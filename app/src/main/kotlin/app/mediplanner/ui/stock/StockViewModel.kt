package app.mediplanner.ui.stock

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.Affectation
import app.mediplanner.core.Annulation
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.Mouvement
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.prescriptionsARattacher
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Stock
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotReglages
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.lireAJour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

/** Le scan en rafale, puis le récapitulatif où l'on confirme les unités. */
enum class EtapeEntree { SCAN, RECAPITULATIF }

/**
 * Une entrée de boîtes en cours : son récapitulatif, l'étape affichée et le bandeau de la dernière lecture.
 * [ratiosTapes] : le texte des champs de ratio, par CIP13, tel que tapé. [feuille] : la feuille de rattachement ouverte.
 */
data class EntreeEnCours(
    val brouillon: BrouillonEntree,
    val etape: EtapeEntree,
    val bandeau: String? = null,
    val ratiosTapes: Map<String, String> = emptyMap(),
    val feuille: FeuilleOuverte? = null,
)

/**
 * Le détail ouvert de la prescription [ligne] : son [journal], dans l'ordre où il a été écrit, et [journalDeplie] pour « Tout
 * le journal » ; [ajustement] : « Ajuster » ou « Remettre en stock » ouvert sur une boîte ; [videsDepliees] : « Boîtes vides ».
 */
data class DetailOuvert(
    val ligne: LigneId,
    val journal: List<Mouvement> = emptyList(),
    val journalDeplie: Boolean = false,
    val ajustement: AjustementOuvert? = null,
    val videsDepliees: Boolean = false,
)

/** Le bandeau « Annuler » qui suit un ajustement, pendant 5 secondes : son [texte] et de quoi défaire l'ajustement. */
data class BandeauAjustement(val texte: String, val annulation: Annulation)

/** La feuille « Pour quelle prescription est cette boîte ? », ouverte sur la rangée [index]. */
data class FeuilleOuverte(val index: Int, val produit: Produit, val prescriptions: List<PrescriptionARattacher>)

/**
 * Tient les ordonnances, le stock et le seuil de couverture lus dans la base utilisateur, et l'entrée de boîtes en cours.
 * L'entrée reste en mémoire : seul [valider] écrit dans la base.
 */
class StockViewModel(
    private val ordonnancesDepot: DepotOrdonnances,
    private val stockDepot: DepotStock,
    private val reglages: DepotReglages,
    private val base: BaseMedicaments,
    private val identifiants: Identifiants,
    private val maintenant: () -> LocalDateTime,
    private val horlogeMs: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _ordonnances = MutableStateFlow<Ordonnances?>(null)
    private val _stock = MutableStateFlow<Stock?>(null)
    private val _seuil = MutableStateFlow(SeuilCouverture.PAR_DEFAUT)
    private val _entree = MutableStateFlow<EntreeEnCours?>(null)
    private val _detail = MutableStateFlow<DetailOuvert?>(null)
    private val _confirmation = MutableStateFlow<String?>(null)
    private val _erreur = MutableStateFlow<String?>(null)
    private val _bandeau = MutableStateFlow<BandeauAjustement?>(null)
    private var minuterieBandeau: Job? = null
    private val filtre = FiltreLectures()
    private var enregistrement: Job? = null

    /** Les lectures et les rattachements passent l'un après l'autre : chacun part du récapitulatif laissé par le précédent. */
    private val lectures = Mutex()

    /** null tant que la base n'est pas lue. */
    val ordonnances: StateFlow<Ordonnances?> = _ordonnances.asStateFlow()
    val stock: StateFlow<Stock?> = _stock.asStateFlow()
    val seuil: StateFlow<SeuilCouverture> = _seuil.asStateFlow()

    /** Le nombre de prescriptions en stock bas, pour la barre du bas ; 0 tant que la base n'est pas lue. */
    val enStockBas: StateFlow<Int> = combine(_ordonnances, _stock, _seuil) { o, s, seuil ->
        if (o == null || s == null) 0 else prescriptionsEnStockBas(o, s, maintenant().date, seuil)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val entree: StateFlow<EntreeEnCours?> = _entree.asStateFlow()

    /** Le détail d'une prescription ouvert depuis une carte de l'onglet Stock ; null sur l'onglet. */
    val detail: StateFlow<DetailOuvert?> = _detail.asStateFlow()

    /** « N boîtes entrées », après « Entrer en stock » ; effacé par [effacerConfirmation]. */
    val confirmation: StateFlow<String?> = _confirmation.asStateFlow()

    /** Message affiché si l'enregistrement a échoué ; le récapitulatif est gardé pour réessayer. */
    val erreur: StateFlow<String?> = _erreur.asStateFlow()

    /** Le bandeau « Annuler » du dernier ajustement, pendant 5 secondes, même si l'onglet est quitté entre-temps. */
    val bandeau: StateFlow<BandeauAjustement?> = _bandeau.asStateFlow()

    /** Relit ordonnances, stock et seuil chaque fois que l'appli ou l'onglet revient au premier plan : ils ont pu changer ailleurs. */
    fun relire() {
        if (enregistrement?.isActive == true) return
        viewModelScope.launch {
            val (ordonnances, stock, seuil) = withContext(Dispatchers.IO) {
                Triple(ordonnancesDepot.lireAJour(maintenant().date), stockDepot.lireStock(), reglages.lireSeuilCouverture())
            }
            _ordonnances.value = ordonnances
            _stock.value = stock
            _seuil.value = seuil
            relireJournal()
        }
    }

    /** Une carte de l'onglet Stock touchée : le détail de sa prescription s'ouvre, avec son journal. */
    fun ouvrirDetail(ligne: LigneId) {
        _erreur.value = null
        _detail.value = DetailOuvert(ligne)
        viewModelScope.launch { relireJournal() }
    }

    fun fermerDetail() {
        _detail.value = null
        oublierAjustement()
    }

    /** « Ajuster » sur une boîte : le panneau se déplie dans sa carte ; touché à nouveau, il se replie. */
    fun ajuster(boite: BoiteId) = _detail.update { d ->
        d?.copy(ajustement = if (d.ajustement?.boite == boite && !d.ajustement.remise) null else AjustementOuvert(boite))
    }

    /** « Remettre en stock » sur une boîte vide : le compte réel est demandé, en inventaire. */
    fun remettreEnStock(boite: BoiteId) = _detail.update { it?.copy(ajustement = AjustementOuvert.remise(boite)) }

    /** « Annuler » sous le panneau : rien n'est enregistré. */
    fun fermerAjustement() = _detail.update { it?.copy(ajustement = null) }

    fun choisirRaison(raison: RaisonAjustement) {
        val stock = _stock.value ?: return
        _detail.update { d ->
            val a = d?.ajustement ?: return@update d
            val boite = stock.boites.firstOrNull { it.id == a.boite } ?: return@update d
            d.copy(ajustement = a.avecRaison(raison, boite))
        }
    }

    /** La quantité tapée : chiffres et une seule virgule, au plus trois décimales. */
    fun quantiteAjustement(texte: String) = _detail.update { d -> d?.copy(ajustement = d.ajustement?.copy(quantite = ratioTape(texte))) }

    fun noteAjustement(texte: String) = _detail.update { d -> d?.copy(ajustement = d.ajustement?.copy(note = texte.take(200))) }

    /** « Boîtes vides (N) » : déplie ou replie la liste. */
    fun basculerVides() = _detail.update { it?.copy(videsDepliees = !it.videsDepliees) }

    /**
     * « Enregistrer » : la boîte et son mouvement s'écrivent ensemble, puis seulement le nouveau stock s'affiche, le panneau se
     * replie et le bandeau « Annuler » apparaît.
     */
    fun enregistrerAjustement() {
        if (enregistrement?.isActive == true) return
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        val a = _detail.value?.ajustement ?: return
        val raison = a.raison ?: return
        if (!stock.peutAjuster(a.boite, raison, a.quantiteLue)) return
        val resultat = stock.ajuster(a.boite, raison, a.quantiteLue, a.noteLue, maintenant(), identifiants)
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { stockDepot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = "L'ajustement n'a pas pu être enregistré. Réessaie."
                return@launch
            }
            _erreur.value = null
            _stock.value = resultat.stock
            _detail.update { it?.copy(ajustement = null) }
            relireJournal()
            montrerBandeau(BandeauAjustement(bandeauAjustement(resultat, stock, ordonnances), checkNotNull(resultat.annulation)))
        }
    }

    private fun montrerBandeau(bandeau: BandeauAjustement) {
        _bandeau.value = bandeau
        minuterieBandeau?.cancel()
        minuterieBandeau = viewModelScope.launch {
            delay(DUREE_BANDEAU_MS)
            _bandeau.value = null
        }
    }

    /** « Annuler » dans le bandeau : le mouvement s'efface et la boîte reprend ses unités et son statut, en une transaction. */
    fun annulerAjustement() {
        if (enregistrement?.isActive == true) return
        val stock = _stock.value ?: return
        val bandeau = _bandeau.value ?: return
        oublierAjustement()
        val resultat = stock.annuler(bandeau.annulation)
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { stockDepot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = "L'ajustement n'a pas pu être annulé."
                return@launch
            }
            _stock.value = resultat.stock
            relireJournal()
        }
    }

    /** Le dernier ajustement ne s'annule plus. */
    private fun oublierAjustement() {
        minuterieBandeau?.cancel()
        _bandeau.value = null
    }

    /** « Tout le journal », puis « Moins ». */
    fun basculerJournal() = _detail.update { it?.copy(journalDeplie = !it.journalDeplie) }

    private suspend fun relireJournal() {
        val ligne = _detail.value?.ligne ?: return
        val journal = withContext(Dispatchers.IO) { stockDepot.mouvements(ligne) }
        _detail.update { d -> d?.takeIf { it.ligne == ligne }?.copy(journal = journal) }
    }

    /** « Entrer des boîtes » : le scanner s'ouvre sur un récapitulatif vide. */
    fun commencerEntree() {
        _erreur.value = null
        _confirmation.value = null
        _entree.value = EntreeEnCours(BrouillonEntree(), EtapeEntree.SCAN)
    }

    /**
     * Un code lu par le scanner, qui reste ouvert. Le même code vu sans interruption ne compte qu'une fois. La lecture
     * interroge la base médicaments, hors du fil principal ; [onAjoutee] est appelé quand une boîte a pris sa place dans
     * le récapitulatif : l'écran vibre alors.
     */
    fun codeLu(texte: String, onAjoutee: () -> Unit) {
        if (_entree.value?.etape != EtapeEntree.SCAN) return
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        if (!filtre.nouveau(texte, horlogeMs())) return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.takeIf { it.etape == EtapeEntree.SCAN }?.brouillon ?: return@withLock
                val lecture = withContext(Dispatchers.IO) { brouillon.boiteLue(texte, stock, ordonnances, base) }
                val apres = (lecture as? LectureBoite.Ajoutee)?.brouillon ?: brouillon
                _entree.update { it?.copy(brouillon = apres, bandeau = bandeauScan(lecture)) }
                if (vibre(lecture)) onAjoutee()
            }
        }
    }

    /** « Voir le récapitulatif » sous le scanner. */
    fun voirRecapitulatif() = _entree.update { it?.copy(etape = EtapeEntree.RECAPITULATIF, bandeau = null) }

    /** « Scanner d'autres boîtes » depuis le récapitulatif. */
    fun reprendreScan() = _entree.update { it?.copy(etape = EtapeEntree.SCAN) }

    /** Les unités par boîte tapées dans une rangée ; seuls les chiffres comptent, un champ vide bloque le bouton final. */
    fun unites(index: Int, texte: String) = _entree.update { it?.copy(brouillon = it.brouillon.avecUnitesParBoite(index, unitesTapees(texte))) }

    /** Le choix d'une prescription sur la rangée [index] « à choisir ». */
    fun choisir(index: Int, ligne: LigneId) {
        val stock = _stock.value ?: return
        _entree.update { it?.copy(brouillon = it.brouillon.choisir(index, ligne, stock)) }
    }

    /** « Rattacher à une prescription » ou « Changer de prescription » : la feuille s'ouvre, les probables en tête. */
    fun ouvrirRattachement(index: Int) {
        val ordonnances = _ordonnances.value ?: return
        val produit = _entree.value?.brouillon?.rangees?.getOrNull(index)?.produit ?: return
        viewModelScope.launch {
            val prescriptions = withContext(Dispatchers.IO) { ordonnances.prescriptionsARattacher(produit, base) }
            _entree.update { it?.copy(feuille = FeuilleOuverte(index, produit, prescriptions)) }
        }
    }

    fun fermerRattachement() = _entree.update { it?.copy(feuille = null) }

    /** Une prescription touchée dans la feuille : la rangée y passe, avec la phrase du ratio quand il faut un ratio. */
    fun rattacher(ligne: LigneId) {
        val stock = _stock.value ?: return
        val feuille = _entree.value?.feuille ?: return
        val choisie = feuille.prescriptions.firstOrNull { it.ligne.id == ligne }?.ligne ?: return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.brouillon ?: return@withLock
                val rattache = withContext(Dispatchers.IO) { brouillon.rattacher(feuille.index, choisie, stock, base) }
                _entree.update { it?.copy(brouillon = rattache, feuille = null, ratiosTapes = it.ratiosTapes - feuille.produit.cip13) }
            }
        }
    }

    /** Le ratio tapé dans la phrase d'une rangée rattachée à la main ; un texte illisible ou vide bloque le bouton final. */
    fun ratio(index: Int, texte: String) = _entree.update { e ->
        val rangee = e?.brouillon?.rangees?.getOrNull(index)?.takeIf { it.affectation is Affectation.Manuelle } ?: return@update e
        val tape = ratioTape(texte)
        e.copy(brouillon = e.brouillon.avecRatio(index, ratioLu(tape)), ratiosTapes = e.ratiosTapes + (rangee.produit.cip13 to tape))
    }

    /** « Retirer » : la rangée quitte le récapitulatif. */
    fun retirer(index: Int) = _entree.update { it?.copy(brouillon = it.brouillon.retirerRangee(index)) }

    /** Retour depuis le scan : rien n'entre en stock. */
    fun abandonner() {
        _entree.value = null
        _erreur.value = null
    }

    fun effacerConfirmation() {
        _confirmation.value = null
    }

    /**
     * « Entrer en stock » : enregistre les boîtes et leurs mouvements, puis seulement affiche le nouveau stock, la confirmation,
     * et revient à l'onglet Stock. En cas d'échec, rien n'est affiché comme entré et le récapitulatif reste ouvert.
     */
    fun valider() {
        if (enregistrement?.isActive == true) return
        val entree = _entree.value ?: return
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        if (!entree.brouillon.peutValider) return
        val resultat = try {
            stock.entrer(entree.brouillon, ordonnances, maintenant(), identifiants)
        } catch (e: IllegalStateException) {
            // une ordonnance a été archivée ou modifiée entre-temps
            _erreur.value = "Une de ces prescriptions n'est plus en cours. Recommence l'entrée."
            return
        }
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { stockDepot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = "Les boîtes n'ont pas pu être entrées. Réessaie."
                return@launch
            }
            _erreur.value = null
            _stock.value = resultat.stock
            _entree.value = null
            _confirmation.value = confirmationEntree(entree.brouillon.nombreDeBoites)
        }
    }
}

/** Le bandeau « Annuler » d'un ajustement reste 5 secondes (DESIGN.md, Snackbar). */
private const val DUREE_BANDEAU_MS = 5_000L

/** Un ratio tapé au clavier : chiffres et une seule virgule, au plus trois décimales. */
internal fun ratioTape(texte: String): String {
    val propre = texte.replace('.', ',').filter { it.isDigit() || it == ',' }
    val entier = propre.substringBefore(',').take(4)
    return if (',' in propre) entier + "," + propre.substringAfter(',').filter(Char::isDigit).take(3) else entier
}

/** La valeur d'un ratio tapé ; null quand il n'y a pas de chiffre. */
internal fun ratioLu(tape: String): Quantite? =
    tape.takeIf { t -> t.any(Char::isDigit) }?.let { Quantite.parse(if (it.startsWith(',')) "0$it" else it) }

/** Un nombre d'unités par boîte tapé au clavier : chiffres seuls, au plus quatre ; null quand il n'y en a pas. */
internal fun unitesTapees(texte: String): Int? = texte.filter(Char::isDigit).take(4).toIntOrNull()
