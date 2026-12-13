package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** La date de l'ordonnance compte comme premier jour, en jours comme en mois. */
class DureeTest {
    private val treizeDecembre = LocalDate(2026, 12, 13)

    @Test
    fun `7 jours depuis le 13 décembre vont jusqu'au 19 décembre`() {
        assertEquals(LocalDate(2026, 12, 19), Duree(7, UniteDuree.JOURS).dernierJour(treizeDecembre))
        assertEquals(treizeDecembre, Duree(1, UniteDuree.JOURS).dernierJour(treizeDecembre))
    }

    @Test
    fun `3 mois depuis le 13 décembre vont jusqu'au 12 mars`() {
        assertEquals(LocalDate(2027, 3, 12), Duree(3, UniteDuree.MOIS).dernierJour(treizeDecembre))
        assertEquals(LocalDate(2027, 12, 12), Duree(12, UniteDuree.MOIS).dernierJour(treizeDecembre))
    }

    @Test
    fun `une durée compte au moins une unité`() {
        assertFailsWith<IllegalArgumentException> { Duree(0, UniteDuree.MOIS) }
    }
}
