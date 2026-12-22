package app.mediplanner.ui.reglages

import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La section « Heures des moments » des réglages, mise en mots depuis les heures réglées. */
class HeuresDesMomentsEtatTest {
    @Test
    fun `sans réglage, quatre moments à leur heure par défaut, et pas d'autres heures`() {
        val section = sectionHeures(HeuresReglees())

        assertEquals(listOf("Matin", "Midi", "Soir", "Coucher"), section.habituelles.map { it.libelle })
        assertEquals(listOf("8h00", "12h30", "19h30", "22h30"), section.habituelles.map { it.heure })
        assertFalse(section.alternativesActives)
        assertEquals(emptyList(), section.alternatives)
        assertEquals(emptyList(), section.jours)
        assertNull(section.message)
    }

    @Test
    fun `autres heures activées, samedi et dimanche cochés et les heures alternatives à remplir`() {
        val heures = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!

        val section = sectionHeures(heures)

        assertTrue(section.alternativesActives)
        assertEquals(listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim."), section.jours.map { it.court })
        assertEquals(listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), section.jours.filter { it.coche }.map { it.jour })
        assertEquals(listOf("10h00", "12h30", "19h30", "22h30"), section.alternatives.map { it.heure })
        assertEquals("8h00", section.habituelles.first().heure)
    }

    @Test
    fun `une heure refusée dit entre quelles heures régler ce moment`() {
        val heures = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!

        assertEquals(
            "Le midi se règle entre 8h01 et 19h29, pour rester entre le matin et le soir.",
            sectionHeures(heures, RefusHeure(Moment.MIDI, alternative = false)).message,
        )
        assertEquals(
            "Le coucher se règle entre 19h31 et 23h59, pour rester après le soir, le même jour.",
            sectionHeures(heures, RefusHeure(Moment.COUCHER, alternative = true)).message,
        )
        assertEquals(
            "Le matin se règle entre 0h00 et 12h29, pour rester avant le midi.",
            sectionHeures(heures, RefusHeure(Moment.MATIN, alternative = true)).message,
        )
    }
}
