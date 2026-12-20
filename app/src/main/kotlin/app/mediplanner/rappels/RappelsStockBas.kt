package app.mediplanner.rappels

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.mediplanner.MainActivity
import app.mediplanner.R
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Moment
import app.mediplanner.core.NotificationStockBas
import app.mediplanner.core.alarmeStockBas
import app.mediplanner.core.rappelStockBas
import app.mediplanner.core.situations
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.heureDuTelephone
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * Exécute le rappel de stock bas décidé par le module métier (ADR 0006) : pose ou annule l'alarme, affiche la notification.
 * Aucune décision ici : quand et quoi notifier vient de [rappelStockBas]. À appeler hors du fil principal.
 */
object RappelsStockBas {
    private const val CANAL = "stock_bas"
    private const val NOTIFICATION = 1
    private const val ACTION_ALARME = "app.mediplanner.RAPPEL_STOCK_BAS"

    /** Le nom de l'extra qui demande à [MainActivity] d'ouvrir un onglet ; sa valeur est le nom de l'[Onglet]. */
    const val EXTRA_ONGLET = "onglet"

    private val verrou = Any()

    /**
     * Réévalue le stock bas : après chaque mouvement, chaque changement d'ordonnance ou de réglage, et aux occasions de
     * régénération des prises (ADR 0011). Une notification déjà due est montrée par l'alarme, posée tout de suite.
     * L'heure du matin est celle par défaut tant que les heures des moments ne sont pas réglables.
     */
    fun reevaluer(context: Context) = evaluer(context, alarme = false)

    /** L'alarme a sonné : montre la notification si elle est due, puis pose la suivante. */
    internal fun alarme(context: Context) = evaluer(context, alarme = true)

    internal fun estAlarme(intent: Intent) = intent.action == ACTION_ALARME

    private fun evaluer(context: Context, alarme: Boolean) = synchronized(verrou) {
        val base = BaseUtilisateur.de(context)
        val maintenant = heureDuTelephone()
        val situations = base.lireStock().situations(base.lire(), maintenant.date, base.lireSeuilCouverture())
        val matin = HeuresDesMoments.PAR_DEFAUT.heure(Moment.MATIN)
        val actifs = base.lireRappelsStockBas()
        val memoire = base.lireMemoireRappelStockBas()
        val rappel = if (alarme) {
            val a = alarmeStockBas(situations, memoire, matin, maintenant, actifs)
            a.aMontrer?.let { afficher(context, it) }
            a.rappel
        } else {
            rappelStockBas(situations, memoire, matin, maintenant, actifs)
        }
        base.enregistrer(rappel.memoire)
        val prochaine = rappel.prochaine
        if (prochaine == null) {
            // plus rien en stock bas, ou rappels coupés : la notification déjà montrée n'a plus lieu d'être
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
            context.getSystemService(AlarmManager::class.java).cancel(intentionAlarme(context))
        } else {
            poser(context, prochaine.quand)
        }
    }

    /** Une alarme inexacte suffit à un rappel du matin, et ne demande aucune permission d'alarme exacte. */
    private fun poser(context: Context, quand: LocalDateTime) {
        val millis = quand.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intentionAlarme(context))
    }

    private fun intentionAlarme(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, RecepteurRappelStockBas::class.java).setAction(ACTION_ALARME), PendingIntent.FLAG_IMMUTABLE,
    )

    /** Sans permission de notifier, rien ne s'affiche ; la notification compte quand même comme montrée. */
    private fun afficher(context: Context, notification: NotificationStockBas) {
        val gestionnaire = context.getSystemService(NotificationManager::class.java)
        gestionnaire.createNotificationChannel(NotificationChannel(CANAL, "Rappels de stock bas", NotificationManager.IMPORTANCE_DEFAULT))
        if (!gestionnaire.areNotificationsEnabled()) return
        val texte = texteRappelStockBas(notification.prescriptions)
        val style = Notification.InboxStyle().setBigContentTitle(texte.titre)
        texte.details.forEach(style::addLine)
        val ouvrirStock = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_ONGLET, Onglet.STOCK.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val appui = PendingIntent.getActivity(context, 0, ouvrirStock, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_stock_alert)
            .setContentTitle(texte.titre)
            .setContentText(texte.details.joinToString(" · "))
            .setStyle(style)
            .setContentIntent(appui)
            .setAutoCancel(true)
            .build()
        gestionnaire.notify(NOTIFICATION, n)
    }
}
