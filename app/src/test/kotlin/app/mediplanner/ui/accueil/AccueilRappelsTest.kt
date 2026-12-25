package app.mediplanner.ui.accueil

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.mediplanner.core.FiabiliteRappels
import app.mediplanner.ui.theme.Couleurs
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BANDEAU = "Les rappels ne peuvent pas sonner, corriger"

/** Ce que l'accueil signale des rappels : un bandeau quand ils sont bloqués, une pastille sur les réglages dans les deux cas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AccueilRappelsTest {
    @get:Rule val compose = createComposeRule()
    private var ouvertures = 0

    private fun afficher(fiabilite: FiabiliteRappels, etat: AccueilEtat? = ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(13))) = compose.setContent {
        Box(Modifier.fillMaxSize().background(Couleurs.JaunePastille)) {
            AccueilEcran(etat, null, {}, {}, {}, {}, {}, {}, {}, {}, { ouvertures++ }, fiabilite = fiabilite)
        }
    }

    private fun capture(nom: String) = compose.onRoot().captureRoboImage("src/test/captures/$nom.png")

    @Test
    fun `bloqués, le bandeau ouvre les réglages`() {
        afficher(FiabiliteRappels.BLOQUEE)
        capture("accueil-rappels-1-bloques")
        compose.onNodeWithText(BANDEAU).performClick()
        compose.onNodeWithContentDescription("Réglages, rappels à vérifier").performClick()
        assertEquals(2, ouvertures)
    }

    @Test
    fun `bloqués un jour sans prise, le bandeau est là aussi`() {
        afficher(FiabiliteRappels.BLOQUEE, etat = null)
        capture("accueil-rappels-2-bloques-sans-prise-du-jour")
        compose.onNodeWithText(BANDEAU).performClick()
        assertEquals(1, ouvertures)
    }

    @Test
    fun `fragilisés, il n'y a que la pastille`() {
        afficher(FiabiliteRappels.FRAGILE)
        capture("accueil-rappels-3-fragilises")
        compose.onNodeWithContentDescription("Réglages, rappels à vérifier").assertExists()
        compose.onAllNodesWithText(BANDEAU).assertCountEquals(0)
    }

    @Test
    fun `tout va bien, rien`() {
        afficher(FiabiliteRappels.SURE)
        compose.onNodeWithContentDescription("Réglages").assertExists()
        compose.onAllNodesWithText(BANDEAU).assertCountEquals(0)
    }
}
