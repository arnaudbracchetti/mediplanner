package app.mediplanner.ui.stock

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Mouvement
import app.mediplanner.core.MouvementId
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.SeuilMinimum
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.TypeMouvement
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 19)

private val RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val DOLIPRANE = LigneOrdonnance(
    LigneId("l3"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)),
    seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES),
)
private val KARDEGIC = LigneOrdonnance(LigneId("l2"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))

private val ORDONNANCES = Ordonnances(
    listOf(
        Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 11, 2), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL, DOLIPRANE, KARDEGIC)),
    ),
)

private val BIOGARAN = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
private val TRIATEC = Produit("3400930000014", "Triatec 5 mg", "plaquette(s) de 30 comprimé(s)", 30)

private fun boite(id: String, cip13: String, restantes: String, statut: StatutBoite, entree: LocalDate, peremption: LocalDate? = null, ligne: LigneId = RAMIPRIL.id) =
    Boite(BoiteId(id), cip13, ligne, Quantite.unites(30), Quantite.parse(restantes), statut, entree, peremption = peremption)

private val STOCK = Stock(
    listOf(BIOGARAN, TRIATEC),
    listOf(Equivalence(BIOGARAN.cip13, RAMIPRIL.id, Quantite.unites(1)), Equivalence(TRIATEC.cip13, RAMIPRIL.id, Quantite.unites(1))),
    listOf(
        boite("b1", BIOGARAN.cip13, "0", StatutBoite.VIDE, LocalDate(2026, 11, 2)),
        boite("b2", BIOGARAN.cip13, "12,5", StatutBoite.ENTAMEE, LocalDate(2026, 12, 2), peremption = LocalDate(2028, 4, 30)),
        boite("b3", TRIATEC.cip13, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 12)),
        boite("b4", BIOGARAN.cip13, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 12)),
        boite("b6", BIOGARAN.cip13, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 18)),
        boite("b7", TRIATEC.cip13, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 19)),
        boite("b5", BIOGARAN.cip13, "20", StatutBoite.ENTAMEE, LocalDate(2026, 12, 2), ligne = KARDEGIC.id),
    ),
)

private fun entree(n: Int, boite: String, le: LocalDateTime) =
    Mouvement(MouvementId("m$n"), BoiteId(boite), RAMIPRIL.id, le, TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(30))

private val JOURNAL = listOf(
    entree(1, "b1", LocalDateTime(2026, 11, 2, 9, 0)),
    entree(2, "b2", LocalDateTime(2026, 12, 2, 9, 0)),
    entree(3, "b3", LocalDateTime(2026, 12, 12, 10, 0)),
    entree(4, "b4", LocalDateTime(2026, 12, 12, 10, 0)),
    entree(5, "b6", LocalDateTime(2026, 12, 18, 18, 0)),
    entree(6, "b7", LocalDateTime(2026, 12, 19, 8, 0)),
)

private fun detail(ligne: LigneOrdonnance = RAMIPRIL, stock: Stock = STOCK, journal: List<Mouvement> = JOURNAL, deplie: Boolean = false) =
    checkNotNull(detailPrescription(ligne.id, ORDONNANCES, stock, journal, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, deplie))

class DetailPrescriptionEtatTest {
    @Test
    fun `en tête, le stock en unités de la prescription, la couverture et le médecin avec la posologie`() {
        val etat = detail()

        assertEquals("Ramipril 5 mg", etat.titre)
        assertEquals("Dr Martin · 1 comprimé le soir", etat.sousTitre)
        assertEquals("132½ comprimés", etat.stock)
        assertEquals("132 jours de traitement", etat.couverture)
        assertEquals(emptyList(), etat.mentions)
    }

    @Test
    fun `une prescription sans boîte le dit, avec sa mention de stock bas`() {
        val etat = detail(stock = STOCK.copy(boites = emptyList()), journal = emptyList())

        assertEquals("0 comprimé", etat.stock)
        assertEquals("aucune boîte", etat.couverture)
        assertEquals(listOf(MentionStock.AUCUNE_BOITE), etat.mentions)
        assertEquals(emptyList(), etat.produits)
        assertEquals("Aucune boîte. Scanne une boîte de ce médicament pour l'ajouter.", etat.aucuneBoite)
        assertEquals("Rien encore : aucune boîte n'est entrée pour ce médicament.", etat.journalVide)
    }

    @Test
    fun `un « si besoin » donne son seuil au lieu d'une couverture`() {
        assertEquals("si besoin · seuil 8 comprimés", detail(DOLIPRANE, journal = emptyList()).couverture)
    }

    @Test
    fun `les boîtes non vides sont rangées par produit, sous le vrai nom du produit, dans l'ordre d'entrée`() {
        val etat = detail()

        assertEquals(listOf("Ramipril Biogaran 5 mg", "Triatec 5 mg"), etat.produits.map { it.nom })
        assertEquals(listOf(listOf("b2", "b4", "b6"), listOf("b3", "b7")), etat.produits.map { p -> p.boites.map { it.id.valeur } })
    }

    @Test
    fun `la zone des boîtes a un titre avec leur nombre`() {
        assertEquals(SectionBoites("Boîtes en stock", "5"), detail().sectionBoites)
        assertEquals(SectionBoites("Boîtes en stock", "0"), detail(stock = STOCK.copy(boites = emptyList()), journal = emptyList()).sectionBoites)
    }

    @Test
    fun `chaque boîte donne son statut, ses unités restantes sur ses unités initiales, sa date d'entrée et sa péremption connue`() {
        val (entamee, fermee) = detail().produits.first().boites

        assertEquals(CarteBoite(BoiteId("b2"), "entamée", "12½ / 30 comprimés", "entrée le 2 déc. · périme le 30 avr. 2028"), entamee)
        assertEquals(CarteBoite(BoiteId("b4"), "fermée", "30 / 30 comprimés", "entrée le 12 déc."), fermee)
    }

    @Test
    fun `les 4 derniers mouvements de la prescription, le plus récent d'abord, groupés par jour, en unités de chaque boîte`() {
        val etat = detail()

        assertEquals(
            listOf(
                JourMouvements("Aujourd'hui", listOf(LigneJournal("entrée", "Triatec 5 mg", "+30"))),
                JourMouvements("Hier", listOf(LigneJournal("entrée", "Ramipril Biogaran 5 mg", "+30"))),
                JourMouvements(
                    "Sam. 12 déc.",
                    listOf(LigneJournal("entrée", "Ramipril Biogaran 5 mg", "+30"), LigneJournal("entrée", "Triatec 5 mg", "+30")),
                ),
            ),
            etat.mouvements,
        )
        assertEquals("Tout le journal", etat.lienJournal)
    }

    @Test
    fun `« Tout le journal » déplie la suite, jusqu'à l'entrée d'une boîte vidée depuis`() {
        val etat = detail(deplie = true)

        assertEquals(6, etat.mouvements.sumOf { it.mouvements.size })
        assertEquals(JourMouvements("Lun. 2 nov.", listOf(LigneJournal("entrée", "Ramipril Biogaran 5 mg", "+30"))), etat.mouvements.last())
        assertEquals("Moins", etat.lienJournal)
    }

    @Test
    fun `jusqu'à 4 mouvements, pas de « Tout le journal »`() {
        assertNull(detail(journal = JOURNAL.take(4)).lienJournal)
    }

    @Test
    fun `une prescription qui n'est plus dans le traitement n'a pas de détail`() {
        assertNull(detailPrescription(LigneId("inconnue"), ORDONNANCES, STOCK, JOURNAL, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false))
    }

    @Test
    fun `jamais le mot « ligne » à l'écran`() {
        val etat = detail(deplie = true)
        val textes = listOf(etat.titre, etat.sousTitre, etat.stock, etat.couverture) +
            etat.produits.flatMap { p -> listOf(p.nom) + p.boites.flatMap { listOf(it.statut, it.quantite, it.detail) } } +
            etat.mouvements.flatMap { j -> listOf(j.jour) + j.mouvements.flatMap { listOf(it.type, it.texte) } }
        assertFalse(textes.any { "ligne" in it.lowercase() })
        assertTrue(textes.isNotEmpty())
    }
}

