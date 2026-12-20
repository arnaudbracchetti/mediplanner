package app.mediplanner.basemedicaments

import app.mediplanner.core.SchemaBaseMedicaments
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** La construction produit une base médicaments au schéma partagé, qui dit d'où viennent ses données. */
class ConstructionTest {
    @TempDir
    lateinit var dossier: Path

    @Test
    fun `la base médicaments construite porte la version du schéma et toutes ses tables`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(listOf("2"), colonne(base, "PRAGMA user_version"))
        assertEquals(
            SchemaBaseMedicaments.TABLES.sorted(),
            colonne(base, "SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name"),
        )
    }

    @Test
    fun `une spécialité se cherche par son nom sans dosage ni forme, sans casse ni accents`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf(listOf("LÉVOTHYROX 100 microgrammes, comprimé sécable", "levothyrox 100 microgrammes")),
            lire(base, "SELECT denomination, recherche FROM specialite WHERE cis = '60000006'"),
        )
    }

    @Test
    fun `les substances d'une spécialité retenue se cherchent sans casse ni accents, une fois chacune`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf(
                listOf("60000001", "DL-lysine (acétylsalicylate de)", "dl lysine acetylsalicylate de"),
                listOf("60000001", "acide acétylsalicylique", "acide acetylsalicylique"),
                listOf("60000003", "ramipril", "ramipril"), // deux éléments, une seule substance
            ),
            lire(base, "SELECT cis, substance, recherche FROM composant WHERE cis IN ('60000001', '60000003') ORDER BY cis, substance COLLATE NOCASE DESC"),
        )
        assertEquals(listOf("0"), colonne(base, "SELECT count(*) FROM composant WHERE cis = '60000007'"))
    }

    @Test
    fun `une spécialité se cherche aussi par les vrais autres noms de ses substances, pas par une autre écriture du nom`() {
        val base = JeuDeTest.base(dossier)

        // Kardégic : « acide acétylsalicylique » et « acétylsalicylate de DL-lysine » ne font que réécrire ses composants
        assertEquals(
            listOf(
                listOf("60000001", "aspirin DL-lysine", "aspirin dl lysine"),
                listOf("60000001", "aspirine", "aspirine"),
                listOf("60000020", "acétaminophène", "acetaminophene"),
                listOf("60000020", "acétaminophénol", "acetaminophenol"),
                listOf("60000027", "aspirine", "aspirine"),
            ),
            lire(base, "SELECT cis, nom, recherche FROM synonyme WHERE cis IN ('60000001', '60000020', '60000027') ORDER BY cis, nom"),
        )
        // le sel et l'hydratation ne font pas un autre nom : « phosphate de codéine sesquihydraté » pour Codoliprane,
        // « lévothyroxine sodique hydraté » pour Lévothyrox ; le ramipril n'a pas de synonyme
        assertEquals(
            listOf("acétaminophène", "acétaminophénol"),
            colonne(base, "SELECT nom FROM synonyme WHERE cis = '60000026' ORDER BY nom"),
        )
        assertEquals(listOf("0"), colonne(base, "SELECT count(*) FROM synonyme WHERE cis IN ('60000002', '60000006')"))
    }

    @Test
    fun `un synonyme se cherche sans ses mots de sel, et un nom chimique de plus de quatre mots n'en est pas un`() {
        val jeu = JeuDeTest.copier(dossier)
        listOf(
            "11532,90001,ramipril sodium hydrate,SYNONYME",
            "11532,90002,HOE 498 sodium,SYNONYME",
            "11532,90003,\"acide (2S,3aS,6aS)-1-[(S)-N-[(S)-1-carboxy-3-phénylpropyl]alanyl]octahydrocyclopenta[b]pyrrole-2-carboxylique\",SYNONYME",
        ).forEach { JeuDeTest.ajouter(jeu, "substance_nom/data.csv", it) }

        val base = assertIs<Construction.Reussie>(JeuDeTest.construire(dossier, jeu)).fichier

        assertEquals(
            listOf(listOf("hoe 498", "hoe 498")),
            lire(base, "SELECT nom, recherche FROM synonyme WHERE cis = '60000002'"),
        )
    }

    @Test
    fun `un synonyme s'écrit comme un libellé, sans sel ni parenthèses ni capitales`() {
        val jeu = JeuDeTest.copier(dossier)
        listOf(
            "11532,90004,vitamine R2 (chlorhydrate de),SYNONYME",
            "11532,90005,RAMIPRILUM (HOMEOPATHIE),SYNONYME",
            "11532,90006,chlorhydrate de triaprilate,SYNONYME",
            "11532,90007,triaprilate,SYNONYME",
        ).forEach { JeuDeTest.ajouter(jeu, "substance_nom/data.csv", it) }

        val base = assertIs<Construction.Reussie>(JeuDeTest.construire(dossier, jeu)).fichier

        assertEquals(
            listOf(listOf("ramiprilum", "ramiprilum"), listOf("triaprilate", "triaprilate"), listOf("vitamine R2", "vitamine r2")),
            lire(base, "SELECT nom, recherche FROM synonyme WHERE cis = '60000002' ORDER BY nom"),
        )
    }

    @Test
    fun `le caractère de contrôle mis par la source à la place d'une apostrophe ou d'un tiret est corrigé`() {
        val jeu = JeuDeTest.copier(dossier)
        JeuDeTest.remplacer(jeu, "specialite/data.csv", "poudre pour solution", "poudre d\u001Aaspirine pour solution")
        JeuDeTest.remplacer(jeu, "presentation/data.csv", "de 153,45 mg", "l'\u001Aunité de 153,45 mg")
        JeuDeTest.remplacer(jeu, "groupe_generique/data.csv", "5 mg - TRIATEC", "5 mg \u001A TRIATEC")

        val base = assertIs<Construction.Reussie>(JeuDeTest.construire(dossier, jeu)).fichier

        assertEquals(
            listOf("KARDEGIC 75 mg, poudre d’aspirine pour solution buvable en sachet-dose"),
            colonne(base, "SELECT denomination FROM specialite WHERE cis = '60000001'"),
        )
        assertEquals(
            listOf("30 sachet(s)-dose(s) papier aluminium polyéthylène l’unité de 153,45 mg"),
            colonne(base, "SELECT denomination FROM presentation WHERE cip = '3400900000011'"),
        )
        assertEquals(
            listOf("RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable."),
            colonne(base, "SELECT libelle FROM groupe_generique WHERE code_groupe = '374'"),
        )
    }

    @Test
    fun `la base médicaments dit sa publication, la date de ses données et leur source`() {
        val construction = JeuDeTest.construire(dossier)

        val attendue = Publication(
            identifiant = "base-v2-20261217-0605",
            dateDonnees = LocalDate.parse("2026-12-14"),
            versionSource = "2026-12-14",
            source = "ANSM Open Data (data.gouv.fr), extrait transformé",
        )
        assertEquals(attendue, assertIs<Construction.Reussie>(construction).publication)
        assertEquals(
            listOf(listOf("base-v2-20261217-0605", "2026-12-14", "2026-12-14", "ANSM Open Data (data.gouv.fr), extrait transformé")),
            lire(construction.fichier, "SELECT identifiant, date_donnees, version_source, source FROM publication"),
        )
    }

    @Test
    fun `sans date dans la version du jeu, les données datent du jour de la construction`() {
        val jeu = JeuDeTest.copier(dossier)
        JeuDeTest.remplacer(jeu, "datapackage.json", "\"version\": \"2026-12-14\"", "\"version\": \"v42\"")

        val construction = assertIs<Construction.Reussie>(JeuDeTest.construire(dossier, jeu))

        assertEquals(LocalDate.parse("2026-12-17"), construction.publication.dateDonnees)
        assertEquals("v42", construction.publication.versionSource)
    }
}
