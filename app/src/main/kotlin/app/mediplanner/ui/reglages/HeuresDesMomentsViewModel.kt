package app.mediplanner.ui.reglages

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import app.mediplanner.donnees.DepotHeuresDesMoments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

/**
 * Tient les heures des moments de l'écran Réglages : lues à l'ouverture, enregistrées à chaque heure permise, à chaque
 * bascule de « Autres heures certains jours » et à chaque jour coché. Une heure qui casse l'ordre des moments est refusée
 * par le module métier : l'heure affichée ne change pas et le message dit la plage permise.
 */
class HeuresDesMomentsViewModel(private val depot: DepotHeuresDesMoments) : ViewModel() {
    private val heures = MutableStateFlow<HeuresReglees?>(null)
    private val refus = MutableStateFlow<RefusHeure?>(null)
    private val ecritures = Mutex()

    /** null tant que les heures ne sont pas lues. */
    val etat: StateFlow<SectionHeures?> = combine(heures, refus) { h, r -> h?.let { sectionHeures(it, r) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            heures.value = withContext(Dispatchers.IO) { depot.lireHeuresReglees() }
        }
    }

    /** L'heure choisie au sélecteur pour le [moment], dans les heures habituelles ou [alternative]s. */
    fun choisirHeure(moment: Moment, alternative: Boolean, heure: LocalTime) {
        val actuelles = heures.value ?: return
        val nouvelles = if (alternative) actuelles.avecAlternative(moment, heure) else actuelles.avecHabituelle(moment, heure)
        if (nouvelles == null) {
            refus.value = RefusHeure(moment, alternative)
            return
        }
        changer(nouvelles)
    }

    fun basculerAlternatives() {
        val actuelles = heures.value ?: return
        changer(actuelles.avecAlternatives(actuelles.alternatives == null))
    }

    fun basculerJour(jour: DayOfWeek) {
        val actuelles = heures.value ?: return
        val coche = actuelles.alternatives?.jours?.contains(jour) ?: return
        changer(actuelles.avecJour(jour, !coche))
    }

    /**
     * Les écritures passent l'une après l'autre, et chacune écrit les heures affichées au moment où elle passe : le dernier
     * réglage touché est celui qui reste.
     */
    private fun changer(nouvelles: HeuresReglees) {
        refus.value = null
        heures.value = nouvelles
        viewModelScope.launch(Dispatchers.IO) {
            ecritures.withLock {
                try {
                    heures.value?.let(depot::enregistrer)
                } catch (e: SQLException) {
                    // les heures affichées restent celles de la session ; elles seront relues au prochain lancement
                    Log.e(TAG, "Enregistrement des heures des moments impossible", e)
                }
            }
        }
    }

    private companion object {
        const val TAG = "HeuresDesMoments"
    }
}
