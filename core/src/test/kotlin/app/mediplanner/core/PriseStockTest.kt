package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

private val MAINTENANT = LocalDateTime(2026, 12, 20, 8, 0)
private val AUJOURD_HUI = LocalDate(2026, 12, 20)
private val L1 = LigneId("l1")
private const val CIP_A = "3400930000038"
private const val CIP_B = "3400930000045"

private class IdsPrise : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private fun boite(
    id: String,
    restantes: String,
    statut: StatutBoite = StatutBoite.ENTAMEE,
    entreeLe: LocalDate = LocalDate(2026, 12, 1),
    produit: ProduitId = ProduitId(CIP_A),
) = Boite(BoiteId(id), produit, L1, Quantite.unites(30), Quantite.parse(restantes), statut, entreeLe)

private fun stock(vararg boites: Boite, ratio: String = "1", ratioB: String = "1") = Stock(
    emptyList(),
    listOf(Equivalence(ProduitId(CIP_A), L1, Quantite.parse(ratio)), Equivalence(ProduitId(CIP_B), L1, Quantite.parse(ratioB))),
    boites.toList(),
)

private fun Stock.prise(dose: String): ResultatStock = prendre(L1, Quantite.parse(dose), MAINTENANT, IdsPrise())

private fun mouvement(n: Int, boite: String, type: TypeMouvement, variation: String) =
    Mouvement(MouvementId("m$n"), BoiteId(boite), L1, MAINTENANT, type, Quantite.parse(variation))

private val ResultatStock.mouvements get() = effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }

class PriseStockTest {
    @Test
    fun `une prise décompte la dose divisée par le ratio dans la boîte entamée`() {
        // 1 unité de ligne = 2 comprimés de 5 mg pour une ligne à 10 mg : ratio ½
        val resultat = stock(boite("b1", "10"), ratio = "0,5").prise("1")

        val apres = boite("b1", "8")
        assertEquals(listOf(apres), resultat.stock.boites)
        assertEquals(
            listOf(Effet.BoiteModifiee(apres), Effet.MouvementAjoute(mouvement(1, "b1", TypeMouvement.PRISE, "-2"))),
            resultat.effets,
        )
    }

    @Test
    fun `entre plusieurs boîtes entamées, la prise se fait dans celle qui contient le moins d'unités`() {
        val fermee = boite("b0", "30", StatutBoite.FERMEE, entreeLe = LocalDate(2026, 11, 1))
        val resultat = stock(fermee, boite("b1", "12"), boite("b2", "5"), boite("b3", "20")).prise("1")

        assertEquals(listOf(fermee, boite("b1", "12"), boite("b2", "4"), boite("b3", "20")), resultat.stock.boites)
    }

    @Test
    fun `sans boîte entamée, la boîte fermée entrée en premier s'ouvre d'office avec un mouvement d'ouverture`() {
        val recente = boite("b1", "30", StatutBoite.FERMEE, entreeLe = LocalDate(2026, 12, 10))
        val ancienne = boite("b2", "30", StatutBoite.FERMEE, entreeLe = LocalDate(2026, 12, 2))

        val resultat = stock(recente, ancienne).prise("1")

        val ouverte = boite("b2", "29", entreeLe = LocalDate(2026, 12, 2))
        assertEquals(listOf(recente, ouverte), resultat.stock.boites)
        assertEquals(
            listOf(
                Effet.BoiteModifiee(ouverte),
                Effet.MouvementAjoute(mouvement(1, "b2", TypeMouvement.OUVERTURE, "0")),
                Effet.MouvementAjoute(mouvement(2, "b2", TypeMouvement.PRISE, "-1")),
            ),
            resultat.effets,
        )
    }

    @Test
    fun `une boîte qui ne suffit pas passe en vide et le reste se prend dans la suivante, convertie avec son propre ratio`() {
        // b1 : 1 comprimé de 10 mg (ratio 1) ; b2, fermée, de 5 mg (ratio ½) : il manque 1 unité de ligne, soit 2 comprimés
        val entamee = boite("b1", "1")
        val fermee = boite("b2", "30", StatutBoite.FERMEE, produit = ProduitId(CIP_B))

        val resultat = stock(entamee, fermee, ratioB = "0,5").prise("2")

        val vide = entamee.copy(unitesRestantes = Quantite.ZERO, statut = StatutBoite.VIDE, videeLe = AUJOURD_HUI)
        val ouverte = boite("b2", "28", produit = ProduitId(CIP_B))
        assertEquals(listOf(vide, ouverte), resultat.stock.boites)
        assertEquals(
            listOf(
                Effet.BoiteModifiee(vide),
                Effet.MouvementAjoute(mouvement(1, "b1", TypeMouvement.PRISE, "-1")),
                Effet.BoiteModifiee(ouverte),
                Effet.MouvementAjoute(mouvement(2, "b2", TypeMouvement.OUVERTURE, "0")),
                Effet.MouvementAjoute(mouvement(3, "b2", TypeMouvement.PRISE, "-2")),
            ),
            resultat.effets,
        )
    }

    @Test
    fun `une demi-dose traverse autant de boîtes qu'il faut, en unités fractionnaires`() {
        // ratio ½ : 1,5 unité de ligne demande 3 comprimés, pris dans trois boîtes entamées, de la moins pleine à la plus pleine
        val resultat = stock(boite("b1", "1,5"), boite("b2", "1"), boite("b3", "20"), ratio = "0,5").prise("1,5")

        val vide = { b: Boite -> b.copy(unitesRestantes = Quantite.ZERO, statut = StatutBoite.VIDE, videeLe = AUJOURD_HUI) }
        assertEquals(listOf(vide(boite("b1", "1,5")), vide(boite("b2", "1")), boite("b3", "19,5")), resultat.stock.boites)
        assertEquals(
            listOf(
                mouvement(1, "b2", TypeMouvement.PRISE, "-1"),
                mouvement(2, "b1", TypeMouvement.PRISE, "-1,5"),
                mouvement(3, "b3", TypeMouvement.PRISE, "-0,5"),
            ),
            resultat.mouvements,
        )
    }

    @Test
    fun `avec un ratio en tiers, l'arrondi au millième n'ouvre pas une boîte de plus`() {
        // 3 comprimés pour une unité de ligne : ratio 0,333 ; la dose de 2 demande 6,006 comprimés, il en reste 6
        val fermee = boite("b2", "30", StatutBoite.FERMEE)

        val resultat = stock(boite("b1", "6"), fermee, ratio = "0,333").prise("2")

        assertEquals(fermee, resultat.stock.boites.last())
        assertEquals(listOf(mouvement(1, "b1", TypeMouvement.PRISE, "-6")), resultat.mouvements)
    }

    @Test
    fun `une dose qui s'arrondit à zéro comprimé n'ouvre pas de boîte`() {
        // ratio 2 : 0,001 unité de ligne fait 0,0005 comprimé, soit 0 au millième
        val fermee = boite("b1", "30", StatutBoite.FERMEE)

        assertEquals(ResultatStock(stock(fermee, ratio = "2"), emptyList()), stock(fermee, ratio = "2").prise("0,001"))
    }

    @Test
    fun `le stock ne devient jamais négatif, on décompte ce qui reste, le manque n'est pas enregistré`() {
        val resultat = stock(boite("b1", "0,5")).prise("2")

        assertEquals(
            listOf(boite("b1", "0").copy(statut = StatutBoite.VIDE, videeLe = AUJOURD_HUI)),
            resultat.stock.boites,
        )
        assertEquals(listOf(mouvement(1, "b1", TypeMouvement.PRISE, "-0,5")), resultat.mouvements)
    }

    @Test
    fun `sans boîte, la prise ne décompte rien`() {
        assertEquals(ResultatStock(stock(), emptyList()), stock().prise("1"))
    }

    @Test
    fun `une demi-dose donne des unités fractionnaires`() {
        val resultat = stock(boite("b1", "10")).prise("0,5")

        assertEquals(listOf(boite("b1", "9,5")), resultat.stock.boites)
        assertEquals(listOf(mouvement(1, "b1", TypeMouvement.PRISE, "-0,5")), resultat.mouvements)
    }
}
