package app.mediplanner.ui

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private val JOURS = listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim.")
private val MOIS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

/** "Sam. 12 déc." */
internal fun dateCourte(d: LocalDate) = "${JOURS[d.dayOfWeek.ordinal]} ${d.day} ${MOIS[d.month.ordinal]}"

/** "12 déc. 2026" */
internal fun dateAvecAnnee(d: LocalDate) = "${d.day} ${MOIS[d.month.ordinal]} ${d.year}"

/** "8h04" */
internal fun heure(t: LocalTime) = "${t.hour}h" + t.minute.toString().padStart(2, '0')
