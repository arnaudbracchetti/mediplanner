package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Le 19 décembre 2026 est un samedi, le 21 un lundi. */
private val SAMEDI = LocalDate(2026, 12, 19)
private val DIMANCHE = LocalDate(2026, 12, 20)
private val LUNDI = LocalDate(2026, 12, 21)

/** L'heure de chaque moment, selon le jour : heures habituelles, ou heures alternatives les jours cochés. */
class HeuresRegleesTest {
    @Test
    fun `sans réglage, chaque moment a son heure par défaut tous les jours`() {
        val heures = HeuresReglees()

        assertEquals(LocalTime(8, 0), heures.heure(Moment.MATIN, LUNDI))
        assertEquals(LocalTime(12, 30), heures.heure(Moment.MIDI, SAMEDI))
        assertEquals(LocalTime(19, 30), heures.heure(Moment.SOIR, LUNDI))
        assertEquals(LocalTime(22, 30), heures.heure(Moment.COUCHER, DIMANCHE))
    }

    @Test
    fun `les jours cochés prennent les heures alternatives, les autres jours les heures habituelles`() {
        val heures = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!

        assertEquals(LocalTime(10, 0), heures.heure(Moment.MATIN, SAMEDI))
        assertEquals(LocalTime(10, 0), heures.heure(Moment.MATIN, DIMANCHE))
        assertEquals(LocalTime(8, 0), heures.heure(Moment.MATIN, LUNDI))
        assertEquals(LocalTime(12, 30), heures.heure(Moment.MIDI, SAMEDI))
    }

    @Test
    fun `à l'activation, samedi et dimanche sont cochés et les heures alternatives reprennent les habituelles`() {
        val habituelles = HeuresReglees().avecHabituelle(Moment.SOIR, LocalTime(20, 15))!!

        val alternatives = habituelles.avecAlternatives(true).alternatives!!

        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), alternatives.jours)
        assertEquals(LocalTime(20, 15), alternatives.heures.heure(Moment.SOIR))
        assertEquals(LocalTime(8, 0), alternatives.heures.heure(Moment.MATIN))
    }

    @Test
    fun `décocher ou cocher un jour change les jours des heures alternatives, et les couper rend les heures habituelles tous les jours`() {
        val heures = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!
            .avecJour(DayOfWeek.SUNDAY, false)
            .avecJour(DayOfWeek.MONDAY, true)

        assertEquals(LocalTime(8, 0), heures.heure(Moment.MATIN, DIMANCHE))
        assertEquals(LocalTime(10, 0), heures.heure(Moment.MATIN, LUNDI))
        assertEquals(LocalTime(8, 0), heures.avecAlternatives(false).heure(Moment.MATIN, LUNDI))
    }

    @Test
    fun `une heure qui casse l'ordre matin, midi, soir, coucher est refusée, habituelle comme alternative`() {
        val heures = HeuresReglees().avecAlternatives(true)

        assertNull(heures.avecHabituelle(Moment.MIDI, LocalTime(7, 30)))
        assertNull(heures.avecHabituelle(Moment.MATIN, LocalTime(12, 30)))
        assertNull(heures.avecAlternative(Moment.SOIR, LocalTime(23, 0)))
        assertEquals(LocalTime(12, 31), heures.avecHabituelle(Moment.MATIN, LocalTime(12, 29))?.avecHabituelle(Moment.MIDI, LocalTime(12, 31))?.habituelles?.heure(Moment.MIDI))
    }

    @Test
    fun `le coucher va jusqu'à 23h59, jamais après minuit`() {
        val heures = HeuresReglees()

        assertEquals(LocalTime(23, 59), heures.avecHabituelle(Moment.COUCHER, LocalTime(23, 59))?.habituelles?.heure(Moment.COUCHER))
        assertNull(heures.avecHabituelle(Moment.COUCHER, LocalTime(0, 15)))
    }

    @Test
    fun `chaque moment a sa plage permise, entre le moment d'avant et celui d'après`() {
        val heures = HeuresDesMoments.PAR_DEFAUT

        assertEquals(LocalTime(0, 0)..LocalTime(12, 29), heures.plage(Moment.MATIN))
        assertEquals(LocalTime(8, 1)..LocalTime(19, 29), heures.plage(Moment.MIDI))
        assertEquals(LocalTime(19, 31)..LocalTime(23, 59), heures.plage(Moment.COUCHER))
    }
}
