package app.mediplanner.ui.alarme

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.PriseId
import app.mediplanner.core.enAlarme
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotPrises
import app.mediplanner.donnees.DepotStock
import app.mediplanner.ui.accueil.produitDecompte
import app.mediplanner.ui.stock.AspectsConnus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime

/** Les gestes de l'alarme, qui écrivent en base et mettent les notifications à jour. Appelés hors du fil principal. */
class ActionsAlarme(val noter: (PriseId) -> Unit, val reporter: () -> Unit)

/**
 * Tient l'alarme ouverte : relit les prises à chaque minute, pour l'heure et les retards, et après chaque geste.
 * [horloge] donne l'heure locale du téléphone (ADR 0010).
 */
class AlarmeViewModel(
    private val prises: DepotPrises,
    private val ordonnances: DepotOrdonnances,
    private val stock: DepotStock,
    private val base: BaseMedicaments?,
    private val actions: ActionsAlarme,
    private val horloge: () -> LocalDateTime,
) : ViewModel() {
    private val _etat = MutableStateFlow<AlarmeEtat?>(null)
    private val _terminee = MutableStateFlow(false)

    /** Les prises montrées depuis que l'alarme sonne. */
    private var vues = emptySet<PriseId>()
    private var lecture: Job? = null

    /** Null avant la première lecture. Une fois l'alarme terminée, le dernier état reste, le temps qu'elle se ferme. */
    val etat: StateFlow<AlarmeEtat?> = _etat.asStateFlow()

    /** Toutes les prises sont réglées, reportées ou manquées : l'alarme se ferme. */
    val terminee: StateFlow<Boolean> = _terminee.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                delay((60 - horloge().second) * 1_000L)
                rafraichir()
            }
        }
    }

    /** L'alarme revient sur un écran resté ouvert : les prises déjà réglées n'y figurent plus. */
    fun recommencer() {
        vues = emptySet()
        rafraichir()
    }

    fun rafraichir() {
        lecture?.cancel()
        lecture = viewModelScope.launch {
            try {
                relire()
            } catch (e: SQLException) {
                // rien de perdu : la minute suivante relira les prises
            }
        }
    }

    private suspend fun relire() {
        val a = horloge()
        val dejaVues = vues
        val (enAlarme, nouvel) = withContext(Dispatchers.IO) {
            val p = prises.genererPrises(a)
            val s = stock.lireStock()
            val connus = AspectsConnus.lire(stock, s, base)
            val ids = p.liste.enAlarme(a).map { it.id }
            ids to alarmeEtat(p, dejaVues, ordonnances.lire(), { prise, ligne -> produitDecompte(prise, ligne, s, emptyList(), connus) }, a)
        }
        vues = vues + enAlarme
        if (nouvel != null) _etat.value = nouvel
        _terminee.value = nouvel == null
    }

    /** La pastille maintenue : toute la [prise] est prise, à l'heure actuelle. */
    fun noter(prise: PriseId) = agir { actions.noter(prise) }

    /** Reporte toutes les prises de l'alarme. */
    fun reporter() = agir(actions.reporter)

    private fun agir(action: () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
            } catch (e: SQLException) {
                // rien n'est écrit : la relecture montre la prise telle qu'elle est
            }
            rafraichir()
        }
    }
}
