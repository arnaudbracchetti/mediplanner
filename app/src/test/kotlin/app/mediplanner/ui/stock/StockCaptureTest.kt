package app.mediplanner.ui.stock

import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Boite
import app.mediplanner.core.Affectation
import app.mediplanner.core.BoiteId
import app.mediplanner.core.PrescriptionARattacher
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
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Proposition
import app.mediplanner.core.Reponse
import app.mediplanner.core.queDeviennentCesBoites
import app.mediplanner.ui.ordonnances.FeuilleDevenirEcran
import app.mediplanner.ui.ordonnances.feuilleDevenir
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.Identifiants
import app.mediplanner.core.OrdonnanceId as IdOrdonnance
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.SeuilMinimum
import app.mediplanner.core.UniteSeuil
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.Mouvement
import app.mediplanner.core.MouvementId
import app.mediplanner.core.TypeMouvement
import kotlinx.datetime.LocalDateTime
import app.mediplanner.ui.theme.Couleurs
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures de l'onglet Stock et de l'entrée de boîtes (l'aperçu de l'appareil photo ne se capture pas : seul le bas du scan).
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class StockCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val ramipril = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))
    private val metformine = LigneOrdonnance(
        LigneId("l2"), "Metformine 500 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1), Moment.SOIR to Quantite.unites(1)),
    )
    private val kardegic = LigneOrdonnance(LigneId("l3"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
    private val doliprane = LigneOrdonnance(
        LigneId("l4"), "Paracétamol 1 g", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)), seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES),
    )
    private val bisoprolol = LigneOrdonnance(LigneId("l5"), "Bisoprolol 2,5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.DEMI))

    private val ordonnances = Ordonnances(
        listOf(
            Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 1, 5), "Dr Bernard", Nature.ARenouveler(Duree(12, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(ramipril, metformine)),
            Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 6, 2), "Dr Nguyen", Nature.ARenouveler(Duree(12, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(kardegic, doliprane)),
            Ordonnance(OrdonnanceId("o3"), LocalDate(2026, 9, 1), "Dr Leroy", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(bisoprolol)),
        ),
    )

    private val pRamipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
    private val pMetformine = Produit("3400930000014", "Metformine Arrow 500 mg", "60 comprimé(s)", 60)
    private val pKardegic = Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", null)
    private val pDoliprane = Produit("3400930000021", "Doliprane 1000 mg", "8 comprimé(s)", 8)

    private fun boite(id: String, ligne: LineRef, restantes: Int, initiales: Int = 30) = Boite(
        BoiteId(id), ligne.produit, ligne.id, Quantite.unites(initiales), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1),
    )

    private data class LineRef(val id: LigneId, val produit: ProduitId)

    private val stock = Stock(
        listOf(pRamipril, pMetformine, pKardegic, pDoliprane),
        listOf(
            Equivalence(pRamipril.id, ramipril.id, Quantite.unites(1)),
            Equivalence(pMetformine.id, metformine.id, Quantite.unites(1)),
            Equivalence(pKardegic.id, kardegic.id, Quantite.unites(1)),
            Equivalence(pDoliprane.id, doliprane.id, Quantite.unites(1)),
            Equivalence(pRamipril.id, bisoprolol.id, Quantite.unites(1)),
        ),
        listOf(
            boite("b1", LineRef(ramipril.id, pRamipril.id), 9),
            boite("b2", LineRef(metformine.id, pMetformine.id), 22, 60),
            boite("b3", LineRef(metformine.id, pMetformine.id), 60, 60),
            boite("b4", LineRef(doliprane.id, pDoliprane.id), 5, 8),
            boite("b8", LineRef(doliprane.id, pDoliprane.id), 8, 8),
            boite("b9", LineRef(bisoprolol.id, pRamipril.id), 2),
        ),
    )

    private val aujourdhui = LocalDate(2026, 12, 19)
    private val gestes = GestesRecapitulatif({ _, _ -> }, { _, _ -> }, { _, _ -> }, { _, _ -> })

    private fun capturer(fichier: String, contenu: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { contenu() }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/$fichier")
    }

    @Test
    fun onglet() = capturer("stock-1-onglet.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Pervenche)) { OngletStockEcran(ongletStock(ordonnances, stock, aujourdhui, SeuilCouverture.PAR_DEFAUT), null, onEntrer = {}) }
    }

    @Test
    fun scan() = capturer("stock-2-scan-boite-ajoutee.png") {
        val brouillon = BrouillonEntree().ajouter(pRamipril, ramipril.id).ajouter(pRamipril, ramipril.id)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            Column(Modifier.align(Alignment.BottomCenter).padding(20.dp)) {
                BasDuScan(bandeauScan(LectureBoite.Ajoutee(brouillon, pRamipril)), brouillon.nombreDeBoites, onRecapitulatif = {}, onAnnuler = {})
            }
        }
    }

    @Test
    fun recapitulatif() = capturer("stock-3-recapitulatif.png") {
        val brouillon = BrouillonEntree().ajouter(pRamipril, ramipril.id).ajouter(pRamipril, ramipril.id).ajouter(pKardegic, kardegic.id)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances), null, gestes, {}, {}, {})
        }
    }

    @Test
    fun apresEntree() = capturer("stock-4-boites-entrees.png") {
        val entrees = stock.copy(
            boites = stock.boites + boite("b5", LineRef(ramipril.id, pRamipril.id), 30) + boite("b6", LineRef(ramipril.id, pRamipril.id), 30) +
                boite("b7", LineRef(kardegic.id, pKardegic.id), 30),
        )
        Box(Modifier.fillMaxSize().background(Couleurs.Pervenche)) {
            OngletStockEcran(ongletStock(ordonnances, entrees, aujourdhui, SeuilCouverture.PAR_DEFAUT), confirmationEntree(3), onEntrer = {})
        }
    }

    private val pTriatec = Produit("3400930000045", "Triatec 5 mg", "plaquette(s) de 90 comprimé(s)", 90)
    private val pZentiva = Produit("3400930000069", "Ramipril Zentiva 10 mg", "plaquette(s) de 30 comprimé(s)", 30)
    private val pLevothyrox = Produit("3400930000076", "Levothyrox 75 microgrammes", "plaquette(s) de 30 comprimé(s)", 30)

    @Test
    fun recapitulatifGeneriques() = capturer("stock-5-recapitulatif-generiques.png") {
        val brouillon = BrouillonEntree()
            .ajouter(pTriatec, Affectation.Generique(ramipril.id))
            .ajouter(pZentiva, Affectation.Manuelle(ramipril.id, Quantite.unites(2)))
            .ajouter(pLevothyrox, Affectation.Aucune(prescriptionProbable = false))
            .ajouter(pMetformine, Affectation.AChoisir(listOf(metformine.id, kardegic.id)))
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances), null, gestes, {}, {}, {})
        }
    }

    @Test
    fun feuilleRattachement() = capturer("stock-6-rattacher-a-une-prescription.png") {
        val (o1, o2) = ordonnances.liste
        val prescriptions = listOf(
            PrescriptionARattacher(ramipril, o1, probable = true),
            PrescriptionARattacher(metformine, o1, probable = false),
            PrescriptionARattacher(kardegic, o2, probable = false),
            PrescriptionARattacher(doliprane, o2, probable = false),
        )
        val brouillon = BrouillonEntree().ajouter(pZentiva, Affectation.Aucune(prescriptionProbable = true))
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances), null, gestes, {}, {}, {})
            FeuilleRattachement(feuilleRattachement(pZentiva, prescriptions), {}, {})
        }
    }

    /** Ramipril : une boîte Biogaran entamée, une fermée, et une Triatec fermée, avec leur journal. */
    private val detailRamipril = stock.copy(
        produits = stock.produits + pTriatec,
        equivalences = stock.equivalences + Equivalence(pTriatec.id, ramipril.id, Quantite.unites(1)),
        boites = stock.boites +
            Boite(BoiteId("b10"), pRamipril.id, ramipril.id, Quantite.unites(30), Quantite.unites(30), StatutBoite.FERMEE, LocalDate(2026, 12, 12), peremption = LocalDate(2028, 4, 30)) +
            Boite(BoiteId("b11"), pTriatec.id, ramipril.id, Quantite.unites(90), Quantite.unites(90), StatutBoite.FERMEE, LocalDate(2026, 12, 12)),
    )
    private val journalRamipril = listOf(
        Mouvement(MouvementId("m1"), BoiteId("b1"), ramipril.id, LocalDateTime(2026, 12, 1, 9, 0), TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(30)),
        Mouvement(MouvementId("m3"), BoiteId("b10"), ramipril.id, LocalDateTime(2026, 12, 12, 10, 0), TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(30)),
        Mouvement(MouvementId("m4"), BoiteId("b11"), ramipril.id, LocalDateTime(2026, 12, 12, 10, 0), TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(90)),
    )

    @Test
    fun detail() = capturer("stock-7-detail-prescription.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            DetailPrescriptionEcran(
                checkNotNull(detailPrescription(ramipril.id, ordonnances, detailRamipril, journalRamipril, aujourdhui, SeuilCouverture.PAR_DEFAUT, false)),
                gestesDetail, {},
            )
        }
    }

    private val gestesDetail = GestesDetail({}, {}, {}, {}, {}, {}, {}, {}, {})

    @Test
    fun ajuster() = capturer("stock-8-ajuster-une-boite.png") {
        val b1 = detailRamipril.boites.first { it.id == BoiteId("b1") }
        val ouvert = AjustementOuvert(b1.id).avecRaison(RaisonAjustement.INVENTAIRE, b1).copy(quantite = "7,5")
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            DetailPrescriptionEcran(
                checkNotNull(detailPrescription(ramipril.id, ordonnances, detailRamipril, journalRamipril, aujourdhui, SeuilCouverture.PAR_DEFAUT, false, ouvert)),
                gestesDetail, {},
            )
        }
    }

    private val ids = object : Identifiants {
        override fun ordonnance() = IdOrdonnance("o9")
        override fun ligne() = LigneId("l9")
        override fun boite() = BoiteId("b99")
        override fun mouvement() = MouvementId("m9")
        override fun produit() = ProduitId("hors-base")
    }

    @Test
    fun apresAjustement() = capturer("stock-9-ajustement-annuler.png") {
        val perte = detailRamipril.ajuster(BoiteId("b1"), RaisonAjustement.PERTE, Quantite.unites(2), null, LocalDateTime(2026, 12, 19, 11, 0), ids)
        val journal = journalRamipril + perte.effets.filterIsInstance<app.mediplanner.core.Effet.MouvementAjoute>().map { it.mouvement }
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            DetailPrescriptionEcran(
                checkNotNull(detailPrescription(ramipril.id, ordonnances, perte.stock, journal, aujourdhui, SeuilCouverture.PAR_DEFAUT, false)),
                gestesDetail, {},
                bandeau = bandeauAjustement(perte, detailRamipril, ordonnances),
            )
        }
    }

    @Test
    fun boitesVides() = capturer("stock-10-boites-vides.png") {
        val vides = stock.copy(
            boites = stock.boites +
                Boite(BoiteId("b12"), pRamipril.id, ramipril.id, Quantite.unites(30), Quantite.ZERO, StatutBoite.VIDE, LocalDate(2026, 10, 2), LocalDate(2026, 11, 14)) +
                Boite(BoiteId("b13"), pRamipril.id, ramipril.id, Quantite.unites(30), Quantite.ZERO, StatutBoite.VIDE, LocalDate(2026, 9, 1), LocalDate(2026, 10, 17)),
        )
        val remise = AjustementOuvert.remise(BoiteId("b12")).copy(quantite = "12")
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            DetailPrescriptionEcran(
                checkNotNull(detailPrescription(ramipril.id, ordonnances, vides, journalRamipril.take(1), aujourdhui, SeuilCouverture.PAR_DEFAUT, false, remise, videsDepliees = true)),
                gestesDetail, {},
            )
        }
    }

    /** Ramipril : une boîte Biogaran entamée et une boîte Zentiva 10 mg, comptée double. */
    private val avecZentiva = stock.copy(
        produits = stock.produits + pZentiva,
        equivalences = stock.equivalences + Equivalence(pZentiva.id, ramipril.id, Quantite.unites(2)),
        boites = stock.boites + Boite(BoiteId("b14"), pZentiva.id, ramipril.id, Quantite.unites(30), Quantite.unites(18), StatutBoite.ENTAMEE, LocalDate(2026, 12, 5)),
    )
    private val journalZentiva = journalRamipril.take(1) +
        Mouvement(MouvementId("m5"), BoiteId("b14"), ramipril.id, LocalDateTime(2026, 12, 5, 9, 0), TypeMouvement.ENTREE_DE_BOITE, Quantite.unites(30))

    private fun detailZentiva(ratioEdite: RatioEdite? = null, pasCeMedicament: ProduitId? = null) = checkNotNull(
        detailPrescription(ramipril.id, ordonnances, avecZentiva, journalZentiva, aujourdhui, SeuilCouverture.PAR_DEFAUT, false, ratioEdite = ratioEdite, pasCeMedicament = pasCeMedicament),
    )

    @Test
    fun produitsEquivalents() = defiler("stock-11-produits-equivalents.png", detailZentiva(), "1 comprimé = 2 comprimés de Ramipril 5 mg")

    @Test
    fun modifierLeRatio() = defiler("stock-12-modifier-le-ratio.png", detailZentiva(ratioEdite = RatioEdite(pZentiva.id, "2")), "Enregistrer")

    @Test
    fun pasCeMedicament() = defiler("stock-13-pas-ce-medicament.png", detailZentiva(pasCeMedicament = pZentiva.id), "Sortir du stock")

    /** Capture le détail après avoir fait défiler jusqu'au dernier texte [jusqua]. */
    private fun defiler(fichier: String, etat: DetailPrescriptionEtat, jusqua: String) {
        compose.setContent { Box(Modifier.fillMaxSize().background(Couleurs.Papier)) { DetailPrescriptionEcran(etat, gestesDetail, {}) } }
        compose.onAllNodesWithText(jusqua, useUnmergedTree = true).onLast().performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/captures/$fichier")
    }

    @Test
    fun autrePrescription() = capturer("stock-14-autre-prescription.png") {
        val (o1, o2) = ordonnances.liste
        val prescriptions = listOf(PrescriptionARattacher(metformine, o1, probable = false), PrescriptionARattacher(kardegic, o2, probable = false))
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            DetailPrescriptionEcran(detailZentiva(), gestesDetail, {})
            FeuilleReaffectation(
                feuilleReaffectation(pZentiva, prescriptions, Affectation.Manuelle(metformine.id, Quantite.unites(1)), "1"),
                {}, {}, {}, {},
            )
        }
    }

    @Test
    fun apresRattachement() {
        val reaffectee = avecZentiva.reaffecter(BoiteId("b14"), Affectation.Manuelle(bisoprolol.id, Quantite.unites(4)), ordonnances, LocalDateTime(2026, 12, 19, 11, 0), ids)
        val journal = journalZentiva + reaffectee.effets.filterIsInstance<app.mediplanner.core.Effet.MouvementAjoute>().map { it.mouvement }
        defiler(
            "stock-15-rattachement-au-journal.png",
            checkNotNull(detailPrescription(ramipril.id, ordonnances, reaffectee.stock, journal, aujourdhui, SeuilCouverture.PAR_DEFAUT, false)),
            "déplacée",
        )
    }

    /** Trois Ramipril que le Dr Bernard et le Dr Leroy prescrivent tous les deux. */
    private val troisRamipril = (1..3).fold(BrouillonEntree()) { b, _ -> b.ajouter(pRamipril, Affectation.AChoisir(listOf(ramipril.id, bisoprolol.id))) }

    @Test
    fun plusieursPrescriptions() = capturer("stock-16-plusieurs-prescriptions.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(troisRamipril, ordonnances, stock), null, gestes, {}, {}, {})
        }
    }

    @Test
    fun repartir() = capturer("stock-17-repartir.png") {
        val brouillon = troisRamipril.choisir(0, ramipril.id, stock)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances, stock, repartition = RepartitionOuverte(0, "1")), null, gestes, {}, {}, {})
        }
    }

    @Test
    fun repartiEtEntamee() = capturer("stock-18-reparti-et-boite-entamee.png") {
        val brouillon = troisRamipril.choisir(0, ramipril.id, stock).repartir(0, 1).choisir(1, bisoprolol.id, stock)
            .ajouter(pMetformine, metformine.id).ajouter(pMetformine, metformine.id).entamer(2)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances, stock, menu = 0), null, gestes, {}, {}, {})
        }
    }

    @Test
    fun boiteEntameeEnBas() {
        val brouillon = troisRamipril.choisir(0, ramipril.id, stock).repartir(0, 1).choisir(1, bisoprolol.id, stock)
            .ajouter(pMetformine, metformine.id).ajouter(pMetformine, metformine.id).entamer(2)
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
                RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances, stock), null, gestes, {}, {}, {})
            }
        }
        compose.onAllNodesWithText("Scanner d'autres boîtes", useUnmergedTree = true).onLast().performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/captures/stock-19-boite-entamee.png")
    }

    @Test
    fun reprendreEntree() = capturer("stock-20-reprendre-l-entree.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Pervenche)) {
            OngletStockEcran(ongletStock(ordonnances, stock, aujourdhui, SeuilCouverture.PAR_DEFAUT), null, onEntrer = {})
            FeuilleReprise(feuilleReprise(5), {}, {}, {})
        }
    }

    private val pInconnu = Produit("3400930000090", "", "", null)
    private val gestesSaisie = GestesSaisie({}, {}, {}, {}, {}, {}, {}, {})
    private val triatec = Specialite("60001", "TRIATEC 5 mg, comprimé sécable")

    @Test
    fun scanProduitInconnu() = capturer("stock-21-scan-produit-inconnu.png") {
        val brouillon = BrouillonEntree().ajouter(pInconnu, Affectation.Aucune(prescriptionProbable = false), aCompleter = true)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            Column(Modifier.align(Alignment.BottomCenter).padding(20.dp)) {
                BasDuScan(bandeauScan(LectureBoite.Ajoutee(brouillon, pInconnu)), brouillon.nombreDeBoites, onRecapitulatif = {}, onSaisir = {})
            }
        }
    }

    @Test
    fun produitInconnuEtHorsBase() = capturer("stock-22-produit-inconnu-et-hors-base.png") {
        val brouillon = BrouillonEntree()
            .ajouter(pInconnu, Affectation.Aucune(prescriptionProbable = false), aCompleter = true)
            .ajouter(Produit(ProduitId("interne-1"), null, "Arnica montana 9 CH", "", 80), Affectation.Aucune(prescriptionProbable = false))
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, ordonnances), null, gestes, {}, {}, {})
        }
    }

    @Test
    fun saisirALaMain() = capturer("stock-23-saisir-a-la-main.png") {
        val ramiprils = listOf(
            triatec,
            Specialite("60006", "RAMIPRIL ARROW 5 mg, comprimé sécable"),
            Specialite("60003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable"),
        )
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            SaisieALaMainEcran(saisieALaMain(SaisieOuverte(texte = "ramipril 5", resultats = ramiprils, cherche = "ramipril 5")), gestesSaisie)
        }
    }

    @Test
    fun saisirALaMainListeIncomplete() = capturer("stock-26-voir-plus.png") {
        val paracetamols = listOf(
            Specialite("60101", "DOLIPRANE 500 mg, comprimé"),
            Specialite("60102", "PARACETAMOL ARROW 500 mg, comprimé"),
            Specialite("60103", "PARACETAMOL BIOGARAN 500 mg, comprimé"),
            Specialite("60104", "PARACETAMOL EG 500 mg, comprimé"),
            Specialite("60105", "PARACETAMOL MYLAN 500 mg, comprimé"),
            Specialite("60106", "PARACETAMOL SANDOZ 500 mg, comprimé"),
            Specialite("60107", "PARACETAMOL TEVA 500 mg, comprimé"),
            Specialite("60108", "PARACETAMOL ZENTIVA 500 mg, comprimé"),
        )
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            SaisieALaMainEcran(
                saisieALaMain(SaisieOuverte(texte = "paracetamol", resultats = paracetamols, cherche = "paracetamol", encore = true)),
                gestesSaisie,
            )
        }
    }

    @Test
    fun conditionnements() = capturer("stock-24-conditionnements.png") {
        val conditionnements = listOf(
            Presentation("3400930000045", "60001", "plaquette(s) PVC aluminium de 30 comprimé(s)", 30),
            Presentation("3400930000052", "60001", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90),
        )
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            SaisieALaMainEcran(saisieALaMain(SaisieOuverte(texte = "triatec", specialite = triatec, conditionnements = conditionnements)), gestesSaisie)
        }
    }

    @Test
    fun horsBase() = capturer("stock-25-hors-base.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            SaisieALaMainEcran(saisieALaMain(SaisieOuverte(texte = "arnica", horsBase = HorsBaseTape("Arnica montana 9 CH", "80"))), gestesSaisie)
        }
    }

    /** Le renouvellement du Dr Bernard, en attente : il reprend le Ramipril, pas la Metformine. */
    private val reprise = ramipril.copy(id = LigneId("r1"), reprend = ramipril.id)
    private val renouvellement = Ordonnance(
        OrdonnanceId("o4"), LocalDate(2026, 12, 15), "Dr Bernard", Nature.ARenouveler(Duree(12, UniteDuree.MOIS)), StatutOrdonnance.EN_ATTENTE,
        listOf(reprise), remplace = OrdonnanceId("o1"),
    )
    private val avecRenouvellement = Ordonnances(ordonnances.liste + renouvellement)

    @Test
    fun commencerUneOrdonnanceEnAttente() = capturer("stock-27-commencer-une-ordonnance-en-attente.png") {
        val brouillon = BrouillonEntree(BrouillonEntree().ajouter(pRamipril, ramipril.id).ajouter(pRamipril, ramipril.id).rangees, listOf(Proposition(renouvellement.id)))
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(brouillon, avecRenouvellement, stock), null, gestes, {}, {}, {})
        }
    }

    private val commencee = BrouillonEntree(
        BrouillonEntree().ajouter(pRamipril, reprise.id).ajouter(pRamipril, reprise.id).rangees,
        listOf(Proposition(renouvellement.id, Reponse.COMMENCER)),
    )

    @Test
    fun queDeviennentALEntree() = capturer("stock-28-que-deviennent-a-l-entree.png") {
        val monde = commencee.monde(avecRenouvellement, stock, aujourdhui)
        val devenir = stock.queDeviennentCesBoites(monde.avant, monde.geste)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            RecapitulatifEntreeEcran(recapitulatifEntree(commencee, monde.ordonnances, monde.stock), null, gestes, {}, {}, {})
            FeuilleDevenirEcran(feuilleDevenir(devenir, stock, monde.ordonnances, "Entrer en stock"), { _, _ -> }, {}, {})
        }
    }
}
