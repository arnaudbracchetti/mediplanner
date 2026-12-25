package app.mediplanner.rappels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.util.Log
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.ui.heureDuTelephone
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.concurrent.thread

/**
 * Régénère les prises d'aujourd'hui et de demain (ADR 0011), repose leurs alarmes et celle de minuit, qui recommencera.
 * Aucune décision ici : la génération vient du module métier. À appeler hors du fil principal.
 */
object GenerationPrises {
    private const val ACTION_MINUIT = "app.mediplanner.PRISES_MINUIT"

    fun regenerer(context: Context) {
        val maintenant = heureDuTelephone()
        BaseUtilisateur.de(context).genererPrises(maintenant)
        poserMinuit(context, LocalDateTime(maintenant.date.plus(DatePeriod(days = 1)), LocalTime(0, 0)))
        RappelsPrises.reposer(context)
    }

    /**
     * Des rappels ont pu se perdre ou être sautés. Pas à minuit, ni quand l'horloge est mise à l'heure : Android fait alors
     * sonner lui-même les alarmes dépassées, et un rappel balayé reviendrait à chaque correction automatique.
     */
    internal fun rappelsAReprendre(intent: Intent) = intent.action != ACTION_MINUIT && intent.action != Intent.ACTION_TIME_CHANGED

    /** Une alarme inexacte suffit : la fenêtre couvre déjà demain, minuit ne fait que la prolonger. */
    private fun poserMinuit(context: Context, quand: LocalDateTime) {
        val millis = quand.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        val intention = PendingIntent.getBroadcast(
            context, 0, Intent(context, RecepteurPrises::class.java).setAction(ACTION_MINUIT), PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intention)
    }
}

/**
 * Reçoit l'alarme de minuit, et les occasions où le téléphone perd ses alarmes ou change d'heure : démarrage, mise à jour
 * de l'appli, changement d'heure ou de fuseau (ADR 0010, ADR 0011). Chaque fois, les prises sont régénérées et leurs
 * alarmes reposées ; au démarrage, après une mise à jour ou un changement de fuseau, les prises en cours reprennent leur
 * escalade à l'étape atteinte.
 */
class RecepteurPrises : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fin = goAsync()
        val appli = context.applicationContext
        thread(name = "generation-prises") {
            try {
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) BaseUtilisateur.de(appli).enregistrerAlarmesReposees(heureDuTelephone())
                GenerationPrises.regenerer(appli)
                if (GenerationPrises.rappelsAReprendre(intent)) RappelsPrises.reprendre(appli)
            } catch (e: SQLException) {
                // rien de perdu : la prochaine ouverture de l'appli régénérera les prises
                Log.e("GenerationPrises", "Génération des prises impossible", e)
            } finally {
                fin.finish()
            }
        }
    }
}
