package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Créneau global de la journée, auquel l'utilisateur associe une heure murale (ADR 0010). */
enum class Moment(val libelle: String) {
    MATIN("Matin"),
    MIDI("Midi"),
    SOIR("Soir"),
    COUCHER("Coucher");

    /** « du matin », « du coucher » : après « Prise » ou « Médicaments ». */
    val duMoment: String get() = "du " + libelle.lowercase()

    /** Le moment d'avant dans la journée, null pour le matin. */
    val precedent: Moment? get() = entries.getOrNull(ordinal - 1)

    /** Le moment d'après dans la journée, null pour le coucher. */
    val suivant: Moment? get() = entries.getOrNull(ordinal + 1)
}

/**
 * Un jeu d'heures, une par moment, à la minute : matin < midi < soir < coucher, dans la même journée (le coucher au plus
 * à 23h59). [PAR_DEFAUT] tant que rien n'est réglé.
 */
class HeuresDesMoments private constructor(private val heures: Map<Moment, LocalTime>) {
    fun heure(moment: Moment): LocalTime = heures.getValue(moment)

    /** Le jeu avec la nouvelle [heure] du [moment], null si elle sort de sa [plage]. */
    fun avec(moment: Moment, heure: LocalTime): HeuresDesMoments? = de(heures + (moment to heure))

    /** Les heures permises pour le [moment] : après le moment d'avant, avant celui d'après, entre 0h00 et 23h59. */
    fun plage(moment: Moment): ClosedRange<LocalTime> {
        val avant = moment.precedent?.let { minutes(heure(it)) + 1 } ?: 0
        val apres = moment.suivant?.let { minutes(heure(it)) - 1 } ?: DERNIERE_MINUTE
        return enHeure(avant)..enHeure(apres)
    }

    override fun equals(other: Any?) = other is HeuresDesMoments && other.heures == heures
    override fun hashCode() = heures.hashCode()
    override fun toString() = "HeuresDesMoments($heures)"

    companion object {
        private const val DERNIERE_MINUTE = 23 * 60 + 59

        /** Le jeu de ces [heures], ramenées à la minute ; null s'il manque un moment ou si l'ordre est cassé. */
        fun de(heures: Map<Moment, LocalTime>): HeuresDesMoments? {
            val ordre = Moment.entries.map { heures[it]?.let(::minutes) ?: return null }
            if (ordre.zipWithNext().any { (a, b) -> a >= b }) return null
            return HeuresDesMoments(Moment.entries.associateWith { enHeure(minutes(heures.getValue(it))) })
        }

        val PAR_DEFAUT = de(
            mapOf(
                Moment.MATIN to LocalTime(8, 0),
                Moment.MIDI to LocalTime(12, 30),
                Moment.SOIR to LocalTime(19, 30),
                Moment.COUCHER to LocalTime(22, 30),
            ),
        )!!

        private fun minutes(t: LocalTime) = t.hour * 60 + t.minute
        private fun enHeure(minutes: Int) = LocalTime(minutes / 60, minutes % 60)
    }
}

/** Les heures alternatives : un second jeu de [heures], qui remplace les habituelles les [jours] cochés. */
data class HeuresAlternatives(val heures: HeuresDesMoments, val jours: Set<DayOfWeek>)

/**
 * Les heures réglées dans Réglages : les [habituelles], et les [alternatives] facultatives (null tant que l'interrupteur
 * « Autres heures certains jours » est coupé). Heures murales, sans fuseau (ADR 0010).
 */
data class HeuresReglees(
    val habituelles: HeuresDesMoments = HeuresDesMoments.PAR_DEFAUT,
    val alternatives: HeuresAlternatives? = null,
) {
    /** L'heure du [moment] le jour [date] : l'alternative si ce jour est coché, l'habituelle sinon. */
    fun heure(moment: Moment, date: LocalDate): LocalTime = heures(date).heure(moment)

    /** Le jeu d'heures qui vaut le jour [date]. */
    fun heures(date: LocalDate): HeuresDesMoments =
        alternatives?.takeIf { date.dayOfWeek in it.jours }?.heures ?: habituelles

    /** Change une heure habituelle. */
    fun avecHabituelle(moment: Moment, heure: LocalTime): HeuresReglees? =
        habituelles.avec(moment, heure)?.let { copy(habituelles = it) }

    /** Change une heure alternative ; rien sans heures alternatives. */
    fun avecAlternative(moment: Moment, heure: LocalTime): HeuresReglees? {
        val alt = alternatives ?: return this
        return alt.heures.avec(moment, heure)?.let { copy(alternatives = alt.copy(heures = it)) }
    }

    /**
     * Active ou coupe les heures alternatives. À l'activation, samedi et dimanche sont cochés et les heures reprennent les
     * habituelles ; les couper les oublie.
     */
    fun avecAlternatives(actives: Boolean): HeuresReglees = when {
        !actives -> copy(alternatives = null)
        alternatives != null -> this
        else -> copy(alternatives = HeuresAlternatives(habituelles, JOURS_PAR_DEFAUT))
    }

    /** Coche ou décoche le [jour] des heures alternatives ; rien sans heures alternatives. */
    fun avecJour(jour: DayOfWeek, coche: Boolean): HeuresReglees {
        val alt = alternatives ?: return this
        return copy(alternatives = alt.copy(jours = if (coche) alt.jours + jour else alt.jours - jour))
    }

    companion object {
        val JOURS_PAR_DEFAUT = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    }
}
