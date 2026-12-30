package app.mediplanner.ui.reglages

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Tient le seuil de couverture, l'horizon de la liste pharmacie, l'interrupteur des rappels de stock bas, l'état de la base médicaments et la vérification lancée par
 * « Mettre à jour maintenant ». Le seuil et l'horizon sont enregistrés à chaque toucher sur − ou +,
 * l'interrupteur à chaque bascule.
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
    private val horizon = MutableStateFlow<HorizonPharmacie?>(null)
    private val rappels = MutableStateFlow<Boolean?>(null)
    private val bip = MutableStateFlow<Boolean?>(null)
    private val ecritures = Mutex()

    /** null tant que la base, le seuil, l'horizon et les interrupteurs des rappels et du bip ne sont pas lus. */
    val etat: StateFlow<ReglagesEtat?> = combine(
        combine(base, enCours, resultat, ::Triple),
        combine(seuil, horizon, rappels, ::Triple),
        bip,
    ) { (base, enCours, resultat), (seuil, horizon, rappels), bip ->
        if (base == null || seuil == null || horizon == null || rappels == null || bip == null) null
        else reglagesEtat(base, enCours, resultat, seuil, horizon, rappels, bip)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            val (s, h, r) = withContext(Dispatchers.IO) {
                Triple(reglages.lireSeuilCouverture(), reglages.lireHorizonPharmacie(), reglages.lireRappelsStockBas() to reglages.lireBipScan())
            }
            seuil.value = s
            horizon.value = h
            rappels.value = r.first
            bip.value = r.second
            relire()
        }
    }

    fun plusSeuil() = changerSeuil(+1)

    fun moinsSeuil() = changerSeuil(-1)

    /** Hors des bornes, rien ne change. */
    private fun changerSeuil(pas: Int) {
        val jours = (seuil.value ?: return).jours + pas
        if (jours !in SeuilCouverture.BORNES) return
        seuil.value = SeuilCouverture(jours)
        enregistrer("du seuil de couverture") { seuil.value?.let(reglages::enregistrer) }
    }

    fun plusHorizon() = changerHorizon(+HorizonPharmacie.PAS)

    fun moinsHorizon() = changerHorizon(-HorizonPharmacie.PAS)

    /** Hors des bornes, rien ne change. */
    private fun changerHorizon(pas: Int) {
        val jours = (horizon.value ?: return).jours + pas
        if (jours !in HorizonPharmacie.BORNES) return
        horizon.value = HorizonPharmacie(jours)
        enregistrer("de l'horizon de la liste pharmacie") { horizon.value?.let(reglages::enregistrer) }
    }

    /** Active ou coupe les rappels de stock bas ; l'onglet Stock signale toujours le stock bas. */
    fun basculerRappels() {
        rappels.value = !(rappels.value ?: return)
        enregistrer("des rappels de stock bas") { rappels.value?.let(reglages::enregistrerRappelsStockBas) }
    }

    /** Active ou coupe le bip au scan des boîtes ; la vibration reste. */
    fun basculerBip() {
        bip.value = !(bip.value ?: return)
        enregistrer("du bip au scan") { bip.value?.let(reglages::enregistrerBipScan) }
    }

    /**
     * Les écritures passent l'une après l'autre, et chacune écrit la valeur affichée au moment où elle passe : la dernière
     * valeur touchée est celle qui reste, même après plusieurs touchers rapides.
     */
    private fun enregistrer(quoi: String, ecrire: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            ecritures.withLock {
                try {
                    ecrire()
                } catch (e: SQLException) {
                    // la valeur affichée reste celle de la session ; elle sera relue au prochain lancement
                    Log.e(TAG, "Enregistrement $quoi impossible", e)
                }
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
