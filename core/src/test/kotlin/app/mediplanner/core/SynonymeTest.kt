package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Taper « aspirine » : les entrées sans laboratoire de l'acide acétylsalicylique, trouvées par son synonyme ANSM. */
class SynonymeTest {
    private val base = BaseMedicamentsEnMemoire.aspirine()

    @Test
    fun `un synonyme propose les groupes et dénominations communes de la substance, sans les génériques qui portent ce nom`() {
        assertEquals(
            listOf("Acide acetylsalicylique 75 mg", "Acide acétylsalicylique 100 mg", "Acide acétylsalicylique 500 mg", "Kardegic 75 mg"),
            base.rechercher("aspirine").map { it.libelleCourt },
        )
    }

    @Test
    fun `le nom du laboratoire tapé après le synonyme retrouve le générique`() {
        assertEquals(listOf("Aspirine upsa 500 mg"), base.rechercher("aspirine upsa").map { it.libelleCourt })
        assertEquals(listOf("Aspirine protect 100 mg"), base.rechercher("aspi prot").map { it.libelleCourt })
    }

    @Test
    fun `une entrée trouvée par un synonyme le dit, pas une entrée trouvée par son nom officiel`() {
        assertEquals(listOf("aspirine", "aspirine", "aspirine", null), base.rechercher("aspirine").map { it.synonyme })
        assertEquals(listOf(null, null, null), base.rechercher("acide").take(3).map { it.synonyme })
    }

    @Test
    fun `la ligne créée depuis une entrée trouvée par un synonyme porte le nom officiel`() {
        val ligne = BrouillonLigne.depuis(base.rechercher("aspirine 100").single())
        assertEquals("Acide acétylsalicylique 100 mg", ligne.libelle)
        assertEquals(Rattachement.DenominationCommune("acetylsalicylique acide 100 mg / comprime"), ligne.rattachement)
    }

    @Test
    fun `une marque de la dénomination commune reste proposée par son nom`() {
        assertEquals(listOf("Aspro 500 mg"), base.rechercher("aspro").map { it.libelleCourt })
    }

    @Test
    fun `une boîte d'Aspirine Upsa scannée propose la dénomination commune, présélectionnée, puis la marque, sans les autres Aspirine`() {
        val reconnu = base.reconnaitre(CIP_ASPIRINE_UPSA)!!
        assertEquals(listOf("Acide acétylsalicylique 500 mg", "Aspro 500 mg"), reconnu.choix("").map { it.libelleCourt })
        assertEquals("Acide acétylsalicylique 500 mg", reconnu.preselection.libelleCourt)
        assertEquals(listOf("Aspirine arrow 500 mg"), reconnu.choix("aspirine arr").map { it.libelleCourt })
        assertEquals(listOf("Aspirine upsa 500 mg"), reconnu.choix("upsa").map { it.libelleCourt })
    }

    @Test
    fun `une boîte de la marque scannée reste présélectionnée`() {
        assertEquals("Aspro 500 mg", base.reconnaitre(CIP_ASPRO)!!.preselection.libelleCourt)
    }
}
