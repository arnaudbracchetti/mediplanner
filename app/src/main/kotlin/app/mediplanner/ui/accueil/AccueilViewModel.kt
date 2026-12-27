package app.mediplanner.ui.accueil

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BrouillonDernieresPrises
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
    private val brouillon = MutableStateFlow<BrouillonPrise?>(null)
    private val brouillonDernieresPrises = MutableStateFlow<BrouillonDernieresPrises?>(null)
    private val brouillonSiBesoin = MutableStateFlow<BrouillonSiBesoin?>(null)
    /** Les prises dont parle [confirmation], que son « Modifier » ouvre. */
    private var dernieresNotees: List<PriseId> = emptyList()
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

    /** La feuille « Dernières prises » ouverte par-dessus l'accueil, null sinon. */
    val dernieresPrises: StateFlow<DernieresPrisesEtat?> = combine(lecture, brouillonDernieresPrises, maintenant) { l, b, m ->
        if (l == null || b == null) null else dernieresPrisesEtat(b, l.prises, l.ordonnances, l::produit, m)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** La feuille « Si besoin » ouverte par-dessus l'accueil, null sinon. */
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
        brouillonDernieresPrises.value = null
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
        confirmer(listOf(id), messageConfirmation(r.prises.prise(id)!!, l.ordonnances))
        ecrire(r.effets)
    }

    /** Montre le [message] sur les [prises] qu'on vient de noter, quelques secondes, avec « Modifier ». */
    private fun confirmer(prises: List<PriseId>, message: String) {
        dernieresNotees = prises
        _confirmation.value = message
        masquage?.cancel()
        masquage = viewModelScope.launch {
            delay(DUREE_CONFIRMATION_MS)
            _confirmation.value = null
        }
    }

    /** Une petite pastille touchée : ouvre la liste, chaque dose à la dose prescrite, [cochee] déjà cochée. */
    fun ouvrirSiBesoin(cochee: LigneId) {
        maintenant.value = horloge()
        brouillonSiBesoin.value = BrouillonSiBesoin(setOf(cochee))
    }

    /** Une petite pastille maintenue : note cette [ligne] tout de suite, à la dose prescrite, délai passé ou non. La prise affichée ne bouge pas. */
    fun noterPetitePastille(ligne: LigneId) = declarer(BrouillonSiBesoin(setOf(ligne)))

    fun fermerSiBesoin() {
        brouillonSiBesoin.value = null
    }

    fun basculerSiBesoin(ligne: LigneId) = brouillonSiBesoin.update { it?.basculer(ligne) }

    fun moinsSiBesoin(ligne: LigneId) = brouillonSiBesoin.update { b -> ligne(ligne)?.let { b?.moins(it) } ?: b }

    fun plusSiBesoin(ligne: LigneId) = brouillonSiBesoin.update { b -> ligne(ligne)?.let { b?.plus(it) } ?: b }

    private fun ligne(id: LigneId): LigneOrdonnance? = lecture.value?.ordonnances?.liste?.flatMap { it.lignes }?.firstOrNull { it.id == id }

    /** Note une prise par prescription « si besoin » cochée, toutes à l'heure actuelle ; leur dose est décomptée comme pour [noter]. */
    fun noterCochees() {
        brouillonSiBesoin.value?.let(::declarer)
    }

    private fun declarer(brouillon: BrouillonSiBesoin) {
        val l = lecture.value ?: return
        val doses = brouillon.choisies(l.ordonnances).takeIf { it.isNotEmpty() } ?: return
        val a = horloge()
        val r = l.prises.declarer(doses, l.ordonnances, l.stock, a, IdentifiantsAleatoires, IdentifiantsAleatoires)
        publier(l, r)
        brouillonSiBesoin.value = null
        maintenant.value = a
        val notees = r.effets.filterIsInstance<Effet.PriseDeclareeCreee>().map { it.prise }
        confirmer(notees.map { it.id }, messageConfirmation(notees, l.ordonnances))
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

    /** « Modifier » de la snackbar : ouvre la feuille de la prise qu'on vient de noter, ou des prises « si besoin » notées ensemble. */
    fun ouvrirModificationNotee() {
        val notees = dernieresNotees
        if (notees.size == 1) ouvrirModification(notees.single()) else ouvrirDernieresPrises(notees)
    }

    /**
     * Ouvre la feuille « Modifier » d'une [prise] planifiée, réglée ou manquée, ou « Dernières prises » sur une prise « si
     * besoin », touchée dans la frise d'un jour passé ; figée, elle le dit.
     */
    fun ouvrirModification(prise: PriseId) {
        val prises = lecture.value?.prises ?: return
        if (prises.declaree(prise) != null) return ouvrirDernieresPrises(listOf(prise))
        val a = horloge()
        maintenant.value = a
        val b = prises.prise(prise)?.takeIf { !it.enAttente(a) }?.let { BrouillonPrise.de(it, a) } ?: return
        fermerConfirmation()
        brouillon.value = b
    }

    /**
     * Ouvre « Dernières prises » sur ces prises « si besoin », une carte chacune, de jours différents ou non. Par « Corriger
     * une prise », elle remplace la feuille « Si besoin » : ce qui y était coché est oublié.
     */
    fun ouvrirDernieresPrises(prises: List<PriseId>) {
        val declarees = lecture.value?.prises?.let { p -> prises.mapNotNull(p::declaree) }.orEmpty()
        if (declarees.isEmpty()) return
        maintenant.value = horloge()
        fermerConfirmation()
        brouillonSiBesoin.value = null
        brouillonDernieresPrises.value = BrouillonDernieresPrises(declarees.map(BrouillonPriseDeclaree::de))
    }

    private fun fermerConfirmation() {
        masquage?.cancel()
        _confirmation.value = null
    }

    fun fermerModification() {
        brouillon.value = null
    }

    fun plusTot() = brouillon.update { it?.plusTot() }

    fun plusTard() {
        maintenant.value = horloge()
        brouillon.update { it?.plusTard(maintenant.value) }
    }

    fun basculerModification(ligne: LigneId) = brouillon.update { it?.basculer(ligne) }

    /** « Modifier la prise » : la prise prend l'heure et les médicaments de la feuille, et le stock suit. */
    fun enregistrerModification() = corrigerPrise { b, (prises, ordonnances), mouvements, stock, a ->
        prises.modifier(b.id, b.nonPrises, minOf(b.heure, a), ordonnances, mouvements, stock, a, IdentifiantsAleatoires)
    }

    /** « Annuler la prise » : elle redevient à venir, en retard ou manquée ; ses unités retournent dans leurs boîtes. */
    fun annulerPrise() = corrigerPrise { b, (prises), mouvements, stock, a -> prises.annuler(b.id, mouvements, stock, a, IdentifiantsAleatoires) }

    /**
     * Ferme la feuille « Modifier » et applique la [commande]. Une prise figée pendant que la feuille était ouverte n'est pas
     * touchée : la feuille reste et le dit.
     */
    private fun corrigerPrise(commande: (BrouillonPrise, Lecture, List<Mouvement>, Stock, LocalDateTime) -> ResultatPrises) {
        val b = brouillon.value ?: return
        val a = horloge()
        maintenant.value = a
        if (!b.prise.estModifiable(a)) return
        brouillon.value = null
        corriger(listOf(b.id)) { l, mouvements, stock ->
            // disparue, ou de nouveau en attente parce que l'horloge du téléphone a reculé : rien à corriger
            if (l.prises.prise(b.id)?.enAttente(a) == false) commande(b, l, mouvements, stock, a) else null
        }
    }

    fun fermerDernieresPrises() {
        brouillonDernieresPrises.value = null
    }

    fun plusTotSiBesoin(prise: PriseId) = surCarte(prise) { it.plusTot() }

    fun plusTardSiBesoin(prise: PriseId) {
        maintenant.value = horloge()
        surCarte(prise) { it.plusTard(maintenant.value) }
    }

    fun moinsDose(prise: PriseId) = surCarte(prise) { b -> ligne(b.prise.ligne)?.let(b::moins) ?: b }

    fun plusDose(prise: PriseId) = surCarte(prise) { b -> ligne(b.prise.ligne)?.let(b::plus) ?: b }

    /** « Supprimer » sur une carte, puis « Garder » : rien n'est supprimé avant [enregistrerDernieresPrises]. */
    fun basculerAnnulation(prise: PriseId) = surCarte(prise) { it.basculerAnnulation() }

    private fun surCarte(prise: PriseId, action: (BrouillonPriseDeclaree) -> BrouillonPriseDeclaree) =
        brouillonDernieresPrises.update { it?.surCarte(prise, action) }

    /**
     * « Enregistrer » dans « Dernières prises » : heures, doses et annulations d'un coup, et le stock suit. Une prise figée
     * entre-temps n'est pas touchée ; si elles le sont toutes, la feuille reste et le dit.
     */
    fun enregistrerDernieresPrises() {
        val b = brouillonDernieresPrises.value ?: return
        val a = horloge()
        maintenant.value = a
        if (!b.estModifiable(a)) return
        brouillonDernieresPrises.value = null
        corriger(b.cartes.map { it.prise.id }) { l, mouvements, stock ->
            l.prises.enregistrer(b, l.ordonnances, mouvements, stock, a, IdentifiantsAleatoires)
        }
    }

    /**
     * Applique la [commande] au stock et au journal de ces [prises] relus en base, une fois les écritures en cours finies ;
     * null : rien à corriger. L'accueil se relit ensuite : une prise annulée avant l'heure suit les changements de traitement
     * faits entre-temps.
     */
    private fun corriger(prises: List<PriseId>, commande: (Lecture, List<Mouvement>, Stock) -> ResultatPrises?) {
        viewModelScope.launch {
            try {
                var attendue: Job?
                var lu: Pair<List<Mouvement>, Stock>
                do {
                    attendue = ecriture
                    attendue?.join()
                    lu = withContext(Dispatchers.IO) { prises.flatMap(stock::mouvementsDeLaPrise) to stock.lireStock() }
                    // une autre prise notée pendant la lecture : on relit, pour ne pas écraser son décompte
                } while (ecriture !== attendue)
                val (mouvements, enStock) = lu
                val l = lecture.value ?: return@launch
                val r = commande(l, mouvements, enStock) ?: return@launch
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
