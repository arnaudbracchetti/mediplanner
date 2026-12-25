package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * La feuille « Modifier » d'une [prise] réglée ou manquée, avant « Enregistrer » ([Prises.modifier]) : l'[heure] réelle et
 * les prescriptions [nonPrises]. L'heure se règle par pas de [PAS_MIN] minutes, de [Prise.heureReelleMin] à maintenant.
 */
data class BrouillonPrise(val prise: Prise, val heure: LocalDateTime, val nonPrises: Set<LigneId>) {

    fun basculer(ligne: LigneId): BrouillonPrise = copy(nonPrises = if (ligne in nonPrises) nonPrises - ligne else nonPrises + ligne)

    val peutPlusTot: Boolean get() = heure > prise.heureReelleMin

    fun plusTot(): BrouillonPrise = copy(heure = maxOf(prise.heureReelleMin, aLaMinute(minutes(heure) - PAS_MIN)))

    /** Faux dès que l'heure est celle de [maintenant], à la minute près. */
    fun peutPlusTard(maintenant: LocalDateTime): Boolean = minutes(heure) < minutes(maintenant)

    /** Le dernier pas s'arrête à [maintenant] : on peut toujours régler l'heure actuelle. */
    fun plusTard(maintenant: LocalDateTime): BrouillonPrise =
        if (!peutPlusTard(maintenant)) this else copy(heure = aLaMinute(minOf(minutes(heure) + PAS_MIN, minutes(maintenant))))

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
