package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CIP_PARACETAMOL_BIOGARAN = "3400930000113"
private const val CIP_LEVOTHYROX_88 = "3400930000120"

/** Le paracétamol du faux, avec une boîte de Paracetamol Biogaran 1 g (dénomination commune « Paracétamol 1 g », comprimé) à scanner. */
private val PARACETAMOL = object : BaseMedicaments by BaseMedicamentsEnMemoire.paracetamol() {
    override fun presentation(cip13: String) =
        if (cip13 == CIP_PARACETAMOL_BIOGARAN) Presentation(cip13, "70003", "plaquette(s) de 8 comprimé(s)", 8) else null
}

private fun ligne(id: String, libelle: String, rattachement: Rattachement? = null) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), rattachement = rattachement)

private fun traitement(vararg lignes: LigneOrdonnance) = Ordonnances(
    listOf(
        Ordonnance(
            OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)),
            StatutOrdonnance.ACTIVE, lignes.toList(),
        ),
    ),
)

private val VIDE = Stock(emptyList(), emptyList(), emptyList())

class ProbableParDenominationCommuneTest {
    private val biogaran = PARACETAMOL.reconnaitre(CIP_PARACETAMOL_BIOGARAN)!!.produit
    private val kardegic = ligne("l1", "Kardégic 75 mg")
    private val paracetamol1g = ligne("l2", "Paracétamol 1 g", Rattachement.DenominationCommune("paracetamol 1000 mg / comprime"))
    private val doliprane1000 = ligne("l3", "Doliprane 1000 mg", Rattachement.Specialite("70001"))

    @Test
    fun `une prescription rattachée à la dénomination commune du produit, ou à une de ses spécialités, est probable, en tête`() {
        val liste = traitement(kardegic, paracetamol1g, doliprane1000).prescriptionsARattacher(biogaran, PARACETAMOL)

        assertEquals(listOf(paracetamol1g.id to true, doliprane1000.id to true, kardegic.id to false), liste.map { it.ligne.id to it.probable })
    }

    @Test
    fun `la boîte n'est rangée d'office sur aucune d'elles, la rangée reste sans prescription, avec une prescription probable`() {
        val lecture = BrouillonEntree().boiteLue(CIP_PARACETAMOL_BIOGARAN, VIDE, traitement(paracetamol1g, doliprane1000), PARACETAMOL)

        val rangee = (lecture as LectureBoite.Ajoutee).brouillon.rangees.single()
        assertEquals(Affectation.Aucune(prescriptionProbable = true), rangee.affectation)
        assertFalse(lecture.brouillon.peutValider)
    }

    @Test
    fun `choisie à la main, une prescription de la dénomination commune demande le ratio, comme toute prescription non reconnue`() {
        assertEquals(Affectation.Manuelle(paracetamol1g.id, Quantite.unites(1)), VIDE.affectationPour(biogaran, paracetamol1g, PARACETAMOL))
        assertEquals(Affectation.Manuelle(doliprane1000.id, Quantite.unites(1)), VIDE.affectationPour(biogaran, doliprane1000, PARACETAMOL))
    }

    @Test
    fun `la règle « le médicament prescrit » ne change pas, une prescription de la dénomination commune reçoit un équivalent`() {
        assertFalse(PARACETAMOL.estLeMedicamentPrescrit(biogaran, paracetamol1g))
        assertFalse(PARACETAMOL.estLeMedicamentPrescrit(biogaran, doliprane1000))
        assertTrue(PARACETAMOL.estLeMedicamentPrescrit(biogaran, ligne("l4", "Paracétamol Biogaran 1 g", Rattachement.Specialite("70003"))))
    }

    @Test
    fun `deux sels d'une même dénomination commune la rendent probable, même sans substance commune`() {
        val base = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("80001", "LEVOTHYROX 88 microgrammes, comprimé sécable", listOf("lévothyroxine sodique")),
                SpecialiteFaux("80002", "THYROFIX 88 microgrammes, comprimé", listOf("lévothyroxine sodique anhydre")),
            ),
            groupes = emptyList(),
            presentations = listOf(PresentationFaux(CIP_LEVOTHYROX_88, "80001", "plaquette(s) de 30 comprimé(s)", 30)),
            denominations = listOf(DenominationCommuneFaux("levothyroxine 88 µg / comprime", "Lévothyroxine 88 µg", UniteLigne.COMPRIME, listOf("80001", "80002"))),
        )
        val levothyrox = base.reconnaitre(CIP_LEVOTHYROX_88)!!.produit
        val thyrofix = ligne("l5", "Thyrofix 88 µg", Rattachement.Specialite("80002"))

        val liste = traitement(thyrofix).prescriptionsARattacher(levothyrox, base)

        assertEquals(listOf(thyrofix.id to true), liste.map { it.ligne.id to it.probable })
    }
}
