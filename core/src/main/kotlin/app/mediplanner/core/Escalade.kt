package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/** Où en est le rappel d'une prise. */
enum class EtapeEscalade {
    /** L'heure prévue n'est pas arrivée. */
    AVANT,

    /** De l'heure prévue à la relance. */
    A_L_HEURE,

    /** De la relance à l'alarme. */
    RELANCE,

    /** L'alarme plein écran, qui revient jusqu'au passage en manquée. Elle regroupe toutes les prises de cette étape ([alarmeASuivre]). */
    ALARME,

    /** Rappels coupés jusqu'à la fin du report. */
    REPORTEE,

    /** Manquée : fin des rappels, une notification silencieuse le dit. */
    MANQUEE,

    /** Réglée, ou créée après coup : jamais de rappel. */
    TERMINEE,
}

/** L'[etape] atteinte et la [prochaine] échéance, où poser l'alarme ; null s'il n'y en a plus. */
data class Escalade(val etape: EtapeEscalade, val prochaine: LocalDateTime?)

/** Le rappel d'une [prise] à montrer tout de suite, à cette [etape], avec le son des notifications ou en silence. */
data class RappelDePrise(val prise: Prise, val etape: EtapeEscalade, val sonore: Boolean)

/** Délai de la relance après l'heure prévue : la prise passe en retard au même moment. */
private const val RELANCE_MIN = Prise.RETARD_MIN

/** Délai de la première alarme après l'heure prévue. */
internal const val ALARME_MIN = 30

/** L'alarme revient au bout de ce délai. */
private const val RETOUR_ALARME_MIN = 15

/** Durée d'un report. */
const val REPORT_MIN = 15

/**
 * L'escalade de la prise [maintenant] (ADR 0006), d'après son heure prévue, son statut et « reportée jusqu'à ». Elle répond
 * toujours l'étape que l'horloge a atteinte : une échéance passée n'est jamais rejouée. Un report coupe les rappels
 * jusqu'à sa fin, sans repousser le passage en manquée.
 */
fun Prise.escalade(maintenant: LocalDateTime): Escalade {
    val relance = prevue.plusMinutes(RELANCE_MIN)
    val alarme = prevue.plusMinutes(ALARME_MIN)
    val manquee = prevue.plusMinutes(Prise.MANQUEE_MIN)
    // un report plus lointain que sa durée date d'avant un recul de l'horloge du téléphone : il ne tient plus
    val report = reporteeJusqua?.takeIf { it > maintenant && it <= maintenant.plusMinutes(REPORT_MIN) }
    return when {
        estReglee || creeeApresCoupLe != null -> Escalade(EtapeEscalade.TERMINEE, null)
        maintenant < prevue -> Escalade(EtapeEscalade.AVANT, prevue)
        maintenant >= manquee -> Escalade(EtapeEscalade.MANQUEE, null)
        report != null -> Escalade(EtapeEscalade.REPORTEE, minOf(report, manquee))
        maintenant < relance -> Escalade(EtapeEscalade.A_L_HEURE, relance)
        maintenant < alarme -> Escalade(EtapeEscalade.RELANCE, alarme)
        else -> Escalade(EtapeEscalade.ALARME, minOf(retourDeLAlarme(alarme, maintenant), manquee))
    }
}

/**
 * Le prochain retour de l'alarme, compté depuis la première [alarme] ou depuis la fin du dernier report : sans ça, une
 * alarme reportée jusqu'à une minute avant un retour sonnerait deux fois de suite.
 */
private fun Prise.retourDeLAlarme(alarme: LocalDateTime, maintenant: LocalDateTime): LocalDateTime {
    val depuis = reporteeJusqua?.takeIf { it in alarme..maintenant } ?: alarme
    val retours = (minutes(maintenant) - minutes(depuis)).toInt() / RETOUR_ALARME_MIN + 1
    return depuis.plusMinutes(retours * RETOUR_ALARME_MIN)
}

/** La fin d'un report demandé [maintenant], au plus tard au passage en manquée. */
internal fun Prise.finDeReport(maintenant: LocalDateTime): LocalDateTime =
    minOf(maintenant.plusMinutes(REPORT_MIN), prevue.plusMinutes(Prise.MANQUEE_MIN))

/** La notification de l'étape atteinte ; null avant l'heure, à l'étape alarme ([alarmeASuivre] s'en charge), pendant un report, réglée, ou manquée depuis trop longtemps ([finDeManquee]). */
private fun Prise.rappel(heures: HeuresReglees, maintenant: LocalDateTime): RappelDePrise? = when (val etape = escalade(maintenant).etape) {
    EtapeEscalade.A_L_HEURE, EtapeEscalade.RELANCE -> RappelDePrise(this, etape, sonore = true)
    EtapeEscalade.MANQUEE -> RappelDePrise(this, etape, sonore = false).takeIf { maintenant < finDeManquee(heures) }
    EtapeEscalade.AVANT, EtapeEscalade.ALARME, EtapeEscalade.REPORTEE, EtapeEscalade.TERMINEE -> null
}

/**
 * Quand la notification « manquée » s'en va d'elle-même : au retour du même moment le lendemain, selon les [heures] réglées
 * pour ce jour-là, et au plus tard quand la prise est figée.
 */
fun Prise.finDeManquee(heures: HeuresReglees): LocalDateTime {
    val lendemain = date.plus(DatePeriod(days = 1))
    return minOf(LocalDateTime(lendemain, heures.heure(moment, lendemain)), modifiableJusqua)
}

/** Pourquoi on demande quels rappels montrer. */
enum class OccasionDeRappel {
    /** Une échéance est arrivée. */
    ECHEANCE,

    /** Le téléphone a pu perdre des rappels ou en sauter : démarrage, mise à jour de l'appli, changement de fuseau. */
    REPRISE,

    /** L'utilisateur vient de toucher à la prise, « Annuler la prise » par exemple : le rappel revient sans son. */
    COMMANDE,
}

/**
 * Les rappels à montrer [maintenant] pour ces prises, de la plus ancienne à la plus récente : chacune à l'étape atteinte,
 * jamais une étape passée. Rien pour celles déjà affichées à cette étape ([montrees]), ni pour une prise réglée, reportée ou
 * pas encore à l'heure. Un seul rappel sonne, même avec plusieurs prises en cours, et aucun après une commande.
 */
fun List<Prise>.rappelsAMontrer(
    occasion: OccasionDeRappel,
    montrees: Map<PriseId, EtapeEscalade>,
    heures: HeuresReglees,
    maintenant: LocalDateTime,
): List<RappelDePrise> {
    val rappels = sortedBy { it.prevue }.mapNotNull { it.rappel(heures, maintenant) }.filter { montrees[it.prise.id] != it.etape }
    val quiSonne = if (occasion == OccasionDeRappel.COMMANDE) null else rappels.firstOrNull { it.sonore }
    return rappels.map { it.copy(sonore = it === quiSonne) }
}

/** Les prises qui en sont à l'étape alarme : elles partagent une seule alarme, de la plus ancienne à la plus récente. */
fun List<Prise>.enAlarme(maintenant: LocalDateTime): List<Prise> =
    filter { it.escalade(maintenant).etape == EtapeEscalade.ALARME }.sortedBy { it.prevue }

/** Ce que devient l'alarme affichée. */
sealed interface AlarmeASuivre {
    /** Rien à faire : elle reste telle quelle, affichée ou non. */
    data object Inchangee : AlarmeASuivre

    /** Plus aucune prise n'en est à l'étape alarme : elle se tait et s'en va. */
    data object Retirer : AlarmeASuivre

    /** Elle montre ces [prises] ; [sonne] : en plein écran avec la sonnerie d'alarme, sinon en silence. */
    data class Montrer(val prises: List<Prise>, val sonne: Boolean) : AlarmeASuivre
}

/**
 * Ce que devient l'alarme [maintenant], pour toutes ces prises. [touchees] : celles dont l'échéance arrive, que la commande
 * change ou qui reprennent ; [montrees] : celles que l'alarme affiche déjà, vide si elle n'est pas affichée.
 *
 * L'échéance d'une prise à l'étape alarme la fait sonner, comme une reprise qui trouve une prise pas encore affichée. Une
 * commande ne fait jamais sonner : l'alarme suit seulement les prises qui y entrent ou la quittent.
 */
fun List<Prise>.alarmeASuivre(
    occasion: OccasionDeRappel,
    touchees: Set<PriseId>,
    montrees: Set<PriseId>,
    maintenant: LocalDateTime,
): AlarmeASuivre {
    val groupe = enAlarme(maintenant)
    val ids = groupe.map { it.id }.toSet()
    val sonne = when (occasion) {
        OccasionDeRappel.ECHEANCE -> touchees.any { it in ids }
        OccasionDeRappel.REPRISE -> touchees.any { it in ids && it !in montrees }
        OccasionDeRappel.COMMANDE -> false
    }
    val change = ids != montrees && (montrees.isNotEmpty() || touchees.any { it in ids })
    return when {
        groupe.isEmpty() -> AlarmeASuivre.Retirer
        sonne || change -> AlarmeASuivre.Montrer(groupe, sonne)
        else -> AlarmeASuivre.Inchangee
    }
}

/**
 * La notification affichée pour une [prise] à l'étape [montree] ([EtapeEscalade.TERMINEE] pour « Midi pris à 13h00 ») a encore
 * lieu d'être. Une prise null a disparu, ou date de plus d'un jour. [changee] : une commande vient de la changer, sa
 * confirmation ne dit plus vrai.
 */
fun notificationReste(
    prise: Prise?,
    montree: EtapeEscalade,
    heures: HeuresReglees,
    maintenant: LocalDateTime,
    changee: Boolean = false,
): Boolean = when (prise?.escalade(maintenant)?.etape) {
    // à l'étape alarme, la notification de l'alarme les remplace toutes
    null, EtapeEscalade.AVANT, EtapeEscalade.ALARME -> false
    EtapeEscalade.TERMINEE -> montree == EtapeEscalade.TERMINEE && !changee
    EtapeEscalade.MANQUEE -> maintenant < prise.finDeManquee(heures)
    EtapeEscalade.A_L_HEURE, EtapeEscalade.RELANCE, EtapeEscalade.REPORTEE -> true
}

/** Cette heure plus [n] minutes, sans les secondes. */
internal fun LocalDateTime.plusMinutes(n: Int): LocalDateTime = aLaMinute(minutes(this) + n)
