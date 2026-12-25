package app.mediplanner.rappels

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.mediplanner.MainActivity
import app.mediplanner.R
import app.mediplanner.core.EtapeEscalade
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import app.mediplanner.core.OccasionDeRappel
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.RappelDePrise
import app.mediplanner.core.escalade
import app.mediplanner.core.finDeManquee
import app.mediplanner.core.notificationReste
import app.mediplanner.core.rappelsAMontrer
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.IdentifiantsAleatoires
import app.mediplanner.ui.accueil.messageConfirmation
import app.mediplanner.ui.accueil.produitDecompte
import app.mediplanner.ui.heureDuTelephone
import app.mediplanner.ui.stock.AspectsConnus
import app.mediplanner.ui.theme.Couleurs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/**
 * Exécute l'escalade des prises décidée par le module métier (ADR 0006) : une alarme exacte et une notification par prise,
 * et les boutons « Pris » et « Reporter ». Aucune décision ici : quand et quoi montrer vient d'[escalade], de
 * [rappelsAMontrer] et de [notificationReste]. À appeler hors du fil principal.
 *
 * Le verrou se prend toujours avant celui de la base, jamais l'inverse : la base appelle [apresCommande] une fois le sien rendu.
 */
object RappelsPrises {
    /** Le son d'un canal ne change plus une fois créé : un nouveau son demande un nouvel identifiant, l'ancien est supprimé. */
    private const val CANAL_PRISES = "prises_piano"
    private const val ANCIEN_CANAL_PRISES = "prises"
    private const val CANAL_MANQUEES = "prises_manquees"
    private const val NOTIFICATION = 2
    private const val PREFIXE_TAG = "prise:"

    /** L'étape que dit une notification affichée, gardée avec elle : [EtapeEscalade.TERMINEE] pour « Midi pris à 13h00 ». */
    private const val EXTRA_ETAPE = "etape"

    private const val ACTION_ECHEANCE = "app.mediplanner.ECHEANCE_PRISE"
    private const val ACTION_PRIS = "app.mediplanner.PRIS"
    private const val ACTION_REPORTER = "app.mediplanner.REPORTER"

    /** Le nom de l'extra qui demande à [MainActivity] d'ouvrir l'accueil sur une prise ; sa valeur est son identifiant. */
    const val EXTRA_PRISE = "prise"

    private val verrou = Any()

    private val _changements = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Une prise vient de changer depuis sa notification : l'accueil, s'il est ouvert, relit les prises. */
    val changements: SharedFlow<Unit> = _changements.asSharedFlow()

    /** Repose l'alarme de chaque prise et retire les notifications qui n'ont plus lieu d'être. Ne montre rien. */
    fun reposer(context: Context) = synchronized(verrou) { reposer(context, lire(context)) }

    /** Le téléphone a pu perdre des rappels ou en sauter : les prises en cours reprennent à l'étape atteinte. */
    fun reprendre(context: Context) = synchronized(verrou) {
        val l = lire(context)
        reposer(context, l)
        montrer(context, l, l.prises.liste, OccasionDeRappel.REPRISE)
    }

    /** Une commande a [changees] ces prises : alarmes et notifications suivent. */
    fun apresCommande(context: Context, changees: List<PriseId>) = synchronized(verrou) {
        val l = lire(context)
        reposer(context, l, changees)
        montrer(context, l, changees.mapNotNull(l.prises::prise), OccasionDeRappel.COMMANDE)
    }

    /** Ce que lisent les décisions du module métier : les prises depuis la veille (au-delà, elles sont figées), les [heures] réglées. */
    private class Lecture(val maintenant: LocalDateTime, val prises: Prises, val heures: HeuresReglees)

    private fun lire(context: Context): Lecture {
        val maintenant = heureDuTelephone()
        val base = BaseUtilisateur.de(context)
        return Lecture(maintenant, base.lirePrises(maintenant.date.minus(DatePeriod(days = 1))), base.lireHeuresReglees())
    }

    private fun reposer(context: Context, l: Lecture, changees: List<PriseId> = emptyList()) {
        poserAlarmes(context, l.prises, l.maintenant)
        affichees(context).forEach { (id, etape) ->
            if (!notificationReste(l.prises.prise(id), etape, l.heures, l.maintenant, changee = id in changees)) retirer(context, id)
        }
    }

    private fun montrer(context: Context, l: Lecture, prises: List<Prise>, occasion: OccasionDeRappel) =
        prises.rappelsAMontrer(occasion, affichees(context), l.heures, l.maintenant).forEach { montrer(context, it, l) }

    internal fun recevoir(context: Context, intent: Intent) {
        val chemin = intent.data?.schemeSpecificPart?.split('/') ?: return
        when (intent.action) {
            ACTION_ECHEANCE -> echeance(context, LocalDate.parse(chemin[1]), Moment.valueOf(chemin[2]))
            ACTION_PRIS -> noter(context, PriseId(chemin[1]))
            ACTION_REPORTER -> reporter(context, PriseId(chemin[1]))
        }
    }

    /** L'alarme de la prise du [moment] le jour [date] a sonné. */
    private fun echeance(context: Context, date: LocalDate, moment: Moment) = synchronized(verrou) {
        val l = lire(context)
        montrer(context, l, l.prises.du(date).filter { it.moment == moment }, OccasionDeRappel.ECHEANCE)
        reposer(context, l)
    }

    /** « Pris » : toute la prise, à l'heure actuelle. */
    private fun noter(context: Context, id: PriseId) = agir(context, id, Prise::enAttente) { base, prises, maintenant ->
        val r = prises.noter(id, emptySet(), base.lireStock(), maintenant, IdentifiantsAleatoires)
        base.executerPrises(r.effets)
        confirmer(context, id, EtapeEscalade.TERMINEE, messageConfirmation(r.prises.prise(id)!!, base.lire()))
    }

    private fun reporter(context: Context, id: PriseId) = agir(context, id, Prise::seReporte) { base, prises, maintenant ->
        val r = prises.reporter(id, maintenant)
        base.executerPrises(r.effets)
        confirmer(context, id, EtapeEscalade.REPORTEE, texteReport(r.prises.prise(id)!!))
    }

    /** Sous verrou, pour qu'un double appui ne note pas deux fois. Une prise réglée ou manquée entre-temps met seulement sa notification à jour. */
    private fun agir(
        context: Context,
        id: PriseId,
        permis: Prise.(LocalDateTime) -> Boolean,
        action: (BaseUtilisateur, Prises, LocalDateTime) -> Unit,
    ) = synchronized(verrou) {
        val maintenant = heureDuTelephone()
        val base = BaseUtilisateur.de(context)
        val prises = base.genererPrises(maintenant)
        if (prises.prise(id)?.permis(maintenant) == true) {
            action(base, prises, maintenant)
        } else {
            val l = lire(context)
            reposer(context, l)
            montrer(context, l, listOfNotNull(l.prises.prise(id)), OccasionDeRappel.COMMANDE)
        }
        _changements.tryEmit(Unit)
    }

    /**
     * Une alarme par prise, au nom de son jour et de son moment : la place d'une prise disparue se retrouve et se libère.
     * L'heure prévue passe par setAlarmClock, que rien ne retarde ; les suivantes par setExactAndAllowWhileIdle.
     */
    private fun poserAlarmes(context: Context, prises: Prises, maintenant: LocalDateTime) {
        val alarmes = context.getSystemService(AlarmManager::class.java)
        val jours = (-1..1).map { maintenant.date.plus(DatePeriod(days = it)) } + prises.liste.map { it.date }
        for (jour in jours.toSet()) for (moment in Moment.entries) {
            val intention = PendingIntent.getBroadcast(
                context, 0,
                Intent(ACTION_ECHEANCE, Uri.parse("mediplanner:echeance/$jour/${moment.name}"), context, RecepteurRappelPrise::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val prise = prises.du(jour).firstOrNull { it.moment == moment }
            val escalade = prise?.escalade(maintenant)
            val quand = escalade?.prochaine
            when {
                // une alarme du passage en manquée peut être en train d'arriver : on la laisse
                escalade?.etape == EtapeEscalade.MANQUEE -> Unit
                quand == null -> alarmes.cancel(intention)
                quand == prise.prevue -> alarmes.setAlarmClock(AlarmManager.AlarmClockInfo(millis(quand), ouvrir(context, prise.id)), intention)
                else -> alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(quand), intention)
            }
        }
    }

    private fun millis(quand: LocalDateTime) = quand.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** L'étape de chaque notification de prise affichée. */
    private fun affichees(context: Context): Map<PriseId, EtapeEscalade> =
        gestionnaire(context).activeNotifications.filter { it.tag?.startsWith(PREFIXE_TAG) == true }.mapNotNull { n ->
            val etape = n.notification.extras.getString(EXTRA_ETAPE)?.let { nom -> EtapeEscalade.entries.firstOrNull { it.name == nom } }
            etape?.let { PriseId(n.tag.removePrefix(PREFIXE_TAG)) to it }
        }.toMap()

    private fun retirer(context: Context, id: PriseId) = gestionnaire(context).cancel(PREFIXE_TAG + id.valeur, NOTIFICATION)

    private fun montrer(context: Context, rappel: RappelDePrise, l: Lecture) {
        val base = BaseUtilisateur.de(context)
        val stock = base.lireStock()
        val prise = rappel.prise
        val texte = texteRappelPrise(rappel, base.lire().liste.flatMap { it.lignes }) { produitDecompte(prise, it, stock, emptyList(), AspectsConnus()) }
        val manquee = rappel.etape == EtapeEscalade.MANQUEE
        val n = notification(context, if (manquee) CANAL_MANQUEES else CANAL_PRISES, prise.id, rappel.etape, rappel.sonore)
            .setContentTitle(texte.titre)
            .setContentText(texte.lignes.joinToString(", "))
            .setStyle(Notification.BigTextStyle().bigText(texte.lignes.joinToString("\n")))
        if (manquee) {
            n.setTimeoutAfter(millis(prise.finDeManquee(l.heures)) - millis(l.maintenant))
        } else {
            n.addAction(bouton(context, "Pris", ACTION_PRIS, prise.id))
            n.addAction(bouton(context, "Reporter 15 min", ACTION_REPORTER, prise.id))
        }
        afficher(context, prise.id, n)
    }

    /** Après « Pris » ou « Reporter » : une phrase, sans bouton ni son, à la place du rappel. */
    private fun confirmer(context: Context, id: PriseId, etape: EtapeEscalade, texte: String) =
        afficher(context, id, notification(context, CANAL_PRISES, id, etape, sonore = false).setContentTitle(texte).setAutoCancel(etape == EtapeEscalade.TERMINEE))

    private fun notification(context: Context, canal: String, id: PriseId, etape: EtapeEscalade, sonore: Boolean): Notification.Builder {
        val n = Notification.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_gelule)
            .setColor(couleur(etape).toArgb())
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(ouvrir(context, id))
            .addExtras(Bundle().apply { putString(EXTRA_ETAPE, etape.name) })
        // sur un canal qui sonne, seul un groupe dont le résumé porte l'alerte rend une notification muette
        if (!sonore) n.setGroup(PREFIXE_TAG + id.valeur).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
        return n
    }

    /** Le fond de l'icône, avec le même rôle par couleur que dans l'appli (DESIGN.md) ; le titre dit toujours l'état en mots. */
    private fun couleur(etape: EtapeEscalade): Color = when (etape) {
        EtapeEscalade.AVANT, EtapeEscalade.A_L_HEURE, EtapeEscalade.RELANCE -> Couleurs.Corail
        EtapeEscalade.REPORTEE -> Couleurs.Pervenche
        EtapeEscalade.MANQUEE -> Couleurs.Encre
        EtapeEscalade.TERMINEE -> Couleurs.Menthe
    }

    /** Sans permission de notifier, rien ne s'affiche ; l'escalade continue quand même. */
    private fun afficher(context: Context, id: PriseId, n: Notification.Builder) {
        val gestionnaire = gestionnaire(context)
        gestionnaire.createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_PRISES, "Rappels de prise", NotificationManager.IMPORTANCE_HIGH).apply { setSound(son(context), SON_DE_NOTIFICATION) },
                NotificationChannel(CANAL_MANQUEES, "Prises manquées", NotificationManager.IMPORTANCE_LOW),
            ),
        )
        gestionnaire.deleteNotificationChannel(ANCIEN_CANAL_PRISES)
        if (gestionnaire.areNotificationsEnabled()) gestionnaire.notify(PREFIXE_TAG + id.valeur, NOTIFICATION, n.build())
    }

    /** Le son de l'appli, désigné par son nom : le numéro d'une ressource change d'une version à l'autre. */
    private fun son(context: Context): Uri =
        Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/raw/${context.resources.getResourceEntryName(R.raw.rappel_prise)}")

    /** Volume des notifications, muet en silencieux. */
    private val SON_DE_NOTIFICATION = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun bouton(context: Context, texte: String, action: String, id: PriseId): Notification.Action {
        val intention = PendingIntent.getBroadcast(
            context, 0, Intent(action, uri(id), context, RecepteurRappelPrise::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(null, texte, intention).build()
    }

    /** Ouvre l'accueil sur la prise, ou sa feuille « Modifier » si elle est réglée ou manquée. */
    private fun ouvrir(context: Context, id: PriseId): PendingIntent {
        val intention = Intent(context, MainActivity::class.java)
            .setData(uri(id))
            .putExtra(EXTRA_PRISE, id.valeur)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intention, PendingIntent.FLAG_IMMUTABLE)
    }

    /** Une adresse par prise : Android distingue les intentions par elle, pas par leurs extras. */
    private fun uri(id: PriseId): Uri = Uri.parse("mediplanner:prise/${id.valeur}")

    private fun gestionnaire(context: Context) = context.getSystemService(NotificationManager::class.java)
}
