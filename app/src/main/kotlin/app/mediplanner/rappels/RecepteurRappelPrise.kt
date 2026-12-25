package app.mediplanner.rappels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.util.Log
import kotlin.concurrent.thread

/** Reçoit les alarmes des prises et les boutons de leurs notifications, sans déverrouiller le téléphone. Aucune décision ici. */
class RecepteurRappelPrise : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fin = goAsync()
        val appli = context.applicationContext
        thread(name = "rappel-prise") {
            try {
                RappelsPrises.recevoir(appli, intent)
            } catch (e: SQLException) {
                // rien d'écrit : la notification reste, et les alarmes seront reposées à la prochaine occasion
                Log.e("RappelsPrises", "Rappel de prise impossible", e)
            } finally {
                fin.finish()
            }
        }
    }
}
