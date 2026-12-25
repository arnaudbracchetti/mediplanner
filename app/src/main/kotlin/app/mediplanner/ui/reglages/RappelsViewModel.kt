package app.mediplanner.ui.reglages

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.ReglagesTelephone
import app.mediplanner.core.Prise
import app.mediplanner.core.enAlarme
import app.mediplanner.core.fiabiliteRappels
import app.mediplanner.core.priseDEssai
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotPrises
import app.mediplanner.donnees.DepotRappels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes

/**
 * Tient la section « Rappels » des Réglages et ce que l'accueil en signale. Android ne prévient pas quand un réglage change :
 * [rafraichir] relit tout, à chaque retour dans l'appli. [lireTelephone] lit les réglages du téléphone, [programmerEssai]
 * pose l'alarme d'essai, [horloge] donne l'heure locale (ADR 0010).
 */
class RappelsViewModel(
    private val prises: DepotPrises,
    private val ordonnances: DepotOrdonnances,
    private val depot: DepotRappels,
    private val lireTelephone: () -> ReglagesTelephone,
    private val programmerEssai: (LocalDateTime) -> Unit,
    private val horloge: () -> LocalDateTime,
) : ViewModel() {
    private val _etat = MutableStateFlow<RappelsEtat?>(null)

    /** Lectures et écritures passent l'une après l'autre : une relecture en cours n'écrase pas un geste plus récent. */
    private val tour = Mutex()

    /** L'heure de l'alarme d'essai posée. */
    private var essai: LocalDateTime? = null

    /** null tant que rien n'est lu. */
    val etat: StateFlow<RappelsEtat?> = _etat.asStateFlow()

    fun rafraichir() = agir { }

    /** « C'est vérifié », sur la ligne des applis en veille : elle s'en va jusqu'au prochain retard. */
    fun confirmerVerification() = agir { depot.enregistrerRetardAVerifier(false) }

    /** « Essayer l'alarme » : une vraie alarme dans 1 minute. */
    fun essayer() = agir {
        val quand = horloge().toInstant(TimeZone.UTC).plus(1.minutes).toLocalDateTime(TimeZone.UTC)
        programmerEssai(quand)
        essai = quand
    }

    /** Exécute l'[action] hors du fil principal, puis relit tout. */
    private fun agir(action: () -> Unit) {
        viewModelScope.launch {
            tour.withLock {
                try {
                    _etat.value = withContext(Dispatchers.IO) {
                        action()
                        lire()
                    }
                } catch (e: SQLException) {
                    // rien de perdu : le prochain retour dans l'appli relira tout
                    Log.e("Rappels", "Section Rappels illisible", e)
                }
            }
        }
    }

    private fun lire(): RappelsEtat {
        val a = horloge()
        val liste = prises.genererPrises(a).liste
        val telephone = lireTelephone()
        val retard = depot.lireRetardAVerifier()
        return RappelsEtat(
            sectionRappels(telephone, retard, etatEssai(liste, a)),
            ordonnances.lire().fiabiliteRappels(telephone, retard),
        )
    }

    private fun etatEssai(prises: List<Prise>, a: LocalDateTime): EtatEssai = when {
        prises.enAlarme(a).isNotEmpty() -> EtatEssai.ALARME_EN_COURS
        prises.priseDEssai(a) == null -> EtatEssai.SANS_PRISE
        essai?.let { a < it } == true -> EtatEssai.LANCE
        else -> EtatEssai.POSSIBLE
    }
}
