package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

private val A_9H = LocalDateTime(2026, 12, 22, 9, 0)
private val MIDI = PriseId("midi")
private val L1 = LigneId("l1")
private val L2 = LigneId("l2")
private val PRODUIT = ProduitId("3400930000038")

private class IdsRendre : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("r${++m}")
    override fun produit() = error("inutile")
}

private fun boite(id: String, restantes: String, statut: StatutBoite = StatutBoite.ENTAMEE) =
    Boite(BoiteId(id), PRODUIT, L1, Quantite.unites(30), Quantite.parse(restantes), statut, LocalDate(2026, 12, 1))

private fun stock(vararg boites: Boite) = Stock(emptyList(), listOf(Equivalence(PRODUIT, L1, Quantite.unites(1))), boites.toList())

private val ResultatStock.journal get() = effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
private fun Stock.unites(id: String) = boites.single { it.id == BoiteId(id) }.unitesRestantes

class RendreUnePriseTest {
    private val ids = IdsRendre()

    @Test
    fun `les unités retournent dans chaque boîte d'où elles venaient, et la boîte vidée redevient entamée`() {
        val pris = stock(boite("a", "1"), boite("b", "30", StatutBoite.FERMEE)).prendre(L1, Quantite.unites(3), A_9H, ids, MIDI)
        assertEquals(StatutBoite.VIDE, pris.stock.boites.first().statut)

        val rendu = pris.stock.rendre(MIDI, pris.journal, A_9H, ids)

        assertEquals(listOf(boite("a", "1"), boite("b", "30")), rendu.stock.boites)
        assertEquals(
            listOf(BoiteId("a") to Quantite.unites(1), BoiteId("b") to Quantite.unites(2)),
            rendu.journal.map { it.boite to it.variation },
        )
        assertEquals(setOf(TypeMouvement.PRISE_ANNULEE to MIDI), rendu.journal.map { it.type to it.prise!! }.toSet())
    }

    @Test
    fun `une boîte recomptée entre-temps ne dépasse jamais ses unités initiales, le surplus est perdu`() {
        val pris = stock(boite("a", "10")).prendre(L1, Quantite.unites(3), A_9H, ids, MIDI)
        val recomptee = pris.stock.ajuster(BoiteId("a"), RaisonAjustement.INVENTAIRE, Quantite.unites(29), null, A_9H, ids).stock

        val rendu = recomptee.rendre(MIDI, pris.journal, A_9H, ids)

        assertEquals(Quantite.unites(30), rendu.stock.unites("a"))
        assertEquals(listOf(Quantite.unites(1)), rendu.journal.map { it.variation })
    }

    @Test
    fun `ce qui a déjà été rendu ne l'est pas une seconde fois, même quand le surplus a été perdu`() {
        val pris = stock(boite("a", "10")).prendre(L1, Quantite.unites(3), A_9H, ids, MIDI)
        val pleine = pris.stock.ajuster(BoiteId("a"), RaisonAjustement.INVENTAIRE, Quantite.unites(30), null, A_9H, ids).stock
        val rendu = pleine.rendre(MIDI, pris.journal, A_9H, ids)
        val repris = rendu.stock.prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)
        val vingt = repris.stock.ajuster(BoiteId("a"), RaisonAjustement.INVENTAIRE, Quantite.unites(20), null, A_9H, ids).stock

        val encore = vingt.rendre(MIDI, pris.journal + rendu.journal + repris.journal, A_9H, ids)

        assertEquals(Quantite.unites(21), encore.stock.unites("a"))
    }

    @Test
    fun `une boîte passée sur une autre prescription reçoit ses unités là où elle est`() {
        val pris = stock(boite("a", "10")).prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)
        val deplacee = pris.stock.copy(
            equivalences = pris.stock.equivalences + Equivalence(PRODUIT, L2, Quantite.unites(1)),
            boites = pris.stock.boites.map { it.copy(ligne = L2) },
        )
        val rendu = deplacee.rendre(MIDI, pris.journal, A_9H, ids)
        assertEquals(Quantite.unites(10), rendu.stock.stockLigne(L2))
        assertEquals(L2, rendu.journal.single().ligne)
    }

    @Test
    fun `une boîte vide dont le produit n'est plus équivalent à sa prescription ne revient pas en stock`() {
        val pris = stock(boite("a", "1")).prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)
        val rendu = pris.stock.supprimerEquivalence(PRODUIT, L1).stock.rendre(MIDI, pris.journal, A_9H, ids)
        assertEquals(StatutBoite.VIDE, rendu.stock.boites.single().statut)
        assertEquals(Quantite.ZERO, rendu.stock.unites("a"))
    }

    @Test
    fun `une boîte rapportée en pharmacie ou sortie du suivi depuis la prise ne revient pas en stock`() {
        val pris = stock(boite("a", "10")).prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)
        for (raison in listOf(RaisonAjustement.RAPPORTEE, RaisonAjustement.SORTIE_DU_SUIVI)) {
            val sortie = pris.stock.sortirHorsTraitement(listOf(BoiteId("a")), raison, Ordonnances(emptyList()), A_9H, ids).stock
            val rendu = sortie.rendre(MIDI, pris.journal, A_9H, ids)
            assertEquals(sortie.boites, rendu.stock.boites)
        }
    }

    @Test
    fun `une boîte jetée depuis la prise ne revient pas en stock, une boîte vidée par une perte si`() {
        val pris = stock(boite("a", "10")).prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)

        val jetee = pris.stock.ajuster(BoiteId("a"), RaisonAjustement.JETE, null, null, A_9H, ids).stock
        assertEquals(jetee.boites, jetee.rendre(MIDI, pris.journal, A_9H, ids).stock.boites)

        val perdue = pris.stock.ajuster(BoiteId("a"), RaisonAjustement.PERTE, Quantite.unites(9), null, A_9H, ids).stock
        assertEquals(listOf(boite("a", "1")), perdue.rendre(MIDI, pris.journal, A_9H, ids).stock.boites)
    }

    @Test
    fun `une prise notée garde sa première boîte, même vidée, et suit une correction`() {
        val pris = stock(boite("a", "1"), boite("b", "30", StatutBoite.FERMEE)).prendre(L1, Quantite.unites(3), A_9H, ids, MIDI)
        assertEquals(BoiteId("a"), pris.stock.boiteDecomptee(MIDI, L1, pris.journal)?.id)

        val rendu = pris.stock.rendre(MIDI, pris.journal, A_9H, ids)
        assertEquals(null, rendu.stock.boiteDecomptee(MIDI, L1, pris.journal + rendu.journal))

        // « a » est jetée entre-temps : la prise renotée sort de « b »
        val jetee = rendu.stock.ajuster(BoiteId("a"), RaisonAjustement.JETE, null, null, A_9H, ids).stock
        val repris = jetee.prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)
        assertEquals(BoiteId("b"), repris.stock.boiteDecomptee(MIDI, L1, pris.journal + rendu.journal + repris.journal)?.id)
    }

    @Test
    fun `la boîte décomptée ne se confond ni avec une autre prescription ni avec une autre prise`() {
        val pris = stock(boite("a", "10")).prendre(L1, Quantite.unites(1), A_9H, ids, MIDI)
        assertEquals(null, pris.stock.boiteDecomptee(MIDI, L2, pris.journal))
        assertEquals(null, pris.stock.boiteDecomptee(PriseId("soir"), L1, pris.journal))
    }
}
