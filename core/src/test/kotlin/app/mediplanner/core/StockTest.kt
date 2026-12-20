package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 19, 10, 30)
private val BASE = BaseMedicamentsEnMemoire(emptyList(), emptyList())

/** Identifiants prévisibles : b1, b2... pour les boîtes, m1, m2... pour les mouvements. */
private class IdsStock : Identifiants {
    var n = 0
    var b = 0
    var m = 0
    override fun ordonnance() = OrdonnanceId("o${++n}")
    override fun ligne() = LigneId("l${++n}")
    override fun boite() = BoiteId("b${++b}")
    override fun mouvement() = MouvementId("m${++m}")
}

private val RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
private val KARDEGIC = Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", null)

private fun ligne(id: String, libelle: String, vararg doses: Pair<Moment, Quantite>, rythme: Rythme = Rythme.TousLesJours) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(*doses), rythme)

private val L_RAMIPRIL = ligne("l1", "Ramipril 5 mg", Moment.SOIR to Quantite.unites(1))
private val L_KARDEGIC = ligne("l2", "Kardégic 75 mg", Moment.MIDI to Quantite.unites(1))

private fun ordonnance(id: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) = Ordonnance(
    OrdonnanceId(id), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList(),
)

private val ORDONNANCES = Ordonnances(listOf(ordonnance("o1", StatutOrdonnance.ACTIVE, L_RAMIPRIL, L_KARDEGIC)))

private val STOCK = Stock(
    produits = listOf(RAMIPRIL, KARDEGIC),
    equivalences = listOf(
        Equivalence(RAMIPRIL.cip13, L_RAMIPRIL.id, Quantite.unites(1)),
        Equivalence(KARDEGIC.cip13, L_KARDEGIC.id, Quantite.unites(1)),
    ),
    boites = emptyList(),
)

class EntreeDeBoitesTest {
    @Test
    fun `entrer deux boîtes de Ramipril crée deux boîtes fermées et un mouvement d'entrée par boîte, datés de maintenant`() {
        val brouillon = BrouillonEntree().ajouter(RAMIPRIL, L_RAMIPRIL.id).ajouter(RAMIPRIL, L_RAMIPRIL.id)

        val resultat = STOCK.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsStock())

        val attendues = listOf("b1", "b2").map {
            Boite(
                id = BoiteId(it),
                cip13 = RAMIPRIL.cip13,
                ligne = L_RAMIPRIL.id,
                unitesInitiales = Quantite.unites(30),
                unitesRestantes = Quantite.unites(30),
                statut = StatutBoite.FERMEE,
                entreeLe = LocalDate(2026, 12, 19),
            )
        }
        assertEquals(attendues, resultat.stock.boites)
        assertEquals(
            listOf(
                Effet.BoiteEntree(attendues[0]),
                Effet.MouvementAjoute(Mouvement(MouvementId("m1"), BoiteId("b1"), L_RAMIPRIL.id, MAINTENANT, TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(30))),
                Effet.BoiteEntree(attendues[1]),
                Effet.MouvementAjoute(Mouvement(MouvementId("m2"), BoiteId("b2"), L_RAMIPRIL.id, MAINTENANT, TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(30))),
            ),
            resultat.effets,
        )
    }
}

/** Data Matrix en clair du Ramipril : GTIN, péremption, lot, série. */
private const val CODE_RAMIPRIL = "(01)03400930000038(17)280430(10)K2271(21)A1B2C3"
private val LU_RAMIPRIL = CodeBoite("3400930000038", serie = "A1B2C3", lot = "K2271", peremption = LocalDate(2028, 4, 30))

class LectureDuScanTest {
    @Test
    fun `une boîte dont le produit a une équivalence avec une seule prescription s'ajoute au récapitulatif sur cette prescription`() {
        val lecture = BrouillonEntree().boiteLue(CODE_RAMIPRIL, STOCK, ORDONNANCES, BASE)

        lecture as LectureBoite.Ajoutee
        assertEquals(RAMIPRIL, lecture.produit)
        assertEquals(listOf(Rangee(RAMIPRIL, Affectation.Memorisee(L_RAMIPRIL.id), 1, 30, codes = listOf(LU_RAMIPRIL))), lecture.brouillon.rangees)
    }

    @Test
    fun `la même boîte lue deux fois donne une seule rangée « ×2 »`() {
        val une = (BrouillonEntree().boiteLue(CODE_RAMIPRIL, STOCK, ORDONNANCES, BASE) as LectureBoite.Ajoutee).brouillon
        val deux = (une.boiteLue("3400930000038", STOCK, ORDONNANCES, BASE) as LectureBoite.Ajoutee).brouillon

        assertEquals(listOf(Rangee(RAMIPRIL, Affectation.Memorisee(L_RAMIPRIL.id), 2, 30, codes = listOf(LU_RAMIPRIL, CodeBoite(RAMIPRIL.cip13)))), deux.rangees)
    }

    @Test
    fun `un code qui n'est pas un médicament français n'est pas reconnu, et le récapitulatif ne change pas`() {
        assertEquals(LectureBoite.NonReconnue, BrouillonEntree().boiteLue("3017620422003", STOCK, ORDONNANCES, BASE))
    }

    @Test
    fun `une prescription retirée, d'une ordonnance en attente ou archivée n'est jamais possible`() {
        val retiree = L_RAMIPRIL.copy(retireeLe = LocalDate(2026, 12, 10))
        val ordonnances = Ordonnances(
            listOf(
                ordonnance("o1", StatutOrdonnance.ACTIVE, retiree),
                ordonnance("o2", StatutOrdonnance.EN_ATTENTE, L_RAMIPRIL.copy(id = LigneId("l8"))),
                ordonnance("o3", StatutOrdonnance.ARCHIVEE, L_RAMIPRIL.copy(id = LigneId("l9"))),
            ),
        )
        val stock = STOCK.copy(equivalences = listOf("l1", "l8", "l9").map { Equivalence(RAMIPRIL.cip13, LigneId(it), Quantite.unites(1)) })

        assertEquals(emptyList(), stock.lignesPossibles(RAMIPRIL.cip13, ordonnances))
        val lecture = BrouillonEntree().boiteLue(CODE_RAMIPRIL, stock, ordonnances, BASE) as LectureBoite.Ajoutee
        assertEquals(null, lecture.brouillon.rangees.single().ligne)
    }

    @Test
    fun `un médicament jamais vu n'a pas de prescription`() {
        assertEquals(LectureBoite.Inconnue, BrouillonEntree().boiteLue("3400930000014", STOCK, ORDONNANCES, BASE))
    }

    @Test
    fun `un produit équivalent à deux prescriptions actives n'est pas affecté au hasard`() {
        val doublon = L_RAMIPRIL.copy(id = LigneId("l7"))
        val ordonnances = Ordonnances(ORDONNANCES.liste + ordonnance("o2", StatutOrdonnance.ACTIVE, doublon))
        val stock = STOCK.copy(equivalences = STOCK.equivalences + Equivalence(RAMIPRIL.cip13, doublon.id, Quantite.unites(1)))

        val lecture = BrouillonEntree().boiteLue(CODE_RAMIPRIL, stock, ordonnances, BASE) as LectureBoite.Ajoutee
        assertEquals(Affectation.AChoisir(listOf(L_RAMIPRIL.id, doublon.id)), lecture.brouillon.rangees.single().affectation)
        assertFalse(lecture.brouillon.peutValider)
    }
}

class RecapitulatifEntreeTest {
    private val unRamipril = BrouillonEntree().ajouter(RAMIPRIL, L_RAMIPRIL.id)

    @Test
    fun `les unités par boîte sont préremplies depuis le produit, modifiables, et le bouton final les exige`() {
        assertTrue(unRamipril.peutValider)
        assertEquals(28, unRamipril.avecUnitesParBoite(0, 28).rangees.single().unitesParBoite)
        assertFalse(unRamipril.avecUnitesParBoite(0, null).peutValider)
        assertFalse(unRamipril.avecUnitesParBoite(0, 0).peutValider)
    }

    @Test
    fun `sans unités par boîte dans la base, le champ est vide et bloque le bouton final`() {
        val kardegic = BrouillonEntree().ajouter(KARDEGIC, L_KARDEGIC.id)
        assertEquals(null, kardegic.rangees.single().unitesParBoite)
        assertFalse(kardegic.peutValider)
        assertFalse(BrouillonEntree().peutValider)
    }

    @Test
    fun `les unités confirmées sont celles des boîtes entrées`() {
        val brouillon = BrouillonEntree().ajouter(KARDEGIC, L_KARDEGIC.id).avecUnitesParBoite(0, 30)

        val boite = STOCK.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsStock()).stock.boites.single()

        assertEquals(Quantite.unites(30), boite.unitesInitiales)
        assertEquals(1, brouillon.nombreDeBoites)
    }

    @Test
    fun `une rangée sur une prescription qui n'est plus possible n'entre pas en stock`() {
        val archivee = Ordonnances(listOf(ORDONNANCES.liste.single().copy(statut = StatutOrdonnance.ARCHIVEE)))
        assertFailsWith<IllegalStateException> { STOCK.entrer(unRamipril, archivee, MAINTENANT, IdsStock()) }
    }
}

class CouvertureTest {
    private fun boite(id: String, ligne: LigneId, restantes: String, statut: StatutBoite = StatutBoite.ENTAMEE, cip13: String = RAMIPRIL.cip13) =
        Boite(BoiteId(id), cip13, ligne, Quantite.unites(30), Quantite.parse(restantes), statut, LocalDate(2026, 12, 1))

    @Test
    fun `le stock d'une prescription compte les unités restantes de ses boîtes non vides, converties par le ratio`() {
        val ramipril10 = Produit("3400930000014", "Ramipril Zentiva 10 mg", "30 comprimé(s)", 30)
        val stock = STOCK.copy(
            produits = STOCK.produits + ramipril10,
            equivalences = STOCK.equivalences + Equivalence(ramipril10.cip13, L_RAMIPRIL.id, Quantite.unites(2)),
            boites = listOf(
                boite("b1", L_RAMIPRIL.id, "9,5", cip13 = ramipril10.cip13),
                boite("b2", L_RAMIPRIL.id, "30", StatutBoite.FERMEE),
                boite("b3", L_RAMIPRIL.id, "0", StatutBoite.VIDE),
                boite("b4", L_KARDEGIC.id, "12", cip13 = KARDEGIC.cip13),
            ),
        )

        assertEquals(Quantite.unites(49), stock.stockLigne(L_RAMIPRIL.id))
        assertEquals(Quantite.unites(12), stock.stockLigne(L_KARDEGIC.id))
    }

    @Test
    fun `1 comprimé le soir et 52 comprimés en stock couvrent 52 jours`() {
        val stock = STOCK.copy(boites = listOf(boite("b1", L_RAMIPRIL.id, "22"), boite("b2", L_RAMIPRIL.id, "30", StatutBoite.FERMEE)))
        assertEquals(52, stock.couverture(L_RAMIPRIL))
    }

    @Test
    fun `matin 1 et soir un demi du lundi au vendredi, 16 comprimés couvrent 14 jours entiers`() {
        val semaine = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val ligne = ligne("l1", "Ramipril 5 mg", Moment.MATIN to Quantite.unites(1), Moment.SOIR to Quantite.DEMI, rythme = Rythme.CertainsJours(semaine))
        val stock = STOCK.copy(boites = listOf(boite("b1", ligne.id, "16")))

        assertEquals(14, stock.couverture(ligne))
    }

    @Test
    fun `une prescription sans boîte a une couverture nulle, un « si besoin » n'en a pas`() {
        assertEquals(0, STOCK.couverture(L_RAMIPRIL))
        val siBesoin = LigneOrdonnance(LigneId("l5"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)))
        assertEquals(null, STOCK.couverture(siBesoin))
    }
}
