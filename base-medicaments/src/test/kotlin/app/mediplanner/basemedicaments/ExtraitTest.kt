package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** L'extrait est une petite base médicaments, au même schéma, limitée à quelques spécialités, pour les tests de l'appli. */
class ExtraitTest {
    @TempDir
    lateinit var dossier: Path

    @Test
    fun `l'extrait garde les spécialités demandées avec leurs présentations, composants et groupes génériques`() {
        val base = JeuDeTest.base(dossier)
        val extrait = dossier.resolve("extrait.sqlite")

        extraireBaseMedicaments(base, listOf("60000002", "60000006"), extrait)

        assertEquals(listOf("1"), colonne(extrait, "PRAGMA user_version"))
        assertEquals(listOf("60000002", "60000006"), colonne(extrait, "SELECT cis FROM specialite ORDER BY cis"))
        assertEquals(listOf("3400900000021", "3400900000061"), colonne(extrait, "SELECT cip FROM presentation ORDER BY cip"))
        assertEquals(listOf("lévothyroxine sodique", "ramipril"), colonne(extrait, "SELECT substance FROM composant ORDER BY substance"))
        assertEquals(listOf("374"), colonne(extrait, "SELECT code_groupe FROM groupe_generique"))
        assertEquals(
            listOf(listOf("374", "60000002", "REFERENCE")),
            lire(extrait, "SELECT code_groupe, cis, role FROM specialite_groupe_generique"),
        )
        assertEquals(
            lire(base, "SELECT * FROM publication"),
            lire(extrait, "SELECT * FROM publication"),
        )
    }

    @Test
    fun `un CIS absent de la base médicaments fait échouer l'extrait en le nommant`() {
        val base = JeuDeTest.base(dossier)

        val erreur = assertFailsWith<IllegalArgumentException> {
            extraireBaseMedicaments(base, listOf("60000002", "60000007"), dossier.resolve("extrait.sqlite"))
        }

        assertContains(erreur.message!!, "60000007")
    }
}
