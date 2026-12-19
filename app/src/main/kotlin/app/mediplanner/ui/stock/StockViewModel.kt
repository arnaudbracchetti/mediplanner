package app.mediplanner.ui.stock

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Stock
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.lireAJour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

/** Le scan en rafale, puis le récapitulatif où l'on confirme les unités. */
enum class EtapeEntree { SCAN, RECAPITULATIF }

/** Une entrée de boîtes en cours : son récapitulatif, l'étape affichée et le bandeau de la dernière lecture. */
data class EntreeEnCours(val brouillon: BrouillonEntree, val etape: EtapeEntree, val bandeau: String? = null)

/**
 * Tient les ordonnances et le stock lus dans la base utilisateur, et l'entrée de boîtes en cours.
 * L'entrée reste en mémoire : seul [valider] écrit dans la base.
 */
class StockViewModel(
    private val ordonnancesDepot: DepotOrdonnances,
    private val stockDepot: DepotStock,
    private val identifiants: Identifiants,
    private val maintenant: () -> LocalDateTime,
    private val horlogeMs: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _ordonnances = MutableStateFlow<Ordonnances?>(null)
    private val _stock = MutableStateFlow<Stock?>(null)
    private val _entree = MutableStateFlow<EntreeEnCours?>(null)
    private val _confirmation = MutableStateFlow<String?>(null)
    private val _erreur = MutableStateFlow<String?>(null)
    private val filtre = FiltreLectures()
    private var enregistrement: Job? = null

    /** null tant que la base n'est pas lue. */
    val ordonnances: StateFlow<Ordonnances?> = _ordonnances.asStateFlow()
    val stock: StateFlow<Stock?> = _stock.asStateFlow()
    val entree: StateFlow<EntreeEnCours?> = _entree.asStateFlow()

    /** « N boîtes entrées », après « Entrer en stock » ; effacé par [effacerConfirmation]. */
    val confirmation: StateFlow<String?> = _confirmation.asStateFlow()

    /** Message affiché si l'enregistrement a échoué ; le récapitulatif est gardé pour réessayer. */
    val erreur: StateFlow<String?> = _erreur.asStateFlow()

    /** Relit ordonnances et stock, chaque fois que l'onglet revient au premier plan : ils ont pu changer ailleurs. */
    fun relire() {
        if (enregistrement?.isActive == true) return
        viewModelScope.launch {
            val (ordonnances, stock) = withContext(Dispatchers.IO) { ordonnancesDepot.lireAJour(maintenant().date) to stockDepot.lireStock() }
            _ordonnances.value = ordonnances
            _stock.value = stock
        }
    }

    /** « Entrer des boîtes » : le scanner s'ouvre sur un récapitulatif vide. */
    fun commencerEntree() {
        _erreur.value = null
        _confirmation.value = null
        _entree.value = EntreeEnCours(BrouillonEntree(), EtapeEntree.SCAN)
    }

    /**
     * Un code lu par le scanner, qui reste ouvert. Le même code vu sans interruption ne compte qu'une fois.
     * Rend true quand une boîte a pris sa place dans le récapitulatif : l'écran vibre alors.
     */
    fun codeLu(texte: String): Boolean {
        val entree = _entree.value?.takeIf { it.etape == EtapeEntree.SCAN } ?: return false
        val stock = _stock.value ?: return false
        val ordonnances = _ordonnances.value ?: return false
        if (!filtre.nouveau(texte, horlogeMs())) return false
        val lecture = entree.brouillon.boiteLue(texte, stock, ordonnances)
        val brouillon = (lecture as? LectureBoite.Ajoutee)?.brouillon ?: entree.brouillon
        _entree.value = entree.copy(brouillon = brouillon, bandeau = bandeauScan(lecture))
        return vibre(lecture)
    }

    /** « Voir le récapitulatif » sous le scanner. */
    fun voirRecapitulatif() = _entree.update { it?.copy(etape = EtapeEntree.RECAPITULATIF, bandeau = null) }

    /** « Scanner d'autres boîtes » depuis le récapitulatif. */
    fun reprendreScan() = _entree.update { it?.copy(etape = EtapeEntree.SCAN) }

    /** Les unités par boîte tapées dans une rangée ; seuls les chiffres comptent, un champ vide bloque le bouton final. */
    fun unites(index: Int, texte: String) = _entree.update { it?.copy(brouillon = it.brouillon.avecUnitesParBoite(index, unitesTapees(texte))) }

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

/** Un nombre d'unités par boîte tapé au clavier : chiffres seuls, au plus quatre ; null quand il n'y en a pas. */
internal fun unitesTapees(texte: String): Int? = texte.filter(Char::isDigit).take(4).toIntOrNull()
