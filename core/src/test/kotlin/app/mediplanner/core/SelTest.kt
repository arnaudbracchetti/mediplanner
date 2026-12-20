package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Le nom d'une substance séparé de son sel, tel que l'écrivent la composition ANSM (minuscules) et les libellés de
 * groupe (capitales) : la même fonction nettoie les deux, l'appelant décide s'il garde le sel.
 */
class SelTest {
    private fun separe(nom: String) = separerSel(nom).let { listOf(it.nom, it.sel) }

    @Test
    fun `un sel en tête ou entre parenthèses se sépare du nom`() {
        assertEquals(listOf("morphine", "sulfate"), separe("sulfate de morphine"))
        assertEquals(listOf("morphine", "sulfate"), separe("morphine (sulfate de)"))
        assertEquals(listOf("amlodipine", "bésilate"), separe("bésilate d'amlodipine"))
        assertEquals(listOf("AMLODIPINE", "BESILATE"), separe("AMLODIPINE (BESILATE D')"))
        assertEquals(listOf("QUINAPRIL", "CHLOHRYDRATE"), separe("QUINAPRIL (CHLOHRYDRATE DE)"))
        assertEquals(listOf("CISATRACURIUM", "BESILATE"), separe("BESILATE DE CISATRACURIUM"))
    }

    @Test
    fun `un sel écrit en adjectif se sépare aussi, l'hydratation et « base » disparaissent`() {
        assertEquals(listOf("lévothyroxine", "sodique"), separe("lévothyroxine sodique anhydre"))
        assertEquals(listOf("PERINDOPRIL", "TERT-BUTYLAMINE"), separe("PERINDOPRIL TERT-BUTYLAMINE"))
        assertEquals(listOf("ATORVASTATINE", "CALCIQUE"), separe("ATORVASTATINE CALCIQUE TRIHYDRATEE"))
        assertEquals(listOf("codéine", "phosphate"), separe("codéine (phosphate de) hémihydraté"))
        assertEquals(listOf("morphine", null), separe("morphine base"))
        assertEquals(listOf("paroxétine", null), separe("paroxétine hémihydratée"))
    }

    @Test
    fun `sans sel le nom reste tel quel, un acide entre parenthèses passe en tête`() {
        assertEquals(listOf("paracétamol", null), separe("paracétamol"))
        assertEquals(listOf("acide acétylsalicylique", null), separe("acétylsalicylique (acide)"))
        assertEquals(listOf("chlorure de sodium", null), separe("chlorure de sodium"))
        assertEquals(listOf("sodique", null), separe("sodique"))
    }

    @Test
    fun `le nom avec son sel s'écrit sel entre parenthèses`() {
        assertEquals("morphine (sulfate)", separerSel("sulfate de morphine").avecSel)
        assertEquals("paracétamol", separerSel("paracétamol").avecSel)
    }
}
