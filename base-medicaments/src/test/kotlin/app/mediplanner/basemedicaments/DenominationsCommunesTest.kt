package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Pour les compositions sans groupe générique, la base médicaments réunit les spécialités commercialisées
 * de même composition et de même unité de ligne sous une dénomination commune (ADR 0018).
 */
class DenominationsCommunesTest {
    @TempDir
    lateinit var dossier: Path

    @Test
    fun `le paracétamol 1 g en comprimé, en gélule et en sachet donne trois dénominations communes`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf(
                listOf("paracetamol 1000 mg / comprime", "Paracétamol 1 g", "COMPRIME", "paracetamol"),
                listOf("paracetamol 1000 mg / gelule", "Paracétamol 1 g", "GELULE", "paracetamol"),
                listOf("paracetamol 1000 mg / sachet", "Paracétamol 1 g", "SACHET", "paracetamol"),
            ),
            lire(base, "SELECT cle, libelle, unite, recherche FROM denomination_commune WHERE cle LIKE 'paracetamol 1000 mg%' ORDER BY cle"),
        )
    }

    @Test
    fun `les comprimés de tous les laboratoires et de toutes les sortes se réunissent, le dosage en g comme en mg`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf("60000020", "60000021", "60000022"), // 1000 mg pour un comprimé, 1 g pour un comprimé, 1000 mg effervescent
            colonne(base, "SELECT cis FROM specialite_denomination_commune WHERE cle = 'paracetamol 1000 mg / comprime' ORDER BY cis"),
        )
    }

    @Test
    fun `une association s'écrit en substances et dosages, quel que soit l'ordre des composants, le sel dans la clé seulement`() {
        val base = JeuDeTest.base(dossier)
        val cle = "codeine phosphate 30 mg + paracetamol 500 mg / comprime"

        assertEquals(
            listOf(listOf("Paracétamol 500 mg + codéine 30 mg", "COMPRIME", "paracetamol codeine")),
            lire(base, "SELECT libelle, unite, recherche FROM denomination_commune WHERE cle = '$cle'"),
        )
        assertEquals(
            listOf("60000025", "60000026"),
            colonne(base, "SELECT cis FROM specialite_denomination_commune WHERE cle = '$cle' ORDER BY cis"),
        )
    }

    @Test
    fun `quand la boîte affiche le dosage de la fraction active, c'est lui qui compte et il réunit le sel à la substance même`() {
        val base = JeuDeTest.base(dossier)

        // Kardégic : DL-lysine (acétylsalicylate de) 135 mg, fraction active acide acétylsalicylique 75 mg.
        assertEquals(
            listOf(listOf("Acide acétylsalicylique 75 mg", "SACHET")),
            lire(base, "SELECT libelle, unite FROM denomination_commune WHERE cle = 'acetylsalicylique acide 75 mg / sachet'"),
        )
        assertEquals(
            listOf("60000001", "60000027"),
            colonne(base, "SELECT cis FROM specialite_denomination_commune WHERE cle = 'acetylsalicylique acide 75 mg / sachet' ORDER BY cis"),
        )
    }

    /** Lévothyrox 100 : la boîte et l'ordonnance disent 100 µg de lévothyroxine sodique, la fraction active est de 97,25 µg. */
    private fun levothyroxCommercialise(jeu: Path) {
        JeuDeTest.remplacer(jeu, "presentation/data.csv", "60000006,3400900000061,,plaquette(s) de 30 comprimé(s),SUSPENDUE", "60000006,3400900000061,,plaquette(s) de 30 comprimé(s),COMMERCIALISEE")
        JeuDeTest.ajouter(jeu, "composant/data.csv", "60000006,1,2,68783,lévothyroxine,Fraction active,\"97,25 microgrammes\",1")
    }

    @Test
    fun `quand la boîte affiche le dosage de la substance active, c'est lui qui compte et non celui de la fraction active`() {
        val jeu = JeuDeTest.copier(dossier)
        levothyroxCommercialise(jeu)

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(
            listOf(listOf("levothyroxine sodique 0,1 mg / comprime", "Lévothyroxine 100 µg", "COMPRIME", "60000006")),
            lire(
                base,
                "SELECT d.cle, d.libelle, d.unite, s.cis FROM denomination_commune d " +
                    "JOIN specialite_denomination_commune s ON s.cle = d.cle WHERE d.recherche = 'levothyroxine'",
            ),
        )
    }

    @Test
    fun `un chiffre collé à une lettre de la dénomination ne fait pas partie du dosage`() {
        val jeu = JeuDeTest.copier(dossier)
        levothyroxCommercialise(jeu)
        // « D3 100 microgrammes » ne se lit pas « 3 100 microgrammes ».
        JeuDeTest.remplacer(jeu, "specialite/data.csv", "LÉVOTHYROX 100 microgrammes", "LÉVOTHYROX D3 100 microgrammes")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(listOf("Lévothyroxine 100 µg"), colonne(base, "SELECT libelle FROM denomination_commune WHERE recherche = 'levothyroxine'"))
    }

    @Test
    fun `sans dosage lisible sur la boîte, c'est la fraction active qui compte`() {
        val jeu = JeuDeTest.copier(dossier)
        levothyroxCommercialise(jeu)
        JeuDeTest.remplacer(jeu, "specialite/data.csv", "LÉVOTHYROX 100 microgrammes", "LÉVOTHYROX")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(listOf("Lévothyroxine 97,25 µg"), colonne(base, "SELECT libelle FROM denomination_commune WHERE recherche = 'levothyroxine'"))
    }

    @Test
    fun `deux hydratations d'un même sel au même dosage forment une seule dénomination commune`() {
        val jeu = JeuDeTest.copier(dossier)
        levothyroxCommercialise(jeu)
        JeuDeTest.ajouter(jeu, "specialite/data.csv", "60000031,\"LEVOTHYROXINE ARROW 100 microgrammes, comprimé\",,NATIONALE,ACTIVE")
        JeuDeTest.ajouter(jeu, "presentation/data.csv", "60000031,3400900000311,,plaquette(s) de 30 comprimé(s),COMMERCIALISEE,2010-01-01,,ACTIVE")
        JeuDeTest.ajouter(jeu, "element/data.csv", "60000031,1,comprimé,1,pour un comprimé")
        JeuDeTest.ajouter(jeu, "composant/data.csv", "60000031,1,1,02346,lévothyroxine sodique anhydre,Substance active,100 microgrammes,1")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(
            listOf(listOf("levothyroxine sodique 0,1 mg / comprime", "Lévothyroxine 100 µg")),
            lire(base, "SELECT cle, libelle FROM denomination_commune WHERE recherche = 'levothyroxine'"),
        )
        assertEquals(
            listOf("60000006", "60000031"),
            colonne(base, "SELECT cis FROM specialite_denomination_commune WHERE cle = 'levothyroxine sodique 0,1 mg / comprime' ORDER BY cis"),
        )
    }

    /** Une gélule de morphine commercialisée, hors groupe : [substance], dosée à [dosage], et sa fraction active s'il y en a une. */
    private fun morphine(jeu: Path, cis: String, nom: String, substance: String, dosage: String, fraction: String? = null) {
        JeuDeTest.ajouter(jeu, "specialite/data.csv", "$cis,\"$nom, gélule\",,NATIONALE,ACTIVE")
        JeuDeTest.ajouter(jeu, "presentation/data.csv", "$cis,3400${cis}1,,plaquette(s) de 14 gélule(s),COMMERCIALISEE,2010-01-01,,ACTIVE")
        JeuDeTest.ajouter(jeu, "element/data.csv", "$cis,1,gélule,1,pour une gélule")
        JeuDeTest.ajouter(jeu, "composant/data.csv", "$cis,1,1,01099,$substance,Substance active,$dosage,1")
        if (fraction != null) JeuDeTest.ajouter(jeu, "composant/data.csv", "$cis,1,2,15686,morphine,Fraction active,$fraction,1")
    }

    @Test
    fun `dosées en sel ou en base, deux compositions de même libellé sans sel ne se réunissent pas`() {
        val jeu = JeuDeTest.copier(dossier)
        // Actiskenan : 10 mg de sulfate de morphine, sans fraction active. Moscontin : la boîte écrit le sel, 10 mg.
        morphine(jeu, "60000040", "ACTISKENAN 10 mg", "sulfate de morphine", "10 mg pour une gélule")
        morphine(jeu, "60000041", "MOSCONTIN 10 mg", "morphine (sulfate de) pentahydraté", "10 mg pour une gélule", fraction = "\"7,5 mg\"")
        // Une morphine dosée en base : 10 mg de morphine.
        morphine(jeu, "60000042", "MORPHINE BASE 10 mg", "morphine", "10 mg pour une gélule")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(
            listOf(
                listOf("morphine 10 mg / gelule", "Morphine 10 mg", "morphine", "60000042"),
                listOf("morphine sulfate 10 mg / gelule", "Morphine (sulfate) 10 mg", "morphine", "60000040"),
                listOf("morphine sulfate 10 mg / gelule", "Morphine (sulfate) 10 mg", "morphine", "60000041"),
            ),
            lire(
                base,
                "SELECT d.cle, d.libelle, d.recherche, s.cis FROM denomination_commune d " +
                    "JOIN specialite_denomination_commune s ON s.cle = d.cle WHERE d.recherche = 'morphine' ORDER BY d.cle, s.cis",
            ),
        )
    }

    @Test
    fun `sans autre dénomination commune au même libellé, une dosée en sel n'affiche pas son sel, sa clé le garde`() {
        val jeu = JeuDeTest.copier(dossier)
        morphine(jeu, "60000040", "ACTISKENAN 10 mg", "sulfate de morphine", "10 mg pour une gélule")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(
            listOf(listOf("morphine sulfate 10 mg / gelule", "Morphine 10 mg")),
            lire(base, "SELECT cle, libelle FROM denomination_commune WHERE recherche = 'morphine'"),
        )
    }

    @Test
    fun `une composition dosée en sel garde sa dénomination commune quand la même dosée en base a un groupe, et l'inverse`() {
        val jeu = JeuDeTest.copier(dossier)
        morphine(jeu, "60000040", "ACTISKENAN 10 mg", "sulfate de morphine", "10 mg pour une gélule")
        morphine(jeu, "60000042", "MORPHINE BASE 10 mg", "morphine", "10 mg pour une gélule")
        // Une morphine dosée en base, dans un groupe générique ; une autre, dosée en sel à 20 mg, dans un autre.
        morphine(jeu, "60000043", "MORPHINE GROUPEE 10 mg", "morphine", "10 mg pour une gélule")
        morphine(jeu, "60000044", "MORPHINE SEL GROUPEE 20 mg", "sulfate de morphine", "20 mg pour une gélule")
        morphine(jeu, "60000045", "MORPHINE BASE 20 mg", "morphine", "20 mg pour une gélule")
        JeuDeTest.ajouter(jeu, "groupe_generique/data.csv", "600,\"MORPHINE 10 mg - MORPHINE GROUPEE 10 mg, gélule\",1,")
        JeuDeTest.ajouter(jeu, "groupe_generique/data.csv", "601,\"SULFATE DE MORPHINE 20 mg - MORPHINE SEL GROUPEE 20 mg, gélule\",1,")
        JeuDeTest.ajouter(jeu, "specialite_groupe_generique/data.csv", "600,60000043,REFERENCE,1")
        JeuDeTest.ajouter(jeu, "specialite_groupe_generique/data.csv", "601,60000044,REFERENCE,1")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(
            listOf(listOf("morphine 20 mg / gelule", "60000045"), listOf("morphine sulfate 10 mg / gelule", "60000040")),
            lire(base, "SELECT cle, cis FROM specialite_denomination_commune WHERE cle LIKE 'morphine%' ORDER BY cle"),
        )
    }

    @Test
    fun `les mots du nom d'une substance s'écrivent dans n'importe quel ordre`() {
        val jeu = JeuDeTest.copier(dossier)
        JeuDeTest.remplacer(jeu, "composant/data.csv", "acide acétylsalicylique,Substance active,75 mg pour un sachet", "acétylsalicylique (acide),Substance active,75 mg pour un sachet")

        val construction = JeuDeTest.construire(dossier, jeu)
        val base = assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif).fichier

        assertEquals(
            listOf("60000001", "60000027"),
            colonne(base, "SELECT cis FROM specialite_denomination_commune WHERE cle = 'acetylsalicylique acide 75 mg / sachet' ORDER BY cis"),
        )
    }

    @Test
    fun `seules les spécialités commercialisées hors groupe au dosage unitaire interprétable ont une dénomination commune`() {
        val base = JeuDeTest.base(dossier)

        // Absentes : 60000002 (groupe 374), 60000012 (complémentarité posologique du groupe 374),
        // 60000030 (Triatec d'importation, hors groupe, mais sa composition a le groupe 374),
        // 60000003, 60000005 et 60000006 (non commercialisées), 60000028 (dosage pour 100 ml), 60000029 (sans dosage).
        assertEquals(
            listOf("60000001", "60000020", "60000021", "60000022", "60000023", "60000024", "60000025", "60000026", "60000027"),
            colonne(base, "SELECT cis FROM specialite_denomination_commune ORDER BY cis"),
        )
        assertEquals(listOf("5"), colonne(base, "SELECT count(*) FROM denomination_commune"))
    }

    @Test
    fun `une composition qui a un groupe générique n'a pas de dénomination commune, même pour une spécialité hors groupe`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(listOf("0"), colonne(base, "SELECT count(*) FROM denomination_commune WHERE recherche = 'ramipril'"))
    }

    @Test
    fun `l'identifiant d'une dénomination commune est le même d'une construction à l'autre`() {
        val jeu = JeuDeTest.copier(dossier)
        val premiere = assertIs<Construction.Reussie>(JeuDeTest.construire(dossier.resolve("1"), jeu)).fichier
        // Un mois plus tard, un nouveau laboratoire arrive et la spécialité de plus petit CIS disparaît.
        JeuDeTest.remplacer(jeu, "presentation/data.csv", "60000020,3400900000201,,plaquette(s) de 8 unité(s),COMMERCIALISEE", "60000020,3400900000201,,plaquette(s) de 8 unité(s),ARRETEE")
        val suivante = assertIs<Construction.Reussie>(
            JeuDeTest.construire(dossier.resolve("2"), jeu, moment = Instant.parse("2027-01-17T06:05:00Z")),
        ).fichier

        val sql = "SELECT cle, libelle FROM denomination_commune ORDER BY cle"
        assertEquals(lire(premiere, sql), lire(suivante, sql))
    }
}
