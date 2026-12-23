package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

private val MARDI = LocalDate(2026, 12, 22)
private val A_8H04 = LocalDateTime(2026, 12, 22, 8, 4)
private val RAMIPRIL = LigneId("ramipril")
private val KARDEGIC = LigneId("kardegic")
private val PRODUIT_RAMIPRIL = ProduitId("3400930000038")
private val PRODUIT_KARDEGIC = ProduitId("3400930000045")

private class IdsDecompte : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = error("inutile")
}

private val MATIN = Prise(
    PriseId("matin"), MARDI, Moment.MATIN, LocalTime(8, 0),
    listOf(PrescriptionDePrise(RAMIPRIL, Quantite.unites(1)), PrescriptionDePrise(KARDEGIC, Quantite.DEMI)),
)

private fun boite(id: String, ligne: LigneId, produit: ProduitId, restantes: Int, statut: StatutBoite = StatutBoite.ENTAMEE, entreeLe: LocalDate = LocalDate(2026, 12, 1)) =
    Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.unites(restantes), statut, entreeLe)

private fun stock(vararg boites: Boite) = Stock(
    emptyList(),
    listOf(Equivalence(PRODUIT_RAMIPRIL, RAMIPRIL, Quantite.unites(1)), Equivalence(PRODUIT_KARDEGIC, KARDEGIC, Quantite.unites(1))),
    boites.toList(),
)

private fun Prises.noter(nonPrises: Set<LigneId>, stock: Stock) = noter(MATIN.id, nonPrises, stock, A_8H04, IdsDecompte())

private val ResultatPrises.mouvements get() = effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }

class DecompteDesPrisesTest {
    @Test
    fun `noter une prise décompte la dose de chaque prescription prise dans sa boîte, et chaque mouvement porte la prise`() {
        val r = Prises(listOf(MATIN)).noter(emptySet(), stock(boite("r1", RAMIPRIL, PRODUIT_RAMIPRIL, 10), boite("k1", KARDEGIC, PRODUIT_KARDEGIC, 5)))

        assertEquals(Quantite.unites(9), r.stock!!.stockLigne(RAMIPRIL))
        assertEquals(Quantite.parse("4,5"), r.stock!!.stockLigne(KARDEGIC))
        assertEquals(
            listOf(
                Mouvement(MouvementId("m1"), BoiteId("r1"), RAMIPRIL, A_8H04, TypeMouvement.PRISE, Quantite.unites(-1), prise = MATIN.id),
                Mouvement(MouvementId("m2"), BoiteId("k1"), KARDEGIC, A_8H04, TypeMouvement.PRISE, -Quantite.DEMI, prise = MATIN.id),
            ),
            r.mouvements,
        )
    }

    @Test
    fun `une prescription non prise ne décompte rien, une prise sautée non plus`() {
        val stock = stock(boite("r1", RAMIPRIL, PRODUIT_RAMIPRIL, 10), boite("k1", KARDEGIC, PRODUIT_KARDEGIC, 5))

        val sansKardegic = Prises(listOf(MATIN)).noter(setOf(KARDEGIC), stock)
        assertEquals(listOf(BoiteId("r1")), sansKardegic.mouvements.map { it.boite })
        assertEquals(Quantite.unites(5), sansKardegic.stock!!.stockLigne(KARDEGIC))

        val sautee = Prises(listOf(MATIN)).noter(setOf(RAMIPRIL, KARDEGIC), stock)
        assertEquals(emptyList(), sautee.mouvements)
        assertEquals(stock, sautee.stock)
    }

    @Test
    fun `sans boîte ou avec des boîtes vides selon l'appli, la prise est notée quand même, le stock reste à 0 et rien n'est noté sur la prise`() {
        val vide = boite("r1", RAMIPRIL, PRODUIT_RAMIPRIL, 0, StatutBoite.VIDE)
        val r = Prises(listOf(MATIN)).noter(emptySet(), stock(vide))

        val notee = r.prises.prise(MATIN.id)!!
        assertEquals(StatutPrise.EFFECTUEE, notee.statut(A_8H04))
        assertEquals(
            MATIN.copy(
                heureReelle = A_8H04,
                prescriptions = MATIN.prescriptions.map { it.copy(etat = EtatPrescription.PRISE) },
            ),
            notee,
        )
        assertEquals(listOf<Effet>(Effet.PriseModifiee(notee)), r.effets)
        assertEquals(Quantite.ZERO, r.stock!!.stockLigne(RAMIPRIL))
        assertEquals(Quantite.ZERO, r.stock!!.stockLigne(KARDEGIC))
    }

    @Test
    fun `la boîte décomptée est l'entamée qui contient le moins d'unités, sinon la fermée entrée en premier, qui s'ouvre au nom de la prise`() {
        val r = Prises(listOf(MATIN)).noter(
            setOf(KARDEGIC),
            stock(
                boite("r-recente", RAMIPRIL, PRODUIT_RAMIPRIL, 30, StatutBoite.FERMEE, LocalDate(2026, 12, 10)),
                boite("r-ancienne", RAMIPRIL, PRODUIT_RAMIPRIL, 30, StatutBoite.FERMEE, LocalDate(2026, 12, 2)),
            ),
        )

        assertEquals(
            listOf(
                Mouvement(MouvementId("m1"), BoiteId("r-ancienne"), RAMIPRIL, A_8H04, TypeMouvement.OUVERTURE, Quantite.ZERO, prise = MATIN.id),
                Mouvement(MouvementId("m2"), BoiteId("r-ancienne"), RAMIPRIL, A_8H04, TypeMouvement.PRISE, Quantite.unites(-1), prise = MATIN.id),
            ),
            r.mouvements,
        )
    }
}
