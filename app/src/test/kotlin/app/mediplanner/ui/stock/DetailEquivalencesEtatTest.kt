package app.mediplanner.ui.stock

import app.mediplanner.core.Affectation
import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Identifiants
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
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Quantite
import app.mediplanner.core.ReglementBoite
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.TypeMouvement
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 20)
private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 0)

private val RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val RAMIPRIL_ROUX = LigneOrdonnance(LigneId("l2"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))
private val KARDEGIC = LigneOrdonnance(LigneId("l3"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))

private val MARTIN = Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 11, 2), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL, KARDEGIC))
private val ROUX = Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL_ROUX))
private val ORDONNANCES = Ordonnances(listOf(MARTIN, ROUX))

private val BIOGARAN = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
private val ARROW_10 = Produit("3400930000069", "Ramipril Arrow 10 mg", "plaquette(s) de 30 comprimé(s)", 30)

private fun boite(id: String, produit: Produit, restantes: String, statut: StatutBoite = StatutBoite.ENTAMEE, ligne: LigneId = RAMIPRIL.id) =
    Boite(BoiteId(id), produit.id, ligne, Quantite.unites(30), Quantite.parse(restantes), statut, LocalDate(2026, 12, 1))

private val STOCK = Stock(
    listOf(BIOGARAN, ARROW_10),
    listOf(Equivalence(BIOGARAN.id, RAMIPRIL.id, Quantite.unites(1)), Equivalence(ARROW_10.id, RAMIPRIL.id, Quantite.unites(2))),
    listOf(boite("b1", BIOGARAN, "10"), boite("b2", ARROW_10, "12"), boite("b3", ARROW_10, "30", StatutBoite.FERMEE)),
)

private object Ids : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private fun detail(stock: Stock = STOCK, journal: List<Mouvement> = emptyList(), ratioEdite: RatioEdite? = null, pasCeMedicament: ProduitId? = null) =
    checkNotNull(
        detailPrescription(
            RAMIPRIL.id, ORDONNANCES, stock, journal, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false,
            ratioEdite = ratioEdite, pasCeMedicament = pasCeMedicament,
        ),
    )

class DetailEquivalencesEtatTest {
    @Test
    fun `chaque boîte offre le lien discret « Changer de prescription »`() {
        assertTrue(detail().produits.flatMap { it.boites }.all { it.autrePrescription == "Changer de prescription" })
    }

    @Test
    fun `le détail liste les produits équivalents avec leur ratio en clair`() {
        val etat = detail()

        assertEquals("Ces produits sont équivalents à Ramipril 5 mg", etat.titreEquivalents)
        assertEquals(listOf("Ramipril Biogaran 5 mg", "Ramipril Arrow 10 mg"), etat.equivalents.map { it.nom })
        assertEquals(listOf("1 comprimé = 1 comprimé de Ramipril 5 mg", "1 comprimé = 2 comprimés de Ramipril 5 mg"), etat.equivalents.map { it.ratio })
        assertEquals("Modifier l'équivalence", etat.equivalents.first().modifier)
        assertEquals("Ce n'est pas ce médicament", etat.equivalents.first().pasCeMedicament)
    }

    @Test
    fun `un produit équivalent sans boîte reste listé, et une boîte d'un autre ratio le rappelle sous son produit`() {
        val etat = detail(stock = STOCK.copy(boites = STOCK.boites.filter { it.produit == ARROW_10.id }))

        assertEquals(2, etat.equivalents.size)
        assertEquals("1 comprimé = 2 comprimés de Ramipril 5 mg", etat.produits.single().ratio)
        assertNull(detail().produits.first().ratio)
    }

    @Test
    fun `« Modifier le ratio » ouvre la phrase préremplie, et « Enregistrer » exige un ratio positif`() {
        val ouvert = detail(ratioEdite = RatioEdite(ARROW_10.id, "2")).equivalents.single { it.nom == ARROW_10.nom }.ratioOuvert
        checkNotNull(ouvert)
        assertEquals(PhraseRatio("1 comprimé de Ramipril Arrow 10 mg =", "2", "comprimé(s) de Ramipril 5 mg", false), ouvert.phrase)
        assertTrue(ouvert.peutEnregistrer)
        assertFalse(detail(ratioEdite = RatioEdite(ARROW_10.id, "0")).equivalents[1].ratioOuvert!!.peutEnregistrer)
        assertFalse(detail(ratioEdite = RatioEdite(ARROW_10.id, "")).equivalents[1].ratioOuvert!!.peutEnregistrer)
        assertNull(detail(ratioEdite = RatioEdite(ARROW_10.id, "2")).equivalents[0].ratioOuvert)
    }

    @Test
    fun `« Ce n'est pas ce médicament » demande d'abord ce que deviennent les boîtes non vides de ce produit`() {
        val panneau = checkNotNull(detail(pasCeMedicament = ARROW_10.id).equivalents[1].retrait)

        assertEquals("Il reste 2 boîtes de Ramipril Arrow 10 mg pour cette prescription. Que deviennent-elles ?", panneau.phrase)
        assertEquals(
            listOf(
                BoiteARegler(BoiteId("b2"), "entamée · 12 sur 30 comprimés · entrée le 1er déc."),
                BoiteARegler(BoiteId("b3"), "fermée · 30 comprimés · entrée le 1er déc."),
            ),
            panneau.boites,
        )
        assertEquals(listOf("Changer de prescription", "Sortir du stock"), listOf(panneau.changer, panneau.sortir))
        assertFalse(panneau.peutConfirmer)
    }

    @Test
    fun `sans boîte non vide, « Ce n'est pas ce médicament » se confirme d'un geste`() {
        val sansArrow = STOCK.copy(boites = STOCK.boites.filter { it.produit != ARROW_10.id } + boite("b9", ARROW_10, "0", StatutBoite.VIDE))

        val panneau = checkNotNull(detail(stock = sansArrow, pasCeMedicament = ARROW_10.id).equivalents[1].retrait)

        assertEquals("Ramipril Arrow 10 mg ne comptera plus pour Ramipril 5 mg.", panneau.phrase)
        assertEquals(emptyList(), panneau.boites)
        assertTrue(panneau.peutConfirmer)
    }

    @Test
    fun `une réaffectation s'affiche « rattachement » dans les deux journaux, sans variation`() {
        val rattachement = Mouvement(MouvementId("m1"), BoiteId("b2"), RAMIPRIL.id, MAINTENANT, TypeMouvement.REAFFECTATION, Quantite.ZERO, vers = RAMIPRIL_ROUX.id)

        assertEquals(
            LigneJournal("déplacée", "Ramipril Arrow 10 mg · vers Ramipril 5 mg (Dr Roux)", ""),
            detail(journal = listOf(rattachement)).mouvements.single().mouvements.single(),
        )
        val chezRoux = checkNotNull(detailPrescription(RAMIPRIL_ROUX.id, ORDONNANCES, STOCK, listOf(rattachement), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false))
        assertEquals(LigneJournal("déplacée", "Ramipril Arrow 10 mg · depuis Ramipril 5 mg (Dr Martin)", ""), chezRoux.mouvements.single().mouvements.single())
    }

    @Test
    fun `la feuille « Pour quelle prescription est cette boîte ? » liste les prescriptions, les probables d'abord`() {
        val prescriptions = listOf(PrescriptionARattacher(RAMIPRIL_ROUX, ROUX, true), PrescriptionARattacher(KARDEGIC, MARTIN, false))

        val feuille = feuilleReaffectation(ARROW_10, prescriptions, null, null)

        assertEquals("Pour quelle prescription est cette boîte ?", feuille.titre)
        assertEquals(listOf("Ramipril 5 mg"), feuille.probables.map { it.libelle })
        assertEquals(listOf("Kardégic 75 mg"), feuille.autres.map { it.libelle })
        assertNull(feuille.ratio)
    }

    @Test
    fun `vers une prescription sans équivalence, la feuille montre la phrase du ratio, et « Enregistrer » exige un ratio`() {
        val prescriptions = listOf(PrescriptionARattacher(KARDEGIC, MARTIN, false))

        val feuille = feuilleReaffectation(ARROW_10, prescriptions, Affectation.Manuelle(KARDEGIC.id, Quantite.unites(1)), "1")

        assertEquals(PhraseRatio("1 comprimé de Ramipril Arrow 10 mg =", "1", "sachet(s) de Kardégic 75 mg", false), feuille.ratio)
        assertEquals("Kardégic 75 mg", feuille.choisie?.libelle)
        assertTrue(feuille.peutEnregistrer)
        assertFalse(feuilleReaffectation(ARROW_10, prescriptions, Affectation.Manuelle(KARDEGIC.id, null), "").peutEnregistrer)
    }

    @Test
    fun `le bandeau dit où la boîte compte désormais, ou que le produit ne compte plus pour la prescription`() {
        val reaffectee = STOCK.reaffecter(BoiteId("b2"), Affectation.Manuelle(RAMIPRIL_ROUX.id, Quantite.unites(2)), ORDONNANCES, MAINTENANT, Ids)
        assertEquals("Ramipril Arrow 10 mg compté pour Ramipril 5 mg (Dr Roux)", bandeauStock(reaffectee, STOCK, ORDONNANCES))

        val un = STOCK.reglerPasCeMedicament(BoiteId("b2"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, Ids)
        assertEquals("Ramipril Arrow 10 mg sorti du stock", bandeauStock(un, STOCK, ORDONNANCES))
        val deux = un.stock.reglerPasCeMedicament(BoiteId("b3"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, Ids)
        assertEquals("Ramipril Arrow 10 mg ne compte plus pour Ramipril 5 mg (Dr Martin)", bandeauStock(deux, un.stock, ORDONNANCES))
    }

    @Test
    fun `jamais le mot « ligne » dans les équivalents ni leurs panneaux`() {
        val etat = detail(ratioEdite = RatioEdite(ARROW_10.id, "2"), pasCeMedicament = ARROW_10.id)
        val textes = listOf(etat.titreEquivalents) + etat.equivalents.flatMap { e ->
            listOfNotNull(e.nom, e.ratio, e.modifier, e.pasCeMedicament, e.retrait?.phrase) + e.retrait?.boites.orEmpty().map { it.texte }
        }
        assertFalse(textes.any { "ligne" in it.lowercase() })
    }

    @Test
    fun `une boîte vide d'un produit qui ne compte plus pour la prescription n'offre pas « Remettre en stock »`() {
        val un = STOCK.reglerPasCeMedicament(BoiteId("b2"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, Ids)
        val deux = un.stock.reglerPasCeMedicament(BoiteId("b3"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, Ids)

        val vides = checkNotNull(detailPrescription(RAMIPRIL.id, ORDONNANCES, deux.stock, emptyList(), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false, videsDepliees = true)?.vides)

        assertEquals(listOf(null, null), vides.boites.map { it.action })
        assertEquals(listOf("Remettre en stock"), checkNotNull(detail(stock = un.stock.copy(boites = un.stock.boites)).let {
            detailPrescription(RAMIPRIL.id, ORDONNANCES, un.stock, emptyList(), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false, videsDepliees = true)?.vides
        }).boites.map { it.action })
    }

    @Test
    fun `le bandeau d'un ratio modifié donne le nouveau ratio, celui d'une équivalence supprimée sans boîte le dit aussi`() {
        val modifie = STOCK.modifierRatio(ARROW_10.id, RAMIPRIL.id, Quantite.unites(3))
        assertEquals("Ramipril Arrow 10 mg : 1 comprimé = 3 comprimés de Ramipril 5 mg", bandeauStock(modifie, STOCK, ORDONNANCES))

        val sansArrow = STOCK.copy(boites = STOCK.boites.filter { it.produit != ARROW_10.id })
        val supprimee = sansArrow.supprimerEquivalence(ARROW_10.id, RAMIPRIL.id)
        assertEquals("Ramipril Arrow 10 mg ne compte plus pour Ramipril 5 mg (Dr Martin)", bandeauStock(supprimee, sansArrow, ORDONNANCES))
    }

    @Test
    fun `chaque geste du détail laisse de quoi l'annuler`() {
        val ratio = STOCK.modifierRatio(ARROW_10.id, RAMIPRIL.id, Quantite.unites(3))
        val reaffectee = STOCK.reaffecter(BoiteId("b2"), Affectation.Manuelle(RAMIPRIL_ROUX.id, Quantite.unites(2)), ORDONNANCES, MAINTENANT, Ids)
        val sortie = STOCK.reglerPasCeMedicament(BoiteId("b2"), ReglementBoite.SortirDuStock, ORDONNANCES, MAINTENANT, Ids)

        assertTrue(listOf(ratio, reaffectee, sortie).all { it.annulation != null })
    }

    @Test
    fun `le médicament prescrit n'est pas listé parmi les produits équivalents, ses boîtes restent`() {
        val etat = checkNotNull(
            detailPrescription(RAMIPRIL.id, ORDONNANCES, STOCK, emptyList(), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false, prescrits = setOf(BIOGARAN.id)),
        )

        assertEquals(listOf("Ramipril Arrow 10 mg"), etat.equivalents.map { it.nom })
        assertEquals(listOf("Ramipril Biogaran 5 mg", "Ramipril Arrow 10 mg"), etat.produits.map { it.nom })
    }
}
