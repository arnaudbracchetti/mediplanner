package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertIs

/**
 * La construction contrôle les tables, champs et énumérations qu'elle lit dans le jeu ANSM,
 * et échoue en nommant l'écart ; le reste du jeu peut changer sans la casser (ADR 0016).
 */
class FormatTest {
    @TempDir
    lateinit var dossier: Path

    private fun echecApres(fichier: String, avant: String, apres: String): String {
        val jeu = JeuDeTest.copier(dossier)
        JeuDeTest.remplacer(jeu, fichier, avant, apres)
        val construction = JeuDeTest.construire(dossier, jeu)
        assertFalse(dossier.resolve("medicaments.sqlite").exists(), "aucune base n'est écrite en cas d'échec")
        return assertIs<Construction.Echec>(construction).motif
    }

    @Test
    fun `un champ lu absent du schéma de sa table fait échouer la construction`() {
        val motif = echecApres("presentation/schema.json", "\"date_arret_commercialisation\"", "\"date_arret\"")

        assertContains(motif, "presentation.date_arret_commercialisation")
        assertContains(motif, "absent")
    }

    @Test
    fun `un champ lu absent de l'en-tête du fichier fait échouer la construction`() {
        val motif = echecApres("specialite/data.csv", "cis,denomination,", "cis,nom,")

        assertContains(motif, "specialite.denomination")
        assertContains(motif, "en-tête")
    }

    @Test
    fun `un champ lu qui change de type fait échouer la construction`() {
        val motif = echecApres(
            "specialite_groupe_generique/schema.json",
            "\"name\": \"code_groupe\",\n      \"type\": \"integer\"",
            "\"name\": \"code_groupe\",\n      \"type\": \"string\"",
        )

        assertContains(motif, "specialite_groupe_generique.code_groupe")
        assertContains(motif, "integer")
        assertContains(motif, "string")
    }

    @Test
    fun `une énumération lue qui gagne une valeur fait échouer la construction`() {
        val motif = echecApres("presentation/schema.json", "\"RETIREE\"", "\"RETIREE\",\n          \"EN_RUPTURE\"")

        assertContains(motif, "presentation.statut_commercialisation")
        assertContains(motif, "EN_RUPTURE")
    }

    @Test
    fun `une énumération lue qui perd une valeur fait échouer la construction`() {
        val motif = echecApres("specialite_groupe_generique/schema.json", "\"SUBSTITUTION\"", "\"SUBSTITUTION_V2\"")

        assertContains(motif, "specialite_groupe_generique.role")
        assertContains(motif, "SUBSTITUTION")
    }

    @Test
    fun `une nature de composant nouvelle fait échouer la construction`() {
        val motif = echecApres("composant/schema.json", "\"Fraction active\"", "\"Fraction active\",\n          \"Fraction thérapeutique\"")

        assertContains(motif, "composant.nature")
        assertContains(motif, "Fraction thérapeutique")
    }

    @Test
    fun `le dosage d'un composant absent du schéma fait échouer la construction`() {
        assertContains(echecApres("composant/schema.json", "\"dosage\"", "\"dosage_v2\""), "composant.dosage")
    }

    @Test
    fun `la référence de dosage d'un élément absente du schéma fait échouer la construction`() {
        assertContains(echecApres("element/schema.json", "\"reference_dosage\"", "\"reference\""), "element.reference_dosage")
    }

    @Test
    fun `une valeur hors de l'énumération dans les données fait échouer la construction`() {
        val motif = echecApres("specialite_groupe_generique/data.csv", "374,60000003,GENERIQUE,2", "374,60000003,BIOSIMILAIRE,2")

        assertContains(motif, "specialite_groupe_generique.role")
        assertContains(motif, "BIOSIMILAIRE")
    }

    @Test
    fun `un champ lu de la table des récipients qui change de type fait échouer la construction`() {
        val motif = echecApres(
            "recipient/schema.json",
            "\"name\": \"quantite_contenance\",\n      \"type\": \"number\"",
            "\"name\": \"quantite_contenance\",\n      \"type\": \"string\"",
        )

        assertContains(motif, "recipient.quantite_contenance")
    }

    @Test
    fun `un nombre de récipients illisible fait échouer la construction`() {
        val motif = echecApres("recipient/data.csv", "plaquette(s),2,15.0", "plaquette(s),deux,15.0")

        assertContains(motif, "recipient.nombre")
        assertContains(motif, "deux")
    }

    @Test
    fun `une table lue absente du jeu fait échouer la construction`() {
        val motif = echecApres("datapackage.json", "\"name\": \"composant\"", "\"name\": \"composant_v2\"")

        assertContains(motif, "composant")
        assertContains(motif, "absente")
    }

    @Test
    fun `une table ajoutée et un champ non lu retiré ne gênent pas la construction`() {
        val jeu = JeuDeTest.copier(dossier)
        JeuDeTest.remplacer(
            jeu, "datapackage.json", "\"resources\": [",
            """"resources": [{"name": "nouvelle_table", "path": "nouvelle_table/data.csv", "schema": "nouvelle_table/schema.json"},""",
        )
        JeuDeTest.remplacer(jeu, "specialite/schema.json", "\"generique\"", "\"generique_v2\"")

        assertIs<Construction.Reussie>(JeuDeTest.construire(dossier, jeu))
    }
}
