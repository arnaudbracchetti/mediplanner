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
import android.util.Log
import app.mediplanner.AlarmeActivity
import app.mediplanner.MainActivity
import app.mediplanner.R
import app.mediplanner.core.AlarmeASuivre
import app.mediplanner.core.Effet
import app.mediplanner.core.EtapeEscalade
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import app.mediplanner.core.OccasionDeRappel
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.REPORT_MIN
import app.mediplanner.core.RappelDePrise
import app.mediplanner.core.alarmeASuivre
import app.mediplanner.core.alarmeEnRetard
import app.mediplanner.core.escalade
import app.mediplanner.core.finDeManquee
import app.mediplanner.core.notificationReste
import app.mediplanner.core.priseDEssai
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
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Exécute l'escalade des prises décidée par le module métier (ADR 0006) : une alarme exacte et une notification par prise,
 * une seule alarme plein écran pour les prises à l'étape alarme, et les boutons « Pris » et « Reporter ». Aucune décision
 * ici : quand et quoi montrer vient d'[escalade], de [rappelsAMontrer], d'[alarmeASuivre] et de [notificationReste]. À appeler hors du fil principal.
 *
 * Le verrou se prend toujours avant celui de la base, jamais l'inverse : la base appelle [apresCommande] une fois le sien rendu.
 */
object RappelsPrises {
    /** Le son d'un canal ne change plus une fois créé : un nouveau son demande un nouvel identifiant, l'ancien est supprimé. */
    private const val CANAL_PRISES = "prises_piano"
    private const val ANCIEN_CANAL_PRISES = "prises"
    private const val CANAL_MANQUEES = "prises_manquees"
    private const val CANAL_ALARME = "alarme_prises"
    private const val NOTIFICATION = 2

    /**
     * L'alarme alterne entre deux numéros : Android n'ouvre le plein écran que pour une notification nouvelle, pas pour la
     * mise à jour de celle qui est restée affichée depuis la sonnerie d'avant.
     */
    private val NOTIFICATIONS_ALARME = listOf(3, 4)

    /** À part de l'alarme des prises : l'escalade qui suit son cours ne retire pas l'essai. */
    private const val NOTIFICATION_ESSAI = 5
    private const val PREFIXE_TAG = "prise:"

    /** L'étape que dit une notification affichée, gardée avec elle : [EtapeEscalade.TERMINEE] pour « Midi pris à 13h00 ». */
    private const val EXTRA_ETAPE = "etape"

    /** Les prises que montre l'alarme affichée, gardées avec sa notification. */
    private const val EXTRA_PRISES = "prises"

    private const val ACTION_ECHEANCE = "app.mediplanner.ECHEANCE_PRISE"
    private const val ACTION_ESSAI = "app.mediplanner.ESSAI"
    private const val ACTION_PRIS = "app.mediplanner.PRIS"
    private const val ACTION_REPORTER = "app.mediplanner.REPORTER"
    private const val ACTION_REPORTER_ALARME = "app.mediplanner.REPORTER_ALARME"
    private const val ACTION_TAIRE = "app.mediplanner.TAIRE"

    /** L'heure pour laquelle une échéance est posée, en millisecondes : à l'arrivée, elle dit son retard. */
    private const val EXTRA_ECHEANCE = "echeance"

    /** Le nom de l'extra qui demande à [MainActivity] d'ouvrir l'accueil sur une prise ; sa valeur est son identifiant. */
    const val EXTRA_PRISE = "prise"

    private val verrou = Any()

    private val _changements = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Une prise vient de changer depuis sa notification ou l'alarme, ou une échéance est arrivée : les écrans ouverts relisent les prises. */
    val changements: SharedFlow<Unit> = _changements.asSharedFlow()

    /** Repose l'alarme de chaque prise et retire les notifications qui n'ont plus lieu d'être. Ne montre rien. */
    fun reposer(context: Context) = synchronized(verrou) {
        val l = lire(context)
        reposer(context, l)
        suivreAlarme(context, l, emptySet(), OccasionDeRappel.COMMANDE)
    }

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

    private fun montrer(context: Context, l: Lecture, prises: List<Prise>, occasion: OccasionDeRappel) {
        prises.rappelsAMontrer(occasion, affichees(context), l.heures, l.maintenant).forEach { montrer(context, it, l) }
        suivreAlarme(context, l, prises.map { it.id }.toSet(), occasion)
    }

    private fun suivreAlarme(context: Context, l: Lecture, touchees: Set<PriseId>, occasion: OccasionDeRappel) =
        when (val suite = l.prises.liste.alarmeASuivre(occasion, touchees, enAlarmeAffichees(context), l.maintenant)) {
            AlarmeASuivre.Inchangee -> Unit
            AlarmeASuivre.Retirer -> {
                if (SonnerieAlarme.numero != NOTIFICATION_ESSAI) SonnerieAlarme.taire(garderNotification = false)
                NOTIFICATIONS_ALARME.forEach(gestionnaire(context)::cancel)
            }
            is AlarmeASuivre.Montrer -> montrerAlarme(context, suite)
        }

    internal fun recevoir(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REPORTER_ALARME -> return reporterAlarme(context)
            ACTION_ESSAI -> return essai(context)
            ACTION_TAIRE -> return SonnerieAlarme.taire(garderNotification = false)
        }
        val chemin = intent.data?.schemeSpecificPart?.split('/') ?: return
        when (intent.action) {
            ACTION_ECHEANCE -> {
                controlerRetard(context, intent)
                echeance(context, LocalDate.parse(chemin[1]), Moment.valueOf(chemin[2]))
            }
            ACTION_PRIS -> noter(context, PriseId(chemin[1]))
            ACTION_REPORTER -> reporter(context, PriseId(chemin[1]))
        }
    }

    /** Une alarme arrivée trop tard fait revérifier la ligne Samsung des Réglages ; c'est [alarmeEnRetard] qui en décide. */
    private fun controlerRetard(context: Context, intent: Intent) {
        val posee = intent.getLongExtra(EXTRA_ECHEANCE, 0).takeIf { it > 0 } ?: return
        val echeance = Instant.fromEpochMilliseconds(posee).toLocalDateTime(TimeZone.currentSystemDefault())
        val base = BaseUtilisateur.de(context)
        if (!alarmeEnRetard(echeance, heureDuTelephone(), base.lireAlarmesReposeesLe())) return
        Log.w("RappelsPrises", "Alarme en retard, posée pour $echeance")
        base.enregistrer(base.lireVeilleSamsung().apresAlarmeEnRetard())
    }

    /** « Essayer l'alarme » : posée comme l'alarme d'une prise, pour l'heure [quand]. */
    fun programmerEssai(context: Context, quand: LocalDateTime) = context.getSystemService(AlarmManager::class.java)
        .setAlarmClock(AlarmManager.AlarmClockInfo(millis(quand), ouvrirEssai(context)), diffusion(context, ACTION_ESSAI, URI_ESSAI))

    /**
     * L'alarme d'essai a sonné : même sonnerie et même plein écran qu'une prise, sans « Pris » ni « Reporter ». Une vraie alarme
     * en cours passe avant.
     */
    private fun essai(context: Context): Unit = synchronized(verrou) {
        val l = lire(context)
        val prise = l.prises.liste.priseDEssai(l.maintenant)
        if (prise != null) {
            val texte = texteDeLAlarme(context, listOf(prise))
            val n = notificationAlarme(context, texte.copy(titre = "Essai : ${texte.titre}"), ouvrirEssai(context))
            gestionnaire(context).cancel(NOTIFICATION_ESSAI)
            sonner(context, NOTIFICATION_ESSAI, n, ouvrirEssai(context))
        }
        _changements.tryEmit(Unit)
        Unit
    }

    /** L'essai fermé : il se tait et sa notification s'en va. Une vraie alarme qui a pris sa place continue. */
    fun finirEssai(context: Context) = synchronized(verrou) {
        if (SonnerieAlarme.numero == NOTIFICATION_ESSAI) SonnerieAlarme.taire(garderNotification = false)
        gestionnaire(context).cancel(NOTIFICATION_ESSAI)
    }

    /** L'intention qui ouvre l'alarme vient de l'essai. */
    fun estEssai(intent: Intent?): Boolean = intent?.data == URI_ESSAI

    private fun ouvrirEssai(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(Intent.ACTION_VIEW, URI_ESSAI, context, AlarmeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
    )

    /** L'alarme de la prise du [moment] le jour [date] a sonné. */
    private fun echeance(context: Context, date: LocalDate, moment: Moment) = synchronized(verrou) {
        val l = lire(context)
        montrer(context, l, l.prises.du(date).filter { it.moment == moment }, OccasionDeRappel.ECHEANCE)
        reposer(context, l)
        _changements.tryEmit(Unit)
    }

    /** « Pris » : toute la prise, à l'heure actuelle. */
    fun noter(context: Context, id: PriseId) = agir(context, id, Prise::enAttente) { base, prises, maintenant ->
        val r = prises.noter(id, emptySet(), base.lireStock(), maintenant, IdentifiantsAleatoires)
        base.executerPrises(r.effets)
        confirmer(context, id, EtapeEscalade.TERMINEE, messageConfirmation(r.prises.prise(id)!!, base.lire()))
    }

    private fun reporter(context: Context, id: PriseId) = agir(context, id, Prise::seReporte) { base, prises, maintenant ->
        val r = prises.reporter(id, maintenant)
        base.executerPrises(r.effets)
        confirmer(context, id, EtapeEscalade.REPORTEE, texteReport(r.prises.prise(id)!!))
    }

    /** « Reporter » sur l'alarme ou sa notification : toutes les prises qu'elle regroupe, chacune avec sa confirmation. */
    fun reporterAlarme(context: Context): Unit = synchronized(verrou) {
        val maintenant = heureDuTelephone()
        val base = BaseUtilisateur.de(context)
        val r = base.genererPrises(maintenant).reporterAlarme(maintenant)
        base.executerPrises(r.effets)
        r.effets.filterIsInstance<Effet.PriseModifiee>().forEach { confirmer(context, it.prise.id, EtapeEscalade.REPORTEE, texteReport(it.prise)) }
        // plus rien à reporter : la notification, restée d'avant, s'en va
        if (r.effets.isEmpty()) reposer(context)
        _changements.tryEmit(Unit)
        Unit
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
     * L'heure prévue et l'alarme passent par setAlarmClock, que rien ne retarde ; les autres par setExactAndAllowWhileIdle.
     */
    private fun poserAlarmes(context: Context, prises: Prises, maintenant: LocalDateTime) {
        val alarmes = context.getSystemService(AlarmManager::class.java)
        val jours = (-1..1).map { maintenant.date.plus(DatePeriod(days = it)) } + prises.liste.map { it.date }
        for (jour in jours.toSet()) for (moment in Moment.entries) {
            val prise = prises.du(jour).firstOrNull { it.moment == moment }
            val escalade = prise?.escalade(maintenant)
            // une alarme du passage en manquée peut être en train d'arriver : on la laisse, avec l'heure qu'elle porte
            if (escalade?.etape == EtapeEscalade.MANQUEE) continue
            val quand = escalade?.prochaine
            val intention = PendingIntent.getBroadcast(
                context, 0,
                Intent(ACTION_ECHEANCE, Uri.parse("mediplanner:echeance/$jour/${moment.name}"), context, RecepteurRappelPrise::class.java)
                    .putExtra(EXTRA_ECHEANCE, quand?.let(::millis) ?: 0),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            when {
                quand == null -> alarmes.cancel(intention)
                prise.escalade(quand).etape in PRIORITAIRES -> alarmes.setAlarmClock(AlarmManager.AlarmClockInfo(millis(quand), ouvrir(context, prise.id)), intention)
                else -> alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(quand), intention)
            }
        }
    }

    /** Les étapes dont Android ne doit jamais décaler l'échéance. */
    private val PRIORITAIRES = setOf(EtapeEscalade.A_L_HEURE, EtapeEscalade.ALARME)

    private fun millis(quand: LocalDateTime) = quand.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    /** L'étape de chaque notification de prise affichée. */
    private fun affichees(context: Context): Map<PriseId, EtapeEscalade> =
        gestionnaire(context).activeNotifications.filter { it.tag?.startsWith(PREFIXE_TAG) == true }.mapNotNull { n ->
            val etape = n.notification.extras.getString(EXTRA_ETAPE)?.let { nom -> EtapeEscalade.entries.firstOrNull { it.name == nom } }
            etape?.let { PriseId(n.tag.removePrefix(PREFIXE_TAG)) to it }
        }.toMap()

    /** Les prises de l'alarme affichée ; vide si elle ne l'est pas. */
    private fun enAlarmeAffichees(context: Context): Set<PriseId> =
        alarmeAffichee(context)?.notification?.extras?.getStringArray(EXTRA_PRISES).orEmpty().map(::PriseId).toSet()

    private fun alarmeAffichee(context: Context) = gestionnaire(context).activeNotifications.firstOrNull { it.id in NOTIFICATIONS_ALARME }

    private fun retirer(context: Context, id: PriseId) = gestionnaire(context).cancel(PREFIXE_TAG + id.valeur, NOTIFICATION)

    private fun montrer(context: Context, rappel: RappelDePrise, l: Lecture) {
        val base = BaseUtilisateur.de(context)
        val stock = base.lireStock()
        val prise = rappel.prise
        val texte = texteRappelPrise(rappel, base.lire().liste.flatMap { it.lignes }) { produitDecompte(prise.id, it, stock, emptyList(), AspectsConnus()) }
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

    /**
     * La notification de l'alarme. Quand elle [sonne][AlarmeASuivre.Montrer.sonne], elle ouvre l'alarme en plein écran et
     * [SonnerieAlarme] l'affiche en jouant la sonnerie ; la balayer la fait taire. Un « Pris » par prise tant qu'il y a la
     * place : Android n'affiche que trois boutons.
     */
    private fun montrerAlarme(context: Context, alarme: AlarmeASuivre.Montrer) {
        val prises = alarme.prises
        val ouvrir = PendingIntent.getActivity(
            context, 0, Intent(context, AlarmeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = notificationAlarme(context, texteDeLAlarme(context, prises), ouvrir)
            .addExtras(Bundle().apply { putStringArray(EXTRA_PRISES, prises.map { it.id.valeur }.toTypedArray()) })
        if (prises.size <= 2) {
            prises.forEach { n.addAction(bouton(context, if (prises.size == 1) "Pris" else "${it.moment.libelle} pris", ACTION_PRIS, it.id)) }
        }
        val reporter = if (prises.size == 1) "Reporter $REPORT_MIN min" else "Reporter les ${prises.size}"
        n.addAction(Notification.Action.Builder(null, reporter, diffusion(context, ACTION_REPORTER_ALARME, URI_ALARME)).build())
        val gestionnaire = gestionnaire(context)
        // la vraie alarme prend la place de l'essai
        gestionnaire.cancel(NOTIFICATION_ESSAI)
        val affichee = alarmeAffichee(context)?.id
        val numero = if (alarme.sonne) NOTIFICATIONS_ALARME.first { it != affichee } else affichee ?: NOTIFICATIONS_ALARME.first()
        if (alarme.sonne) {
            if (affichee != null) gestionnaire.cancel(affichee)
            sonner(context, numero, n, ouvrir)
        } else {
            creerCanaux(context)
            muette(n, "alarme")
            if (gestionnaire.areNotificationsEnabled()) gestionnaire.notify(numero, n.build())
        }
    }

    private fun texteDeLAlarme(context: Context, prises: List<Prise>): TexteRappelPrise {
        val base = BaseUtilisateur.de(context)
        val stock = base.lireStock()
        return texteAlarme(prises, base.lire().liste.flatMap { it.lignes }) { prise, ligne -> produitDecompte(prise.id, ligne, stock, emptyList(), AspectsConnus()) }
    }

    /** La notification d'une alarme, d'une prise ou d'essai ; la toucher ouvre l'alarme par [ouvrir], la balayer la fait taire. */
    private fun notificationAlarme(context: Context, texte: TexteRappelPrise, ouvrir: PendingIntent): Notification.Builder =
        Notification.Builder(context, CANAL_ALARME)
            .setSmallIcon(R.drawable.ic_gelule)
            .setColor(couleur(EtapeEscalade.ALARME).toArgb())
            .setCategory(Notification.CATEGORY_ALARM)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentTitle(texte.titre)
            .setContentText(texte.lignes.joinToString(", "))
            .setStyle(Notification.BigTextStyle().bigText(texte.lignes.joinToString("\n")))
            .setContentIntent(ouvrir)
            .setDeleteIntent(diffusion(context, ACTION_TAIRE, URI_ALARME))

    /** Affiche l'alarme [n] sous ce [numero], en plein écran par [ouvrir], avec la sonnerie d'alarme. */
    private fun sonner(context: Context, numero: Int, n: Notification.Builder, ouvrir: PendingIntent) {
        creerCanaux(context)
        val notification = n.setFullScreenIntent(ouvrir, true).build()
        try {
            SonnerieAlarme.sonner(context, numero, notification)
        } catch (e: IllegalStateException) {
            // Android refuse le service : l'alarme s'affiche quand même en plein écran, sans sonnerie
            Log.e("RappelsPrises", "Sonnerie d'alarme refusée", e)
            val gestionnaire = gestionnaire(context)
            if (gestionnaire.areNotificationsEnabled()) gestionnaire.notify(numero, notification)
        }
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
        return if (sonore) n else muette(n, PREFIXE_TAG + id.valeur)
    }

    /** Sur un canal qui alerte, seul un [groupe] dont le résumé porte l'alerte rend une notification muette. */
    private fun muette(n: Notification.Builder, groupe: String): Notification.Builder =
        n.setGroup(groupe).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)

    /** Le fond de l'icône, avec le même rôle par couleur que dans l'appli (DESIGN.md) ; le titre dit toujours l'état en mots. */
    private fun couleur(etape: EtapeEscalade): Color = when (etape) {
        EtapeEscalade.AVANT, EtapeEscalade.A_L_HEURE, EtapeEscalade.RELANCE, EtapeEscalade.ALARME -> Couleurs.Corail
        EtapeEscalade.REPORTEE -> Couleurs.Pervenche
        EtapeEscalade.MANQUEE -> Couleurs.Encre
        EtapeEscalade.TERMINEE -> Couleurs.Menthe
    }

    /** Sans permission de notifier, rien ne s'affiche ; l'escalade continue quand même. */
    private fun afficher(context: Context, id: PriseId, n: Notification.Builder) {
        creerCanaux(context)
        val gestionnaire = gestionnaire(context)
        if (gestionnaire.areNotificationsEnabled()) gestionnaire.notify(PREFIXE_TAG + id.valeur, NOTIFICATION, n.build())
    }

    /**
     * Les rappels de prise ont le droit de s'afficher : ni l'appli ni les canaux qui portent l'escalade ne sont coupés. Un canal
     * pas encore créé ne l'est pas.
     */
    internal fun notificationsAutorisees(context: Context): Boolean {
        val gestionnaire = gestionnaire(context)
        return gestionnaire.areNotificationsEnabled() &&
            listOf(CANAL_PRISES, CANAL_ALARME).none { gestionnaire.getNotificationChannel(it)?.importance == NotificationManager.IMPORTANCE_NONE }
    }

    private fun creerCanaux(context: Context) {
        val gestionnaire = gestionnaire(context)
        gestionnaire.createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_PRISES, "Rappels de prise", NotificationManager.IMPORTANCE_HIGH).apply { setSound(son(context), SON_DE_NOTIFICATION) },
                // muet : la sonnerie d'alarme vient de SonnerieAlarme
                NotificationChannel(CANAL_ALARME, "Alarme de prise", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) },
                NotificationChannel(CANAL_MANQUEES, "Prises manquées", NotificationManager.IMPORTANCE_LOW),
            ),
        )
        gestionnaire.deleteNotificationChannel(ANCIEN_CANAL_PRISES)
    }

    /** Le son de l'appli, désigné par son nom : le numéro d'une ressource change d'une version à l'autre. */
    private fun son(context: Context): Uri =
        Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/raw/${context.resources.getResourceEntryName(R.raw.rappel_prise)}")

    /** Volume des notifications, muet en silencieux. */
    private val SON_DE_NOTIFICATION = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun bouton(context: Context, texte: String, action: String, id: PriseId): Notification.Action =
        Notification.Action.Builder(null, texte, diffusion(context, action, uri(id))).build()

    private fun diffusion(context: Context, action: String, cible: Uri): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(action, cible, context, RecepteurRappelPrise::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    /** Ouvre l'accueil sur la prise, ou sa feuille « Modifier » si elle est réglée ou manquée. */
    private fun ouvrir(context: Context, id: PriseId): PendingIntent =
        PendingIntent.getActivity(context, 0, intentionAccueil(context, id), PendingIntent.FLAG_IMMUTABLE)

    fun intentionAccueil(context: Context, id: PriseId): Intent = Intent(context, MainActivity::class.java)
        .setData(uri(id))
        .putExtra(EXTRA_PRISE, id.valeur)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    private val URI_ALARME: Uri = Uri.parse("mediplanner:alarme")
    private val URI_ESSAI: Uri = Uri.parse("mediplanner:essai")

    /** Une adresse par prise : Android distingue les intentions par elle, pas par leurs extras. */
    private fun uri(id: PriseId): Uri = Uri.parse("mediplanner:prise/${id.valeur}")

    private fun gestionnaire(context: Context) = context.getSystemService(NotificationManager::class.java)
}
