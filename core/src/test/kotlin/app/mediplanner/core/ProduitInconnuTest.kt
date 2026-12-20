package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 19, 10, 30)
private val BASE = BaseMedicamentsEnMemoire.demo()

/** Identifiants prévisibles : b1, b2... pour les boîtes, m1... pour les mouvements, interne-1... pour les produits hors base. */
private class IdsInconnu : Identifiants {
    var n = 0
    override fun ordonnance() = OrdonnanceId("o${++n}")
    override fun ligne() = LigneId("l${++n}")
    override fun boite() = BoiteId("b${++n}")
    override fun mouvement() = MouvementId("m${++n}")
    override fun produit() = ProduitId("interne-${++n}")
}

private val L_TAHOR = LigneOrdonnance(LigneId("l1"), "Tahor 20 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val ORDONNANCES = Ordonnances(
    listOf(
        Ordonnance(
            OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)),
            StatutOrdonnance.ACTIVE, listOf(L_TAHOR),
        ),
    ),
)
private val VIDE = Stock(emptyList(), emptyList(), emptyList())

/** Data Matrix d'une boîte que la base médicaments ne connaît pas : GTIN, péremption, lot, série. */
private const val CODE_INCONNU = "(01)0${CIP_INCONNU}(17)280430(10)K77(21)S1"
private val LU_INCONNU = CodeBoite(CIP_INCONNU, serie = "S1", lot = "K77", peremption = LocalDate(2028, 4, 30))

class ProduitInconnuTest {
    private fun lire(brouillon: BrouillonEntree = BrouillonEntree(), texte: String = CODE_INCONNU, stock: Stock = VIDE) =
        brouillon.boiteLue(texte, stock, ORDONNANCES, BASE) as LectureBoite.Ajoutee

    @Test
    fun `une boîte au CIP13 valide que la base ne connaît pas entre comme produit inconnu, à compléter, avec son numéro de série, son lot et sa péremption`() {
        val rangee = lire().brouillon.rangees.single()

        assertEquals(Produit(CIP_INCONNU, "", "", null), rangee.produit)
        assertTrue(rangee.aCompleter)
        assertEquals(listOf(LU_INCONNU), rangee.codes)
        assertEquals(null, rangee.unitesParBoite)
        assertFalse(rangee.complete)
    }

    @Test
    fun `le produit inconnu bloque « Entrer en stock » tant qu'il n'a ni nom, ni unités, ni prescription`() {
        val lu = lire().brouillon
        val unites = lu.avecUnitesParBoite(0, 28)
        val nomme = unites.avecNom(0, "Tahor 20 mg")
        val rattache = nomme.rattacher(0, L_TAHOR, VIDE, BASE)

        assertFalse(unites.peutValider)
        assertTrue(unites.rangees.single().nomARemplir)
        assertFalse(nomme.peutValider)
        assertFalse(nomme.rangees.single().nomARemplir)
        assertEquals(Affectation.Manuelle(L_TAHOR.id, Quantite.unites(1)), rattache.rangees.single().affectation)
        assertTrue(rattache.peutValider)
        assertFalse(rattache.avecNom(0, "  ").peutValider)
    }

    @Test
    fun `le nom tapé vaut pour toutes les boîtes du produit inconnu, même celle sortie comme entamée`() {
        val deux = lire(lire().brouillon, "(01)0${CIP_INCONNU}(21)S2").brouillon.entamer(0)

        val nomme = deux.avecNom(1, "Tahor 20 mg")

        assertEquals(listOf("Tahor 20 mg", "Tahor 20 mg"), nomme.rangees.map { it.produit.nom })
        assertEquals(listOf(true, true), nomme.rangees.map { it.aCompleter })
    }

    @Test
    fun `une boîte de plus du produit inconnu, quand sa seule rangée est entamée, reprend le nom déjà tapé`() {
        val nomme = lire().brouillon.entamer(0).avecNom(0, "Tahor 20 mg")

        val rangees = lire(nomme, "(01)0${CIP_INCONNU}(21)S2").brouillon.rangees

        assertEquals(listOf("Tahor 20 mg", "Tahor 20 mg"), rangees.map { it.produit.nom })
        assertEquals(listOf(true, true), rangees.map { it.aCompleter })
    }

    @Test
    fun `« Entrer en stock » crée le produit complété avec son CIP13, son nom et ses unités, et la boîte garde son code`() {
        val brouillon = lire().brouillon.avecUnitesParBoite(0, 28).avecNom(0, "Tahor 20 mg").rattacher(0, L_TAHOR, VIDE, BASE)

        val resultat = VIDE.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsInconnu())

        val tahor = Produit(CIP_INCONNU, "Tahor 20 mg", "", 28)
        assertEquals(listOf(tahor), resultat.stock.produits)
        assertTrue(Effet.ProduitCree(tahor) in resultat.effets)
        assertEquals(listOf(Equivalence(tahor.id, L_TAHOR.id, Quantite.unites(1))), resultat.stock.equivalences)
        val boite = resultat.stock.boites.single()
        assertEquals(Triple("S1", "K77", LocalDate(2028, 4, 30)), Triple(boite.serie, boite.lot, boite.peremption))
        assertEquals(Quantite.unites(28), boite.unitesInitiales)
    }

    @Test
    fun `le produit complété est retrouvé par son CIP13 aux scans suivants, sur sa prescription, sans rien à compléter`() {
        val brouillon = lire().brouillon.avecUnitesParBoite(0, 28).avecNom(0, "Tahor 20 mg").rattacher(0, L_TAHOR, VIDE, BASE)
        val stock = VIDE.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsInconnu()).stock

        val rangee = lire(texte = "(01)0${CIP_INCONNU}(21)S2", stock = stock).brouillon.rangees.single()

        assertEquals("Tahor 20 mg", rangee.produit.nom)
        assertFalse(rangee.aCompleter)
        assertEquals(Affectation.Memorisee(L_TAHOR.id), rangee.affectation)
        assertEquals(28, rangee.unitesParBoite)
        assertTrue(BrouillonEntree(listOf(rangee)).peutValider)
    }
}
