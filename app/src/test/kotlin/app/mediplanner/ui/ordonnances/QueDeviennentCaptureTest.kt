package app.mediplanner.ui.ordonnances

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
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
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.queDeviennentCesBoites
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
 * Captures de « Que deviennent ces boîtes ? » et de la mention sur la fiche d'une ordonnance qui commence.
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class QueDeviennentCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val aujourdhui = LocalDate(2026, 12, 20)

    private fun ligne(id: String, libelle: String, unite: UniteLigne = UniteLigne.COMPRIME) =
        LigneOrdonnance(LigneId(id), libelle, unite, Posologie.de(Moment.SOIR to Quantite.unites(1)))

    private val ramipril = ligne("l1", "Ramipril 5 mg")
    private val kardegic = ligne("l2", "Kardégic 75 mg", UniteLigne.SACHET)
    private val ramiprilRoux = ligne("l3", "Ramipril 5 mg")
    private val ramiprilDupont = ligne("l4", "Ramipril 5 mg")
    private val martin = Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 10, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(ramipril, kardegic))
    private val roux = Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ramiprilRoux))
    private val dupont = Ordonnance(OrdonnanceId("o3"), LocalDate(2026, 12, 5), "Dr Dupont", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ramiprilDupont))

    private val pRamipril = Produit("3400930000069", "Ramipril Arrow 5 mg", "30 comprimé(s)", 30)
    private val pKardegic = Produit("3400930000076", "Kardégic 75 mg", "30 sachet(s)", 30)

    private fun boite(id: String, ligne: LigneOrdonnance, produit: Produit = pRamipril, restantes: Int = 30) =
        Boite(BoiteId(id), produit.id, ligne.id, Quantite.unites(30), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

    private fun eq(produit: Produit, ligne: LigneOrdonnance) = Equivalence(produit.id, ligne.id, Quantite.unites(1))

    private fun capture(nom: String, contenu: @Composable () -> Unit) {
        compose.setContent { Box(Modifier.fillMaxSize().background(Couleurs.Papier)) { contenu() } }
        compose.onRoot().captureRoboImage("src/test/captures/$nom.png")
    }

    private fun feuille(stock: Stock, avant: Ordonnances): FeuilleDevenirEtat {
        val geste = avant.archiver(martin.id, aujourdhui)
        return feuilleDevenir(stock.queDeviennentCesBoites(avant, geste), stock, geste.ordonnances, "Archiver l'ordonnance")
    }

    @Test
    fun uneCompatibleEtUneSans() {
        val biogaran = Produit("3400930000083", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
        val stock = Stock(
            listOf(pRamipril, pKardegic, biogaran),
            listOf(eq(pRamipril, ramipril), eq(pRamipril, ramiprilRoux), eq(biogaran, ramipril), eq(pKardegic, kardegic)),
            listOf(boite("b1", ramipril, restantes = 12), boite("b2", ramipril, biogaran), boite("b3", kardegic, pKardegic, 20)),
        )
        val etat = feuille(stock, Ordonnances(listOf(martin, roux)))
        capture("ordonnance-30-que-deviennent-ces-boites") {
            FicheOrdonnanceEcran(ficheOrdonnance(martin, aujourdhui), null, {}, {}, {})
            FeuilleDevenirEcran(etat, { _, _ -> }, {}, {})
        }
    }

    @Test
    fun plusieursCompatibles() {
        val stock = Stock(listOf(pRamipril), listOf(eq(pRamipril, ramipril), eq(pRamipril, ramiprilRoux), eq(pRamipril, ramiprilDupont)), listOf(boite("b1", ramipril)))
        val etat = feuille(stock, Ordonnances(listOf(martin, roux, dupont)))
        capture("ordonnance-31-que-deviennent-a-choisir") {
            FicheOrdonnanceEcran(ficheOrdonnance(martin, aujourdhui), null, {}, {}, {})
            FeuilleDevenirEcran(etat, { _, _ -> }, {}, {})
        }
    }

    @Test
    fun aucuneCompatible() {
        val stock = Stock(listOf(pKardegic), listOf(eq(pKardegic, kardegic)), listOf(boite("b1", kardegic, pKardegic, 20)))
        val etat = feuille(stock, Ordonnances(listOf(martin, roux)))
        capture("ordonnance-32-que-deviennent-hors-traitement") {
            FicheOrdonnanceEcran(ficheOrdonnance(martin, aujourdhui), null, {}, {}, {})
            FeuilleDevenirEcran(etat, { _, _ -> }, {}, {})
        }
    }

    @Test
    fun mentionSurLaFiche() = capture("ordonnance-33-boites-passees-sur-la-nouvelle") {
        FicheOrdonnanceEcran(
            ficheOrdonnance(roux, aujourdhui), null, {}, {}, {},
            information = "Les 2 boîtes de Kardégic 75 mg comptent maintenant pour Kardégic 160 mg.",
        )
    }
}
