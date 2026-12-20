package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 19, 10, 30)
private val BASE = BaseMedicamentsEnMemoire.demo()

/** Identifiants prévisibles ; les produits hors base reçoivent interne-1, interne-2... */
private class IdsSaisie : Identifiants {
    var n = 0
    var p = 0
    override fun ordonnance() = OrdonnanceId("o${++n}")
    override fun ligne() = LigneId("l${++n}")
    override fun boite() = BoiteId("b${++n}")
    override fun mouvement() = MouvementId("m${++n}")
    override fun produit() = ProduitId("interne-${++p}")
}

private val L_RAMIPRIL = LigneOrdonnance(
    LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)),
    rattachement = Rattachement.GroupeGenerique("101"),
)
private val L_HOMEO = LigneOrdonnance(LigneId("l2"), "Arnica montana 9 CH", UniteLigne.AUTRE, Posologie.de(Moment.MATIN to Quantite.unites(5)))
private val ORDONNANCES = Ordonnances(
    listOf(
        Ordonnance(
            OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)),
            StatutOrdonnance.ACTIVE, listOf(L_RAMIPRIL, L_HOMEO),
        ),
    ),
)
private val VIDE = Stock(emptyList(), emptyList(), emptyList())

class RechercheParNomTest {
    /** Un groupe du paracétamol de 25 génériques commercialisés, du Paracetamol 01 au Paracetamol 25. */
    private val vingtCinq = BaseMedicamentsEnMemoire(
        (1..25).map { SpecialiteFaux("p$it", "PARACETAMOL %02d 500 mg, comprimé".format(it), listOf("paracétamol")) },
        listOf(GroupeFaux("900", "PARACETAMOL 500 mg - PARACETAMOL 01 500 mg, comprimé", (1..25).map { "p$it" })),
    )

    @Test
    fun `une recherche aux nombreux résultats en propose une page et annonce qu'il en reste, jusqu'à la dernière`() {
        val premiere = vingtCinq.rechercherSpecialites("paracetamol", 20)
        val toutes = vingtCinq.rechercherSpecialites("paracetamol", 40)

        assertEquals((1..20).map { "Paracetamol %02d 500 mg".format(it) }, premiere.specialites.map { it.libelleCourt })
        assertTrue(premiere.encore)
        assertEquals((1..25).map { "Paracetamol %02d 500 mg".format(it) }, toutes.specialites.map { it.libelleCourt })
        assertFalse(toutes.encore)
        assertFalse(vingtCinq.rechercherSpecialites("paracetamol", 25).encore)
    }

    @Test
    fun `une substance propose les spécialités de ses groupes, princeps d'abord, un nom commercial ses spécialités, jamais un groupe`() {
        assertEquals(
            listOf("Triatec 2,5 mg", "Triatec 5 mg", "Ramipril arrow 5 mg", "Ramipril biogaran 5 mg"),
            BASE.rechercherSpecialites("ramipril").specialites.map { it.libelleCourt },
        )
        assertEquals(listOf("Triatec 2,5 mg", "Triatec 5 mg"), BASE.rechercherSpecialites("triatec").specialites.map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 5 mg"), BASE.rechercherSpecialites("ramipril bio").specialites.map { it.libelleCourt })
    }

    @Test
    fun `une spécialité propose ses conditionnements, avec leurs unités par boîte`() {
        assertEquals(
            listOf(Presentation(CIP_TRIATEC, "60001", "plaquette(s) PVC aluminium de 30 comprimé(s)", 30)),
            BASE.presentations("60001"),
        )
    }
}

class SaisieALaMainTest {
    @Test
    fun `un conditionnement choisi entre comme une boîte scannée sans code, sur la prescription que son groupe reconnaît`() {
        val saisie = BrouillonEntree().saisie(CIP_RAMIPRIL_BIOGARAN, VIDE, ORDONNANCES, BASE)

        val rangee = saisie.brouillon.rangees.single()
        assertEquals("Ramipril biogaran 5 mg", rangee.produit.nom)
        assertEquals(Affectation.Generique(L_RAMIPRIL.id), rangee.affectation)
        assertEquals(listOf(null), rangee.codes)
        assertEquals(90, rangee.unitesParBoite)
        assertFalse(rangee.aCompleter)
    }

    @Test
    fun `le même conditionnement choisi deux fois rejoint sa rangée`() {
        val une = BrouillonEntree().saisie(CIP_RAMIPRIL_BIOGARAN, VIDE, ORDONNANCES, BASE).brouillon

        assertEquals(listOf(2), une.saisie(CIP_RAMIPRIL_BIOGARAN, VIDE, ORDONNANCES, BASE).brouillon.rangees.map { it.nombre })
    }

    @Test
    fun `un produit hors base entre avec un identifiant interne, son nom et ses unités, à rattacher à une prescription`() {
        val saisie = BrouillonEntree().horsBase("Arnica montana 9 CH granules", 80, VIDE, ORDONNANCES, BASE, IdsSaisie())

        val rangee = saisie.brouillon.rangees.single()
        assertEquals(Produit(ProduitId("interne-1"), null, "Arnica montana 9 CH granules", "", 80), rangee.produit)
        assertEquals(80, rangee.unitesParBoite)
        assertEquals(Affectation.Aucune(prescriptionProbable = true), rangee.affectation)
        assertFalse(rangee.aCompleter)
    }

    @Test
    fun `rattaché à une prescription, le produit hors base entre en stock et garde son identifiant interne`() {
        val brouillon = BrouillonEntree().horsBase("Arnica montana 9 CH granules", 80, VIDE, ORDONNANCES, BASE, IdsSaisie()).brouillon
            .rattacher(0, L_HOMEO, VIDE, BASE)

        val resultat = VIDE.entrer(brouillon, ORDONNANCES, MAINTENANT, IdsSaisie())

        val arnica = Produit(ProduitId("interne-1"), null, "Arnica montana 9 CH granules", "", 80)
        assertEquals(listOf(arnica), resultat.stock.produits)
        assertEquals(listOf(Equivalence(arnica.id, L_HOMEO.id, Quantite.unites(1))), resultat.stock.equivalences)
        assertEquals(listOf(arnica.id), resultat.stock.boites.map { it.produit })
    }

    @Test
    fun `un produit hors base déjà en stock est retrouvé par son nom, avec sa prescription, sans nouvel identifiant`() {
        val premiere = BrouillonEntree().horsBase("Arnica montana 9 CH granules", 80, VIDE, ORDONNANCES, BASE, IdsSaisie()).brouillon
            .rattacher(0, L_HOMEO, VIDE, BASE)
        val stock = VIDE.entrer(premiere, ORDONNANCES, MAINTENANT, IdsSaisie()).stock

        val rangee = BrouillonEntree().horsBase("arnica Montana 9 CH  granules", 80, stock, ORDONNANCES, BASE, IdsSaisie()).brouillon.rangees.single()

        assertEquals(ProduitId("interne-1"), rangee.produit.id)
        assertEquals(Affectation.Memorisee(L_HOMEO.id), rangee.affectation)
    }

    @Test
    fun `le même produit hors base saisi deux fois dans l'entrée rejoint sa rangée`() {
        val ids = IdsSaisie()
        val une = BrouillonEntree().horsBase("Arnica montana 9 CH granules", 80, VIDE, ORDONNANCES, BASE, ids).brouillon

        val deux = une.horsBase("Arnica montana 9 CH granules", 80, VIDE, ORDONNANCES, BASE, ids).brouillon

        assertEquals(listOf(2), deux.rangees.map { it.nombre })
        assertTrue(deux.rangees.single().produit.id == ProduitId("interne-1"))
    }
}
