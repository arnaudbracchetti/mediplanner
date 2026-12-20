package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 15)
private val L1 = LigneId("l1")
private val L2 = LigneId("l2")
private const val CIP_10 = "3400930000069"
private const val CIP_5 = "3400930000038"

private class IdsEquivalence : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private fun ligne(id: LigneId) = LigneOrdonnance(id, "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))

private val ORDONNANCES = Ordonnances(
    listOf(Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 11, 2), "Dr Martin", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ligne(L1), ligne(L2)))),
)

private fun boite(id: String, restantes: String, produit: ProduitId = ProduitId(CIP_10), ligne: LigneId = L1, statut: StatutBoite = StatutBoite.ENTAMEE) =
    Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.parse(restantes), statut, LocalDate(2026, 12, 1))

private fun eq(cip13: String, ligne: LigneId, ratio: String) = Equivalence(ProduitId(cip13), ligne, Quantite.parse(ratio))

/** Invariant (§ Équivalence) : une boîte non vide n'est jamais affectée à une ligne sans équivalence avec son produit. */
private fun Stock.respecteInvariant(): Boolean =
    boites.filter { it.statut != StatutBoite.VIDE }.all { b -> estEquivalent(b.produit, b.ligne) }

class ModifierRatioTest {
    @Test
    fun `modifier le ratio vaut pour toutes les boîtes de ce produit sur la prescription, sans mouvement`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "1"), eq(CIP_5, L1, "1")), listOf(boite("b1", "10"), boite("b2", "30"), boite("b3", "5", ProduitId(CIP_5))))

        val resultat = stock.modifierRatio(ProduitId(CIP_10), L1, Quantite.unites(2))

        assertEquals(listOf(Effet.EquivalenceModifiee(eq(CIP_10, L1, "2"))), resultat.effets)
        assertEquals(Quantite.unites(85), resultat.stock.stockLigne(L1))
    }

    @Test
    fun `un ratio nul ou une équivalence inconnue sont refusés`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "1")), emptyList())

        assertFailsWith<IllegalStateException> { stock.modifierRatio(ProduitId(CIP_10), L1, Quantite.ZERO) }
        assertFailsWith<IllegalStateException> { stock.modifierRatio(ProduitId(CIP_10), L2, Quantite.unites(2)) }
    }
}

class PasCeMedicamentTest {
    @Test
    fun `sans boîte non vide, l'équivalence disparaît, et les boîtes vides gardent leur ancienne affectation`() {
        val vide = boite("b0", "0", statut = StatutBoite.VIDE)
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "2"), eq(CIP_5, L1, "1")), listOf(vide))

        val resultat = stock.supprimerEquivalence(ProduitId(CIP_10), L1)

        assertEquals(listOf(Effet.EquivalenceSupprimee(ProduitId(CIP_10), L1)), resultat.effets)
        assertEquals(listOf(eq(CIP_5, L1, "1")), resultat.stock.equivalences)
        assertEquals(listOf(vide), resultat.stock.boites)
    }

    @Test
    fun `la suppression est refusée tant qu'il reste une boîte non vide de ce produit sur la prescription`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "2")), listOf(boite("b1", "4")))

        assertEquals(listOf(boite("b1", "4")), stock.boitesARegler(ProduitId(CIP_10), L1))
        assertFailsWith<IllegalStateException> { stock.supprimerEquivalence(ProduitId(CIP_10), L1) }
    }

    @Test
    fun `« Sortir du stock » vide la boîte par un ajustement « autre », et la dernière boîte emporte l'équivalence`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "2")), listOf(boite("b1", "4"), boite("b2", "30", statut = StatutBoite.FERMEE)))
        val ids = IdsEquivalence()

        val premiere = stock.reglerPasCeMedicament(BoiteId("b1"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, ids)

        val videe = boite("b1", "0", statut = StatutBoite.VIDE).copy(videeLe = MAINTENANT.date)
        assertEquals(
            listOf(
                Effet.BoiteModifiee(videe),
                Effet.MouvementAjoute(Mouvement(MouvementId("m1"), BoiteId("b1"), L1, MAINTENANT, TypeMouvement.AJUSTEMENT, Quantite.parse("-4"), RaisonAjustement.AUTRE, "pas ce médicament")),
            ),
            premiere.effets,
        )
        assertTrue(premiere.stock.estEquivalent(ProduitId(CIP_10), L1))

        val derniere = premiere.stock.reglerPasCeMedicament(BoiteId("b2"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, ids)

        assertEquals(Effet.EquivalenceSupprimee(ProduitId(CIP_10), L1), derniere.effets.last())
        assertEquals(emptyList(), derniere.stock.equivalences)
        assertTrue(derniere.stock.respecteInvariant())
    }

    @Test
    fun `« Changer de prescription » réaffecte la boîte, et l'invariant tient à chaque étape`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "2"), eq(CIP_5, L1, "1")), listOf(boite("b1", "4"), boite("b2", "6"), boite("b3", "8", ProduitId(CIP_5))))
        val ids = IdsEquivalence()

        val premiere = stock.reglerPasCeMedicament(
            BoiteId("b1"), ReglementBoite.ChangerDePrescription(Affectation.Manuelle(L2, Quantite.unites(2))), ORDONNANCES, MAINTENANT, ids,
        )
        assertTrue(premiere.stock.respecteInvariant())
        assertTrue(premiere.stock.estEquivalent(ProduitId(CIP_10), L1))

        val derniere = premiere.stock.reglerPasCeMedicament(
            BoiteId("b2"), ReglementBoite.ChangerDePrescription(Affectation.Memorisee(L2)), ORDONNANCES, MAINTENANT, ids,
        )

        assertEquals(listOf(eq(CIP_5, L1, "1"), eq(CIP_10, L2, "2")), derniere.stock.equivalences)
        assertEquals(listOf(L2, L2, L1), derniere.stock.boites.map { it.ligne })
        assertEquals(Quantite.unites(20), derniere.stock.stockLigne(L2))
        assertTrue(derniere.stock.respecteInvariant())
    }

    @Test
    fun `une boîte vide n'est pas à régler`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "2")), listOf(boite("b1", "0", statut = StatutBoite.VIDE)))

        assertFailsWith<IllegalStateException> {
            stock.reglerPasCeMedicament(BoiteId("b1"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, IdsEquivalence())
        }
    }

    @Test
    fun `une boîte vide d'un produit qui ne compte plus pour la prescription ne se remet pas en stock`() {
        val stock = Stock(emptyList(), listOf(eq(CIP_10, L1, "2")), listOf(boite("b1", "4")))
        val sortie = stock.reglerPasCeMedicament(BoiteId("b1"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, IdsEquivalence())

        assertFalse(sortie.stock.peutAjuster(BoiteId("b1"), RaisonAjustement.INVENTAIRE, Quantite.unites(4)))
        assertFailsWith<IllegalStateException> {
            sortie.stock.ajuster(BoiteId("b1"), RaisonAjustement.INVENTAIRE, Quantite.unites(4), null, MAINTENANT, IdsEquivalence())
        }
        assertTrue(sortie.stock.respecteInvariant())
    }
}
