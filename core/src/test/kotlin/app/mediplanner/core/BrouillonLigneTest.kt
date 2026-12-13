package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrouillonLigneTest {
    @Test
    fun `une ligne libre prend le texte tapé comme libellé et part de 0 à chaque moment`() {
        val b = BrouillonLigne.libre("  Préparation magistrale  ")
        assertEquals("Préparation magistrale", b.libelle)
        assertNull(b.rattachement)
        assertEquals(UniteLigne.COMPRIME, b.unite)
        assertTrue(Moment.entries.all { b.dose(it).estZero })
    }

    @Test
    fun `plus et moins avancent par demi pour le comprimé, moins s'arrête à 0`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR).plus(Moment.SOIR).plus(Moment.SOIR)
        assertEquals(Quantite.parse("1,5"), b.dose(Moment.SOIR))
        val ramene = b.moins(Moment.SOIR).moins(Moment.SOIR).moins(Moment.SOIR).moins(Moment.SOIR)
        assertEquals(Quantite.ZERO, ramene.dose(Moment.SOIR))
        assertEquals(Quantite.ZERO, ramene.dose(Moment.MATIN))
    }

    @Test
    fun `Ajouter la ligne reste impossible tant qu'aucune dose n'est saisie`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg")
        assertFalse(b.peutAjouter)
        assertTrue(b.plus(Moment.MATIN).peutAjouter)
        assertFalse(b.plus(Moment.MATIN).moins(Moment.MATIN).peutAjouter)
    }

    @Test
    fun `le cas courant, 1 le matin, donne une ligne libre prise tous les jours`() {
        val ligne = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.MATIN).ligne(LigneId("l1"))
        assertEquals("Levothyrox 75", ligne.libelle)
        assertTrue(ligne.estLibre)
        assertEquals(Rythme.TousLesJours, ligne.rythme)
        assertEquals(Quantite.unites(1), ligne.posologie.dose(Moment.MATIN))
        assertEquals(listOf(Moment.MATIN), ligne.posologie.moments)
    }
}
