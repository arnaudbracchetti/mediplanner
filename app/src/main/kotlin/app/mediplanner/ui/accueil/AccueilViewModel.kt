package app.mediplanner.ui.accueil

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.LigneId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.SpecialitesDesProduits
import app.mediplanner.core.Stock
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotPrises
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.IdentifiantsAleatoires
import app.mediplanner.ui.stock.AspectsConnus
import app.mediplanner.ui.stock.DessinPrescription
import app.mediplanner.ui.stock.dessinBoiteDecomptee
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

/** Durée d'affichage du message de confirmation, avec « Modifier ». */
const val DUREE_CONFIRMATION_MS = 5_000L

/**
 * Ce que l'accueil lit en base : les prises, les ordonnances pour les libellés, le stock que décompte une prise, et le
 * dessin de chaque prescription (celui de la boîte qui serait décomptée, d'après les aspects [connus]).
 */
private data class Lecture(
    val prises: Prises,
    val ordonnances: Ordonnances,
    val stock: Stock,
    val connus: AspectsConnus,
    val dessins: Map<LigneId, DessinPrescription>,
)

/** Le dessin de chaque prescription des [prises] : celui de la boîte qui serait décomptée dans le [stock]. */
private fun dessins(prises: Prises, ordonnances: Ordonnances, stock: Stock, connus: AspectsConnus): Map<LigneId, DessinPrescription> {
    val lignes = prises.liste.flatMap { it.prescriptions }.map { it.ligne }.toSet()
    return ordonnances.liste.flatMap { it.lignes }.filter { it.id in lignes }
        .mapNotNull { ligne -> dessinBoiteDecomptee(stock, ligne, connus)?.let { ligne.id to it } }.toMap()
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
    private var masquage: Job? = null
    private var chargement: Job? = null
    private var annonceEnBase: Job? = null

    val confirmation: StateFlow<String?> = _confirmation.asStateFlow()

    val etat: StateFlow<AccueilEtat?> = combine(lecture, decochees, maintenant, choisie, jourFrise) { l, d, m, c, j ->
        l?.let { accueilEtat(it.prises, it.ordonnances, { ligne -> it.dessins[ligne.id] }, d, m, c, j) }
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
                val l = withContext(Dispatchers.IO) { lire(a) }
                val nouvelles = l.prises.aAnnoncer
                val aMontrer = (lecture.value?.prises?.aAnnoncer ?: 0) + nouvelles
                lecture.value = l.copy(prises = l.prises.copy(aAnnoncer = aMontrer))
                maintenant.value = a
                if (nouvelles > 0) annonceEnBase = viewModelScope.launch(Dispatchers.IO) { faireAnnonce(l.prises) }
            } catch (e: SQLException) {
                // rien de perdu : la prochaine ouverture relira les prises
            }
        }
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
     * ou manquée ne se choisit pas : sa feuille « Modifier » viendra avec le ticket « Modifier ou annuler une prise ».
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
        val stockApres = r.stock ?: l.stock
        lecture.value = l.copy(prises = r.prises, stock = stockApres, dessins = dessins(r.prises, l.ordonnances, stockApres, l.connus))
        decochees.value -= id
        choisie.value = null
        maintenant.value = a
        _confirmation.value = messageConfirmation(r.prises.prise(id)!!, l.ordonnances)
        masquage?.cancel()
        masquage = viewModelScope.launch {
            delay(DUREE_CONFIRMATION_MS)
            _confirmation.value = null
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                prises.executerPrises(r.effets)
            } catch (e: SQLException) {
                // la prise reste notée à l'écran ; la relecture suivante dira ce que la base a gardé
            }
        }
    }

    /** « OK » sur l'annonce des prises créées après coup : comptée comme faite en base dès son affichage, elle quitte l'écran. */
    fun fermerAnnonce() {
        val l = lecture.value ?: return
        lecture.value = l.copy(prises = l.prises.annonceFaite().prises)
    }

    /** « Modifier » de la snackbar : la feuille « Modifier » viendra avec le ticket « Modifier ou annuler une prise ». */
    fun modifier() {
        masquage?.cancel()
        _confirmation.value = null
    }

    private fun lire(a: LocalDateTime): Lecture {
        val p = prises.genererPrises(a)
        val o = ordonnances.lire()
        val s = stock.lireStock()
        val connus = AspectsConnus(stock.lireAspects(), specialites(s))
        return Lecture(p, o, s, connus, dessins(p, o, s, connus))
    }

    private fun specialites(s: Stock): SpecialitesDesProduits = try {
        SpecialitesDesProduits(s.produits.mapNotNull { p -> p.cip13?.let { base?.presentation(it) }?.let { p.id to it.cis } }.toMap())
    } catch (e: SQLException) {
        SpecialitesDesProduits()
    }
}
