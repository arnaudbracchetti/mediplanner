package app.mediplanner.ui.stock

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 19)

private val RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val KARDEGIC = LigneOrdonnance(LigneId("l2"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
private val DOLIPRANE = LigneOrdonnance(LigneId("l3"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)))
private val RETIREE = LigneOrdonnance(LigneId("l4"), "Amlodipine 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)), retireeLe = LocalDate(2026, 12, 1))

private fun ordonnance(id: String, medecin: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) =
    Ordonnance(OrdonnanceId(id), LocalDate(2026, 11, 2), medecin, Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList())

private val ORDONNANCES = Ordonnances(
    listOf(
        ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, RAMIPRIL, RETIREE),
        ordonnance("o2", "Dr Nguyen", StatutOrdonnance.ACTIVE, KARDEGIC, DOLIPRANE),
        ordonnance("o3", "Dr Leroy", StatutOrdonnance.EN_ATTENTE, RAMIPRIL.copy(id = LigneId("l9"))),
    ),
)

private val P_RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
private val P_KARDEGIC = Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", null)

private fun boite(id: String, ligne: LigneId, cip13: String, restantes: Int) =
    Boite(BoiteId(id), cip13, ligne, Quantite.unites(30), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

private val STOCK = Stock(
    listOf(P_RAMIPRIL, P_KARDEGIC),
    listOf(Equivalence(P_RAMIPRIL.cip13, RAMIPRIL.id, Quantite.unites(1)), Equivalence(P_KARDEGIC.cip13, KARDEGIC.id, Quantite.unites(1))),
    listOf(boite("b1", RAMIPRIL.id, P_RAMIPRIL.cip13, 52), boite("b2", KARDEGIC.id, P_KARDEGIC.cip13, 6)),
)

class OngletStockEtatTest {
    private val etat = ongletStock(ORDONNANCES, STOCK, AUJOURDHUI)

    @Test
    fun `une carte par prescription du traitement, la moins couverte d'abord, « si besoin » en dernier`() {
        assertEquals(listOf("Kardégic 75 mg", "Ramipril 5 mg", "Doliprane 1000 mg"), etat.cartes.map { it.libelle })
    }

    @Test
    fun `chaque carte donne le médecin, le stock en unités de la prescription et la couverture en jours`() {
        val ramipril = etat.cartes.single { it.libelle == "Ramipril 5 mg" }
        assertEquals(CarteStock(RAMIPRIL.id, "Ramipril 5 mg", "52", "jours", "Dr Martin · 52 comprimés"), ramipril)
        assertEquals(CarteStock(KARDEGIC.id, "Kardégic 75 mg", "6", "jours", "Dr Nguyen · 6 sachets"), etat.cartes[0])
    }

    @Test
    fun `une prescription « si besoin » montre son stock en unités, une prescription sans boîte le dit`() {
        assertEquals(CarteStock(DOLIPRANE.id, "Doliprane 1000 mg", "0", "comprimé", "Dr Nguyen · si besoin · aucune boîte"), etat.cartes.last())
        val vide = ongletStock(ORDONNANCES, STOCK.copy(boites = emptyList()), AUJOURDHUI).cartes.first()
        assertEquals("0", vide.couverture)
        assertEquals("jour", vide.unite)
        assertEquals("Dr Martin · aucune boîte", vide.detail)
    }

    @Test
    fun `la ligne de contexte donne la date du jour, et l'écran sans traitement l'explique`() {
        assertEquals("Sam. 19 déc.", etat.contexte)
        assertEquals(null, etat.vide)
        assertEquals("Aucune ordonnance active : ajoute d'abord tes ordonnances, puis entre tes boîtes.", ongletStock(Ordonnances(emptyList()), STOCK, AUJOURDHUI).vide)
    }

    @Test
    fun `le mot « ligne » n'apparaît jamais`() {
        val textes = etat.cartes.flatMap { listOf(it.libelle, it.couverture, it.unite, it.detail) } + etat.contexte
        assertTrue(textes.none { "ligne" in it.lowercase() })
    }
}

class RecapitulatifEntreeEtatTest {
    private val brouillon = BrouillonEntree()
        .ajouter(P_RAMIPRIL, RAMIPRIL.id).ajouter(P_RAMIPRIL, RAMIPRIL.id)
        .ajouter(P_KARDEGIC, KARDEGIC.id)

    @Test
    fun `une rangée par produit et par prescription, avec « ×N » et les unités par boîte préremplies`() {
        val etat = recapitulatifEntree(brouillon, ORDONNANCES)

        assertEquals("3 boîtes à entrer", etat.titre)
        assertEquals(
            RangeeRecap("Ramipril Biogaran 5 mg", "×2", "pour Ramipril 5 mg · Dr Martin", "30", "comprimés par boîte"),
            etat.rangees[0],
        )
        assertEquals(RangeeRecap("Kardégic 75 mg", "×1", "pour Kardégic 75 mg · Dr Nguyen", "", "sachets par boîte", aRemplir = true), etat.rangees[1])
        assertFalse(etat.boutonActif)
        assertEquals("Entrer en stock", etat.bouton)
    }

    @Test
    fun `le bouton final est permis quand chaque rangée a ses unités`() {
        val etat = recapitulatifEntree(brouillon.avecUnitesParBoite(1, 30), ORDONNANCES)
        assertTrue(etat.boutonActif)
        assertFalse(etat.rangees[1].aRemplir)
    }

    @Test
    fun `sans boîte lue, le récapitulatif invite à scanner`() {
        val etat = recapitulatifEntree(BrouillonEntree(), ORDONNANCES)
        assertEquals("Aucune boîte", etat.titre)
        assertFalse(etat.boutonActif)
    }

    @Test
    fun `la confirmation compte les boîtes entrées`() {
        assertEquals("3 boîtes entrées", confirmationEntree(3))
        assertEquals("1 boîte entrée", confirmationEntree(1))
    }
}

class BandeauScanTest {
    @Test
    fun `chaque lecture donne son bandeau`() {
        assertEquals("Ramipril Biogaran 5 mg ajouté", bandeauScan(LectureBoite.Ajoutee(BrouillonEntree(), P_RAMIPRIL)))
        assertEquals("Code non reconnu", bandeauScan(LectureBoite.NonReconnue))
        assertEquals("Ramipril Biogaran 5 mg n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance", bandeauScan(LectureBoite.SansPrescription(P_RAMIPRIL)))
        assertEquals("Ce médicament n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance", bandeauScan(LectureBoite.SansPrescription(null)))
        assertEquals("Ramipril Biogaran 5 mg est sur plusieurs ordonnances : pas encore possible ici", bandeauScan(LectureBoite.PlusieursPrescriptions(P_RAMIPRIL)))
    }

    @Test
    fun `seule une boîte ajoutée fait vibrer`() {
        assertTrue(vibre(LectureBoite.Ajoutee(BrouillonEntree(), P_RAMIPRIL)))
        assertFalse(vibre(LectureBoite.NonReconnue))
    }
}

class FiltreLecturesTest {
    @Test
    fun `le même code vu sans interruption ne compte qu'une fois, un autre code passe tout de suite`() {
        val filtre = FiltreLectures(delaiMs = 1500)
        assertTrue(filtre.nouveau("A", 0))
        assertFalse(filtre.nouveau("A", 500))
        assertFalse(filtre.nouveau("A", 1800))
        assertTrue(filtre.nouveau("B", 1900))
        assertTrue(filtre.nouveau("B", 4000))
    }
}
