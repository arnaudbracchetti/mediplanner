package app.mediplanner.ui.stock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.ChoixAspect
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Forme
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
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.Silhouette
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.Teinte
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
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
 * Captures de l'aspect des produits : la vignette d'une prescription dont un produit n'a pas d'aspect, le détail, et
 * « Choisir son aspect ». Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AspectCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val ramipril = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))
    private val metformine = LigneOrdonnance(
        LigneId("l2"), "Metformine 500 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1), Moment.SOIR to Quantite.unites(1)),
    )
    private val kardegic = LigneOrdonnance(LigneId("l3"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
    private val sirop = LigneOrdonnance(LigneId("l4"), "Lactulose", UniteLigne.ML, Posologie.de(Moment.MATIN to Quantite.unites(10)))

    private val ordonnances = Ordonnances(
        listOf(
            Ordonnance(
                OrdonnanceId("o1"), LocalDate(2026, 9, 5), "Dr Bernard", Nature.ARenouveler(Duree(12, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE,
                listOf(ramipril, metformine, kardegic, sirop),
            ),
        ),
    )

    private val pRamipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
    private val pTriatec = Produit("3400930000045", "Triatec 5 mg", "plaquette(s) de 90 comprimé(s)", 90)
    private val pMetformine = Produit("3400930000014", "Metformine Arrow 500 mg", "60 comprimé(s)", 60)
    private val pKardegic = Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", null)
    private val pSirop = Produit(ProduitId("hb-1"), null, "Lactulose de la pharmacie", "flacon de 200 ml", null)

    private fun boite(id: String, ligne: LigneOrdonnance, produit: Produit, restantes: Int, initiales: Int = 30, statut: StatutBoite = StatutBoite.ENTAMEE) =
        Boite(BoiteId(id), produit.id, ligne.id, Quantite.unites(initiales), Quantite.unites(restantes), statut, LocalDate(2026, 12, 1))

    private val stock = Stock(
        listOf(pRamipril, pTriatec, pMetformine, pKardegic, pSirop),
        listOf(
            Equivalence(pRamipril.id, ramipril.id, Quantite.unites(1)),
            Equivalence(pTriatec.id, ramipril.id, Quantite.unites(1)),
            Equivalence(pMetformine.id, metformine.id, Quantite.unites(1)),
            Equivalence(pKardegic.id, kardegic.id, Quantite.unites(1)),
            Equivalence(pSirop.id, sirop.id, Quantite.unites(1)),
        ),
        listOf(
            boite("b1", ramipril, pRamipril, 21),
            boite("b2", ramipril, pTriatec, 90, 90, StatutBoite.FERMEE),
            boite("b3", metformine, pMetformine, 48, 60),
            boite("b4", kardegic, pKardegic, 25),
            boite("b5", sirop, pSirop, 160, 200),
        ),
    )

    private val cis = mapOf(pRamipril.id to "60001111", pTriatec.id to "60003333", pMetformine.id to "60002222", pKardegic.id to "60004444")

    /** Ramipril Biogaran et Kardégic ont leur aspect ; Triatec, Metformine Arrow et le sirop hors base pas encore. */
    private val aspects = AspectsConnus(
        Aspects(
            mapOf(
                app.mediplanner.core.CleAspect.DeSpecialite("60001111") to Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ROSE),
                app.mediplanner.core.CleAspect.DeSpecialite("60004444") to Aspect(Silhouette.DeForme(Forme.SACHET), Teinte.VERT),
            ),
        ),
        app.mediplanner.core.SpecialitesDesProduits(cis),
    )

    private val aujourdhui = LocalDate(2026, 12, 19)
    private val gestesAspect = GestesAspect({}, {}, {}, {}, {})

    private fun capturer(fichier: String, contenu: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { contenu() }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/$fichier")
    }

    @Test
    fun vignette() = capturer("aspect-1-vignette-produit-sans-aspect.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Pervenche)) {
            OngletStockEcran(ongletStock(ordonnances, stock, aujourdhui, SeuilCouverture.PAR_DEFAUT, aspects), null, onEntrer = {})
        }
    }

    @Test
    fun detail() = capturer("aspect-2-detail-produit-sans-aspect.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            DetailPrescriptionEcran(
                checkNotNull(detailPrescription(ramipril.id, ordonnances, stock, emptyList(), aujourdhui, SeuilCouverture.PAR_DEFAUT, false, aspects = aspects)),
                GestesDetail({}, {}, {}, {}, {}, {}, {}, {}, {}), {},
            )
        }
    }

    @Test
    fun choisirGelule() = capturer("aspect-3-choisir-son-aspect-gelule.png") {
        val choix = ChoixAspect.pour(UniteLigne.COMPRIME, null).choisirForme(Forme.GELULE).choisirCouleur(Teinte.JAUNE).choisirCouleurSecondaire(Teinte.ROUGE)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            ChoisirAspectEcran(choisirAspect(pTriatec, UniteLigne.COMPRIME, choix, horsBase = false), gestesAspect)
        }
    }

    @Test
    fun choisirSansCouleur() = capturer("aspect-4-choisir-son-aspect-pas-encore-choisi.png") {
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            ChoisirAspectEcran(choisirAspect(pTriatec, UniteLigne.COMPRIME, ChoixAspect.pour(UniteLigne.COMPRIME, null), horsBase = false), gestesAspect)
        }
    }

    @Test
    fun choisirFlacon() = capturer("aspect-5-choisir-son-aspect-flacon.png") {
        val choix = ChoixAspect.pour(UniteLigne.ML, null).choisirCouleur(Teinte.BRUN)
        Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
            ChoisirAspectEcran(choisirAspect(pSirop, UniteLigne.ML, choix, horsBase = true), gestesAspect)
        }
    }
}
