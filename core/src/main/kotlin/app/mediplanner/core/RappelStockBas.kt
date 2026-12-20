package app.mediplanner.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/**
 * Ce que le rappel de stock bas retient d'une évaluation à l'autre : les [lignesSignalees], en stock bas à la dernière
 * évaluation, l'heure de la [derniereNotification] et celle du [dernierPassage] d'une ligne en stock bas.
 */
data class MemoireRappelStockBas(
    val lignesSignalees: Set<LigneId> = emptySet(),
    val derniereNotification: LocalDateTime? = null,
    val dernierPassage: LocalDateTime? = null,
) {
    /** La mémoire après une notification montrée [quand]. */
    fun apresNotification(quand: LocalDateTime) = copy(derniereNotification = quand)
}

/** Une notification de stock bas, à montrer [quand], qui liste les [prescriptions] en stock bas avec leur couverture. */
data class NotificationStockBas(val quand: LocalDateTime, val prescriptions: List<SituationStock>)

/** La [memoire] à garder après l'évaluation, et la [prochaine] notification, null s'il n'y en a pas à prévoir. */
data class RappelStockBas(val memoire: MemoireRappelStockBas, val prochaine: NotificationStockBas?)

/** Ce que fait l'alarme du rappel : la notification [aMontrer] tout de suite (null si rien n'est dû), puis le [rappel] suivant. */
data class AlarmeStockBas(val aMontrer: NotificationStockBas?, val rappel: RappelStockBas)

/**
 * Le rappel de stock bas (ADR 0006), évalué [maintenant] d'après les [situations] du traitement et la [memoire] : quand
 * poser l'alarme. Le [matin] qui suit un passage en stock bas, puis tous les deux jours tant qu'une ligne y reste ; un nouveau
 * passage relance le compteur, et jamais deux notifications le même jour. Rien sans ligne en stock bas, ni quand les rappels
 * sont coupés dans les réglages ([actifs] faux) : la mémoire se tient quand même à jour.
 * Une notification du jour qui n'a pas pu partir à l'heure (alarme perdue, téléphone éteint) part tout de suite ; plus
 * ancienne, elle attend le matin suivant plutôt que de partir le soir.
 */
fun rappelStockBas(
    situations: List<SituationStock>,
    memoire: MemoireRappelStockBas,
    matin: LocalTime,
    maintenant: LocalDateTime,
    actifs: Boolean = true,
): RappelStockBas {
    val (retenue, prevue) = prevue(situations, memoire, matin, maintenant, actifs)
    val quand = when {
        prevue == null -> return RappelStockBas(retenue, null)
        prevue.quand >= maintenant -> prevue.quand
        prevue.quand.date == maintenant.date -> maintenant
        else -> matinSuivant(maintenant, matin)
    }
    return RappelStockBas(retenue, prevue.copy(quand = quand))
}

/**
 * L'alarme du rappel sonne [maintenant] : la notification prévue à cette heure ou avant est à montrer, et la mémoire en tient
 * compte pour prévoir la suivante. Mêmes règles que [rappelStockBas].
 */
fun alarmeStockBas(
    situations: List<SituationStock>,
    memoire: MemoireRappelStockBas,
    matin: LocalTime,
    maintenant: LocalDateTime,
    actifs: Boolean = true,
): AlarmeStockBas {
    val (retenue, prevue) = prevue(situations, memoire, matin, maintenant, actifs)
    if (prevue == null || prevue.quand > maintenant) return AlarmeStockBas(null, rappelStockBas(situations, retenue, matin, maintenant, actifs))
    val montree = prevue.copy(quand = maintenant)
    return AlarmeStockBas(montree, rappelStockBas(situations, retenue.apresNotification(maintenant), matin, maintenant, actifs))
}

/** La mémoire tenue à jour, et la notification prévue par les règles, même si son heure est passée. */
private fun prevue(
    situations: List<SituationStock>,
    memoire: MemoireRappelStockBas,
    matin: LocalTime,
    maintenant: LocalDateTime,
    actifs: Boolean,
): Pair<MemoireRappelStockBas, NotificationStockBas?> {
    val basses = situations.filter { it.enStockBas }
    val lignes = basses.map { it.ligne.id }.toSet()
    // une ligne en stock bas qui ne l'était pas à la dernière évaluation y passe maintenant
    val passage = if ((lignes - memoire.lignesSignalees).isNotEmpty()) maintenant else memoire.dernierPassage
    val retenue = memoire.copy(lignesSignalees = lignes, dernierPassage = passage)
    if (basses.isEmpty() || !actifs) return retenue to null
    val derniere = retenue.derniereNotification
    val selonLesRegles = if (derniere == null || passage != null && passage > derniere) {
        matinSuivant(passage ?: maintenant, matin)
    } else {
        LocalDateTime(derniere.date.plus(2, DateTimeUnit.DAY), matin)
    }
    // jamais deux notifications le même jour
    val quand = if (derniere == null) selonLesRegles else maxOf(selonLesRegles, LocalDateTime(derniere.date.plus(1, DateTimeUnit.DAY), matin))
    return retenue to NotificationStockBas(quand, basses)
}

/** La première heure du [matin] à partir de [instant]. */
private fun matinSuivant(instant: LocalDateTime, matin: LocalTime): LocalDateTime {
    val ceJour = LocalDateTime(instant.date, matin)
    return if (ceJour >= instant) ceJour else LocalDateTime(instant.date.plus(1, DateTimeUnit.DAY), matin)
}
