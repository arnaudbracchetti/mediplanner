package app.mediplanner.donnees

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * La tâche de fond hebdomadaire qui vérifie et met à jour la base médicaments, sur réseau non facturé.
 * Quel que soit le résultat, elle réussit : un échec (404 compris) est seulement noté pour les réglages,
 * et la vérification reprend la semaine suivante. Rien n'est montré au patient.
 */
class TacheMiseAJourBaseMedicaments(context: Context, parametres: WorkerParameters) : Worker(context, parametres) {
    override fun doWork(): Result {
        try {
            MiseAJourBaseMedicaments.de(applicationContext).verifierEtMettreAJour()
        } catch (e: RuntimeException) {
            // imprévu : la vérification note déjà les échecs attendus ; celui-ci est journalisé et la tâche reprendra
            Log.e(NOM, "Vérification de la base médicaments interrompue", e)
        }
        return Result.success()
    }

    companion object {
        private const val NOM = "mise-a-jour-base-medicaments"

        /** Planifie la tâche une fois pour toutes ; une planification déjà en place est gardée. */
        fun planifier(context: Context) {
            val requete = PeriodicWorkRequestBuilder<TacheMiseAJourBaseMedicaments>(7, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NOM, ExistingPeriodicWorkPolicy.KEEP, requete)
        }
    }
}
