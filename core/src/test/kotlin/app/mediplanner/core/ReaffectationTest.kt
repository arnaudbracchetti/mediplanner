package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 15)

private class IdsReaffectation : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private fun ligne(id: String, libelle: String, rattachement: Rattachement? = null) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), rattachement = rattachement)

private val RAMIPRIL_5 = ligne("l1", "Ramipril 5 mg")
private val RAMIPRIL_5_BIS = ligne("l2", "Ramipril 5 mg")
private val KARDEGIC = ligne("l3", "Kardégic 75 mg")
private val ARCHIVEE = ligne("l9", "Ramipril 5 mg")

private val ORDONNANCES = Ordonnances(
    listOf(
        Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 11, 2), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL_5, KARDEGIC)),
        Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL_5_BIS)),
        Ordonnance(OrdonnanceId("o0"), LocalDate(2026, 6, 1), "Dr Martin", Nature.Ponctuelle(null), StatutOrdonnance.ARCHIVEE, listOf(ARCHIVEE)),
    ),
)

private const val CIP_10 = "3400930000069"
private val RAMIPRIL_10 = Produit(CIP_10, "Ramipril Arrow 10 mg", "30 comprimé(s)", 30)

private fun boite(id: String, ligne: LigneId, restantes: String = "30", statut: StatutBoite = StatutBoite.FERMEE, produit: ProduitId = ProduitId(CIP_10)) =
    Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.parse(restantes), statut, LocalDate(2026, 12, 1))

private fun equivalence(ligne: LigneOrdonnance, ratio: String, produit: ProduitId = ProduitId(CIP_10)) = Equivalence(produit, ligne.id, Quantite.parse(ratio))

private fun reaffectation(boite: String, de: LigneId, vers: LigneId) =
    Mouvement(MouvementId("m1"), BoiteId(boite), de, MAINTENANT, TypeMouvement.REAFFECTATION, Quantite.ZERO, vers = vers)

class ReaffectationTest {
    @Test
    fun `une boîte passe sur une prescription déjà équivalente, unités inchangées, avec un mouvement de réaffectation`() {
        val b = boite("b1", RAMIPRIL_5.id, "12")
        val stock = Stock(listOf(RAMIPRIL_10), listOf(equivalence(RAMIPRIL_5, "2"), equivalence(RAMIPRIL_5_BIS, "2")), listOf(b))

        val resultat = stock.reaffecter(b.id, Affectation.Memorisee(RAMIPRIL_5_BIS.id), ORDONNANCES, MAINTENANT, IdsReaffectation())

        val apres = b.copy(ligne = RAMIPRIL_5_BIS.id)
        assertEquals(listOf(apres), resultat.stock.boites)
        assertEquals(
            listOf(Effet.BoiteModifiee(apres), Effet.MouvementAjoute(reaffectation("b1", RAMIPRIL_5.id, RAMIPRIL_5_BIS.id))),
            resultat.effets,
        )
        assertEquals(Quantite.ZERO, resultat.stock.stockLigne(RAMIPRIL_5.id))
        assertEquals(Quantite.unites(24), resultat.stock.stockLigne(RAMIPRIL_5_BIS.id))
    }

    @Test
    fun `vers une prescription sans équivalence, l'équivalence est créée avec le ratio de la phrase`() {
        val b = boite("b1", RAMIPRIL_5.id, "12")
        val stock = Stock(listOf(RAMIPRIL_10), listOf(equivalence(RAMIPRIL_5, "2")), listOf(b))

        val resultat = stock.reaffecter(b.id, Affectation.Manuelle(RAMIPRIL_5_BIS.id, Quantite.parse("2")), ORDONNANCES, MAINTENANT, IdsReaffectation())

        assertEquals(Effet.EquivalenceCreee(equivalence(RAMIPRIL_5_BIS, "2")), resultat.effets.first())
        assertEquals(listOf(equivalence(RAMIPRIL_5, "2"), equivalence(RAMIPRIL_5_BIS, "2")), resultat.stock.equivalences)
        assertEquals(Quantite.unites(24), resultat.stock.stockLigne(RAMIPRIL_5_BIS.id))
    }

    @Test
    fun `une boîte vide, une prescription hors du traitement ou un ratio vide sont refusés`() {
        val vide = boite("b0", RAMIPRIL_5.id, "0", StatutBoite.VIDE)
        val b = boite("b1", RAMIPRIL_5.id)
        val stock = Stock(listOf(RAMIPRIL_10), listOf(equivalence(RAMIPRIL_5, "2"), equivalence(ARCHIVEE, "2")), listOf(vide, b))
        val ids = IdsReaffectation()

        assertFailsWith<IllegalStateException> { stock.reaffecter(vide.id, Affectation.Manuelle(KARDEGIC.id, Quantite.unites(1)), ORDONNANCES, MAINTENANT, ids) }
        assertFailsWith<IllegalStateException> { stock.reaffecter(b.id, Affectation.Memorisee(ARCHIVEE.id), ORDONNANCES, MAINTENANT, ids) }
        assertFailsWith<IllegalStateException> { stock.reaffecter(b.id, Affectation.Manuelle(KARDEGIC.id, null), ORDONNANCES, MAINTENANT, ids) }
        assertFailsWith<IllegalStateException> { stock.reaffecter(b.id, Affectation.Manuelle(KARDEGIC.id, Quantite.ZERO), ORDONNANCES, MAINTENANT, ids) }
    }

    @Test
    fun `la prescription choisie dans la feuille garde son équivalence, prend un générique à 1, ou demande le ratio prérempli`() {
        val base = BaseMedicamentsEnMemoire.demo()
        val biogaran = checkNotNull(base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)).produit
        val groupe = ligne("l4", "Ramipril 5 mg", Rattachement.GroupeGenerique("101"))
        val stock = Stock(listOf(RAMIPRIL_10, biogaran), listOf(equivalence(RAMIPRIL_5, "2")), emptyList())

        assertEquals(Affectation.Memorisee(RAMIPRIL_5.id), stock.affectationPour(RAMIPRIL_10, RAMIPRIL_5, base))
        assertEquals(Affectation.Generique(groupe.id), stock.affectationPour(biogaran, groupe, base))
        assertEquals(Affectation.Manuelle(RAMIPRIL_5_BIS.id, Quantite.unites(2)), stock.affectationPour(RAMIPRIL_10, RAMIPRIL_5_BIS, base))
        val sansDosage = ligne("l5", "Tensio")
        assertEquals(Affectation.Manuelle(sansDosage.id, Quantite.unites(1)), stock.affectationPour(RAMIPRIL_10, sansDosage, base))
    }
}
