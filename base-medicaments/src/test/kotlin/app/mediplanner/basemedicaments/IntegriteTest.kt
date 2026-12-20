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
        assertEquals("Garde-fou intégrité : user_version 0 au lieu de 2", motif(abimer("PRAGMA user_version = 0")))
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

    @Test
    fun `une spécialité à la fois dans un groupe générique et dans une dénomination commune est refusée`() {
        val base = abimer("INSERT INTO specialite_denomination_commune (cis, cle) VALUES ('60000002', 'paracetamol 1000 mg / comprime')")

        assertEquals(
            "Garde-fou intégrité : spécialités à la fois dans un groupe générique et une dénomination commune : 60000002",
            motif(base),
        )
    }

    @Test
    fun `un membre de dénomination commune sans spécialité ou sans dénomination commune est refusé`() {
        val base = abimer(
            "INSERT INTO specialite_denomination_commune (cis, cle) VALUES ('69999999', 'paracetamol 1000 mg / comprime')",
            "UPDATE specialite_denomination_commune SET cle = 'inconnue 1 mg / comprime' WHERE cis = '60000023'",
        )

        assertEquals(
            "Garde-fou intégrité : CIS absents de specialite : specialite_denomination_commune.cis 69999999 ; " +
                "dénominations communes absentes de denomination_commune : inconnue 1 mg / comprime",
            motif(base),
        )
    }

    @Test
    fun `une dénomination commune sans spécialité est refusée`() {
        val base = abimer("DELETE FROM specialite_denomination_commune WHERE cle = 'paracetamol 1000 mg / gelule'")

        assertEquals(
            "Garde-fou intégrité : dénominations communes sans spécialité : paracetamol 1000 mg / gelule",
            motif(base),
        )
    }

    @Test
    fun `deux dénominations communes de même libellé et de même unité sont refusées`() {
        val base = abimer(
            "INSERT INTO denomination_commune (cle, libelle, unite, recherche) VALUES ('paracetamol 1 g / comprime', 'Paracétamol 1 g', 'COMPRIME', 'paracetamol')",
            "INSERT INTO specialite_denomination_commune (cis, cle) VALUES ('60000028', 'paracetamol 1 g / comprime')",
        )

        assertEquals(
            "Garde-fou intégrité : dénominations communes de même libellé et de même unité : Paracétamol 1 g (COMPRIME)",
            motif(base),
        )
    }
}
