package app.mediplanner

import android.app.Application
import android.util.Log
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.rappels.RappelsStockBas

/** Branche la réévaluation du rappel de stock bas sur chaque écriture de la base utilisateur qui peut changer le stock bas. */
class MediplannerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val context = applicationContext
        BaseUtilisateur.de(context).apresChangement = {
            try {
                RappelsStockBas.reevaluer(context)
            } catch (e: RuntimeException) {
                // l'écriture est faite : un rappel non replanifié le sera à la prochaine réévaluation
                Log.e("RappelStockBas", "Réévaluation du rappel de stock bas impossible", e)
            }
        }
    }
}
