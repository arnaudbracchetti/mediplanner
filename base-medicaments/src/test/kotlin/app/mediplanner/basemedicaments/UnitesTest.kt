package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Les unités par boîte d'une présentation se calculent depuis son récipient, et restent vides quand ce n'est pas sûr. */
class UnitesTest {
    @TempDir
    lateinit var dossier: Path

    private fun unites(base: Path, cip: String): Any? =
        lire(base, "SELECT unites FROM presentation WHERE cip = '$cip'").single()[0]

    /** Unités de la boîte de Triatec quand son récipient est décrit par [recipients] (lignes sans le CIP). */
    private fun unitesSi(vararg recipients: String): Any? {
        val cas = Files.createTempDirectory(dossier, "cas")
        val jeu = JeuDeTest.copier(cas)
        JeuDeTest.remplacer(
            jeu, "recipient/data.csv",
            "3400900000021,1,1,plaquette(s) PVC-Aluminium,,30.0,,comprimé(s)\r\n",
            recipients.joinToString("") { "3400900000021,$it\r\n" },
        )
        // Le témoin Triatec attend 30 unités : il n'a pas cours quand on change sa boîte.
        val construction = JeuDeTest.construire(cas, jeu, gardeFous = JeuDeTest.GARDE_FOUS.copy(temoins = emptyList()))
        return unites(assertIs<Construction.Reussie>(construction).fichier, "3400900000021")
    }

    @Test
    fun `des sachets dosés en mg comptent autant d'unités que de sachets`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(30, unites(base, "3400900000011")) // Kardégic : 30 sachets de 153,45 mg
    }

    @Test
    fun `une plaquette de comprimés compte ses comprimés`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(30, unites(base, "3400900000021")) // Triatec : plaquette(s) de 30 comprimé(s), nombre vide
    }

    @Test
    fun `plusieurs plaquettes de comprimés comptent leurs comprimés multipliés`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(30, unites(base, "3400900000031")) // 2 plaquettes de 15 comprimés
    }

    @Test
    fun `des ampoules en ml comptent autant d'unités que d'ampoules`() {
        assertEquals(20, unitesSi("1,1,ampoule(s),20,10.0,,ml"))
    }

    @Test
    fun `un flacon unique en ml n'a pas d'unités`() {
        assertEquals(null, unitesSi("1,1,flacon(s),1,150.0,,ml")) // Toplexil sirop
        assertEquals(null, unitesSi("1,1,flacon(s),,150.0,,ml"))
    }

    @Test
    fun `une présentation à plusieurs récipients n'a pas d'unités`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(null, unites(base, "3400900000051")) // deux plaquettes de 15 comprimés décrites à part
        assertEquals(null, unitesSi("1,1,flacon(s),,4.0,,ml", "2,2,ampoule(s),,2.0,,ml")) // un kit flacon + ampoule
    }

    @Test
    fun `une présentation sans récipient n'a pas d'unités`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(null, unites(base, "3400900000061")) // Lévothyrox
    }

    @Test
    fun `une unité inconnue donne des unités vides sans faire échouer la construction`() {
        assertEquals(null, unitesSi("1,1,boîte(s),3,10.0,,bouchée(s)"))
        assertEquals(null, unitesSi("1,1,boîte(s),3,10.0,,"))
    }

    @Test
    fun `une quantité comptable absente ou non entière donne des unités vides`() {
        assertEquals(null, unitesSi("1,1,sachet(s),28,,,comprimé(s)"))
        assertEquals(null, unitesSi("1,1,plaquette(s),2,7.5,,comprimé(s)"))
    }

    @Test
    fun `une quantité comptable écrite en flottant approché est arrondie`() {
        assertEquals(28, unitesSi("1,1,plaquette(s),,27.999999046325684,,gélule(s)"))
    }
}
