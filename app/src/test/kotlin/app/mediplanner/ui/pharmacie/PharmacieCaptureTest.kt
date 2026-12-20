package app.mediplanner.ui.pharmacie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.HorizonPharmacie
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
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.SeuilMinimum
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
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
 * Captures de l'onglet Pharmacie.
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class PharmacieCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val ramipril = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))
    private val metformine = LigneOrdonnance(
        LigneId("l2"), "Metformine 500 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1), Moment.SOIR to Quantite.unites(1)),
    )
    private val atorvastatine = LigneOrdonnance(LigneId("l3"), "Atorvastatine 20 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
    private val kardegic = LigneOrdonnance(LigneId("l4"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
    private val doliprane = LigneOrdonnance(
        LigneId("l5"), "Paracétamol 1 g", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)), seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES),
    )
    private val bisoprolol = LigneOrdonnance(LigneId("l6"), "Bisoprolol 2,5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.DEMI))
    private val levothyrox = LigneOrdonnance(LigneId("l7"), "Levothyrox 75 µg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))

    private fun aRenouveler(id: String, date: LocalDate, medecin: String, mois: Int, vararg lignes: LigneOrdonnance, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE, remplace: String? = null) =
        Ordonnance(OrdonnanceId(id), date, medecin, Nature.ARenouveler(Duree(mois, UniteDuree.MOIS)), statut, lignes.toList(), remplace = remplace?.let(::OrdonnanceId))

    private val ordonnances = Ordonnances(
        listOf(
            aRenouveler("o1", LocalDate(2026, 1, 5), "Dr Bernard", 12, ramipril, metformine, atorvastatine),
            aRenouveler("o2", LocalDate(2026, 6, 2), "Dr Nguyen", 12, kardegic, doliprane),
            aRenouveler("o5", LocalDate(2026, 12, 14), "Dr Nguyen", 12, kardegic.copy(id = LigneId("l9")), statut = StatutOrdonnance.EN_ATTENTE, remplace = "o2"),
            aRenouveler("o3", LocalDate(2026, 9, 1), "Dr Leroy", 3, bisoprolol),
            aRenouveler("o4", LocalDate(2026, 10, 12), "Dr Moreau", 6, levothyrox),
        ),
    )

    private val pRamipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
    private val pMetformine = Produit("3400930000014", "Metformine Arrow 500 mg", "60 comprimé(s)", 60)
    private val pAtorvastatine = Produit("3400930000052", "Atorvastatine Teva 20 mg", "90 comprimé(s)", 90)
    private val pDoliprane = Produit("3400930000021", "Doliprane 1000 mg", "8 comprimé(s)", 8)
    private val pBisoprolol = Produit("3400930000083", "Bisoprolol Mylan 2,5 mg", "30 comprimé(s)", 30)
    private val pLevothyrox = Produit("3400930000076", "Levothyrox 75 microgrammes", "30 comprimé(s)", 30)

    private fun boite(id: String, ligne: LigneOrdonnance, produit: Produit, restantes: Int, initiales: Int) = Boite(
        BoiteId(id), produit.id, ligne.id, Quantite.unites(initiales), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1),
    )

    private val boites = listOf(
        boite("b1", ramipril, pRamipril, 4, 30),
        boite("b2", metformine, pMetformine, 22, 60),
        boite("b3", atorvastatine, pAtorvastatine, 70, 90),
        boite("b4", doliprane, pDoliprane, 3, 8),
        boite("b5", bisoprolol, pBisoprolol, 26, 30),
        boite("b6", levothyrox, pLevothyrox, 30, 30),
        boite("b7", levothyrox, pLevothyrox, 12, 30),
    )

    private val stock = Stock(
        listOf(pRamipril, pMetformine, pAtorvastatine, pDoliprane, pBisoprolol, pLevothyrox),
        boites.map { Equivalence(it.produit, it.ligne, Quantite.unites(1)) },
        boites,
    )

    @Test
    fun liste() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Couleurs.Rose)) {
                OngletPharmacieEcran(ongletPharmacie(ordonnances, stock, LocalDate(2026, 12, 19), SeuilCouverture.PAR_DEFAUT, HorizonPharmacie.PAR_DEFAUT))
            }
        }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/pharmacie-1-liste.png")
    }

    /** Le Dr Martin archivé : deux boîtes hors traitement, dont une de Ramipril que le Dr Bernard prescrit aussi ; une Amoxicilline retirée. */
    private val martin = aRenouveler("o6", LocalDate(2026, 10, 1), "Dr Martin", 3, ramipril.copy(id = LigneId("l10")), kardegic.copy(id = LigneId("l11")), statut = StatutOrdonnance.ARCHIVEE)
        .copy(archiveeLe = LocalDate(2026, 12, 18))
    private val amoxicilline = LigneOrdonnance(LigneId("l12"), "Amoxicilline 1 g", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)), retireeLe = LocalDate(2026, 12, 15))
    private val pKardegic = Produit("3400930000090", "Kardégic 75 mg", "30 sachet(s)", 30)
    private val pAmoxicilline = Produit("3400930000106", "Amoxicilline Biogaran 1 g", "6 comprimé(s)", 6)
    private val avecHorsTraitement = Ordonnances(
        listOf(aRenouveler("o1", LocalDate(2026, 1, 5), "Dr Bernard", 12, ramipril, amoxicilline), martin),
    )
    private val horsTraitement = listOf(
        Boite(BoiteId("h1"), pRamipril.id, LigneId("l10"), Quantite.unites(30), Quantite.unites(30), StatutBoite.FERMEE, LocalDate(2026, 11, 2), peremption = LocalDate(2028, 4, 30)),
        Boite(BoiteId("h2"), pKardegic.id, LigneId("l11"), Quantite.unites(30), Quantite.unites(12), StatutBoite.ENTAMEE, LocalDate(2026, 11, 2)),
        Boite(BoiteId("h3"), pAmoxicilline.id, amoxicilline.id, Quantite.unites(6), Quantite.unites(2), StatutBoite.ENTAMEE, LocalDate(2026, 12, 8)),
        boite("b1", ramipril, pRamipril, 26, 30),
    )
    private val stockHorsTraitement = Stock(
        listOf(pRamipril, pKardegic, pAmoxicilline),
        horsTraitement.map { Equivalence(it.produit, it.ligne, Quantite.unites(1)) },
        horsTraitement,
    )

    private val sansGeste = GestesARapporter({}, {}, {}, {}, { _, _ -> })

    @Test
    fun boutonARapporter() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Couleurs.Rose)) {
                OngletPharmacieEcran(ongletPharmacie(avecHorsTraitement, stockHorsTraitement, LocalDate(2026, 12, 19), SeuilCouverture.PAR_DEFAUT, HorizonPharmacie.PAR_DEFAUT))
            }
        }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/pharmacie-2-bouton-a-rapporter.png")
    }

    @Test
    fun aRapporterCoche() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
                ARapporterEcran(aRapporter(avecHorsTraitement, stockHorsTraitement, setOf(BoiteId("h2"))), sansGeste, onRetour = {})
            }
        }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/pharmacie-3-a-rapporter.png")
    }

    @Test
    fun aRapporterBandeau() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
                ARapporterEcran(
                    aRapporter(avecHorsTraitement, stockHorsTraitement.copy(boites = horsTraitement.drop(2)), emptySet()),
                    sansGeste,
                    onRetour = {},
                    bandeau = "2 boîtes rapportées en pharmacie",
                )
            }
        }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/pharmacie-4-a-rapporter-annuler.png")
    }
}
