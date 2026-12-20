package app.mediplanner.basemedicaments

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.GZIPInputStream
import kotlin.io.path.deleteExisting
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

/** La construction publiable produit la base compressée et sa description JSON, côte à côte. */
class DescriptionTest {
    @TempDir
    lateinit var dossier: Path

    private fun description(fichier: Path): JsonObject = Json.parseToJsonElement(fichier.readText()).jsonObject

    @Test
    fun `la description dit la publication, ses données, ses empreintes et ses volumes`() {
        val construction = assertIs<Construction.Reussie>(JeuDeTest.construire(dossier))
        val sortie = construction.fichier.parent

        val json = description(sortie.resolve("medicaments-v2.json"))
        val gz = sortie.resolve("medicaments-v2.sqlite.gz")
        val sqlite = GZIPInputStream(Files.newInputStream(gz)).use { it.readBytes() }

        assertEquals("base-v2-20261217-0605", json["identifiant"]!!.jsonPrimitive.content)
        assertEquals(2, json["versionSchema"]!!.jsonPrimitive.int)
        assertEquals("2026-12-14", json["dateDonnees"]!!.jsonPrimitive.content)
        assertEquals("2026-12-14", json["versionAnsm"]!!.jsonPrimitive.content)
        assertContentEquals(construction.fichier.readBytes(), sqlite)
        assertEquals(sha256(sqlite), json["sha256"]!!.jsonPrimitive.content)
        assertEquals(gz.fileSize(), json["tailleCompressee"]!!.jsonPrimitive.long)
        assertEquals(64, json["empreinteContenu"]!!.jsonPrimitive.content.length)
        // Le mini-jeu retient 17 spécialités, 17 présentations et le seul groupe 374.
        val volumes = json["volumes"]!!.jsonObject
        assertEquals(listOf(17, 17, 1), listOf("specialites", "presentations", "groupes").map { volumes[it]!!.jsonPrimitive.int })
    }

    private fun empreinte(construction: Construction) =
        description(assertIs<Construction.Reussie>(construction).description)["empreinteContenu"]!!.jsonPrimitive.content

    @Test
    fun `l'empreinte du contenu ignore la publication et ne change qu'avec les données`() {
        val jeu = JeuDeTest.copier(dossier)
        val premiere = JeuDeTest.construire(dossier.resolve("1"), jeu)
        val plusTard = JeuDeTest.construire(dossier.resolve("2"), jeu, moment = Instant.parse("2026-12-17T18:30:00Z"))
        JeuDeTest.remplacer(jeu, "specialite/data.csv", "TRIATEC 5 mg, comprimé sécable", "TRIATEC 5 mg, comprimé")
        val modifiee = JeuDeTest.construire(dossier.resolve("3"), jeu)

        assertEquals("base-v2-20261217-1830", assertIs<Construction.Reussie>(plusTard).publication.identifiant)
        assertEquals(empreinte(premiere), empreinte(plusTard))
        assertNotEquals(empreinte(premiere), empreinte(modifiee))
    }

    @Test
    fun `l'empreinte du contenu change quand seules les dénominations communes changent`() {
        val jeu = JeuDeTest.copier(dossier)
        val avant = JeuDeTest.construire(dossier.resolve("1"), jeu)
        JeuDeTest.remplacer(jeu, "composant/data.csv", "1000 mg pour un comprimé", "500 mg pour un comprimé")
        val apres = JeuDeTest.construire(dossier.resolve("2"), jeu)

        assertNotEquals(empreinte(avant), empreinte(apres))
    }

    @Test
    fun `un contenu identique à la dernière publication n'est pas à publier`() {
        val jeu = JeuDeTest.copier(dossier)
        val empreinte = empreinte(JeuDeTest.construire(dossier.resolve("1"), jeu))
        val derniere = dossier.resolve("derniere.json")
        derniere.writeText("""{"versionAnsm": "2026-12-07", "empreinteContenu": "$empreinte"}""")

        val construction = JeuDeTest.construire(dossier, jeu, derniere = derniere)

        assertEquals(Construction.Inchangee(empreinte), construction)
        assertEquals(emptyList(), dossier.resolve("sortie").listDirectoryEntries())
    }

    @Test
    fun `la même version ANSM que la dernière publication arrête la construction avant de lire le jeu`() {
        val jeu = JeuDeTest.copier(dossier)
        jeu.resolve("specialite/data.csv").deleteExisting()
        val derniere = dossier.resolve("derniere.json")
        derniere.writeText("""{"identifiant": "base-v1-20261210-0500", "versionAnsm": "2026-12-14"}""")

        val construction = JeuDeTest.construire(dossier, jeu, derniere = derniere)

        assertEquals(Construction.DejaPubliee("2026-12-14"), construction)
        assertEquals(emptyList(), dossier.resolve("sortie").listDirectoryEntries())
    }

    private fun sha256(octets: ByteArray) = MessageDigest.getInstance("SHA-256").digest(octets).joinToString("") { "%02x".format(it) }
}
