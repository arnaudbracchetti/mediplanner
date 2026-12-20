package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 0)
private val BASE = BaseMedicamentsEnMemoire(emptyList(), emptyList())

private class IdsDoubleScan : Identifiants {
    var b = 0
    var m = 0
    override fun ordonnance() = error("Pas d'ordonnance ici")
    override fun ligne() = error("Pas de ligne ici")
    override fun boite() = BoiteId("b${++b}")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private val RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
private val L_RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val ORDONNANCES = Ordonnances(
    listOf(Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(L_RAMIPRIL))),
)
private val STOCK = Stock(listOf(RAMIPRIL), listOf(Equivalence(RAMIPRIL.id, L_RAMIPRIL.id, Quantite.unites(1))), emptyList())

/** Data Matrix en clair d'une boîte de Ramipril, numéro de série [serie]. */
private fun datamatrix(serie: String) = "(01)03400930000038(17)280400(10)K2271(21)$serie"

private fun BrouillonEntree.lu(texte: String, stock: Stock = STOCK) = boiteLue(texte, stock, ORDONNANCES, BASE)
private fun BrouillonEntree.ajoute(texte: String, stock: Stock = STOCK) = (lu(texte, stock) as LectureBoite.Ajoutee).brouillon

class DoubleScanTest {
    @Test
    fun `chaque boîte entre en stock avec le numéro de série, le lot et la péremption de son code, jamais demandés`() {
        val brouillon = BrouillonEntree().ajoute(datamatrix("S1")).ajoute(datamatrix("S2")).ajoute("3400930000038")

        val boites = STOCK.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsDoubleScan()).stock.boites

        assertEquals(listOf("S1", "S2", null), boites.map { it.serie })
        assertEquals(listOf("K2271", "K2271", null), boites.map { it.lot })
        assertEquals(listOf(LocalDate(2028, 4, 30), LocalDate(2028, 4, 30), null), boites.map { it.peremption })
    }

    @Test
    fun `une boîte ajoutée sans code entre sans numéro de série, même entre deux boîtes scannées`() {
        val brouillon = BrouillonEntree().ajoute(datamatrix("S1")).ajouter(RAMIPRIL, L_RAMIPRIL.id).ajoute(datamatrix("S2"))

        assertEquals(listOf("S1", null, "S2"), brouillon.rangees.single().codes.map { it?.serie })
        assertEquals(listOf("S1", null), brouillon.retirerDerniereBoite(0).rangees.single().codes.map { it?.serie })
        assertEquals(listOf("S1", null, "S2"), STOCK.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsDoubleScan()).stock.boites.map { it.serie })
    }

    @Test
    fun `la même boîte scannée deux fois dans la rafale est ignorée, « déjà scannée »`() {
        val une = BrouillonEntree().ajoute(datamatrix("S1"))

        assertEquals(LectureBoite.DejaScannee, une.lu(datamatrix("S1")))
        assertEquals(2, une.ajoute(datamatrix("S2")).nombreDeBoites)
    }

    @Test
    fun `une boîte retirée du récapitulatif peut être scannée à nouveau`() {
        val retiree = BrouillonEntree().ajoute(datamatrix("S1")).ajoute(datamatrix("S2")).retirerDerniereBoite(0)

        assertEquals(2, retiree.ajoute(datamatrix("S2")).nombreDeBoites)
        assertEquals(LectureBoite.DejaScannee, retiree.lu(datamatrix("S1")))
    }

    @Test
    fun `une boîte déjà scannée est reconnue même après « Répartir » ou « Une boîte est entamée »`() {
        val trois = BrouillonEntree().ajoute(datamatrix("S1")).ajoute(datamatrix("S2")).ajoute(datamatrix("S3"))
        val entamee = trois.entamer(0)

        assertEquals(listOf(listOf("S1", "S2"), listOf("S3")), entamee.rangees.map { r -> r.codes.map { it?.serie } })
        listOf("S1", "S2", "S3").forEach { assertEquals(LectureBoite.DejaScannee, entamee.lu(datamatrix(it))) }
    }

    @Test
    fun `sans numéro de série, il n'y a pas de contrôle`() {
        val deux = BrouillonEntree().ajoute("3400930000038").ajoute("3400930000038")
        assertEquals(2, deux.nombreDeBoites)
        assertEquals(3, deux.ajoute("(01)03400930000038(10)K2271").nombreDeBoites)
    }

    private fun boite(serie: String?, statut: StatutBoite, produit: ProduitId = RAMIPRIL.id) = Boite(
        BoiteId("b9"), produit, L_RAMIPRIL.id, Quantite.unites(30),
        if (statut == StatutBoite.VIDE) Quantite.ZERO else Quantite.unites(12), statut,
        entreeLe = LocalDate(2026, 11, 3), videeLe = LocalDate(2026, 12, 2).takeIf { statut == StatutBoite.VIDE }, serie = serie,
    )

    @Test
    fun `une boîte non vide de même CIP13 et même numéro de série déjà en stock est refusée, avec sa date d'entrée`() {
        listOf(StatutBoite.FERMEE, StatutBoite.ENTAMEE).forEach { statut ->
            val enStock = boite("S1", statut)
            val stock = STOCK.copy(boites = listOf(enStock))

            assertEquals(LectureBoite.DejaEnStock(enStock), BrouillonEntree().lu(datamatrix("S1"), stock))
            assertEquals(LocalDate(2026, 11, 3), (BrouillonEntree().lu(datamatrix("S1"), stock) as LectureBoite.DejaEnStock).boite.entreeLe)
        }
    }

    @Test
    fun `une autre boîte du même produit, ou le même numéro de série sur un autre produit, n'est pas refusée`() {
        val stock = STOCK.copy(boites = listOf(boite("S1", StatutBoite.FERMEE), boite("S2", StatutBoite.FERMEE, produit = ProduitId("3400930000014"))))

        assertEquals(1, BrouillonEntree().ajoute(datamatrix("S2"), stock).nombreDeBoites)
    }

    @Test
    fun `une boîte vidée de même CIP13 et même numéro de série est signalée, sans entrer dans le récapitulatif`() {
        val vide = boite("S1", StatutBoite.VIDE)

        val lecture = BrouillonEntree().lu(datamatrix("S1"), STOCK.copy(boites = listOf(vide)))

        assertEquals(LectureBoite.Videe(vide, RAMIPRIL, peutRevenir = true), lecture)
    }

    @Test
    fun `une boîte vidée ne peut pas revenir sur une prescription sortie du traitement ou sans équivalence avec son produit`() {
        val vide = boite("S1", StatutBoite.VIDE)
        val sansEquivalence = STOCK.copy(equivalences = emptyList(), boites = listOf(vide))
        val retiree = Ordonnances(ORDONNANCES.liste.map { o -> o.copy(lignes = o.lignes.map { it.copy(retireeLe = LocalDate(2026, 12, 10)) }) })

        assertEquals(LectureBoite.Videe(vide, RAMIPRIL, peutRevenir = false), BrouillonEntree().lu(datamatrix("S1"), sansEquivalence))
        assertEquals(LectureBoite.Videe(vide, RAMIPRIL, peutRevenir = false), BrouillonEntree().boiteLue(datamatrix("S1"), STOCK.copy(boites = listOf(vide)), retiree, BASE))
    }

    @Test
    fun `« Remettre en stock » met la boîte vidée dans le récapitulatif, sur sa prescription, en attendant ce qu'il en reste`() {
        val vide = boite("S1", StatutBoite.VIDE)
        val stock = STOCK.copy(boites = listOf(vide))

        val brouillon = BrouillonEntree().ajoute(datamatrix("S0"), stock).remettre(vide, RAMIPRIL)

        val remise = brouillon.rangees.last()
        assertEquals(vide.id, remise.remise)
        assertEquals(L_RAMIPRIL.id, remise.ligne)
        assertEquals(listOf(1, 30), listOf(remise.nombre, remise.unitesParBoite))
        assertTrue(remise.entamee)
        assertEquals(2, brouillon.nombreDeBoites)
        assertFalse(brouillon.peutValider)
        assertEquals(LectureBoite.DejaScannee, brouillon.lu(datamatrix("S1"), stock))
        assertEquals(2, brouillon.ajoute("3400930000038", stock).rangees.size)
    }

    @Test
    fun `« Entrer en stock » fait revenir la même boîte, par un inventaire, sans en créer une autre`() {
        val vide = boite("S1", StatutBoite.VIDE)
        val stock = STOCK.copy(boites = listOf(vide))
        val brouillon = BrouillonEntree().ajoute(datamatrix("S0"), stock).remettre(vide, RAMIPRIL).avecUnitesRestantes(1, 12)

        val resultat = stock.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsDoubleScan())

        val revenue = vide.copy(unitesRestantes = Quantite.unites(12), statut = StatutBoite.ENTAMEE, videeLe = null)
        assertEquals(listOf(revenue.id, BoiteId("b1")), resultat.stock.boites.map { it.id })
        assertEquals(revenue, resultat.stock.boites.first())
        val ajustement = resultat.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }.single { it.boite == vide.id }
        assertEquals(Mouvement(ajustement.id, vide.id, L_RAMIPRIL.id, MAINTENANT, TypeMouvement.AJUSTEMENT, Quantite.unites(12), RaisonAjustement.INVENTAIRE), ajustement)
        assertTrue(Effet.BoiteModifiee(revenue) in resultat.effets)
    }

    @Test
    fun `une boîte remise ne garde pas plus que ses unités initiales et ne change pas de prescription`() {
        val vide = boite("S1", StatutBoite.VIDE)
        val remise = BrouillonEntree().remettre(vide, RAMIPRIL)

        assertFalse(remise.avecUnitesRestantes(0, 31).peutValider)
        assertTrue(remise.avecUnitesRestantes(0, 30).peutValider)
        assertFalse(remise.rangees.single().peutRepartir)
        assertFailsWith<IllegalArgumentException> { remise.avecUnitesParBoite(0, 60) }
    }

    @Test
    fun `une boîte remise dont la prescription sort du traitement quitte le récapitulatif à la reprise`() {
        val remise = BrouillonEntree().ajoute(datamatrix("S0")).remettre(boite("S1", StatutBoite.VIDE), RAMIPRIL)
        val retiree = Ordonnances(ORDONNANCES.liste.map { o -> o.copy(lignes = o.lignes.map { it.copy(retireeLe = LocalDate(2026, 12, 10)) }) })

        assertEquals(listOf(null), remise.aJour(retiree, STOCK, MAINTENANT.date).rangees.map { it.remise })
    }

    @Test
    fun `une boîte en stock sans numéro de série ne refuse rien`() {
        val stock = STOCK.copy(boites = listOf(boite(null, StatutBoite.FERMEE)))
        assertEquals(1, BrouillonEntree().ajoute("3400930000038", stock).nombreDeBoites)
    }
}
