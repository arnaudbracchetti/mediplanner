package app.mediplanner.ui.reglages

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.donnees.DepotReglages
import app.mediplanner.donnees.EtatBaseMedicaments
import app.mediplanner.donnees.MiseAJourBaseMedicaments
import app.mediplanner.donnees.ResultatMiseAJour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tient le seuil de couverture, l'état de la base médicaments et la vérification lancée par « Mettre à jour maintenant ».
 * Le seuil est enregistré à chaque toucher sur − ou +.
 * L'état est relu par [lireEtat] à l'ouverture et après chaque vérification : une base mise à jour montre aussitôt
 * sa nouvelle date. Les deux opérations tournent hors du fil principal.
 */
class ReglagesViewModel(
    private val reglages: DepotReglages,
    private val lireEtat: () -> EtatBaseMedicaments,
    private val verifierEtMettreAJour: () -> ResultatMiseAJour,
) : ViewModel() {

    /** Les réglages de la base médicaments de l'appli. */
    constructor(reglages: DepotReglages, maj: MiseAJourBaseMedicaments) : this(reglages, maj::etat, maj::verifierEtMettreAJour)

    private val base = MutableStateFlow<EtatBaseMedicaments?>(null)
    private val enCours = MutableStateFlow(false)
    private val resultat = MutableStateFlow<ResultatMiseAJour?>(null)
    private val seuil = MutableStateFlow<SeuilCouverture?>(null)

    /** null tant que la base et le seuil ne sont pas lus. */
    val etat: StateFlow<ReglagesEtat?> = combine(base, enCours, resultat, seuil) { base, enCours, resultat, seuil ->
        if (base == null || seuil == null) null else reglagesEtat(base, enCours, resultat, seuil)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            seuil.value = withContext(Dispatchers.IO) { reglages.lireSeuilCouverture() }
            relire()
        }
    }

    fun plusSeuil() = changerSeuil(+1)

    fun moinsSeuil() = changerSeuil(-1)

    /** Hors des bornes, rien ne change. */
    private fun changerSeuil(pas: Int) {
        val jours = (seuil.value ?: return).jours + pas
        if (jours !in SeuilCouverture.BORNES) return
        val nouveau = SeuilCouverture(jours)
        seuil.value = nouveau
        viewModelScope.launch(Dispatchers.IO) {
            try {
                reglages.enregistrer(nouveau)
            } catch (e: SQLException) {
                // le seuil affiché reste celui de la session ; il sera relu au prochain lancement
                Log.e(TAG, "Enregistrement du seuil de couverture impossible", e)
            }
        }
    }

    /** Geste volontaire : la même vérification que la tâche de fond, sur n'importe quel réseau. Ignoré si une tourne déjà. */
    fun mettreAJour() {
        if (enCours.value) return
        enCours.value = true
        viewModelScope.launch {
            try {
                resultat.value = withContext(Dispatchers.IO) {
                    try {
                        verifierEtMettreAJour()
                    } catch (e: RuntimeException) {
                        // imprévu (les échecs attendus sont déjà des résultats) : montré comme un échec plutôt que d'arrêter l'appli
                        Log.e(TAG, "Vérification de la base médicaments interrompue", e)
                        ResultatMiseAJour.EchecTelechargement
                    }
                }
                relire()
            } finally {
                enCours.value = false
            }
        }
    }

    private suspend fun relire() {
        base.value = withContext(Dispatchers.IO) {
            try {
                lireEtat()
            } catch (e: RuntimeException) {
                // imprévu : l'écran reste utilisable, sans date des données
                Log.e(TAG, "Lecture de l'état de la base médicaments impossible", e)
                EtatBaseMedicaments(null, null, null, appliTropAncienne = false)
            }
        }
    }

    private companion object {
        const val TAG = "Reglages"
    }
}
