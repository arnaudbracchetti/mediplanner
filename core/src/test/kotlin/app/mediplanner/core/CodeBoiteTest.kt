package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val GS = '\u001D'

class CodeBoiteTest {
    @Test
    fun `le Data Matrix lu en clair donne le CIP13 de la boîte`() {
        assertEquals("3400930000014", cip13DuCode("(01)03400930000014(17)280131(10)LOT42(21)ABC123"))
    }

    @Test
    fun `le Data Matrix brut, avec ses séparateurs, donne le CIP13`() {
        assertEquals("3400930000014", cip13DuCode("]d2${GS}0103400930000014172801311" + "0LOT42${GS}21ABC123"))
        assertEquals("3400930000014", cip13DuCode("0103400930000014"))
    }

    @Test
    fun `le CIP13 est trouvé même quand d'autres données précèdent l'identifiant 01`() {
        assertEquals("3400930000014", cip13DuCode("${GS}21ABC123${GS}172801311" + "0LOT42${GS}0103400930000014"))
        assertEquals("3400930000014", cip13DuCode("(17)280131(01)03400930000014"))
        assertNull(cip13DuCode("${GS}21ABC0103400930000014"))
    }

    @Test
    fun `le code-barres EAN-13 d'une ancienne boîte donne aussi le CIP13`() {
        assertEquals("3400930000014", cip13DuCode("3400930000014"))
    }

    @Test
    fun `un code qui n'est pas celui d'un médicament français ne donne rien`() {
        assertNull(cip13DuCode("(01)03760123456781(17)280131"))
        assertNull(cip13DuCode("3760123456781"))
        assertNull(cip13DuCode("https://example.org"))
        assertNull(cip13DuCode(""))
    }

    @Test
    fun `une clé de contrôle fausse ne donne rien`() {
        assertNull(cip13DuCode("3400930000015"))
        assertNull(cip13DuCode("(01)03400930000015"))
    }
}
