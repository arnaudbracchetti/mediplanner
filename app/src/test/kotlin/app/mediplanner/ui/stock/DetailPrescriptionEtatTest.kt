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
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.RaisonAjustement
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
import kotlinx.datetime.LocalTime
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

private fun boite(
    id: String, produit: ProduitId, restantes: String, statut: StatutBoite, entree: LocalDate, peremption: LocalDate? = null, ligne: LigneId = RAMIPRIL.id,
    videeLe: LocalDate? = null,
) = Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.parse(restantes), statut, entree, videeLe, peremption = peremption)

private val STOCK = Stock(
    listOf(BIOGARAN, TRIATEC),
    listOf(Equivalence(BIOGARAN.id, RAMIPRIL.id, Quantite.unites(1)), Equivalence(TRIATEC.id, RAMIPRIL.id, Quantite.unites(1))),
    listOf(
        boite("b1", BIOGARAN.id, "0", StatutBoite.VIDE, LocalDate(2026, 11, 2), videeLe = LocalDate(2026, 11, 14)),
        boite("b2", BIOGARAN.id, "12,5", StatutBoite.ENTAMEE, LocalDate(2026, 12, 2), peremption = LocalDate(2028, 4, 30)),
        boite("b3", TRIATEC.id, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 12)),
        boite("b4", BIOGARAN.id, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 12)),
        boite("b6", BIOGARAN.id, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 18)),
        boite("b7", TRIATEC.id, "30", StatutBoite.FERMEE, LocalDate(2026, 12, 19)),
        boite("b5", BIOGARAN.id, "20", StatutBoite.ENTAMEE, LocalDate(2026, 12, 2), ligne = KARDEGIC.id),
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

private fun detail(
    ligne: LigneOrdonnance = RAMIPRIL, stock: Stock = STOCK, journal: List<Mouvement> = JOURNAL, deplie: Boolean = false,
    ajustement: AjustementOuvert? = null, videsDepliees: Boolean = false,
) = checkNotNull(detailPrescription(ligne.id, ORDONNANCES, stock, journal, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, deplie, ajustement, videsDepliees))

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
        assertEquals("0 jour de traitement", etat.couverture)
        assertEquals(listOf(MentionStock.AUCUNE_BOITE), etat.mentions)
        assertEquals(emptyList(), etat.produits)
        assertEquals("Aucune boîte. Pour en ajouter, scanne-la depuis l'onglet Stock.", etat.aucuneBoite)
        assertEquals("Rien encore : aucune boîte n'est entrée pour ce médicament.", etat.journalVide)
    }

    @Test
    fun `un « si besoin » donne son seuil au lieu d'une couverture`() {
        assertEquals("si besoin · alerte sous 8 comprimés", detail(DOLIPRANE, journal = emptyList()).couverture)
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

        assertEquals(CarteBoite(BoiteId("b2"), "entamée", "12½ sur 30 comprimés", "entrée le 2 déc. · périme le 30 avr. 2028"), entamee)
        assertEquals(CarteBoite(BoiteId("b4"), "fermée", "30 comprimés", "entrée le 12 déc."), fermee)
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
        assertEquals("Tout l'historique", etat.lienJournal)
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

    private val b2 = STOCK.boites.first { it.id.valeur == "b2" }

    /** Le panneau « Ajuster » de la boîte entamée b2 (12½ comprimés sur 30), ouvert sur [raison] avec [quantite] tapée. */
    private fun panneau(raison: RaisonAjustement?, quantite: String? = null, note: String = ""): PanneauAjustement {
        val ouvert = AjustementOuvert(b2.id).let { a -> raison?.let { a.avecRaison(it, b2) } ?: a }
        val tape = quantite?.let { ouvert.copy(quantite = it) } ?: ouvert
        return checkNotNull(detail(ajustement = tape.copy(note = note)).produits.first().boites.first().ajustement)
    }

    @Test
    fun `« Ajuster » se déplie dans la carte de la boîte, la raison d'abord, sans bouton tant qu'elle n'est pas choisie`() {
        assertNull(detail().produits.first().boites.first().ajustement)

        val p = panneau(null)

        assertEquals(listOf("recompté", "perte", "casse", "jeté", "autre"), p.raisons.map { it.libelle })
        assertEquals(emptyList(), p.raisons.filter { it.choisie })
        assertNull(p.question)
        assertFalse(p.peutEnregistrer)
        assertNull(detail(ajustement = AjustementOuvert(b2.id)).produits.first().boites[1].ajustement)
    }

    @Test
    fun `inventaire demande ce qu'il en reste, prérempli avec la valeur de l'appli, jamais au-delà des unités initiales`() {
        val p = panneau(RaisonAjustement.INVENTAIRE)

        assertEquals("Il en reste", p.question)
        assertEquals("12,5", p.quantite)
        assertEquals("comprimés", p.unite)
        assertTrue(p.peutEnregistrer)
        assertNull(p.note)
        assertTrue(panneau(RaisonAjustement.INVENTAIRE, "30").peutEnregistrer)
        assertFalse(panneau(RaisonAjustement.INVENTAIRE, "31").peutEnregistrer)
        assertFalse(panneau(RaisonAjustement.INVENTAIRE, "").peutEnregistrer)
    }

    @Test
    fun `perte et casse demandent combien en moins, décimales permises`() {
        val p = panneau(RaisonAjustement.PERTE)

        assertEquals("Combien en moins ?", p.question)
        assertEquals("", p.quantite)
        assertFalse(p.peutEnregistrer)
        assertTrue(panneau(RaisonAjustement.CASSE, "0,5").peutEnregistrer)
        assertFalse(panneau(RaisonAjustement.CASSE, "0").peutEnregistrer)
    }

    @Test
    fun `jeté sort toute la boîte sans saisie`() {
        val p = panneau(RaisonAjustement.JETE)

        assertNull(p.question)
        assertEquals("Toute la boîte sort du stock (12½ comprimés).", p.phrase)
        assertTrue(p.peutEnregistrer)
    }

    @Test
    fun `autre demande le compte réel et offre une note libre facultative`() {
        val p = panneau(RaisonAjustement.AUTRE, note = "retrouvée")

        assertEquals("Il en reste", p.question)
        assertEquals("12,5", p.quantite)
        assertEquals("retrouvée", p.note)
        assertEquals(listOf("autre"), p.raisons.filter { it.choisie }.map { it.libelle })
    }

    @Test
    fun `en bas du détail, « Boîtes vides » replié, puis chaque boîte vide avec sa date et « Remettre en stock »`() {
        assertEquals(BoitesVides("Boîtes vides", "1", emptyList()), detail().vides)

        val deplie = checkNotNull(detail(videsDepliees = true).vides)

        assertEquals(listOf(LigneBoiteVide(BoiteId("b1"), "Ramipril Biogaran 5 mg", "vidée le 14 nov.", "Remettre en stock")), deplie.boites)
        assertNull(detail(stock = STOCK.copy(boites = STOCK.boites.filter { it.statut != StatutBoite.VIDE })).vides)
    }

    @Test
    fun `« Remettre en stock » demande le compte réel, sans choix de raison, et exige qu'il en reste`() {
        val b1 = STOCK.boites.first { it.id.valeur == "b1" }
        val remise = AjustementOuvert.remise(b1.id)

        val p = checkNotNull(detail(ajustement = remise, videsDepliees = true).vides).boites.single().remise
        checkNotNull(p)
        assertEquals(emptyList(), p.raisons)
        assertEquals("Il en reste", p.question)
        assertEquals("", p.quantite)
        assertFalse(p.peutEnregistrer)
        assertTrue(checkNotNull(detail(ajustement = remise.copy(quantite = "8"), videsDepliees = true).vides).boites.single().remise!!.peutEnregistrer)
    }

    @Test
    fun `un ajustement se lit dans le journal avec sa raison et sa note`() {
        val perte = Mouvement(MouvementId("m9"), BoiteId("b2"), RAMIPRIL.id, LocalDateTime(2026, 12, 19, 9, 0), TypeMouvement.AJUSTEMENT, Quantite.parse("-2"), RaisonAjustement.PERTE)
        val autre = perte.copy(id = MouvementId("m10"), raison = RaisonAjustement.AUTRE, variation = Quantite.parse("1,5"), note = "retrouvée")

        val aujourdhui = detail(journal = listOf(perte, autre)).mouvements.single()

        assertEquals(
            listOf(LigneJournal("correction", "Ramipril Biogaran 5 mg · autre, retrouvée", "+1½"), LigneJournal("correction", "Ramipril Biogaran 5 mg · perte", "-2")),
            aujourdhui.mouvements,
        )
    }

    @Test
    fun `une prise se lit dans le journal avec son moment et son jour, même notée après minuit`() {
        val matin = Prise(PriseId("p-matin"), AUJOURDHUI, Moment.MATIN, LocalTime(8, 0), emptyList())
        val soirVeille = Prise(PriseId("p-soir"), LocalDate(2026, 12, 18), Moment.SOIR, LocalTime(19, 30), emptyList())
        val tard = Mouvement(MouvementId("m9"), BoiteId("b2"), RAMIPRIL.id, LocalDateTime(2026, 12, 19, 0, 40), TypeMouvement.PRISE, Quantite.parse("-1"), prise = soirVeille.id)
        val ceMatin = tard.copy(id = MouvementId("m10"), le = LocalDateTime(2026, 12, 19, 8, 4), prise = matin.id)

        val siBesoin = PriseDeclaree(PriseId("p-besoin"), LocalDateTime(2026, 12, 19, 10, 0), RAMIPRIL.id, Quantite.unites(1))
        val dansLaJournee = tard.copy(id = MouvementId("m11"), le = siBesoin.heureReelle, prise = siBesoin.id)

        val aujourdhui = checkNotNull(
            detailPrescription(RAMIPRIL.id, ORDONNANCES, STOCK, listOf(tard, ceMatin, dansLaJournee), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false, prises = Prises(listOf(matin, soirVeille), declarees = listOf(siBesoin))),
        ).mouvements.single()

        assertEquals(
            listOf(
                LigneJournal("prise", "Ramipril Biogaran 5 mg · Prise si besoin, 19 déc.", "-1"),
                LigneJournal("prise", "Ramipril Biogaran 5 mg · Prise du matin, 19 déc.", "-1"),
                LigneJournal("prise", "Ramipril Biogaran 5 mg · Prise du soir, 18 déc.", "-1"),
            ),
            aujourdhui.mouvements,
        )
    }

    @Test
    fun `le bandeau qui suit un ajustement dit le produit, la raison et l'écart, ou que rien ne change`() {
        val perte = STOCK.ajuster(b2.id, RaisonAjustement.PERTE, Quantite.unites(2), null, LocalDateTime(2026, 12, 19, 9, 0), IdsTest)
        assertEquals("Ramipril Biogaran 5 mg : perte, -2 comprimés", bandeauAjustement(perte, STOCK, ORDONNANCES))

        val rien = STOCK.ajuster(b2.id, RaisonAjustement.INVENTAIRE, Quantite.parse("12,5"), null, LocalDateTime(2026, 12, 19, 9, 0), IdsTest)
        assertEquals("Recompté : rien ne change", bandeauAjustement(rien, STOCK, ORDONNANCES))
    }
}

private object IdsTest : app.mediplanner.core.Identifiants {
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m99")
    override fun produit() = ProduitId("hors-base")
}
