package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * Ce que toute feuille « Modifier » a en commun : la prise [id] et son [heure] réelle, réglée par pas de
 * [BrouillonPrise.PAS_MIN] minutes, de [heureMin] à maintenant.
 */
sealed interface BrouillonDeModification {
    val id: PriseId
    val heure: LocalDateTime
    val heureMin: LocalDateTime

    fun estModifiable(maintenant: LocalDateTime): Boolean

    val peutPlusTot: Boolean get() = heure > heureMin

    /** Faux dès que l'heure est celle de [maintenant], à la minute près. */
    fun peutPlusTard(maintenant: LocalDateTime): Boolean = minutes(heure) < minutes(maintenant)

    fun plusTot(): BrouillonDeModification

    /** Le dernier pas s'arrête à [maintenant] : on peut toujours régler l'heure actuelle. */
    fun plusTard(maintenant: LocalDateTime): BrouillonDeModification
}

internal fun BrouillonDeModification.heurePlusTot(): LocalDateTime = maxOf(heureMin, aLaMinute(minutes(heure) - BrouillonPrise.PAS_MIN))

internal fun BrouillonDeModification.heurePlusTard(maintenant: LocalDateTime): LocalDateTime =
    if (!peutPlusTard(maintenant)) heure else aLaMinute(minOf(minutes(heure) + BrouillonPrise.PAS_MIN, minutes(maintenant)))

/**
 * La feuille « Modifier » d'une [prise] réglée ou manquée, avant « Enregistrer » ([Prises.modifier]) : l'[heure] réelle et
 * les prescriptions [nonPrises]. L'heure se règle par pas de [PAS_MIN] minutes, de [Prise.heureReelleMin] à maintenant.
 */
data class BrouillonPrise(val prise: Prise, override val heure: LocalDateTime, val nonPrises: Set<LigneId>) : BrouillonDeModification {
    override val id: PriseId get() = prise.id
    override val heureMin: LocalDateTime get() = prise.heureReelleMin

    override fun estModifiable(maintenant: LocalDateTime) = prise.estModifiable(maintenant)
    override fun plusTot() = copy(heure = heurePlusTot())
    override fun plusTard(maintenant: LocalDateTime) = copy(heure = heurePlusTard(maintenant))

    fun basculer(ligne: LigneId): BrouillonPrise = copy(nonPrises = if (ligne in nonPrises) nonPrises - ligne else nonPrises + ligne)

    companion object {
        const val PAS_MIN = 5

        /**
         * Une prise effectuée, en tout ou en partie, s'ouvre telle qu'elle est ; une prise manquée ou sautée, tout décoché et à
         * l'heure prévue (à [maintenant] si elle n'est pas encore arrivée) : on coche ce qu'on a pris.
         */
        fun de(prise: Prise, maintenant: LocalDateTime): BrouillonPrise {
            val reelle = prise.heureReelle
            return if (reelle != null && prise.statut(maintenant) != StatutPrise.SAUTEE) {
                BrouillonPrise(prise, reelle, prise.nonPrises)
            } else {
                BrouillonPrise(prise, minOf(prise.prevue, maintenant), prise.prescriptions.map { it.ligne }.toSet())
            }
        }
    }
}

/** L'heure locale à ce nombre de [minutes] depuis l'époque, l'inverse de [minutes]. */
internal fun aLaMinute(minutes: Long): LocalDateTime {
    val duJour = (minutes % (24 * 60)).toInt()
    return LocalDateTime(LocalDate.fromEpochDays((minutes / (24 * 60)).toInt()), LocalTime(duJour / 60, duJour % 60))
}
