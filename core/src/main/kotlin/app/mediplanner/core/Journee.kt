package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * Les prises d'une journée, dans l'ordre des moments. Valeur immuable :
 * chaque opération renvoie une nouvelle journée. L'horloge est toujours passée en paramètre.
 */
data class Journee(val date: LocalDate, val prises: List<Prise>) {

    /**
     * La prise à montrer maintenant :
     * 1. la plus ancienne prise dont l'heure est passée et qui reste à faire ;
     * 2. sinon la dernière prise dont l'heure est passée (déjà notée ou manquée), jusqu'à l'heure de la suivante ;
     * 3. sinon la première prise de la journée.
     */
    fun priseCourante(maintenant: LocalDateTime): Prise? {
        val passees = prises.filter { estPassee(it, maintenant) }
        return passees.firstOrNull { it.resteAFaire }
            ?: passees.lastOrNull()
            ?: prises.firstOrNull()
    }

    /** Minutes écoulées depuis l'heure prévue, 0 si elle n'est pas encore arrivée. */
    fun retardMinutes(prise: Prise, maintenant: LocalDateTime): Int {
        val ecart = minutesDepuisEpoque(maintenant) - minutesDepuisEpoque(LocalDateTime(date, prise.heurePrevue))
        return ecart.coerceAtLeast(0).toInt()
    }

    fun restantesAFaire(): Int = prises.count { it.resteAFaire }

    fun etatFrise(prise: Prise, maintenant: LocalDateTime): EtatFrise = when {
        prise.validation?.enPartie == true -> EtatFrise.PRIS_EN_PARTIE
        prise.estNotee -> EtatFrise.PRIS
        prise.manquee -> EtatFrise.MANQUEE
        estPassee(prise, maintenant) -> EtatFrise.MAINTENANT
        else -> EtatFrise.A_VENIR
    }

    fun valider(moment: Moment, lignesNonPrises: Set<String>, heure: LocalDateTime) =
        modifier(moment) { it.copy(validation = Validation(heure, lignesNonPrises)) }

    fun annuler(moment: Moment) = modifier(moment) { it.copy(validation = null) }

    fun marquerManquee(moment: Moment) = modifier(moment) { it.copy(manquee = true) }

    fun prise(moment: Moment): Prise? = prises.firstOrNull { it.moment == moment }

    private fun estPassee(prise: Prise, maintenant: LocalDateTime) =
        LocalDateTime(date, prise.heurePrevue) <= maintenant

    private fun modifier(moment: Moment, f: (Prise) -> Prise) =
        copy(prises = prises.map { if (it.moment == moment) f(it) else it })

    private fun minutesDepuisEpoque(t: LocalDateTime): Long =
        t.date.toEpochDays().toLong() * 24 * 60 + t.hour * 60 + t.minute
}

/** État d'un moment dans la frise de la journée (DESIGN.md, Frise de la journée). */
enum class EtatFrise { PRIS, PRIS_EN_PARTIE, MAINTENANT, MANQUEE, A_VENIR }
