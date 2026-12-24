package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 19, 10, 30)
private val L1 = LigneId("l1")

private class IdsAjustement : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private fun boite(restantes: String, statut: StatutBoite = StatutBoite.ENTAMEE, videeLe: LocalDate? = null) =
    Boite(BoiteId("b1"), ProduitId("3400930000038"), L1, Quantite.unites(30), Quantite.parse(restantes), statut, LocalDate(2026, 12, 1), videeLe = videeLe)

private fun stock(b: Boite) = Stock(emptyList(), listOf(Equivalence(b.produit, b.ligne, Quantite.unites(1))), listOf(b))

private fun ajuster(b: Boite, raison: RaisonAjustement, quantite: String?, note: String? = null) =
    stock(b).ajuster(b.id, raison, quantite?.let(Quantite::parse), note, MAINTENANT, IdsAjustement())

private fun mouvement(raison: RaisonAjustement, variation: String, note: String? = null) =
    Mouvement(MouvementId("m1"), BoiteId("b1"), L1, MAINTENANT, TypeMouvement.AJUSTEMENT, Quantite.parse(variation), raison, note)

class AjustementTest {
    @Test
    fun `un inventaire prend le compte réel et enregistre l'écart`() {
        val resultat = ajuster(boite("12,5"), RaisonAjustement.INVENTAIRE, "10")

        val apres = boite("10")
        assertEquals(listOf(apres), resultat.stock.boites)
        assertEquals(
            listOf(Effet.BoiteModifiee(apres), Effet.MouvementAjoute(mouvement(RaisonAjustement.INVENTAIRE, "-2,5"))),
            resultat.effets,
        )
    }

    @Test
    fun `une perte et une casse retirent la quantité en moins`() {
        assertEquals(boite("10"), ajuster(boite("12,5"), RaisonAjustement.PERTE, "2,5").stock.boites.single())
        val casse = ajuster(boite("12,5"), RaisonAjustement.CASSE, "0,5")
        assertEquals(boite("12"), casse.stock.boites.single())
        assertEquals(Effet.MouvementAjoute(mouvement(RaisonAjustement.CASSE, "-0,5")), casse.effets.last())
    }

    @Test
    fun `jeté sort toute la boîte sans saisie, et une boîte à 0 passe en vide, datée du jour`() {
        val jetee = ajuster(boite("12,5"), RaisonAjustement.JETE, null)

        val vide = boite("0", StatutBoite.VIDE, videeLe = LocalDate(2026, 12, 19))
        assertEquals(listOf(Effet.BoiteModifiee(vide.copy(videePar = RaisonAjustement.JETE)), Effet.MouvementAjoute(mouvement(RaisonAjustement.JETE, "-12,5"))), jetee.effets)
        assertEquals(vide, ajuster(boite("12,5"), RaisonAjustement.INVENTAIRE, "0").stock.boites.single())
    }

    @Test
    fun `une boîte fermée qui baisse passe en entamée, sans mouvement d'ouverture, et recomptée pleine, elle reste fermée`() {
        val perte = ajuster(boite("30", StatutBoite.FERMEE), RaisonAjustement.PERTE, "1")

        assertEquals(boite("29"), perte.stock.boites.single())
        assertEquals(listOf(TypeMouvement.AJUSTEMENT), perte.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement.type })
        assertEquals(boite("30", StatutBoite.FERMEE), ajuster(boite("30", StatutBoite.FERMEE), RaisonAjustement.INVENTAIRE, "30").stock.boites.single())
    }

    @Test
    fun `« Remettre en stock », un inventaire sur une boîte vide la fait revenir en entamée`() {
        val vide = boite("0", StatutBoite.VIDE, videeLe = LocalDate(2026, 12, 10))

        val remise = ajuster(vide, RaisonAjustement.INVENTAIRE, "8")

        assertEquals(boite("8"), remise.stock.boites.single())
        assertEquals(Effet.MouvementAjoute(mouvement(RaisonAjustement.INVENTAIRE, "8")), remise.effets.last())
    }

    @Test
    fun `« autre » garde sa note libre, et peut faire monter une boîte`() {
        val autre = ajuster(boite("10"), RaisonAjustement.AUTRE, "14", note = "retrouvée dans le sac")

        assertEquals(boite("14"), autre.stock.boites.single())
        assertEquals(Effet.MouvementAjoute(mouvement(RaisonAjustement.AUTRE, "4", "retrouvée dans le sac")), autre.effets.last())
    }

    private fun permis(b: Boite, raison: RaisonAjustement, quantite: String?) =
        stock(b).peutAjuster(b.id, raison, quantite?.let(Quantite::parse))

    @Test
    fun `un compte réel ne dépasse jamais les unités initiales, et n'est jamais négatif`() {
        assertTrue(permis(boite("10"), RaisonAjustement.INVENTAIRE, "30"))
        assertFalse(permis(boite("10"), RaisonAjustement.INVENTAIRE, "30,5"))
        assertFalse(permis(boite("10"), RaisonAjustement.AUTRE, "-1"))
        assertFalse(permis(boite("10"), RaisonAjustement.INVENTAIRE, null))
        assertFailsWith<IllegalStateException> { ajuster(boite("10"), RaisonAjustement.INVENTAIRE, "31") }
    }

    @Test
    fun `une perte ne fait jamais monter une boîte, et plus que ce qui reste la vide sans passer sous 0`() {
        assertFalse(permis(boite("10"), RaisonAjustement.PERTE, "0"))
        assertFalse(permis(boite("10"), RaisonAjustement.CASSE, "-2"))
        assertFalse(permis(boite("10"), RaisonAjustement.PERTE, null))

        val trop = ajuster(boite("3"), RaisonAjustement.CASSE, "5")

        assertEquals(boite("0", StatutBoite.VIDE, videeLe = LocalDate(2026, 12, 19)), trop.stock.boites.single())
        assertEquals(Effet.MouvementAjoute(mouvement(RaisonAjustement.CASSE, "-3")), trop.effets.last())
    }

    @Test
    fun `une boîte vide ne se remet en stock que par un compte réel non nul`() {
        val vide = boite("0", StatutBoite.VIDE, videeLe = LocalDate(2026, 12, 10))

        assertTrue(permis(vide, RaisonAjustement.INVENTAIRE, "0,5"))
        assertFalse(permis(vide, RaisonAjustement.INVENTAIRE, "0"))
        assertFalse(permis(vide, RaisonAjustement.PERTE, "1"))
        assertFalse(permis(vide, RaisonAjustement.JETE, null))
        assertTrue(permis(boite("4"), RaisonAjustement.JETE, null))
    }

    @Test
    fun `« Annuler » efface le mouvement et rend à la boîte ses unités et son statut d'avant`() {
        val fermee = boite("30", StatutBoite.FERMEE)
        val depart = stock(fermee)
        val jetee = depart.ajuster(fermee.id, RaisonAjustement.JETE, null, null, MAINTENANT, IdsAjustement())

        val annule = jetee.stock.annuler(checkNotNull(jetee.annulation))

        assertEquals(depart, annule.stock)
        assertEquals(listOf(Effet.BoiteModifiee(fermee), Effet.MouvementEfface(MouvementId("m1"))), annule.effets)
    }
}
