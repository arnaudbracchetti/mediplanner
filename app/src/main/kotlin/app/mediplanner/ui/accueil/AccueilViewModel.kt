package app.mediplanner.ui.accueil

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BrouillonDeModification
import app.mediplanner.core.BrouillonPrise
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.Effet
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Mouvement
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.ResultatPrises
import app.mediplanner.core.Stock
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotPrises
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.IdentifiantsAleatoires
import app.mediplanner.ui.stock.AspectsConnus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

/** Durée d'affichage du message de confirmation, avec « Modifier ». */
const val DUREE_CONFIRMATION_MS = 5_000L

/**
 * Ce que l'accueil lit en base : les prises, les ordonnances pour les libellés, le stock que décompte une prise, les aspects
 * [connus], et les [mouvements] des prises notées encore modifiables, pour montrer ce qui est vraiment sorti des boîtes.
 */
private data class Lecture(
    val prises: Prises,
    val ordonnances: Ordonnances,
    val stock: Stock,
    val connus: AspectsConnus,
    val mouvements: List<Mouvement>,
) {
    fun produit(prise: PriseId?, ligne: LigneOrdonnance): ProduitDecompte? = produitDecompte(prise, ligne, stock, mouvements, connus)
}

/**
 * Tient les prises lues en base, les prescriptions décochées et l'heure courante. [horloge] donne l'heure locale du
 * téléphone (ADR 0010). [base] : la base médicaments, pour retrouver la spécialité d'un produit et son aspect ; null si
 * elle est illisible (les produits gardent leur silhouette).
 */
class AccueilViewModel(
    private val prises: DepotPrises,
    private val ordonnances: DepotOrdonnances,
    private val stock: DepotStock,
    private val base: BaseMedicaments?,
    private val horloge: () -> LocalDateTime,
) : ViewModel() {

    private val lecture = MutableStateFlow<Lecture?>(null)
    private val decochees = MutableStateFlow(emptyMap<PriseId, Set<LigneId>>())
    private val maintenant = MutableStateFlow(horloge())
    private val choisie = MutableStateFlow<PriseId?>(null)
    /** Le jour choisi pour la frise, ou null pour aujourd'hui. Passé minuit, le choix ne tient plus : retour à aujourd'hui. */
    private val jourFrise = MutableStateFlow<JourFrise?>(null)
    private val _confirmation = MutableStateFlow<String?>(null)
    private val brouillon = MutableStateFlow<BrouillonDeModification?>(null)
    private val brouillonSiBesoin = MutableStateFlow<BrouillonSiBesoin?>(null)
    /** La prise dont parle [confirmation], que son « Modifier » ouvre. */
    private var derniereNotee: PriseId? = null
    /** La prise demandée par l'appui sur sa notification, ouverte à la prochaine lecture. */
    private var aOuvrir: PriseId? = null
    private var masquage: Job? = null
    private var chargement: Job? = null
    private var annonceEnBase: Job? = null
    /** La dernière écriture lancée : une relecture, ou une correction qui relit le journal, l'attend. */
    private var ecriture: Job? = null

    val confirmation: StateFlow<String?> = _confirmation.asStateFlow()

    val etat: StateFlow<AccueilEtat?> = combine(lecture, decochees, maintenant, choisie, jourFrise) { l, d, m, c, j ->
        l?.let { accueilEtat(it.prises, it.ordonnances, it::produit, d, m, c, j) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** La feuille « Modifier » ouverte par-dessus l'accueil, null sinon. */
    val modification: StateFlow<ModificationEtat?> = combine(lecture, brouillon, maintenant) { l, b, m ->
        if (l == null || b == null) null else modificationEtat(b, l.ordonnances, l::produit, m)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** La liste « Si besoin » ouverte par-dessus l'accueil, null sinon. */
    val siBesoin: StateFlow<SiBesoinEtat?> = combine(lecture, brouillonSiBesoin, maintenant) { l, b, m ->
        if (l == null || b == null) null else siBesoinEtat(b, l.prises, l.ordonnances, l::produit, m)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Vrai une fois la première lecture faite : avant, l'écran ne dit pas encore « aucune prise ». */
    val pret: StateFlow<Boolean> = lecture.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                val avant = maintenant.value
                maintenant.value = horloge()
                // minuit passé, l'appli ouverte : la fenêtre glisse d'un jour (ADR 0011)
                if (maintenant.value.date != avant.date) rafraichir()
            }
        }
    }

    /**
     * Régénère et relit les prises : à chaque retour sur l'accueil (ouverture de l'appli, fin d'une saisie ailleurs).
     *
     * Les prises créées après coup ne s'annoncent qu'une fois. Une lecture remplacée par une autre avant d'avoir rendu son
     * résultat ne touche à rien ; une fois le résultat publié, l'annonce passe au view model, qui la garde jusqu'à « OK »,
     * et n'est comptée comme faite en base qu'à ce moment. La lecture suivante attend que ce soit écrit, pour ne pas
     * l'annoncer deux fois.
     */
    fun rafraichir() {
        chargement?.cancel()
        chargement = viewModelScope.launch {
            val a = horloge()
            try {
                annonceEnBase?.join()
                ecriture?.join()
                val l = withContext(Dispatchers.IO) { lire(a) }
                val nouvelles = l.prises.aAnnoncer
                val aMontrer = (lecture.value?.prises?.aAnnoncer ?: 0) + nouvelles
                lecture.value = l.copy(prises = l.prises.copy(aAnnoncer = aMontrer))
                maintenant.value = a
                aOuvrir?.let(::montrer)
                aOuvrir = null
                if (nouvelles > 0) annonceEnBase = viewModelScope.launch(Dispatchers.IO) { faireAnnonce(l.prises) }
            } catch (e: SQLException) {
                // rien de perdu : la prochaine ouverture relira les prises
            }
        }
    }

    /**
     * L'appui sur la notification d'une [prise] : relit les prises, puis l'affiche si elle attend d'être notée, ou ouvre sa
     * feuille « Modifier » si elle est réglée ou manquée.
     */
    fun ouvrirPrise(prise: PriseId) {
        aOuvrir = prise
        rafraichir()
    }

    private fun montrer(prise: PriseId) {
        brouillon.value = null
        brouillonSiBesoin.value = null
        choisir(prise)
        ouvrirModification(prise)
    }

    private fun faireAnnonce(lues: Prises) {
        try {
            prises.executerPrises(lues.annonceFaite().effets)
        } catch (e: SQLException) {
            // l'annonce reviendra à la prochaine ouverture : mieux vaut deux fois que jamais
        }
    }

    fun basculer(ligne: LigneId) {
        val prise = etat.value?.prise?.takeIf { it.pastille.active }?.id ?: return
        val lignes = decochees.value[prise].orEmpty()
        decochees.value += prise to (if (ligne in lignes) lignes - ligne else lignes + ligne)
    }

    /**
     * Affiche la prise touchée dans la frise ou par « puis » : elle reste affichée tant qu'elle attend. Une prise réglée
     * ou manquée ne se choisit pas : la toucher ouvre sa feuille ([ouvrirModification]).
     */
    fun choisir(prise: PriseId) {
        maintenant.value = horloge()
        choisie.value = prise
    }

    /** « Hier » ou « Jour précédent » : la frise passe au jour d'avant, s'il a encore une prise modifiable. */
    fun jourPrecedent() {
        val l = lecture.value ?: return
        maintenant.value = horloge()
        jourFrise.value = app.mediplanner.ui.accueil.jourPrecedent(l.prises, jourFrise.value, maintenant.value)
    }

    /** « Aujourd'hui » : la frise revient au jour courant. */
    fun aujourdhui() {
        maintenant.value = horloge()
        jourFrise.value = null
    }

    /**
     * Note la prise affichée à l'heure actuelle, sans les prescriptions décochées ; tout décoché, elle est sautée. Chaque
     * prescription prise décompte sa dose dans ses boîtes, sans rien demander ; la prise n'est jamais bloquée.
     */
    fun noter() {
        val l = lecture.value ?: return
        val id = etat.value?.prise?.takeIf { it.pastille.active }?.id ?: return
        val a = horloge()
        if (l.prises.prise(id)?.enAttente(a) != true) return
        val r = l.prises.noter(id, decochees.value[id].orEmpty(), l.stock, a, IdentifiantsAleatoires)
        publier(l, r)
        decochees.value -= id
        choisie.value = null
        maintenant.value = a
        confirmer(id, messageConfirmation(r.prises.prise(id)!!, l.ordonnances))
        ecrire(r.effets)
    }

    /** Montre le [message] sur la [prise] qu'on vient de noter, quelques secondes, avec « Modifier ». */
    private fun confirmer(prise: PriseId, message: String) {
        derniereNotee = prise
        _confirmation.value = message
        masquage?.cancel()
        masquage = viewModelScope.launch {
            delay(DUREE_CONFIRMATION_MS)
            _confirmation.value = null
        }
    }

    /** « + Si besoin » : ouvre la liste, rien de coché, chaque dose à la dose prescrite. */
    fun ouvrirSiBesoin() {
        maintenant.value = horloge()
        brouillonSiBesoin.value = BrouillonSiBesoin()
    }

    fun fermerSiBesoin() {
        brouillonSiBesoin.value = null
    }

    fun basculerSiBesoin(ligne: LigneId) = brouillonSiBesoin.update { it?.basculer(ligne) }

    fun moinsSiBesoin(ligne: LigneId) = surLigne(ligne) { l -> brouillonSiBesoin.update { it?.moins(l) } }

    fun plusSiBesoin(ligne: LigneId) = surLigne(ligne) { l -> brouillonSiBesoin.update { it?.plus(l) } }

    private fun surLigne(id: LigneId, action: (LigneOrdonnance) -> Unit) {
        lecture.value?.ordonnances?.liste?.flatMap { it.lignes }?.firstOrNull { it.id == id }?.let(action)
    }

    /** Note la prise des prescriptions « si besoin » cochées, à l'heure actuelle ; leur dose est décomptée comme pour [noter]. */
    fun noterSiBesoin() {
        val l = lecture.value ?: return
        val doses = brouillonSiBesoin.value?.choisies(l.ordonnances)?.takeIf { it.isNotEmpty() } ?: return
        val a = horloge()
        val r = l.prises.declarer(doses, l.ordonnances, l.stock, a, IdentifiantsAleatoires, IdentifiantsAleatoires)
        publier(l, r)
        brouillonSiBesoin.value = null
        maintenant.value = a
        val prise = r.prises.declarees.last()
        confirmer(prise.id, messageConfirmation(prise, l.ordonnances))
        ecrire(r.effets)
    }

    private fun publier(l: Lecture, r: ResultatPrises) {
        val ajoutes = r.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
        lecture.value = l.copy(prises = r.prises, stock = r.stock ?: l.stock, mouvements = l.mouvements + ajoutes)
    }

    /** Écrit ces [effets] après les écritures déjà lancées. */
    private fun ecrire(effets: List<Effet>) {
        val avant = ecriture
        ecriture = viewModelScope.launch(Dispatchers.IO) {
            avant?.join()
            try {
                prises.executerPrises(effets)
            } catch (e: SQLException) {
                // l'écran garde le geste ; la relecture suivante dira ce que la base a gardé
            }
        }
    }

    /** « OK » sur l'annonce des prises créées après coup : comptée comme faite en base dès son affichage, elle quitte l'écran. */
    fun fermerAnnonce() {
        val l = lecture.value ?: return
        lecture.value = l.copy(prises = l.prises.annonceFaite().prises)
    }

    /** « Modifier » de la snackbar : ouvre la feuille de la prise qu'on vient de noter. */
    fun ouvrirModificationNotee() {
        derniereNotee?.let(::ouvrirModification)
    }

    /** Ouvre la feuille « Modifier » d'une [prise] réglée ou manquée, ou « si besoin », touchée sur l'accueil ou dans la frise ; figée, elle le dit. */
    fun ouvrirModification(prise: PriseId) {
        val a = horloge()
        maintenant.value = a
        val prises = lecture.value?.prises ?: return
        val b = prises.declaree(prise)?.let(BrouillonPriseDeclaree::de)
            ?: prises.prise(prise)?.takeIf { !it.enAttente(a) }?.let { BrouillonPrise.de(it, a) }
            ?: return
        masquage?.cancel()
        _confirmation.value = null
        brouillon.value = b
    }

    fun fermerModification() {
        brouillon.value = null
    }

    fun plusTot() = brouillon.update { it?.plusTot() }

    fun plusTard() {
        maintenant.value = horloge()
        brouillon.update { it?.plusTard(maintenant.value) }
    }

    fun basculerModification(ligne: LigneId) = brouillon.update { if (it is BrouillonPrise) it.basculer(ligne) else it }

    fun moinsDose(ligne: LigneId) = surLigne(ligne) { l -> brouillon.update { if (it is BrouillonPriseDeclaree) it.moins(l) else it } }

    fun plusDose(ligne: LigneId) = surLigne(ligne) { l -> brouillon.update { if (it is BrouillonPriseDeclaree) it.plus(l) else it } }

    /** « Enregistrer » : la prise prend l'heure et les médicaments (ou les doses) de la feuille, et le stock suit. */
    fun enregistrerModification() = corriger { b, (prises, ordonnances), mouvements, stock, a ->
        val heure = minOf(b.heure, a)
        when (b) {
            is BrouillonPrise -> prises.modifier(b.id, b.nonPrises, heure, ordonnances, mouvements, stock, a, IdentifiantsAleatoires)
            is BrouillonPriseDeclaree -> prises.modifierDeclaree(b.id, b.doses, heure, ordonnances, mouvements, stock, a, IdentifiantsAleatoires)
        }
    }

    /** « Annuler la prise » : elle redevient à venir, en retard ou manquée, ou disparaît si elle était « si besoin » ; ses unités retournent dans leurs boîtes. */
    fun annulerPrise() = corriger { b, (prises), mouvements, stock, a ->
        when (b) {
            is BrouillonPrise -> prises.annuler(b.id, mouvements, stock, a, IdentifiantsAleatoires)
            is BrouillonPriseDeclaree -> prises.annulerDeclaree(b.id, mouvements, stock, a, IdentifiantsAleatoires)
        }
    }

    /**
     * Ferme la feuille et applique la [commande] au stock et au journal de la prise relus en base, une fois les écritures en
     * cours finies. Une prise figée pendant que la feuille était ouverte n'est pas touchée : la feuille reste et le dit.
     * L'accueil se relit ensuite : une prise annulée avant l'heure suit les changements de traitement faits entre-temps.
     */
    private fun corriger(commande: (BrouillonDeModification, Lecture, List<Mouvement>, Stock, LocalDateTime) -> ResultatPrises) {
        val b = brouillon.value ?: return
        val a = horloge()
        maintenant.value = a
        if (!b.estModifiable(a)) return
        brouillon.value = null
        viewModelScope.launch {
            try {
                var attendue: Job?
                var lu: Pair<List<Mouvement>, Stock>
                do {
                    attendue = ecriture
                    attendue?.join()
                    lu = withContext(Dispatchers.IO) { stock.mouvementsDeLaPrise(b.id) to stock.lireStock() }
                    // une autre prise notée pendant la lecture : on relit, pour ne pas écraser son décompte
                } while (ecriture !== attendue)
                val (mouvements, enStock) = lu
                val l = lecture.value ?: return@launch
                // disparue, ou de nouveau en attente parce que l'horloge du téléphone a reculé : rien à corriger
                val aCorriger = when (b) {
                    is BrouillonPrise -> l.prises.prise(b.id)?.enAttente(a) == false
                    is BrouillonPriseDeclaree -> l.prises.declaree(b.id) != null && a >= b.heureMin
                }
                if (!aCorriger) return@launch
                val r = commande(b, l, mouvements, enStock, a)
                publier(l, r)
                if (r.effets.isNotEmpty()) ecrire(r.effets)
            } catch (e: SQLException) {
                // rien n'est écrit : la relecture montre la prise telle qu'elle est
            }
            rafraichir()
        }
    }

    private fun lire(a: LocalDateTime): Lecture {
        val p = prises.genererPrises(a)
        val o = ordonnances.lire()
        val s = stock.lireStock()
        val connus = AspectsConnus.lire(stock, s, base)
        val notees = p.liste.filter { it.estReglee && it.estModifiable(a) }.map { it.id } + p.declarees.filter { it.estModifiable(a) }.map { it.id }
        val mouvements = notees.flatMap(stock::mouvementsDeLaPrise)
        return Lecture(p, o, s, connus, mouvements)
    }
}
