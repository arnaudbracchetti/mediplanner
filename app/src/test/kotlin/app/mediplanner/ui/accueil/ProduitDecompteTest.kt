package app.mediplanner.ui.accueil

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Equivalence
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.Mouvement
import app.mediplanner.core.MouvementId
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.Stock
import app.mediplanner.core.TypeMouvement
import app.mediplanner.ui.stock.AspectsConnus
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Le produit que montre une tuile : celui qu'une prise notée a décompté, sinon celui de la boîte source (§8.5). */
class ProduitDecompteTest {
    private val ligne = ExemplePrises.ordonnances.traitement.single { it.id == ExemplePrises.RAMIPRIL }
    private val prise = ExemplePrises.matinNote.prise(ExemplePrises.prise(Moment.MATIN))!!
    private val dix = Produit("3400930000052", "Ramipril 10 mg", "plaquette de 30 comprimés", 30)
    private val cinq = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette de 30 comprimés", 30)

    private fun boite(id: String, p: Produit, restantes: Int, statut: StatutBoite) =
        Boite(BoiteId(id), p.id, ligne.id, Quantite.unites(30), Quantite.unites(restantes), statut, LocalDate(2026, 12, 1))

    private val stock = Stock(
        listOf(dix, cinq),
        listOf(Equivalence(dix.id, ligne.id, Quantite.unites(2)), Equivalence(cinq.id, ligne.id, Quantite.unites(1))),
        listOf(boite("dix", dix, 0, StatutBoite.VIDE), boite("cinq", cinq, 30, StatutBoite.FERMEE)),
    )
    private val journal = listOf(Mouvement(MouvementId("m"), BoiteId("dix"), ligne.id, ExemplePrises.a(8, 4), TypeMouvement.PRISE, -Quantite.DEMI, prise = prise.id))

    private fun nom(s: Stock, mouvements: List<Mouvement>) = produitDecompte(prise.id, ligne, s, mouvements, AspectsConnus())?.nom

    @Test
    fun `la boîte décomptée par la prise passe avant la boîte source`() {
        assertEquals("Ramipril 10 mg", nom(stock, journal))
        assertEquals("Ramipril Biogaran 5 mg", nom(stock, emptyList()))
    }

    @Test
    fun `un produit qui n'est plus équivalent n'est plus montré, sa dose serait fausse`() {
        val sansDix = stock.copy(equivalences = stock.equivalences.filter { it.produit != dix.id })
        assertEquals("Ramipril Biogaran 5 mg", nom(sansDix, journal))
        assertNull(nom(sansDix.copy(boites = sansDix.boites.take(1)), journal))
    }
}
