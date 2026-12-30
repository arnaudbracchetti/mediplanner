package app.mediplanner.ui.stock

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.Affectation
import app.mediplanner.core.ChoixAspect
import app.mediplanner.core.Forme
import app.mediplanner.core.SpecialitesDesProduits
import app.mediplanner.core.Teinte
import app.mediplanner.core.Annulation
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.Devenir
import app.mediplanner.core.DevenirBoites
import app.mediplanner.core.MondeEntree
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.queDeviennentCesBoites
import app.mediplanner.core.Mouvement
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Produit
import app.mediplanner.core.Prises
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.ReglementBoite
import app.mediplanner.core.ResultatStock
import app.mediplanner.core.estLeMedicamentPrescrit
import app.mediplanner.core.prescriptionsARattacher
import app.mediplanner.core.rechercherSpecialites
import app.mediplanner.core.MAX_RESULTATS
import app.mediplanner.core.PageSpecialites
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Stock
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotReglages
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.lireAJour
import app.mediplanner.ui.pharmacie.bandeauSortie
import app.mediplanner.ui.pharmacie.cocheesValides
import app.mediplanner.ui.ordonnances.mentionTransferts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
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
 * [ratiosTapes] : le texte des champs de ratio, par produit et prescription ([cleRatio]), tel que tapé. [feuille] : la feuille de rattachement ouverte.
 * [menu] : la rangée dont le menu « Corriger » est déplié ; [repartition] : « Répartir » ouvert sur une rangée.
 * [saisie] : « Saisir à la main » ouvert par-dessus l'étape en cours. [devenir] : la feuille « Que deviennent ces boîtes ? »,
 * ouverte par « Entrer en stock » quand l'ordonnance commencée fait sortir du traitement des boîtes qui restent à décider.
 * [annulable] : la dernière boîte ajoutée au scan, que le bandeau propose d'« Annuler », tant qu'aucune autre lecture ni
 * aucun autre geste ne l'a suivie.
 */
data class EntreeEnCours(
    val brouillon: BrouillonEntree,
    val etape: EtapeEntree,
    val bandeau: String? = null,
    val aRemettre: LectureBoite.Videe? = null,
    val ratiosTapes: Map<String, String> = emptyMap(),
    val feuille: FeuilleOuverte? = null,
    val menu: Int? = null,
    val repartition: RepartitionOuverte? = null,
    val saisie: SaisieOuverte? = null,
    val devenir: DevenirBoites? = null,
    val annulable: ScanAnnulable? = null,
)

/** Une boîte de [produit] ajoutée au scan : « Annuler » remet le récapitulatif tel qu'il était [avant] elle. */
data class ScanAnnulable(val avant: BrouillonEntree, val produit: Produit)

/**
 * Le détail ouvert de la prescription [ligne] : son [journal], dans l'ordre où il a été écrit, et [journalDeplie] pour « Tout
 * le journal » ; [ajustement] : « Ajuster » ou « Remettre en stock » ouvert sur une boîte ; [videsDepliees] : « Boîtes vides » ;
 * [prescrits] : les produits qui sont le médicament prescrit, lus dans la base médicaments avec le journal ; [prises] : celles
 * qui ont causé des mouvements du journal.
 */
data class DetailOuvert(
    val ligne: LigneId,
    val journal: List<Mouvement> = emptyList(),
    val journalDeplie: Boolean = false,
    val ajustement: AjustementOuvert? = null,
    val videsDepliees: Boolean = false,
    val feuille: FeuilleReaffectationOuverte? = null,
    val ratioEdite: RatioEdite? = null,
    val pasCeMedicament: ProduitId? = null,
    val prescrits: Set<ProduitId> = emptySet(),
    val aspect: AspectOuvert? = null,
    val prises: Prises = Prises(),
)

/** « Choisir son aspect » ouvert sur ce [produit], tel que touché. */
data class AspectOuvert(val produit: ProduitId, val choix: ChoixAspect)

/**
 * « Pour quelle prescription est cette boîte ? » ouverte sur la [boite] de ce [produit], avec les [prescriptions] du traitement
 * autres que la sienne. [choix] : la prescription touchée qui attend la phrase du ratio, avec son texte [ratioTape].
 * [depuisPasCeMedicament] : ouverte depuis « Ce n'est pas ce médicament » ; l'équivalence disparaît avec la dernière boîte.
 */
data class FeuilleReaffectationOuverte(
    val boite: BoiteId,
    val produit: Produit,
    val prescriptions: List<PrescriptionARattacher>,
    val depuisPasCeMedicament: Boolean,
    val choix: Affectation.Manuelle? = null,
    val ratioTape: String? = null,
)

/** Le bandeau qui suit un geste du détail, pendant 5 secondes : son [texte] et de quoi défaire le geste. */
data class BandeauGeste(val texte: String, val annulation: Annulation)

/** La feuille « Pour quelle prescription est cette boîte ? », ouverte sur la rangée [index]. */
data class FeuilleOuverte(val index: Int, val produit: Produit, val prescriptions: List<PrescriptionARattacher>)

/**
 * Tient les ordonnances, le stock, le seuil de couverture et l'horizon de la liste pharmacie lus dans la base utilisateur, et l'entrée de boîtes en cours.
 * Rien n'entre en stock avant [valider] ; l'entrée en cours est gardée dans la base à chaque changement, jusqu'à validation
 * ou abandon, pour la reprendre après une interruption.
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
    private val _horizon = MutableStateFlow(HorizonPharmacie.PAR_DEFAUT)
    private val _entree = MutableStateFlow<EntreeEnCours?>(null)
    private val _detail = MutableStateFlow<DetailOuvert?>(null)
    private val _confirmation = MutableStateFlow<String?>(null)
    private val _erreur = MutableStateFlow<String?>(null)
    private val _bandeau = MutableStateFlow<BandeauGeste?>(null)
    private val _enAttente = MutableStateFlow<BrouillonEntree?>(null)
    private val _reprise = MutableStateFlow(false)
    private val _boitesCochees = MutableStateFlow<Set<BoiteId>?>(null)
    private val _aspects = MutableStateFlow(AspectsConnus())
    private val _bipScan = MutableStateFlow(false)

    /** L'entrée en cours s'écrit dans la base une fois à la fois, et jamais après « Entrer en stock » ou l'abandon. */
    private val sauvegarde = Mutex()
    private var minuterieBandeau: Job? = null
    private val filtre = FiltreLectures()
    private var enregistrement: Job? = null
    private var rechercheSaisie: Job? = null
    private var relecture: Job? = null

    /** Les lectures et les rattachements passent l'un après l'autre : chacun part du récapitulatif laissé par le précédent. */
    private val lectures = Mutex()

    /** null tant que la base n'est pas lue. */
    val ordonnances: StateFlow<Ordonnances?> = _ordonnances.asStateFlow()
    val stock: StateFlow<Stock?> = _stock.asStateFlow()
    val seuil: StateFlow<SeuilCouverture> = _seuil.asStateFlow()

    /** Les corrections d'aspect, et la spécialité des produits du stock lue dans la base médicaments. */
    val aspects: StateFlow<AspectsConnus> = _aspects.asStateFlow()

    /** Le bip à chaque boîte prise en compte au scan, réglé dans Réglages ; coupé tant qu'il n'a jamais été réglé. */
    val bipScan: StateFlow<Boolean> = _bipScan.asStateFlow()

    /** L'horizon de la liste pharmacie, pour l'onglet Pharmacie, qui lit les mêmes ordonnances et le même stock. */
    val horizon: StateFlow<HorizonPharmacie> = _horizon.asStateFlow()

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

    /** Le bandeau « Annuler » du dernier geste du détail, pendant 5 secondes, même si l'onglet est quitté entre-temps. */
    val bandeau: StateFlow<BandeauGeste?> = _bandeau.asStateFlow()

    /** Les boîtes cochées de l'écran « À rapporter en pharmacie », ouvert depuis l'onglet Pharmacie ; null quand il est fermé. */
    val boitesCochees: StateFlow<Set<BoiteId>?> = _boitesCochees.asStateFlow()

    /** La feuille « Reprendre l'entrée en cours » est ouverte sur cette entrée laissée en cours ; null sinon. */
    val reprise: StateFlow<BrouillonEntree?> = combine(_enAttente, _reprise) { b, ouverte -> b.takeIf { ouverte } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // chaque changement du récapitulatif est gardé ; la dernière valeur gagne
        viewModelScope.launch {
            _entree.map { it?.brouillon }.distinctUntilChanged().drop(1).collectLatest { garderEntree() }
        }
    }

    /** Écrit l'entrée affichée à cet instant ; sans entrée, il n'y a plus rien à reprendre. */
    private suspend fun garderEntree() = sauvegarde.withLock {
        val brouillon = _entree.value?.brouillon ?: BrouillonEntree()
        try {
            withContext(Dispatchers.IO) { stockDepot.enregistrer(brouillon) }
        } catch (e: SQLException) {
            // la reprise après interruption est un filet : l'entrée reste à l'écran
        }
    }

    /**
     * Relit ordonnances, stock, seuil et horizon chaque fois que l'appli ou l'onglet revient au premier plan : ils ont pu changer ailleurs.
     * Une relecture encore en cours est annulée : une lecture plus ancienne, finie après, écraserait la plus récente.
     */
    fun relire() {
        if (enregistrement?.isActive == true) return
        relecture?.cancel()
        relecture = viewModelScope.launch {
            val (ordonnances, stock, reglagesLus) = withContext(Dispatchers.IO) {
                Triple(
                    ordonnancesDepot.lireAJour(maintenant()),
                    stockDepot.lireStock(),
                    Triple(reglages.lireSeuilCouverture(), reglages.lireHorizonPharmacie(), reglages.lireBipScan()),
                )
            }
            val (seuil, horizon, bip) = reglagesLus
            val enAttente = if (_entree.value == null) withContext(Dispatchers.IO) { stockDepot.lireEntree() } else null
            _ordonnances.value = ordonnances
            _stock.value = stock
            _seuil.value = seuil
            _horizon.value = horizon
            _bipScan.value = bip
            // une prescription a pu sortir du traitement pendant l'entrée, une ordonnance proposée a pu commencer ailleurs
            _entree.update { e ->
                e?.copy(
                    brouillon = e.brouillon.aJour(ordonnances, stock, maintenant().date),
                    annulable = e.annulable?.let { it.copy(avant = it.avant.aJour(ordonnances, stock, maintenant().date)) },
                )
            }
            if (_entree.value == null) _enAttente.value = enAttente
            relireJournal()
            relireAspects(stock)
        }
    }

    /** Les corrections d'aspect, et la spécialité (CIS) de chaque produit que la base médicaments connaît. */
    private suspend fun relireAspects(stock: Stock) {
        try {
            _aspects.value = withContext(Dispatchers.IO) {
                AspectsConnus(
                    stockDepot.lireAspects(),
                    SpecialitesDesProduits(stock.produits.mapNotNull { p -> p.cip13?.let { base.presentation(it) }?.let { p.id to it.cis } }.toMap()),
                )
            }
        } catch (e: SQLException) {
            // sans aspects lus, les produits gardent leur silhouette : rien n'est perdu
        }
    }

    /** Le dessin d'un produit touché dans le détail : « Choisir son aspect » s'ouvre sur son aspect connu, ou sur la silhouette de son unité. */
    fun ouvrirAspect(produit: ProduitId) {
        val stock = _stock.value ?: return
        val d = _detail.value ?: return
        val ligne = _ordonnances.value?.ligneDuTraitement(d.ligne) ?: return
        val p = stock.produit(produit) ?: return
        val choix = ChoixAspect.pour(uniteProduit(stock, produit, ligne), _aspects.value.de(p))
        _detail.update { it?.copy(aspect = AspectOuvert(produit, choix), ajustement = null) }
    }

    fun choisirForme(forme: Forme) = changerAspect { it.choisirForme(forme) }

    fun choisirTeinte(teinte: Teinte) = changerAspect { it.choisirCouleur(teinte) }

    fun choisirTeinteSecondaire(teinte: Teinte) = changerAspect { it.choisirCouleurSecondaire(teinte) }

    private fun changerAspect(changement: (ChoixAspect) -> ChoixAspect) =
        _detail.update { d -> d?.copy(aspect = d.aspect?.let { it.copy(choix = changement(it.choix)) }) }

    fun fermerAspect() = _detail.update { it?.copy(aspect = null) }

    /** « Enregistrer » : l'aspect vaut pour toute la spécialité du produit, ou pour lui seul hors base ; l'écran se referme. */
    fun enregistrerAspect() {
        val stock = _stock.value ?: return
        val ouvert = _detail.value?.aspect ?: return
        val aspect = ouvert.choix.aspect ?: return
        val produit = stock.produit(ouvert.produit) ?: return
        val connus = _aspects.value
        val resultat = connus.aspects.corriger(produit, aspect, connus.specialites)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { stockDepot.enregistrer(resultat.correction) }
            } catch (e: SQLException) {
                _erreur.value = "L'aspect n'a pas pu être enregistré. Réessaie."
                return@launch
            }
            _aspects.update { it.copy(aspects = resultat.aspects) }
            _detail.update { it?.copy(aspect = null) }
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
        oublierBandeau()
    }

    /** « Changer de prescription » : la feuille s'ouvre sur les autres prescriptions, les probables en tête. */
    fun ouvrirReaffectation(boite: BoiteId) = ouvrirFeuille(boite, depuisPasCeMedicament = false)

    /** « Changer de prescription » sous « Ce n'est pas ce médicament ». */
    fun changerDePrescription(boite: BoiteId) = ouvrirFeuille(boite, depuisPasCeMedicament = true)

    private fun ouvrirFeuille(boite: BoiteId, depuisPasCeMedicament: Boolean) {
        val ordonnances = _ordonnances.value ?: return
        val stock = _stock.value ?: return
        val b = stock.boites.firstOrNull { it.id == boite } ?: return
        val produit = stock.produit(b.produit) ?: return
        viewModelScope.launch {
            val prescriptions = withContext(Dispatchers.IO) { ordonnances.prescriptionsARattacher(produit, base) }.filter { it.ligne.id != b.ligne }
            _detail.update { it?.copy(feuille = FeuilleReaffectationOuverte(boite, produit, prescriptions, depuisPasCeMedicament), ajustement = null) }
        }
    }

    fun fermerReaffectation() = _detail.update { it?.copy(feuille = null) }

    /**
     * Une prescription touchée dans la feuille : avec une équivalence, ou par le groupe générique, la boîte y passe tout de
     * suite ; sinon la phrase du ratio s'affiche, préremplie.
     */
    fun choisirPrescription(ligne: LigneId) {
        val stock = _stock.value ?: return
        val feuille = _detail.value?.feuille ?: return
        val choisie = feuille.prescriptions.firstOrNull { it.ligne.id == ligne }?.ligne ?: return
        viewModelScope.launch {
            when (val affectation = withContext(Dispatchers.IO) { stock.affectationPour(feuille.produit, choisie, base) }) {
                is Affectation.Manuelle -> _detail.update { d ->
                    d?.copy(feuille = d.feuille?.copy(choix = affectation, ratioTape = affectation.ratio?.let(::decimal)))
                }
                else -> reaffecter(feuille, affectation)
            }
        }
    }

    /** Le ratio tapé dans la phrase de la feuille. */
    fun ratioReaffectation(texte: String) = _detail.update { d ->
        val f = d?.feuille ?: return@update d
        val choix = f.choix ?: return@update d
        val tape = ratioTape(texte)
        d.copy(feuille = f.copy(choix = choix.copy(ratio = ratioLu(tape)), ratioTape = tape))
    }

    /** « Enregistrer » sous la phrase du ratio : la boîte passe sur la prescription choisie, l'équivalence est créée. */
    fun enregistrerReaffectation() {
        val feuille = _detail.value?.feuille ?: return
        val choix = feuille.choix?.takeIf { ratioPermis(it.ratio) } ?: return
        reaffecter(feuille, choix)
    }

    private fun reaffecter(feuille: FeuilleReaffectationOuverte, affectation: Affectation) {
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        val resultat = try {
            if (feuille.depuisPasCeMedicament) {
                stock.reglerPasCeMedicament(feuille.boite, ReglementBoite.ChangerDePrescription(affectation), ordonnances, maintenant(), identifiants)
            } else {
                stock.reaffecter(feuille.boite, affectation, ordonnances, maintenant(), identifiants)
            }
        } catch (e: IllegalStateException) {
            _erreur.value = "Cette prescription n'est plus en cours."
            return
        }
        geste(resultat, stock, "La boîte n'a pas pu changer de prescription. Réessaie.")
    }

    /** « Modifier le ratio » d'un produit équivalent : la phrase s'ouvre, préremplie ; touché à nouveau, elle se replie. */
    fun modifierRatio(produit: ProduitId) {
        val stock = _stock.value ?: return
        _detail.update { d ->
            d?.copy(
                ratioEdite = if (d.ratioEdite?.produit == produit) null else RatioEdite(produit, decimal(stock.ratio(produit, d.ligne))),
                pasCeMedicament = null,
            )
        }
    }

    fun ratioEquivalence(texte: String) = _detail.update { d -> d?.copy(ratioEdite = d.ratioEdite?.copy(texte = ratioTape(texte))) }

    fun fermerRatio() = _detail.update { it?.copy(ratioEdite = null) }

    /** « Enregistrer » le ratio : toutes les boîtes de ce produit sur la prescription sont recomptées, sans mouvement. */
    fun enregistrerRatio() {
        val stock = _stock.value ?: return
        val d = _detail.value ?: return
        val r = d.ratioEdite?.takeIf { it.permis } ?: return
        geste(stock.modifierRatio(r.produit, d.ligne, checkNotNull(r.ratioLu)), stock, "L'équivalence n'a pas pu être enregistrée. Réessaie.")
    }

    /** « Ce n'est pas ce médicament » sur un produit équivalent : le panneau s'ouvre ; touché à nouveau, il se replie. */
    fun pasCeMedicament(produit: ProduitId) = _detail.update { d ->
        d?.copy(pasCeMedicament = if (d.pasCeMedicament == produit) null else produit, ratioEdite = null)
    }

    fun fermerPasCeMedicament() = _detail.update { it?.copy(pasCeMedicament = null) }

    /** « Sortir du stock » : la boîte sort entière par un ajustement « autre » ; la dernière emporte l'équivalence. */
    fun sortirDuStock(boite: BoiteId) {
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        if (_detail.value?.pasCeMedicament == null) return
        val resultat = stock.reglerPasCeMedicament(boite, ReglementBoite.SortirDuStock, ordonnances, maintenant(), identifiants)
        geste(resultat, stock, "La boîte n'a pas pu sortir du stock. Réessaie.")
    }

    /** « Confirmer », quand il ne reste aucune boîte non vide de ce produit : l'équivalence disparaît. */
    fun confirmerPasCeMedicament() {
        val stock = _stock.value ?: return
        val d = _detail.value ?: return
        val produit = d.pasCeMedicament ?: return
        if (stock.boitesARegler(produit, d.ligne).isNotEmpty()) return
        geste(stock.supprimerEquivalence(produit, d.ligne), stock, "L'équivalence n'a pas pu être supprimée. Réessaie.")
    }

    /**
     * Un geste du détail : tout s'écrit en une transaction, puis seulement le nouveau stock s'affiche ; les panneaux et la
     * feuille se replient, et le bandeau dit ce qui s'est passé, avec « Annuler ».
     */
    private fun geste(resultat: ResultatStock, avant: Stock, echec: String, texte: String? = null) {
        val ordonnances = _ordonnances.value ?: return
        val annulation = checkNotNull(resultat.annulation) { "Un geste du détail s'annule toujours" }
        ecrire(resultat, echec) {
            _detail.update { d ->
                d?.copy(
                    feuille = null,
                    ajustement = null,
                    ratioEdite = null,
                    pasCeMedicament = d.pasCeMedicament?.takeIf { resultat.stock.estEquivalent(it, d.ligne) },
                )
            }
            relireJournal()
            // une boîte qui n'est plus hors traitement ne reste pas cochée
            _boitesCochees.update { c -> c?.let { cocheesValides(ordonnances, resultat.stock, it) } }
            montrerBandeau(BandeauGeste(texte ?: bandeauStock(resultat, avant, ordonnances), annulation))
        }
    }

    /**
     * Écrit les effets du [resultat] en une transaction, hors du fil principal, un enregistrement à la fois. En cas d'échec,
     * [echec] s'affiche et rien ne change à l'écran ; sinon le nouveau stock s'affiche, puis [ensuite].
     */
    private fun ecrire(resultat: ResultatStock, echec: String, ensuite: suspend () -> Unit) {
        if (enregistrement?.isActive == true) return
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { stockDepot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = echec
                return@launch
            }
            _erreur.value = null
            _stock.value = resultat.stock
            ensuite()
        }
    }

    /** « À rapporter en pharmacie (N) » en bas de l'onglet Pharmacie : l'écran s'ouvre, rien n'est coché. */
    fun ouvrirARapporter() {
        _erreur.value = null
        _boitesCochees.value = emptySet()
    }

    fun fermerARapporter() {
        _boitesCochees.value = null
        oublierBandeau()
    }

    /** Coche ou décoche une boîte. */
    fun cocher(boite: BoiteId) = _boitesCochees.update { c -> c?.let { if (boite in it) it - boite else it + boite } }

    /** « Tout cocher », ou « Tout décocher » quand toutes les boîtes hors traitement le sont déjà. */
    fun toutCocher() {
        val ordonnances = _ordonnances.value ?: return
        val toutes = _stock.value?.horsTraitement(ordonnances)?.map { it.id }?.toSet() ?: return
        _boitesCochees.update { c -> c?.let { if (it.containsAll(toutes)) emptySet() else toutes } }
    }

    /** « Rapportées en pharmacie » : chaque boîte cochée passe à 0, par un ajustement « rapportée », avec « Annuler ». */
    fun rapporter() = sortirHorsTraitement(RaisonAjustement.RAPPORTEE)

    /** « Garder hors suivi » : chaque boîte cochée passe à 0, par un ajustement « sortie du suivi », avec « Annuler ». */
    fun garderHorsSuivi() = sortirHorsTraitement(RaisonAjustement.SORTIE_DU_SUIVI)

    private fun sortirHorsTraitement(raison: RaisonAjustement) {
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        val cochees = cocheesValides(ordonnances, stock, _boitesCochees.value ?: return)
        if (cochees.isEmpty()) return
        val boites = stock.boites.map { it.id }.filter { it in cochees }
        val resultat = stock.sortirHorsTraitement(boites, raison, ordonnances, maintenant(), identifiants)
        geste(resultat, stock, "Ces boîtes n'ont pas pu sortir du stock. Réessaie.", bandeauSortie(raison, boites.size))
    }

    /**
     * « Aussi prescrite par le Dr X : la remettre dans le traitement » : la boîte passe sur cette prescription, qui a déjà une
     * équivalence avec son produit. Jamais d'office : seulement au toucher.
     */
    fun remettreDansLeTraitement(boite: BoiteId, ligne: LigneId) {
        val stock = _stock.value ?: return
        val ordonnances = _ordonnances.value ?: return
        val resultat = try {
            stock.reaffecter(boite, Affectation.Memorisee(ligne), ordonnances, maintenant(), identifiants)
        } catch (e: IllegalStateException) {
            _erreur.value = "Cette prescription n'est plus en cours."
            return
        }
        geste(resultat, stock, "La boîte n'a pas pu revenir dans le traitement. Réessaie.")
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
        val stock = _stock.value ?: return
        val a = _detail.value?.ajustement ?: return
        val raison = a.raison ?: return
        if (!stock.peutAjuster(a.boite, raison, a.quantiteLue)) return
        geste(stock.ajuster(a.boite, raison, a.quantiteLue, a.noteLue, maintenant(), identifiants), stock, "L'ajustement n'a pas pu être enregistré. Réessaie.")
    }

    private fun montrerBandeau(bandeau: BandeauGeste) {
        _bandeau.value = bandeau
        minuterieBandeau?.cancel()
        minuterieBandeau = viewModelScope.launch {
            delay(DUREE_BANDEAU_MS)
            _bandeau.value = null
        }
    }

    /** « Annuler » dans le bandeau : le dernier geste est défait, en une transaction (voir [Stock.annuler]). */
    fun annuler() {
        if (enregistrement?.isActive == true) return
        val stock = _stock.value ?: return
        val annulation = _bandeau.value?.annulation ?: return
        oublierBandeau()
        ecrire(stock.annuler(annulation), "Ce geste n'a pas pu être annulé.") { relireJournal() }
    }

    /** Le dernier geste ne s'annule plus. */
    private fun oublierBandeau() {
        minuterieBandeau?.cancel()
        _bandeau.value = null
    }

    /** « Tout le journal », puis « Moins ». */
    fun basculerJournal() = _detail.update { it?.copy(journalDeplie = !it.journalDeplie) }

    /** Relit le journal de la prescription ouverte, et lesquels de ses produits sont le médicament prescrit lui-même. */
    private suspend fun relireJournal() {
        val ligne = _detail.value?.ligne ?: return
        val stock = _stock.value
        val l = _ordonnances.value?.traitement?.firstOrNull { it.id == ligne }
        val (journal, prescrits, prises) = withContext(Dispatchers.IO) {
            val produits = stock?.equivalences.orEmpty().filter { it.ligne == ligne }.mapNotNull { stock?.produit(it.produit) }
            Triple(
                stockDepot.mouvements(ligne),
                produits.filter { p -> l != null && base.estLeMedicamentPrescrit(p, l) }.map { it.id }.toSet(),
                stockDepot.prisesDuJournal(ligne),
            )
        }
        _detail.update { d -> d?.takeIf { it.ligne == ligne }?.copy(journal = journal, prescrits = prescrits, prises = prises) }
    }

    /**
     * « Entrer des boîtes » : le scanner s'ouvre sur un récapitulatif vide ; si une entrée a été laissée en cours, la feuille
     * propose d'abord de la reprendre ou de recommencer. Sans effet tant que la base n'est pas lue : l'entrée laissée n'est
     * pas encore connue, et une entrée vide l'effacerait.
     */
    fun commencerEntree() {
        if (_stock.value == null) return
        _erreur.value = null
        _confirmation.value = null
        if (_enAttente.value?.rangees?.isNotEmpty() == true) {
            _reprise.value = true
            return
        }
        _entree.value = EntreeEnCours(BrouillonEntree(), EtapeEntree.SCAN)
    }

    /** « Reprendre l'entrée en cours » : son récapitulatif s'ouvre, à jour du traitement d'aujourd'hui. */
    fun reprendreEntree() {
        val brouillon = _enAttente.value ?: return
        val ordonnances = _ordonnances.value ?: return
        val stock = _stock.value ?: return
        fermerReprise()
        _enAttente.value = null
        _entree.value = EntreeEnCours(brouillon.aJour(ordonnances, stock, maintenant().date), EtapeEntree.RECAPITULATIF)
    }

    /** « Recommencer » : l'entrée laissée en cours est oubliée, le scanner s'ouvre sur un récapitulatif vide. */
    fun recommencerEntree() {
        fermerReprise()
        _enAttente.value = null
        _entree.value = EntreeEnCours(BrouillonEntree(), EtapeEntree.SCAN)
    }

    /** La feuille se ferme sans choix : l'entrée reste en attente. */
    fun fermerReprise() {
        _reprise.value = false
    }

    /**
     * Un code lu par le scanner, qui reste ouvert. Le même code vu sans interruption ne compte qu'une fois. La lecture
     * interroge la base médicaments, hors du fil principal ; [onAjoutee] est appelé quand une boîte a pris sa place dans
     * le récapitulatif : l'écran vibre alors, et bipe si le bip est activé. Le bandeau propose alors d'annuler ce scan.
     */
    fun codeLu(texte: String, onAjoutee: () -> Unit) {
        if (_entree.value?.etape != EtapeEntree.SCAN) return
        // sans base lue, rien ne se place
        if (_stock.value == null || _ordonnances.value == null) return
        if (!filtre.nouveau(texte, horlogeMs())) return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.takeIf { it.etape == EtapeEntree.SCAN }?.brouillon ?: return@withLock
                val monde = monde(brouillon) ?: return@withLock
                val lecture = withContext(Dispatchers.IO) { brouillon.boiteLue(texte, monde.stock, monde.ordonnances, base) }
                val ajoutee = lecture as? LectureBoite.Ajoutee
                _entree.update {
                    it?.copy(
                        brouillon = ajoutee?.brouillon ?: brouillon,
                        bandeau = bandeauScan(lecture),
                        aRemettre = aRemettre(lecture),
                        annulable = ajoutee?.let { a -> ScanAnnulable(brouillon, a.produit) },
                    )
                }
                if (vibre(lecture)) onAjoutee()
            }
        }
    }

    /**
     * « Remettre en stock » dans le bandeau d'une boîte vidée qu'on vient de rescanner : elle entre dans le récapitulatif, sur
     * sa prescription d'avant, et attend ses unités restantes. Elle ne reviendra qu'à « Entrer en stock ».
     */
    fun remettreDepuisScan() {
        val lecture = _entree.value?.aRemettre ?: return
        modifier { e ->
            if (e.brouillon.rangees.any { it.remise == lecture.boite.id }) return@modifier e.copy(aRemettre = null)
            e.copy(brouillon = e.brouillon.remettre(lecture.boite, lecture.produit), bandeau = bandeauRemise(lecture.produit), aRemettre = null, annulable = null)
        }
    }

    /**
     * « Annuler » dans le bandeau de la boîte qu'on vient de scanner : le récapitulatif redevient ce qu'il était avant elle,
     * et la même boîte peut être scannée de nouveau.
     */
    fun annulerScan() = modifier { e ->
        val a = e.annulable?.takeIf { e.etape == EtapeEntree.SCAN } ?: return@modifier e
        e.copy(brouillon = a.avant, bandeau = bandeauAnnulation(a.produit), aRemettre = null, annulable = null)
    }

    /** « Saisir à la main », sous le scanner ou dans le récapitulatif : la recherche s'ouvre, vide. */
    fun ouvrirSaisie() = _entree.update { it?.copy(saisie = SaisieOuverte(), bandeau = null, aRemettre = null, annulable = null) }

    /**
     * Retour depuis « Saisir à la main » : du formulaire hors base ou des conditionnements vers la recherche, gardée telle
     * qu'elle était ; depuis la recherche, l'étape d'avant revient.
     */
    fun retourSaisie() = _entree.update { e ->
        val s = e?.saisie ?: return@update e
        e.copy(
            saisie = when {
                s.horsBase != null -> s.copy(horsBase = null)
                s.specialite != null -> s.copy(specialite = null, conditionnements = emptyList())
                else -> null
            },
        )
    }

    /** Le texte cherché : la base médicaments est interrogée hors du fil principal ; une base illisible ne trouve rien. */
    fun texteSaisie(texte: String) {
        _entree.update { e -> e?.copy(saisie = e.saisie?.copy(texte = texte)) }
        chercherSaisie(texte, MAX_RESULTATS)
    }

    /** « Voir plus » : la recherche affichée propose ses spécialités suivantes, à la suite des premières. */
    fun voirPlusSaisie() {
        val s = _entree.value?.saisie ?: return
        chercherSaisie(s.texte, s.resultats.size + MAX_RESULTATS)
    }

    private fun chercherSaisie(texte: String, nombre: Int) {
        rechercheSaisie?.cancel()
        rechercheSaisie = viewModelScope.launch {
            val page = try {
                withContext(Dispatchers.IO) { base.rechercherSpecialites(texte, nombre) }
            } catch (e: SQLException) {
                PageSpecialites(emptyList(), encore = false)
            }
            _entree.update { e ->
                e?.copy(saisie = e.saisie?.takeIf { it.texte == texte }?.copy(resultats = page.specialites, encore = page.encore, cherche = texte) ?: e.saisie)
            }
        }
    }

    /** Une spécialité touchée : ses conditionnements s'affichent. */
    fun choisirSpecialite(cis: String) {
        val specialite = _entree.value?.saisie?.resultats?.firstOrNull { it.cis == cis } ?: return
        viewModelScope.launch {
            val conditionnements = try {
                withContext(Dispatchers.IO) { base.presentations(cis) }
            } catch (e: SQLException) {
                emptyList()
            }
            _entree.update { e -> e?.copy(saisie = e.saisie?.copy(specialite = specialite, conditionnements = conditionnements)) }
        }
    }

    /** Un conditionnement touché : la boîte entre au récapitulatif comme une boîte scannée sans code, et la saisie se ferme. */
    fun choisirConditionnement(cip13: String) {
        // sans base lue, rien ne se place
        if (_stock.value == null || _ordonnances.value == null) return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.brouillon ?: return@withLock
                val monde = monde(brouillon) ?: return@withLock
                val lecture = try {
                    withContext(Dispatchers.IO) { brouillon.saisie(cip13, monde.stock, monde.ordonnances, base) }
                } catch (e: SQLException) {
                    return@withLock
                }
                modifier { it.copy(brouillon = lecture.brouillon, saisie = null, bandeau = bandeauScan(lecture)) }
            }
        }
    }

    /** « Il n'est pas dans la base » : le formulaire du produit hors base s'ouvre, avec le nom déjà cherché. */
    fun ouvrirHorsBase() = _entree.update { e -> e?.copy(saisie = e.saisie?.let { it.copy(horsBase = HorsBaseTape(nom = it.texte.trim())) }) }

    /** Le nom tapé dans le formulaire du produit hors base. */
    fun nomHorsBase(texte: String) = _entree.update { e ->
        e?.copy(saisie = e.saisie?.let { s -> s.copy(horsBase = s.horsBase?.copy(nom = texte.take(LONGUEUR_NOM))) })
    }

    /** Les unités par boîte tapées hors base : chiffres seuls. */
    fun unitesHorsBase(texte: String) = _entree.update { e ->
        e?.copy(saisie = e.saisie?.let { s -> s.copy(horsBase = s.horsBase?.copy(unites = unitesTapees(texte)?.toString().orEmpty())) })
    }

    /** « Ajouter » : le produit hors base entre au récapitulatif, à rattacher à une prescription, et la saisie se ferme. */
    fun ajouterHorsBase() {
        // sans base lue, rien ne se place
        if (_stock.value == null || _ordonnances.value == null) return
        val tape = _entree.value?.saisie?.horsBase ?: return
        val unites = unitesTapees(tape.unites)?.takeIf { it > 0 } ?: return
        if (tape.nom.isBlank()) return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.brouillon ?: return@withLock
                val monde = monde(brouillon) ?: return@withLock
                val lecture = withContext(Dispatchers.IO) { brouillon.horsBase(tape.nom, unites, monde.stock, monde.ordonnances, base, identifiants) }
                modifier { it.copy(brouillon = lecture.brouillon, saisie = null, bandeau = bandeauScan(lecture)) }
            }
        }
    }

    /** Le nom tapé pour un produit inconnu de la base, dans sa rangée du récapitulatif. */
    fun nom(index: Int, texte: String) = modifier { e ->
        if (e.brouillon.rangees.getOrNull(index)?.aCompleter != true) e else e.copy(brouillon = e.brouillon.avecNom(index, texte.take(LONGUEUR_NOM)))
    }

    /** « Voir le récapitulatif » sous le scanner. */
    fun voirRecapitulatif() = _entree.update { it?.copy(etape = EtapeEntree.RECAPITULATIF, bandeau = null, aRemettre = null, annulable = null) }

    /** « Scanner d'autres boîtes » depuis le récapitulatif : le récapitulatif a pu changer, plus rien n'est à annuler. */
    fun reprendreScan() = _entree.update { it?.copy(etape = EtapeEntree.SCAN, annulable = null) }

    /** Les unités par boîte tapées dans une rangée ; seuls les chiffres comptent, un champ vide bloque le bouton final. */
    fun unites(index: Int, texte: String) = modifier { e ->
        // une boîte remise garde ses unités initiales
        if (e.brouillon.rangees.getOrNull(index)?.remise != null) e else e.copy(brouillon = e.brouillon.avecUnitesParBoite(index, unitesTapees(texte)))
    }

    /** Le choix d'une prescription sur la rangée [index] « à choisir ». */
    fun choisir(index: Int, ligne: LigneId) {
        modifier { e -> monde(e.brouillon)?.let { e.copy(brouillon = e.brouillon.choisir(index, ligne, it.stock)) } ?: e }
    }

    /** « Rattacher à une prescription » ou « Changer de prescription » : la feuille s'ouvre, les probables en tête. */
    fun ouvrirRattachement(index: Int) {
        val brouillon = _entree.value?.brouillon ?: return
        val ordonnances = monde(brouillon)?.ordonnances ?: return
        val rangee = brouillon.rangees.getOrNull(index) ?: return
        val produit = rangee.produit
        viewModelScope.launch {
            // la prescription actuelle de la rangée n'est pas un changement
            val prescriptions = withContext(Dispatchers.IO) { ordonnances.prescriptionsARattacher(produit, base) }.filter { it.ligne.id != rangee.ligne }
            _entree.update { it?.copy(feuille = FeuilleOuverte(index, produit, prescriptions)) }
        }
    }

    fun fermerRattachement() = _entree.update { it?.copy(feuille = null) }

    /** Une prescription touchée dans la feuille : la rangée y passe, avec la phrase du ratio quand il faut un ratio. */
    fun rattacher(ligne: LigneId) {
        val feuille = _entree.value?.feuille ?: return
        val choisie = feuille.prescriptions.firstOrNull { it.ligne.id == ligne }?.ligne ?: return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.brouillon ?: return@withLock
                val stock = monde(brouillon)?.stock ?: return@withLock
                val rattache = withContext(Dispatchers.IO) { brouillon.rattacher(feuille.index, choisie, stock, base) }
                modifier { it.copy(brouillon = rattache, feuille = null, ratiosTapes = it.ratiosTapes - cleRatio(feuille.produit.id, ligne)) }
            }
        }
    }

    /** Le ratio tapé dans la phrase d'une rangée rattachée à la main ; un texte illisible ou vide bloque le bouton final. */
    fun ratio(index: Int, texte: String) = modifier { e ->
        val rangee = e.brouillon.rangees.getOrNull(index) ?: return@modifier e
        val manuelle = rangee.affectation as? Affectation.Manuelle ?: return@modifier e
        val tape = ratioTape(texte)
        e.copy(brouillon = e.brouillon.avecRatio(index, ratioLu(tape)), ratiosTapes = e.ratiosTapes + (cleRatio(rangee.produit.id, manuelle.ligne) to tape))
    }

    /** « Retirer la rangée » : la rangée et ses boîtes quittent le récapitulatif. */
    fun retirer(index: Int) = corriger { it.retirerRangee(index) }

    /** « Retirer une boîte » : la dernière scannée quitte la rangée. */
    fun retirerDerniereBoite(index: Int) = corriger { it.retirerDerniereBoite(index) }

    /** « Une boîte est entamée » : elle sort dans sa propre rangée, qui attend ses unités restantes. */
    fun entamer(index: Int) = corriger { it.entamer(index) }

    /** Les unités restantes tapées dans une rangée entamée ; seuls les chiffres comptent. */
    fun restantes(index: Int, texte: String) = modifier { it.copy(brouillon = it.brouillon.avecUnitesRestantes(index, unitesTapees(texte))) }

    /** « Corriger » sur une rangée : son menu se déplie ; touché à nouveau, il se replie. */
    fun basculerMenu(index: Int) = _entree.update { it?.copy(menu = if (it.menu == index) null else index, repartition = null) }

    /** « Répartir » dans le menu : la question s'ouvre sur la rangée, une boîte proposée. */
    fun ouvrirRepartition(index: Int) = _entree.update { it?.copy(menu = null, repartition = RepartitionOuverte(index, "1")) }

    /** Le nombre de boîtes tapé sous « Répartir » : chiffres seuls. */
    fun repartitionTapee(texte: String) = _entree.update { e -> e?.copy(repartition = e.repartition?.copy(texte = texte.filter(Char::isDigit).take(3))) }

    /** « Annuler » sous « Répartir » : rien ne change. */
    fun fermerRepartition() = _entree.update { it?.copy(repartition = null) }

    /** « Répartir » sous la question : ces boîtes passent dans une rangée en dessous, prescription à choisir. */
    fun repartir() {
        val e = _entree.value ?: return
        val r = e.repartition ?: return
        val rangee = e.brouillon.rangees.getOrNull(r.index)?.takeIf { it.peutRepartir } ?: return
        val nombre = nombreAPartager(r.texte, rangee) ?: return
        corriger { it.repartir(r.index, nombre) }
    }

    /** Un geste du menu : il change les rangées, donc le menu et « Répartir » se referment. */
    private fun corriger(geste: (BrouillonEntree) -> BrouillonEntree) = modifier { it.copy(brouillon = geste(it.brouillon), menu = null, repartition = null) }

    /** Change l'entrée en cours, sauf pendant « Entrer en stock » : les boîtes entrent telles qu'elles étaient au toucher. */
    private fun modifier(f: (EntreeEnCours) -> EntreeEnCours) {
        if (enregistrement?.isActive == true) return
        _entree.update { it?.let(f) }
    }

    /** Retour depuis le scan ou le récapitulatif : rien n'entre en stock, et l'entrée n'est plus à reprendre. */
    fun abandonner() {
        _entree.value = null
        _erreur.value = null
    }

    fun effacerConfirmation() {
        _confirmation.value = null
    }

    /**
     * Ce que voit l'entrée [brouillon] : le traitement et le stock enregistrés, avec ses ordonnances commencées démarrées
     * aujourd'hui ; null tant que la base n'est pas lue.
     */
    private fun monde(brouillon: BrouillonEntree): MondeEntree? {
        val ordonnances = _ordonnances.value ?: return null
        val stock = _stock.value ?: return null
        return brouillon.monde(ordonnances, stock, maintenant().date)
    }

    /**
     * « Commencer » dans le bandeau de l'ordonnance en attente [ordonnance] : ses prescriptions deviennent possibles, et les
     * boîtes qui la concernent y passent. Elle ne démarre qu'à « Entrer en stock ».
     */
    fun commencerOrdonnance(ordonnance: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        val stock = _stock.value ?: return
        viewModelScope.launch {
            lectures.withLock {
                val brouillon = _entree.value?.brouillon?.takeIf { ordonnance in it.aProposer } ?: return@withLock
                val commence = try {
                    withContext(Dispatchers.IO) { brouillon.commencer(ordonnance, stock, ordonnances, base, maintenant().date) }
                } catch (e: IllegalStateException) {
                    // commencée ou supprimée ailleurs entre-temps
                    brouillon.aJour(ordonnances, stock, maintenant().date)
                } catch (e: SQLException) {
                    return@withLock
                }
                modifier { it.copy(brouillon = commence, menu = null, repartition = null) }
            }
        }
    }

    /** « Pas maintenant » : le bandeau disparaît, les boîtes restent sur les prescriptions actives, ou sans prescription. */
    fun pasMaintenant(ordonnance: OrdonnanceId) = modifier { e ->
        if (ordonnance in e.brouillon.aProposer) e.copy(brouillon = e.brouillon.pasMaintenant(ordonnance)) else e
    }

    /**
     * « Entrer en stock ». Avec une ordonnance commencée, elle démarre aujourd'hui : si des boîtes d'une prescription qui quitte
     * le traitement restent à décider, la feuille « Que deviennent ces boîtes ? » s'ouvre d'abord ; sinon tout s'enregistre.
     */
    fun valider() {
        if (enregistrement?.isActive == true) return
        val entree = _entree.value ?: return
        val stock = _stock.value ?: return
        if (!entree.brouillon.peutValider) return
        val monde = monde(entree.brouillon) ?: return
        val devenir = stock.queDeviennentCesBoites(monde.avant, monde.geste)
        if (devenir.aDemander) {
            _entree.update { it?.copy(devenir = devenir) }
            return
        }
        enregistrerEntree(entree.brouillon, monde, devenir)
    }

    /** Dans la feuille, le patient choisit ce que devient la [boite]. */
    fun choisirDevenir(boite: BoiteId, devenir: Devenir) = _entree.update { e -> e?.copy(devenir = e.devenir?.choisir(boite, devenir)) }

    /** « Entrer en stock » dans la feuille : l'ordonnance démarre, les boîtes décidées et les boîtes entrées s'enregistrent ensemble. */
    fun confirmerDevenir() {
        if (enregistrement?.isActive == true) return
        val entree = _entree.value ?: return
        val devenir = entree.devenir?.takeIf { it.peutValider } ?: return
        val monde = monde(entree.brouillon) ?: return
        enregistrerEntree(entree.brouillon, monde, devenir)
    }

    /** « Annuler » dans la feuille : rien ne démarre ni n'entre, le récapitulatif reste ouvert. */
    fun annulerDevenir() {
        if (enregistrement?.isActive == true) return
        _entree.update { it?.copy(devenir = null) }
    }

    /**
     * Enregistre en une transaction le démarrage des ordonnances commencées, ce que deviennent les boîtes qui quittent le
     * traitement, les boîtes entrées et leurs mouvements, puis seulement affiche le nouveau stock, la confirmation, et revient à
     * l'onglet Stock. En cas d'échec, rien n'est affiché comme entré ni commencé et le récapitulatif reste ouvert.
     */
    private fun enregistrerEntree(brouillon: BrouillonEntree, monde: MondeEntree, devenir: DevenirBoites) {
        val stock = _stock.value ?: return
        val resultat = try {
            stock.entrer(brouillon, monde, devenir, maintenant(), identifiants)
        } catch (e: IllegalStateException) {
            // une ordonnance a été archivée ou modifiée entre-temps
            _entree.update { it?.copy(devenir = null) }
            _erreur.value = "Une de ces prescriptions n'est plus en cours. Recommence l'entrée."
            return
        }
        // l'entrée en cours s'efface avec les boîtes, et aucune sauvegarde en retard ne la fait revenir
        enregistrement = viewModelScope.launch {
            sauvegarde.withLock {
                try {
                    withContext(Dispatchers.IO) { stockDepot.terminerEntree(resultat.effets) }
                } catch (e: SQLException) {
                    _entree.update { it?.copy(devenir = null) }
                    _erreur.value = "Les boîtes n'ont pas pu être entrées. Réessaie."
                    return@withLock
                }
                _erreur.value = null
                _ordonnances.value = monde.ordonnances
                _stock.value = resultat.stock
                _entree.value = null
                _confirmation.value = listOfNotNull(confirmationEntree(brouillon.nombreDeBoites), mentionTransferts(devenir)).joinToString(". ")
            }
        }
    }
}

/** Le nom d'un produit saisi par le patient : assez pour « Ramipril Zentiva 10 mg, comprimé sécable ». */
private const val LONGUEUR_NOM = 80

/** Le bandeau « Annuler » d'un geste reste 5 secondes (DESIGN.md, Snackbar). */
private const val DUREE_BANDEAU_MS = 5_000L

/** Un ratio tapé au clavier : chiffres et une seule virgule, au plus trois décimales. */
internal fun ratioTape(texte: String): String {
    val propre = texte.replace('.', ',').filter { it.isDigit() || it == ',' }
    val entier = propre.substringBefore(',').take(4)
    return if (',' in propre) entier + "," + propre.substringAfter(',').filter(Char::isDigit).take(3) else entier
}

/** Un ratio s'enregistre seulement s'il est positif. */
internal fun ratioPermis(ratio: Quantite?): Boolean = ratio != null && ratio > Quantite.ZERO

/** La valeur d'un ratio tapé ; null quand il n'y a pas de chiffre. */
internal fun ratioLu(tape: String): Quantite? =
    tape.takeIf { t -> t.any(Char::isDigit) }?.let { Quantite.parse(if (it.startsWith(',')) "0$it" else it) }

/** Un nombre d'unités par boîte tapé au clavier : chiffres seuls, au plus quatre ; null quand il n'y en a pas. */
internal fun unitesTapees(texte: String): Int? = texte.filter(Char::isDigit).take(4).toIntOrNull()
