package app.mediplanner.rappels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.util.Log
import kotlin.concurrent.thread

/**
 * Reçoit l'alarme du rappel de stock bas, et les occasions de le réévaluer quand le téléphone perd ses alarmes ou change
 * d'heure : démarrage, mise à jour de l'appli, changement d'heure ou de fuseau (ADR 0010, ADR 0011). Aucune décision ici.
 */
class RecepteurRappelStockBas : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fin = goAsync()
        val appli = context.applicationContext
        thread(name = "rappel-stock-bas") {
            try {
                if (RappelsStockBas.estAlarme(intent)) RappelsStockBas.alarme(appli) else RappelsStockBas.reevaluer(appli)
            } catch (e: SQLException) {
                // rien de perdu : la prochaine réévaluation reposera l'alarme
                Log.e("RappelStockBas", "Réévaluation du rappel de stock bas impossible", e)
            } finally {
                fin.finish()
            }
        }
    }
}
