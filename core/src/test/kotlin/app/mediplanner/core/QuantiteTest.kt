package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class QuantiteTest {
    @Test
    fun `trois tiers de comprimé additionnés font un comprimé à un millième près`() {
        val tiers = Quantite.parse("0,333")
        assertEquals(Quantite.parse("0,999"), tiers + tiers + tiers)
    }

    @Test
    fun `diviser par un ratio arrondit au millième inférieur, et jamais par zéro`() {
        assertEquals(Quantite.parse("2"), Quantite.parse("1").divisePar(Quantite.parse("0,5")))
        assertEquals(Quantite.parse("3,003"), Quantite.parse("1").divisePar(Quantite.parse("0,333")))
        assertFailsWith<IllegalArgumentException> { Quantite.parse("1").divisePar(Quantite.ZERO) }
    }

    @Test
    fun `un demi plus un demi fait exactement un, et un moins un fait zéro`() {
        val un = Quantite.DEMI + Quantite.DEMI
        assertEquals(Quantite.unites(1), un)
        assertTrue((un - Quantite.unites(1)).estZero)
    }
}

class QuantiteAffichageTest {
    @Test
    fun `les demis s'écrivent avec le caractère demi, le reste en décimal à la française`() {
        assertEquals("1", Quantite.unites(1).affichage())
        assertEquals("½", Quantite.DEMI.affichage())
        assertEquals("1½", Quantite.parse("1,5").affichage())
        assertEquals("2,333", Quantite.parse("2,333").affichage())
        assertEquals("0,125", Quantite.parse("0,125").affichage())
    }

    @Test
    fun `les quarts s'écrivent avec les caractères quart et trois quarts, partie entière collée`() {
        assertEquals("¼", Quantite.parse("0,25").affichage())
        assertEquals("¾", Quantite.parse("0,75").affichage())
        assertEquals("1¼", Quantite.parse("1,25").affichage())
        assertEquals("2¾", Quantite.parse("2,75").affichage())
    }
}

class QuantiteLectureTest {
    @Test
    fun `une saisie illisible est refusée plutôt que tronquée`() {
        for (texte in listOf("1.2.3", "", "abc", "0,1234", ",5")) {
            kotlin.test.assertFailsWith<IllegalArgumentException>(texte) { Quantite.parse(texte) }
        }
    }

    @Test
    fun `les quantités se comparent`() {
        assertTrue(Quantite.DEMI < Quantite.unites(1))
        assertTrue(Quantite.parse("0,001") > Quantite.ZERO)
    }
}
