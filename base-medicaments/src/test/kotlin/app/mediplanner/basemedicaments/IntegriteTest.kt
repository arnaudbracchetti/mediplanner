package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.sql.DriverManager
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Le garde-fou d'intégrité relit la base écrite. La construction ne sait pas écrire une base abîmée :
 * on l'exerce directement, sur une base du mini-jeu abîmée à la main.
 */
class IntegriteTest {
    @TempDir
    lateinit var dossier: Path

    private fun abimer(vararg sql: String): Path {
        val base = JeuDeTest.base(dossier)
        DriverManager.getConnection("jdbc:sqlite:$base").use { c -> c.createStatement().use { s -> sql.forEach(s::execute) } }
        return base
    }

    private fun motif(base: Path): String {
        val echec = assertFailsWith<EchecConstruction> { controlerIntegrite(base) }
        assertEquals(GardeFou.INTEGRITE, echec.gardeFou)
        return echec.message!!
    }

    @Test
    fun `la base construite passe le contrôle d'intégrité`() {
        controlerIntegrite(JeuDeTest.base(dossier))
    }

    @Test
    fun `une base qui ne se rouvre pas est refusée`() {
        val base = dossier.resolve("pas-une-base.sqlite").also { it.writeText("ceci n'est pas une base SQLite, mais du texte assez long pour passer l'en-tête") }

        assertEquals("Garde-fou intégrité : la base écrite ne se rouvre pas ([SQLITE_NOTADB] File opened that is not a database file (file is not a database))", motif(base))
    }

    @Test
    fun `une mauvaise version de schéma est refusée`() {
        assertEquals("Garde-fou intégrité : user_version 0 au lieu de 1", motif(abimer("PRAGMA user_version = 0")))
    }

    @Test
    fun `une table manquante est refusée`() {
        assertEquals("Garde-fou intégrité : tables absentes : composant", motif(abimer("DROP TABLE composant")))
    }

    @Test
    fun `une présentation ou un membre de groupe sans spécialité est refusé`() {
        val base = abimer(
            "INSERT INTO presentation (cip, cis, denomination) VALUES ('3400999999999', '69999999', 'orpheline')",
            "INSERT INTO specialite_groupe_generique (code_groupe, cis, role) VALUES ('374', '68888888', 'GENERIQUE')",
        )

        assertEquals(
            "Garde-fou intégrité : CIS absents de specialite : presentation.cis 69999999 ; specialite_groupe_generique.cis 68888888",
            motif(base),
        )
    }
}
