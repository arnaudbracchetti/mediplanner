package app.mediplanner

import android.app.Application
import android.util.Log
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.rappels.GenerationPrises
import app.mediplanner.rappels.RappelsPrises
import app.mediplanner.rappels.RappelsStockBas

/**
 * Branche sur chaque écriture de la base utilisateur qui peut changer le stock bas ou les prises (ordonnance, posologie,
 * heures des moments, ADR 0011) la régénération des prises et la réévaluation du rappel de stock bas ;
 * et sur chaque commande sur une prise la reprise de son escalade (ADR 0006).
 */
class MediplannerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val context = applicationContext
        val base = BaseUtilisateur.de(context)
        base.apresCommandePrises = { prises ->
            try {
                RappelsPrises.apresCommande(context, prises)
            } catch (e: RuntimeException) {
                // l'écriture est faite : les alarmes seront reposées à la prochaine occasion
                Log.e("RappelsPrises", "Rappels des prises non repris", e)
            }
        }
        base.apresChangement = {
            try {
                GenerationPrises.regenerer(context)
            } catch (e: RuntimeException) {
                // l'écriture est faite : les prises seront régénérées à la prochaine occasion
                Log.e("GenerationPrises", "Génération des prises impossible", e)
            }
            try {
                RappelsStockBas.reevaluer(context)
            } catch (e: RuntimeException) {
                // l'écriture est faite : un rappel non replanifié le sera à la prochaine réévaluation
                Log.e("RappelStockBas", "Réévaluation du rappel de stock bas impossible", e)
            }
        }
    }
}
