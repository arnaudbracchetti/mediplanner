package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 19, 10, 30)
private val BASE = BaseMedicamentsEnMemoire(emptyList(), emptyList())

private class IdsEntree : Identifiants {
    var n = 0
    var b = 0
    var m = 0
    override fun ordonnance() = OrdonnanceId("o${++n}")
    override fun ligne() = LigneId("l${++n}")
    override fun boite() = BoiteId("b${++b}")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private val RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)

private fun ligne(id: String) =
    LigneOrdonnance(LigneId(id), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))

/** Deux ordonnances actives prescrivent le même Ramipril : le Dr Martin (l1) et le Dr Nguyen (l2). */
private val L_MARTIN = ligne("l1")
private val L_NGUYEN = ligne("l2")

private fun ordonnance(id: String, medecin: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) = Ordonnance(
    OrdonnanceId(id), LocalDate(2026, 12, 1), medecin, Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList(),
)

private val ORDONNANCES = Ordonnances(
    listOf(ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, L_MARTIN), ordonnance("o2", "Dr Nguyen", StatutOrdonnance.ACTIVE, L_NGUYEN)),
)

private val STOCK = Stock(
    produits = listOf(RAMIPRIL),
    equivalences = listOf(Equivalence(RAMIPRIL.id, L_MARTIN.id, Quantite.unites(1)), Equivalence(RAMIPRIL.id, L_NGUYEN.id, Quantite.unites(1))),
    boites = emptyList(),
)

private fun lire(brouillon: BrouillonEntree = BrouillonEntree(), stock: Stock = STOCK, ordonnances: Ordonnances = ORDONNANCES) =
    (brouillon.boiteLue(CIP_RAMIPRIL_BIOGARAN, stock, ordonnances, BASE) as LectureBoite.Ajoutee).brouillon

private fun trois() = lire(lire(lire()))

class PlusieursPrescriptionsTest {
    @Test
    fun `une fois choisie, la prescription peut encore changer parmi les prescriptions possibles`() {
        val choisie = trois().choisir(0, L_MARTIN.id, STOCK)

        val rangee = choisie.rangees.single()
        assertEquals(listOf(L_MARTIN.id, L_NGUYEN.id), rangee.candidates)
        assertEquals(Affectation.Memorisee(L_MARTIN.id), rangee.affectation)
        assertTrue(choisie.peutValider)
        assertEquals(L_NGUYEN.id, choisie.choisir(0, L_NGUYEN.id, STOCK).rangees.single().ligne)
    }

    @Test
    fun `chaque prescription possible dit les unités restantes de ce produit qui lui sont déjà affectées`() {
        fun boite(id: String, ligne: LigneId, restantes: Int, statut: StatutBoite = StatutBoite.ENTAMEE, produit: ProduitId = RAMIPRIL.id) =
            Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.unites(restantes), statut, LocalDate(2026, 12, 1))
        val stock = STOCK.copy(
            boites = listOf(
                boite("b1", L_MARTIN.id, 12),
                boite("b2", L_MARTIN.id, 30, StatutBoite.FERMEE),
                boite("b3", L_MARTIN.id, 0, StatutBoite.VIDE),
                boite("b4", L_MARTIN.id, 30, produit = ProduitId("3400930000014")),
            ),
        )

        assertEquals(Quantite.unites(42), stock.unitesDuProduit(RAMIPRIL.id, L_MARTIN.id))
        assertEquals(Quantite.ZERO, stock.unitesDuProduit(RAMIPRIL.id, L_NGUYEN.id))
    }

    @Test
    fun `« Changer de prescription » vers une autre que celles du sélecteur le fait disparaître`() {
        val autre = ligne("l3").copy(libelle = "Ramipril 10 mg")
        val choisie = trois().choisir(0, L_MARTIN.id, STOCK)

        val ailleurs = choisie.rattacher(0, autre, STOCK, BASE).rangees.single()
        val parmi = choisie.rattacher(0, L_NGUYEN, STOCK, BASE).rangees.single()

        assertEquals(autre.id, ailleurs.ligne)
        assertEquals(emptyList(), ailleurs.candidates)
        assertEquals(Affectation.Memorisee(L_NGUYEN.id), parmi.affectation)
        assertEquals(listOf(L_MARTIN.id, L_NGUYEN.id), parmi.candidates)
    }

    @Test
    fun `un produit d'une seule prescription n'a pas de sélecteur`() {
        val une = Ordonnances(listOf(ORDONNANCES.liste.first()))

        assertEquals(emptyList(), lire(ordonnances = une).rangees.single().candidates)
    }
}

class RepartirTest {
    @Test
    fun `« Répartir » sépare une rangée entre deux prescriptions, la nouvelle rangée sans présélection`() {
        val reparti = trois().choisir(0, L_MARTIN.id, STOCK).repartir(0, 1)

        val (martin, autre) = reparti.rangees
        assertEquals(2, martin.nombre)
        assertEquals(L_MARTIN.id, martin.ligne)
        assertEquals(1, autre.nombre)
        assertEquals(Affectation.AChoisir(listOf(L_MARTIN.id, L_NGUYEN.id)), autre.affectation)
        assertEquals(martin.unitesParBoite, autre.unitesParBoite)
        assertFalse(reparti.peutValider)
        assertEquals(3, reparti.nombreDeBoites)
    }

    @Test
    fun `chaque part entre sur sa prescription`() {
        val brouillon = trois().choisir(0, L_MARTIN.id, STOCK).repartir(0, 1).choisir(1, L_NGUYEN.id, STOCK)

        val boites = STOCK.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsEntree()).stock.boites

        assertEquals(listOf(L_MARTIN.id, L_MARTIN.id, L_NGUYEN.id), boites.map { it.ligne })
    }

    @Test
    fun `on ne répartit qu'une rangée de plusieurs boîtes d'un produit de plusieurs prescriptions`() {
        assertTrue(trois().rangees.single().peutRepartir)
        assertFalse(lire().rangees.single().peutRepartir)
        val une = Ordonnances(listOf(ORDONNANCES.liste.first()))
        assertFalse(lire(lire(ordonnances = une), ordonnances = une).rangees.single().peutRepartir)
    }

    @Test
    fun `une nouvelle boîte de ce produit rejoint la première rangée`() {
        val reparti = trois().repartir(0, 2)

        assertEquals(listOf(2, 2), lire(reparti).rangees.map { it.nombre })
    }
}

class BoiteEntameeTest {
    private val martin = Ordonnances(listOf(ORDONNANCES.liste.first()))
    private fun ramiprils(n: Int) = (1..n).fold(BrouillonEntree()) { b, _ -> lire(b, ordonnances = martin) }

    @Test
    fun `la boîte entamée sort dans sa propre rangée ×1, à compléter de ses unités restantes`() {
        val entamee = ramiprils(3).entamer(0)

        val (fermees, boite) = entamee.rangees
        assertEquals(2, fermees.nombre)
        assertFalse(fermees.entamee)
        assertEquals(1, boite.nombre)
        assertTrue(boite.entamee)
        assertEquals(L_MARTIN.id, boite.ligne)
        assertEquals(null, boite.unitesRestantes)
        assertFalse(entamee.peutValider)
        assertTrue(entamee.avecUnitesRestantes(1, 12).peutValider)
    }

    @Test
    fun `les unités restantes sont entre 1 et les unités par boîte`() {
        val entamee = ramiprils(1).entamer(0)

        assertEquals(1, entamee.rangees.size)
        assertFalse(entamee.avecUnitesRestantes(0, 0).peutValider)
        assertFalse(entamee.avecUnitesRestantes(0, 31).peutValider)
        assertTrue(entamee.avecUnitesRestantes(0, 30).peutValider)
    }

    @Test
    fun `elle entre entamée avec ses unités restantes, les autres entrent fermées`() {
        val brouillon = ramiprils(2).entamer(0).avecUnitesRestantes(1, 12)

        val resultat = STOCK.entrer(brouillon, martin, MAINTENANT, IdsEntree())

        val (fermee, entamee) = resultat.stock.boites
        assertEquals(StatutBoite.FERMEE, fermee.statut)
        assertEquals(Quantite.unites(30), fermee.unitesRestantes)
        assertEquals(StatutBoite.ENTAMEE, entamee.statut)
        assertEquals(Quantite.unites(30), entamee.unitesInitiales)
        assertEquals(Quantite.unites(12), entamee.unitesRestantes)
        val mouvement = resultat.effets.filterIsInstance<Effet.MouvementAjoute>().last().mouvement
        assertEquals(Quantite.unites(12), mouvement.variation)
    }

    @Test
    fun `une nouvelle boîte du produit rejoint les fermées, jamais l'entamée`() {
        assertEquals(listOf(2, 1), lire(ramiprils(2).entamer(0), ordonnances = martin).rangees.map { it.nombre })
        val seule = lire(ramiprils(1).entamer(0), ordonnances = martin)
        assertEquals(listOf(true, false), seule.rangees.map { it.entamee })
    }

    @Test
    fun `une rangée entamée ne se répartit pas et ne s'entame pas une seconde fois`() {
        val entamee = trois().entamer(0).rangees.last()

        assertFalse(entamee.peutRepartir)
        assertFalse(entamee.peutEntamer)
    }
}

class CorrectionsTest {
    @Test
    fun `« Retirer une boîte » enlève la dernière scannée, et la rangée avec sa dernière boîte`() {
        val deux = trois().retirerDerniereBoite(0)

        assertEquals(2, deux.rangees.single().nombre)
        assertEquals(emptyList(), deux.retirerDerniereBoite(0).retirerDerniereBoite(0).rangees)
    }

    @Test
    fun `« Retirer la rangée » enlève toutes ses boîtes`() {
        val reparti = trois().repartir(0, 1)

        assertEquals(listOf(2), reparti.retirerRangee(1).rangees.map { it.nombre })
    }

    @Test
    fun `le ratio tapé vaut pour toutes les rangées du produit rattachées à la main à cette prescription`() {
        val autre = ligne("l3").copy(libelle = "Ramipril 10 mg")
        val ordonnances = Ordonnances(listOf(ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, autre)))
        val vide = Stock(listOf(RAMIPRIL), emptyList(), emptyList())
        val brouillon = lire(lire(stock = vide, ordonnances = ordonnances), stock = vide, ordonnances = ordonnances)
            .rattacher(0, autre, vide, BASE)
            .entamer(0)

        val avecRatio = brouillon.avecRatio(1, Quantite.DEMI)

        assertEquals(List(2) { Affectation.Manuelle(autre.id, Quantite.DEMI) }, avecRatio.rangees.map { it.affectation })
    }
}

class RepriseTest {
    private val martinArchivee = Ordonnances(listOf(ORDONNANCES.liste[0].copy(statut = StatutOrdonnance.ARCHIVEE), ORDONNANCES.liste[1]))

    @Test
    fun `à la reprise, une rangée dont la prescription a quitté le traitement se choisit parmi celles qui restent`() {
        val brouillon = trois().choisir(0, L_MARTIN.id, STOCK)

        val rangee = brouillon.aJour(martinArchivee, STOCK, MAINTENANT.date).rangees.single()

        assertEquals(Affectation.AChoisir(listOf(L_NGUYEN.id)), rangee.affectation)
        assertEquals(3, rangee.nombre)
        assertEquals(L_NGUYEN.id, brouillon.aJour(martinArchivee, STOCK, MAINTENANT.date).choisir(0, L_NGUYEN.id, STOCK).rangees.single().ligne)
    }

    @Test
    fun `sans prescription qui reste, la rangée est à rattacher`() {
        val aucune = Ordonnances(ORDONNANCES.liste.map { it.copy(statut = StatutOrdonnance.ARCHIVEE) })

        val rangee = trois().choisir(0, L_MARTIN.id, STOCK).aJour(aucune, STOCK, MAINTENANT.date).rangees.single()

        assertEquals(Affectation.Aucune(prescriptionProbable = true), rangee.affectation)
        assertEquals(emptyList(), rangee.candidates)
    }

    @Test
    fun `une rangée encore possible est reprise telle quelle`() {
        val brouillon = trois().choisir(0, L_NGUYEN.id, STOCK).entamer(0).avecUnitesRestantes(1, 12)

        assertEquals(brouillon, brouillon.aJour(ORDONNANCES, STOCK, MAINTENANT.date))
        assertEquals(L_NGUYEN.id, brouillon.aJour(martinArchivee, STOCK, MAINTENANT.date).rangees.first().ligne)
    }
}
