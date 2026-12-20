package app.mediplanner.donnees

import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Specialite
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.cip13DuCode
import app.mediplanner.core.lire
import app.mediplanner.core.reconnaitre
import app.mediplanner.core.rechercher
import app.mediplanner.core.rechercherSpecialites
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La base médicaments lue dans un extrait de la vraie base (voir `base-medicaments/README.md` des ressources de test). */
@RunWith(RobolectricTestRunner::class)
class BaseMedicamentsSqliteTest {
    private val base = BaseMedicamentsSqlite { extraitDeLaVraieBase() }

    @Test
    fun `ramipril propose ses groupes en premier, avec leur princeps, sans les génériques de laboratoire`() {
        val r = base.rechercher("ramip")
        // deux spécialités Triatec 5 mg : le princeps du groupe et une autre hors groupe, trouvée par sa substance
        assertEquals(listOf("Ramipril 1,25 mg", "Ramipril 5 mg", "Triatec 5 mg", "Triatec 5 mg"), r.map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 5 mg"), base.rechercher("ramipril biogaran 5").map { it.libelleCourt })
        val premier = assertIs<GroupeGenerique>(r.first())
        assertEquals("Triatec", premier.princeps)
    }

    @Test
    fun `un nom commercial propose les spécialités commercialisées, et le Kardégic se présente en sachet`() {
        val triatec = base.rechercher("triatec")
        assertEquals(listOf("Triatec 5 mg", "Triatec 5 mg"), triatec.map { it.libelleCourt })
        assertEquals(setOf("63524315", "62095667"), triatec.map { assertIs<Specialite>(it).cis }.toSet())
        val kardegic = base.rechercher("kardégic").single()
        assertEquals(UniteLigne.SACHET, kardegic.unite)
    }

    @Test
    fun `une substance propose ses groupes sans sel, ses dénominations communes, le princeps, puis les marques sans groupe`() {
        val levothyrox88 = base.denominationCommuneDeLaSpecialite("63409505")!! // le libellé dépend de la construction : lu dans la base
        assertEquals(
            listOf("Levothyroxine 75 microgrammes", levothyrox88.libelleCourt, "Levothyrox 75 microgrammes", "Levothyrox 88 microgrammes"),
            base.rechercher("lévothyroxine").map { it.libelleCourt },
        )
    }

    @Test
    fun `paracétamol 1 propose Paracétamol 1 g en comprimé, gélule et sachet, puis les marques, sans Paracetamol Arrow ni Biogaran`() {
        val r = base.rechercher("paracétamol 1")
        val entete = r.take(3).map { assertIs<DenominationCommune>(it) }
        assertEquals(List(3) { "Paracétamol 1 g" }, entete.map { it.libelleCourt })
        assertEquals(listOf(UniteLigne.COMPRIME, UniteLigne.GELULE, UniteLigne.SACHET), entete.map { it.unite })
        val cis = r.drop(3).map { assertIs<Specialite>(it).cis }
        assertTrue(cis.containsAll(listOf("60234100", "69309629", "67154532", "61681702"))) // Doliprane et Dafalgan, des marques
        assertFalse("69767594" in cis) // Paracetamol Arrow 1 g
        assertFalse("68787715" in cis) // Paracetamol Biogaran 1 g
        assertEquals(listOf("69767594"), base.rechercher("paracetamol arrow").map { assertIs<Specialite>(it).cis })
    }

    @Test
    fun `aspirine propose les entrées sans laboratoire de l'acide acétylsalicylique, par le synonyme ANSM, sans Aspirine Upsa`() {
        val r = base.rechercher("aspirine")
        assertEquals(
            listOf(
                "Clopidogrel 75 mg + acide acetylsalicylique 75 mg", "Acide acétylsalicylique 100 mg", "Acide acétylsalicylique 500 mg",
                "Acide acétylsalicylique 75 mg", "Duoplavin 75 mg/75 mg",
            ),
            r.map { it.libelleCourt },
        )
        assertEquals(listOf("aspirine", "aspirine", "aspirine", "aspirine", null), r.map { it.synonyme })
        assertEquals(listOf("Aspirine upsa 500 mg"), base.rechercher("aspirine upsa").map { it.libelleCourt })
        assertEquals(listOf("aspirin DL-lysine", "aspirine"), base.synonymes("64755969"))
    }

    @Test
    fun `une vraie boîte d'Aspirine Upsa scannée propose « Acide acétylsalicylique 500 mg », sans Aspirine du Rhône`() {
        val reconnu = base.reconnaitre("3400933515102")!!
        assertEquals(listOf("Acide acétylsalicylique 500 mg", "Aspro 500 effervescent"), reconnu.choix("").map { it.libelleCourt })
        assertIs<DenominationCommune>(reconnu.preselection)
        assertEquals(listOf("Aspirine du rhone 500 mg"), reconnu.choix("aspirine du").map { it.libelleCourt })
    }

    @Test
    fun `une substance trouvée par son nom officiel ne dit pas de synonyme`() {
        val r = base.rechercher("acide acétyl")
        assertEquals(List(r.size) { null }, r.map { it.synonyme })
        assertTrue(r.isNotEmpty())
    }

    @Test
    fun `une dénomination commune se lit par sa clé, avec ses spécialités, comme dans le faux en mémoire`() {
        val cle = "paracetamol 1000 mg / comprime"
        val comprime = base.denominationCommune(cle)!!
        assertEquals(DenominationCommune(cle, "Paracétamol 1 g", UniteLigne.COMPRIME), comprime)
        assertEquals(setOf("60234100", "69767594", "68787715"), base.specialitesDeLaDenominationCommune(cle).map { it.cis }.toSet())
        assertEquals("paracetamol 1000 mg / gelule", base.denominationCommuneDeLaSpecialite("67154532")?.cle)
        assertNull(base.denominationCommuneDeLaSpecialite("60091086")) // Paracetamol Teva, arrêté
        assertEquals(comprime, base.lire(Rattachement.DenominationCommune(cle)))
        assertNull(base.lire(Rattachement.DenominationCommune("paracetamol 1000 mg / suppositoire")))
        assertEquals(
            setOf("paracetamol 1000 mg / comprime", "paracetamol 1000 mg / gelule", "paracetamol 1000 mg / sachet", "paracetamol 500 mg / comprime"),
            base.denominationsCommunesParSubstance("paracet").map { it.cle }.filter { "codeine" !in it }.toSet(),
        )
    }

    @Test
    fun `« Saisir à la main » ouvre Paracétamol 1 g en spécialités de chaque laboratoire`() {
        val cis = base.rechercherSpecialites("paracetamol 1").specialites.map { it.cis }
        assertTrue(cis.containsAll(listOf("60234100", "69767594", "68787715")))
    }

    @Test
    fun `l'autocomplétion ignore les spécialités qui ne sont plus commercialisées`() {
        val paracetamol = base.rechercher("paracetamol").map { it.rattachement }
        assertTrue(Rattachement.Specialite("60234100") in paracetamol) // Doliprane 1000 mg, commercialisé
        assertFalse(Rattachement.Specialite("60091086") in paracetamol) // Paracetamol Teva 500 mg gélule, arrêté
        assertEquals(emptyList(), base.rechercher("quinapril"))
    }

    @Test
    fun `les boîtes témoins ont leurs unités par boîte, le sirop en flacon n'en a pas`() {
        assertEquals(30, base.presentation("3400934744198")?.unites) // Kardégic 75 mg, 30 sachets
        assertEquals(8, base.presentation("3400935955838")?.unites) // Doliprane 1000 mg, 8 comprimés
        assertNull(base.presentation("3400935957849")?.unites) // Toplexil sirop, flacon en ml
        assertEquals("3400935957849", base.presentation("3400935957849")?.cip13)
    }

    @Test
    fun `un rattachement absent de la base se relit comme une ligne libre, une spécialité arrêtée se relit encore`() {
        val groupe = base.rechercher("ramipril").first().rattachement
        assertEquals(groupe, base.lire(groupe)?.rattachement)
        assertEquals("Triatec 1,25 mg", base.lire(Rattachement.Specialite("67103203"))?.libelleCourt)
        assertNull(base.lire(Rattachement.Specialite("00000000")))
        assertNull(base.lire(Rattachement.GroupeGenerique("99999")))
    }
}

/** La reconnaissance au scan, sur l'extrait de la vraie base : seuls les membres commercialisés sont substituables. */
@RunWith(RobolectricTestRunner::class)
class ReconnaissanceProduitSqliteTest {
    private val base = BaseMedicamentsSqlite { extraitDeLaVraieBase() }

    @Test
    fun `un générique scanné propose le produit, le princeps, puis les autres membres du groupe`() {
        val reconnu = base.reconnaitre("3400937253765")!!
        assertEquals("Ramipril biogaran 5 mg", reconnu.produit.nom)
        assertEquals("plaquette(s) polyamide aluminium PVC-Aluminium de 30 comprimé(s)", reconnu.produit.conditionnement)
        assertEquals(listOf("Ramipril biogaran 5 mg", "Triatec 5 mg"), reconnu.substituables.map { it.libelleCourt })
        assertEquals(listOf("Triatec 5 mg"), reconnu.princeps.map { it.libelleCourt })
    }

    @Test
    fun `une boîte d'une présentation arrêtée est reconnue, sans proposer son princeps arrêté`() {
        val reconnu = base.reconnaitre("3400936439740")!!
        assertEquals("Triatec 1,25 mg", reconnu.produit.nom)
        assertEquals("Ramipril 1,25 mg", reconnu.groupe?.libelleCourt)
        assertEquals(listOf("Triatec 1,25 mg", "Ramipril biogaran 1,25 mg"), reconnu.substituables.map { it.libelleCourt })
        assertEquals(emptyList(), reconnu.princeps)
    }

    @Test
    fun `un produit sans groupe n'a que sa spécialité`() {
        val reconnu = base.reconnaitre("3400930157930")!!
        assertNull(reconnu.groupe)
        assertEquals(listOf("Levothyrox 88 microgrammes"), reconnu.substituables.map { it.libelleCourt })
    }

    @Test
    fun `un vrai pantoprazole 20 mg scanné ne propose que le princeps encore commercialisé`() {
        val reconnu = base.reconnaitre(cip13DuCode("(01)03400939322186(17)280131(10)A1")!!)!!
        assertEquals("Pantoprazole biogaran 20 mg", reconnu.produit.nom)
        assertEquals(listOf("Inipomp 20 mg"), reconnu.princeps.map { it.libelleCourt })
        assertEquals(listOf("Pantoprazole biogaran 20 mg", "Inipomp 20 mg"), reconnu.substituables.map { it.libelleCourt })
        assertEquals(UniteLigne.COMPRIME, reconnu.specialite.unite)
    }

    @Test
    fun `un CIP13 absent de la base n'est pas reconnu`() {
        assertNull(base.reconnaitre("3400930000090"))
    }

    @Test
    fun `« Saisir à la main » trouve le Doliprane par son nom, puis ses conditionnements avec leurs unités`() {
        val doliprane = base.rechercherSpecialites("doliprane").specialites.single { it.cis == "60234100" } // en comprimés
        val conditionnements = base.presentations(doliprane.cis)

        assertTrue(conditionnements.isNotEmpty())
        assertTrue(conditionnements.all { it.cis == doliprane.cis })
        assertEquals(8, conditionnements.single { it.cip13 == "3400935955838" }.unites)
    }
}

/** Copie de l'extrait des ressources de test dans un fichier propre au test, que SQLite peut ouvrir. */
internal fun extraitDeLaVraieBase(): File {
    val fichier = File.createTempFile("extrait", ".sqlite").apply { deleteOnExit() }
    val ressource = requireNotNull(BaseMedicamentsSqliteTest::class.java.getResourceAsStream("/base-medicaments/extrait.sqlite"))
    ressource.use { entree -> fichier.outputStream().use { entree.copyTo(it) } }
    return fichier

}
