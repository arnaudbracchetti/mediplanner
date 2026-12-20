package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 15)
private val L1 = LigneId("l1")
private val L2 = LigneId("l2")
private const val CIP_10 = "3400930000069"
private const val CIP_5 = "3400930000038"

private class IdsAnnuler : Identifiants {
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

private fun boite(id: String, restantes: String, produit: ProduitId = ProduitId(CIP_10)) =
    Boite(BoiteId(id), produit, L1, Quantite.unites(30), Quantite.parse(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

private fun eq(cip13: String, ligne: LigneId, ratio: String) = Equivalence(ProduitId(cip13), ligne, Quantite.parse(ratio))

private val STOCK = Stock(emptyList(), listOf(eq(CIP_5, L1, "1"), eq(CIP_10, L1, "2")), listOf(boite("b1", "4"), boite("b2", "12"), boite("b3", "8", ProduitId(CIP_5))))

/** Le même stock, à l'ordre des équivalences près : une équivalence rétablie revient en dernier, comme dans la base. */
private fun assertMemeStock(attendu: Stock, obtenu: Stock) {
    assertEquals(attendu.boites, obtenu.boites)
    assertEquals(attendu.equivalences.toSet(), obtenu.equivalences.toSet())
}

/** Annule le [resultat] obtenu depuis [STOCK] : on retrouve [STOCK], et chaque mouvement ajouté est effacé du journal. */
private fun annulerEtVerifier(resultat: ResultatStock) {
    val annule = resultat.stock.annuler(checkNotNull(resultat.annulation))
    assertMemeStock(STOCK, annule.stock)
    val ajoutes = resultat.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement.id }
    assertEquals(ajoutes, annule.effets.filterIsInstance<Effet.MouvementEfface>().map { it.mouvement })
}

class AnnulerUnGesteTest {
    @Test
    fun `annuler un changement de prescription remet la boîte à sa place et efface l'équivalence créée`() {
        val reaffectee = STOCK.reaffecter(BoiteId("b2"), Affectation.Manuelle(L2, Quantite.unites(2)), ORDONNANCES, MAINTENANT, IdsAnnuler())

        annulerEtVerifier(reaffectee)
        assertTrue(Effet.EquivalenceSupprimee(ProduitId(CIP_10), L2) in reaffectee.stock.annuler(reaffectee.annulation!!).effets)
    }

    @Test
    fun `annuler un ratio modifié rend l'ancien ratio, sans mouvement`() {
        val modifie = STOCK.modifierRatio(ProduitId(CIP_10), L1, Quantite.unites(3))

        val annule = modifie.stock.annuler(checkNotNull(modifie.annulation))

        assertEquals(listOf(Effet.EquivalenceModifiee(eq(CIP_10, L1, "2"))), annule.effets)
        assertMemeStock(STOCK, annule.stock)
    }

    @Test
    fun `annuler la sortie d'une boîte « pas ce médicament » la remet en stock`() {
        annulerEtVerifier(STOCK.reglerPasCeMedicament(BoiteId("b1"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, IdsAnnuler()))
    }

    @Test
    fun `annuler la dernière boîte réglée rétablit aussi l'équivalence, avec son ratio`() {
        val ids = IdsAnnuler()
        val premiere = STOCK.reglerPasCeMedicament(BoiteId("b1"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, ids)
        val derniere = premiere.stock.reglerPasCeMedicament(
            BoiteId("b2"), ReglementBoite.ChangerDePrescription(Affectation.Manuelle(L2, Quantite.unites(2))), ORDONNANCES, MAINTENANT, ids,
        )

        val annule = derniere.stock.annuler(checkNotNull(derniere.annulation))

        assertMemeStock(premiere.stock, annule.stock)
        assertTrue(annule.stock.estEquivalent(ProduitId(CIP_10), L1))
        assertEquals(Quantite.unites(2), annule.stock.ratio(ProduitId(CIP_10), L1))
    }

    @Test
    fun `annuler « Ce n'est pas ce médicament » sans boîte rétablit l'équivalence`() {
        val sansBoite = STOCK.copy(boites = STOCK.boites.filter { it.produit != ProduitId(CIP_10) })
        val supprimee = sansBoite.supprimerEquivalence(ProduitId(CIP_10), L1)

        val annule = supprimee.stock.annuler(checkNotNull(supprimee.annulation))

        assertEquals(listOf(Effet.EquivalenceCreee(eq(CIP_10, L1, "2"))), annule.effets)
        assertEquals(sansBoite.equivalences.toSet(), annule.stock.equivalences.toSet())
    }
}
