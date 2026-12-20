package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Le scan d'une boîte pendant la saisie d'une ligne, pour une composition sans groupe générique mais avec une dénomination commune. */
class ScanDenominationCommuneTest {
    private val base = BaseMedicamentsEnMemoire(
        specialites = listOf(
            SpecialiteFaux("70001", "DOLIPRANE 1000 mg, comprimé", listOf("paracétamol")),
            SpecialiteFaux("70002", "PARACETAMOL ARROW 1 g, comprimé", listOf("paracétamol")),
            SpecialiteFaux("70003", "PARACETAMOL BIOGARAN 1 g, comprimé", listOf("paracétamol")),
            SpecialiteFaux("70011", "EFFERALGAN 1 g, comprimé", listOf("paracétamol")),
            SpecialiteFaux("70012", "PARACETAMOL TEVA 1 g, comprimé", listOf("paracétamol"), commercialisee = false),
            SpecialiteFaux("60005", "LEVOTHYROX 75 microgrammes, comprimé sécable", listOf("lévothyroxine sodique")),
        ),
        groupes = emptyList(),
        presentations = listOf(
            PresentationFaux(CIP_DOLIPRANE, "70001", "plaquette(s) de 8 comprimé(s)", 8),
            PresentationFaux(CIP_PARACETAMOL_BIOGARAN, "70003", "plaquette(s) de 8 comprimé(s)", 8),
            PresentationFaux(CIP_LEVOTHYROX, "60005", "plaquette(s) PVC aluminium de 30 comprimé(s)", null),
        ),
        denominations = listOf(
            DenominationCommuneFaux(
                "paracetamol 1000 mg / comprime",
                "Paracétamol 1 g",
                UniteLigne.COMPRIME,
                listOf("70001", "70002", "70003", "70011", "70012"),
            ),
        ),
    )
    private val paracetamol1g = DenominationCommune("paracetamol 1000 mg / comprime", "Paracétamol 1 g", UniteLigne.COMPRIME)

    @Test
    fun `le produit reconnu porte sa dénomination commune`() {
        assertEquals(paracetamol1g, base.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!.denomination)
        assertEquals(paracetamol1g, base.reconnaitre(CIP_DOLIPRANE)!!.denomination)
        assertEquals(null, base.reconnaitre(CIP_LEVOTHYROX)!!.denomination)
    }

    @Test
    fun `une boîte de générique de laboratoire propose la dénomination commune, présélectionnée, puis les marques`() {
        val reconnu = base.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!
        assertEquals(listOf("Paracétamol 1 g", "Doliprane 1000 mg", "Efferalgan 1 g"), reconnu.choix("").map { it.libelleCourt })
        assertEquals<EntreeMedicament>(paracetamol1g, reconnu.preselection)
    }

    @Test
    fun `une boîte de marque propose aussi la dénomination commune en tête, mais la marque scannée est présélectionnée`() {
        val reconnu = base.reconnaitre(CIP_DOLIPRANE)!!
        assertEquals(listOf("Paracétamol 1 g", "Doliprane 1000 mg", "Efferalgan 1 g"), reconnu.choix("").map { it.libelleCourt })
        assertEquals<EntreeMedicament?>(base.specialite("70001"), reconnu.preselection)
    }

    @Test
    fun `les génériques de laboratoire n'apparaissent que si le filtre contient le nom du laboratoire`() {
        val reconnu = base.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!
        assertEquals(listOf("Paracétamol 1 g"), reconnu.choix("parac 1").map { it.libelleCourt })
        assertEquals(listOf("Paracetamol biogaran 1 g"), reconnu.choix("paracetamol bio").map { it.libelleCourt })
        assertEquals(listOf("Paracetamol arrow 1 g"), reconnu.choix("ARROW").map { it.libelleCourt })
        assertEquals(listOf("Doliprane 1000 mg"), reconnu.choix("doli").map { it.libelleCourt })
        assertEquals(emptyList(), reconnu.choix("teva"))
    }

    @Test
    fun `choisir la dénomination commune crée une ligne rattachée à elle, avec son libellé court et son unité`() {
        val reconnu = base.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!
        val brouillon = BrouillonLigne.depuisProduit(reconnu)
        assertEquals("Paracétamol 1 g", brouillon.libelle)
        assertEquals(UniteLigne.COMPRIME, brouillon.unite)
        assertEquals<Rattachement?>(Rattachement.DenominationCommune("paracetamol 1000 mg / comprime"), brouillon.rattachement)
        assertEquals(reconnu.produit, brouillon.produitScanne)
    }

    @Test
    fun `on peut aussi choisir une marque ou un autre générique de la dénomination commune, mais rien d'autre`() {
        val reconnu = base.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!
        assertEquals<Rattachement?>(Rattachement.Specialite("70001"), BrouillonLigne.depuisProduit(reconnu, base.specialite("70001")!!).rattachement)
        assertEquals<Rattachement?>(Rattachement.Specialite("70002"), BrouillonLigne.depuisProduit(reconnu, base.specialite("70002")!!).rattachement)
        assertFailsWith<IllegalArgumentException> { BrouillonLigne.depuisProduit(reconnu, base.specialite("60005")!!) }
    }

    @Test
    fun `une composition sans groupe ni dénomination commune ne propose qu'elle-même`() {
        val reconnu = base.reconnaitre(CIP_LEVOTHYROX)!!
        assertEquals(listOf("Levothyrox 75 microgrammes"), reconnu.choix("").map { it.libelleCourt })
        assertEquals<EntreeMedicament>(reconnu.specialite, reconnu.preselection)
    }

    @Test
    fun `la reconnaissance au Stock ne change pas, la boîte n'a pas d'autre substituable qu'elle-même`() {
        assertEquals(listOf("Paracetamol biogaran 1 g"), base.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!.substituables.map { it.libelleCourt })
    }

    private companion object {
        const val CIP_DOLIPRANE = "3400930000106"
        const val CIP_PARACETAMOL_BIOGARAN = "3400930000113"
    }
}
