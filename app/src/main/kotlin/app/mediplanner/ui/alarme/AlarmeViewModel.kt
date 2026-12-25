package app.mediplanner.ui.alarme

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.ID_ESSAI
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.enAlarme
import app.mediplanner.core.priseDEssai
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

/**
 * Les gestes de l'alarme, qui écrivent en base et mettent les notifications à jour ; [finirEssai] n'écrit rien, il fait
 * taire l'essai. Appelés hors du fil principal.
 */
class ActionsAlarme(val noter: (PriseId) -> Unit, val reporter: () -> Unit, val finirEssai: () -> Unit)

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

    /** « Essayer l'alarme » : l'écran montre une prise d'essai, tant qu'aucune vraie alarme ne prend sa place. */
    private var enEssai = false
    private var essai: Prise? = null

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

    /** L'alarme s'ouvre, ou revient sur un écran resté ouvert : les prises déjà réglées n'y figurent plus. [essai] : c'est l'alarme d'essai. */
    fun recommencer(essai: Boolean) {
        vues = emptySet()
        enEssai = essai
        this.essai = null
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
        val essaiVoulu = enEssai
        val essaiMontre = essai
        val (enAlarme, essaiLu, nouvel) = withContext(Dispatchers.IO) {
            val p = prises.genererPrises(a)
            val s = stock.lireStock()
            val connus = AspectsConnus.lire(stock, s, base)
            val ids = p.liste.enAlarme(a).map { it.id }
            val produits = { prise: PriseId?, ligne: LigneOrdonnance -> produitDecompte(prise, ligne, s, emptyList(), connus) }
            // l'essai garde la prise du début ; une vraie alarme arrivée depuis prend sa place
            val prise = if (essaiVoulu) p.liste.priseDEssai(a)?.let { essaiMontre ?: it } else null
            val o = ordonnances.lire()
            Triple(ids, prise, if (prise != null) alarmeDEssaiEtat(prise, o, produits, a) else alarmeEtat(p, dejaVues, o, produits, a))
        }
        vues = vues + enAlarme
        essai = essaiLu
        enEssai = essaiLu != null
        if (nouvel != null) _etat.value = nouvel
        _terminee.value = nouvel == null
    }

    /** La pastille maintenue : toute la [prise] est prise, à l'heure actuelle. Celle de l'essai le ferme, sans rien noter. */
    fun noter(prise: PriseId) = if (prise == ID_ESSAI) finirEssai() else agir { actions.noter(prise) }

    /** Reporte toutes les prises de l'alarme, ou ferme l'essai. */
    fun reporter() = if (_etat.value?.essai != null) finirEssai() else agir(actions.reporter)

    fun finirEssai() {
        enEssai = false
        // une relecture en route remettrait l'essai à l'écran
        lecture?.cancel()
        agir(actions.finirEssai)
    }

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
