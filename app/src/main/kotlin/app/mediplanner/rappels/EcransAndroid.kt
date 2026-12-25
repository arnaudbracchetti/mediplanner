package app.mediplanner.rappels

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import app.mediplanner.core.ReglagesTelephone
import app.mediplanner.ui.reglages.ReglageRappel

/** Lit les réglages d'Android et de Samsung dont dépendent les rappels, et ouvre leurs écrans. Aucune décision ici. */
object EcransAndroid {
    fun lire(context: Context) = ReglagesTelephone(
        notifications = RappelsPrises.notificationsAutorisees(context),
        batterieSansRestriction = sansRestriction(context),
        samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true),
        pleinEcran = context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent(),
        volumeAlarmesNul = context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0,
    )

    private fun sansRestriction(context: Context) = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** Ouvre l'écran où se règle [reglage] ; s'il n'existe pas sur ce téléphone, le suivant qui convient, au pire la fiche de l'appli. */
    fun ouvrir(context: Context, reglage: ReglageRappel) {
        val appli = Uri.fromParts("package", context.packageName, null)
        val fiche = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appli)
        val ecrans = when (reglage) {
            ReglageRappel.NOTIFICATIONS -> listOf(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
            // le dialogue ne s'ouvre plus une fois accepté : on revient dessus par la fiche de l'appli
            ReglageRappel.BATTERIE ->
                if (sansRestriction(context)) emptyList() else listOf(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appli))
            // la liste « Applis jamais en veille » (docs/research/rappels-android-fiables.md, section 4)
            ReglageRappel.VEILLE_SAMSUNG -> listOf(
                Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage("com.samsung.android.lool").putExtra("activity_type", 2),
            )
            ReglageRappel.PLEIN_ECRAN -> listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appli))
            ReglageRappel.VOLUME -> listOf(Intent(Settings.Panel.ACTION_VOLUME), Intent(Settings.ACTION_SOUND_SETTINGS))
        }
        for (ecran in ecrans + fiche) {
            try {
                return context.startActivity(ecran)
            } catch (e: ActivityNotFoundException) {
                Log.w("Rappels", "Écran absent : ${ecran.action}", e)
            } catch (e: SecurityException) {
                Log.w("Rappels", "Écran interdit : ${ecran.action}", e)
            }
        }
    }
}
