package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val GS = '\u001D'

class CodeBoiteTest {
    @Test
    fun `le Data Matrix lu en clair donne le CIP13, le numéro de série, le lot et la péremption`() {
        assertEquals(
            CodeBoite("3400930000014", serie = "ABC123", lot = "LOT42", peremption = LocalDate(2028, 1, 31)),
            codeBoite("(01)03400930000014(17)280131(10)LOT42(21)ABC123"),
        )
    }

    @Test
    fun `le Data Matrix brut, avec ses séparateurs GS1, donne les mêmes données, dans n'importe quel ordre`() {
        val attendu = CodeBoite("3400930000014", serie = "ABC123", lot = "LOT42", peremption = LocalDate(2028, 1, 31))
        assertEquals(attendu, codeBoite("]d2${GS}0103400930000014172801311" + "0LOT42${GS}21ABC123"))
        assertEquals(attendu, codeBoite("${GS}21ABC123${GS}10LOT42${GS}17280131" + "0103400930000014"))
    }

    @Test
    fun `une péremption au jour 00 désigne le dernier jour du mois`() {
        assertEquals(LocalDate(2028, 2, 29), codeBoite("(01)03400930000014(17)280200")?.peremption)
        assertEquals(LocalDate(2027, 2, 28), codeBoite("${GS}0103400930000014172702001" + "0L1")?.peremption)
    }

    @Test
    fun `une donnée absente ou illisible reste vide`() {
        assertEquals(CodeBoite("3400930000014", lot = "LOT42"), codeBoite("(01)03400930000014(10)LOT42"))
        assertEquals(CodeBoite("3400930000014", serie = "S1"), codeBoite("(01)03400930000014(17)281399(21)S1"))
        assertEquals(CodeBoite("3400930000014"), codeBoite("0103400930000014"))
    }

    @Test
    fun `le code-barres EAN-13 d'une ancienne boîte ne donne que le CIP13`() {
        assertEquals(CodeBoite("3400930000014"), codeBoite("3400930000014"))
    }

    @Test
    fun `un code qui n'est pas celui d'un médicament français ne donne rien, même avec un numéro de série`() {
        assertNull(codeBoite("(01)03760123456781(17)280131(21)ABC123"))
        assertNull(codeBoite("(01)03400930000015(21)ABC123"))
    }

    @Test
    fun `un code brut dont le numéro de série contient une parenthèse reste lu en brut`() {
        assertEquals(CodeBoite("3400930000014", serie = "AB(1)"), codeBoite("${GS}0103400930000014" + "21AB(1)"))
    }

    @Test
    fun `une donnée à longueur fixe sans séparateur ne fait pas perdre les suivantes`() {
        assertEquals(CodeBoite("3400930000014", serie = "S1"), codeBoite("${GS}01034009300000143103000500" + "21S1"))
        assertEquals(CodeBoite("3400930000014", lot = "L1"), codeBoite("${GS}0103400930000014180101011" + "0L1"))
    }
}
