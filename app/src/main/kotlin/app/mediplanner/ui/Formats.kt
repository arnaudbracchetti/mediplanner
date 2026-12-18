package app.mediplanner.ui

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private val JOURS = listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim.")
private val MOIS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

/** "Sam. 12 déc." */
internal fun dateCourte(d: LocalDate) = "${JOURS[d.dayOfWeek.ordinal]} ${jour(d)} ${MOIS[d.month.ordinal]}"

/** "12 déc. 2026" */
internal fun dateAvecAnnee(d: LocalDate) = "${jour(d)} ${MOIS[d.month.ordinal]} ${d.year}"

private val MOIS_LONGS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)

/** "14 décembre 2026" */
internal fun dateLongue(d: LocalDate) = "${jour(d)} ${MOIS_LONGS[d.month.ordinal]} ${d.year}"

/** "1er" pour le premier du mois, le nombre seul sinon. */
private fun jour(d: LocalDate) = if (d.day == 1) "1er" else "${d.day}"

/** "8h04" */
internal fun heure(t: LocalTime) = "${t.hour}h" + t.minute.toString().padStart(2, '0')
