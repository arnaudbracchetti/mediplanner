package app.mediplanner.ui.composants

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Passer d'un onglet à l'autre en glissant, dans l'ordre de la barre du bas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class PagesOngletsTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var pages: PagerState
    private var glissable by mutableStateOf(true)
    private var affichees by mutableStateOf(true)
    private var touchers = 0
    private var notees = 0

    private fun fond(onglet: Onglet) = if (onglet == Onglet.AUJOURDHUI) Color.Yellow else Color.Blue

    private fun afficher() = compose.setContent {
        pages = rememberPagesOnglets()
        if (affichees) Column(Modifier.fillMaxSize()) {
            PagesOnglets(pages, glissable, ::fond, Modifier.weight(1f).testTag("pages")) { onglet ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    if (onglet == Onglet.AUJOURDHUI) {
                        Box(Modifier.size(200.dp).testTag("pastille").maintenir(rememberAppuiLong(), true, remember { MutableInteractionSource() }, { notees++ }, { touchers++ }))
                    }
                    Box(Modifier.height(2000.dp))
                }
            }
            BarreNavigation(pages.onglet, pages.fondEntre(::fond), 0, pages::ouvrir)
        }
    }

    private fun aGauche() = compose.onNodeWithTag("pages").performTouchInput { swipeLeft() }
    private fun aDroite() = compose.onNodeWithTag("pages").performTouchInput { swipeRight() }
    private fun ouvert(): Onglet = compose.runOnIdle { pages.ongletPose }

    @Test
    fun `glisser suit l'ordre de la barre, dans les deux sens, sans boucler`() {
        afficher()
        aDroite()
        assertEquals(Onglet.AUJOURDHUI, ouvert())
        for (suivant in listOf(Onglet.STOCK, Onglet.PHARMACIE, Onglet.HISTORIQUE, Onglet.HISTORIQUE)) {
            aGauche()
            assertEquals(suivant, ouvert())
        }
        aDroite()
        assertEquals(Onglet.PHARMACIE, ouvert())
    }

    @Test
    fun `faire défiler l'écran ne change pas d'onglet`() {
        afficher()
        compose.onNodeWithTag("pages").performTouchInput { swipeUp() }
        assertEquals(Onglet.AUJOURDHUI, ouvert())
    }

    @Test
    fun `sur un écran sans barre du bas, glisser ne fait rien`() {
        glissable = false
        afficher()
        aGauche()
        assertEquals(Onglet.AUJOURDHUI, ouvert())
    }

    @Test
    fun `glisser depuis une pastille change d'onglet sans la noter ni la toucher`() {
        afficher()
        compose.onNodeWithTag("pastille").performTouchInput { swipeLeft() }
        assertEquals(Onglet.STOCK, ouvert())
        assertEquals(0 to 0, notees to touchers)
    }

    @Test
    fun `toucher la barre ouvre l'onglet, même éloigné`() {
        afficher()
        compose.onNodeWithContentDescription("Historique").performClick()
        assertEquals(Onglet.HISTORIQUE, ouvert())
    }

    @Test
    fun `un onglet demandé pendant que les réglages couvrent tout est ouvert au retour`() {
        afficher()
        compose.runOnIdle { affichees = false }
        compose.runOnIdle { pages.ouvrir(Onglet.STOCK) }
        compose.runOnIdle { affichees = true }
        assertEquals(Onglet.STOCK, ouvert())
    }

    @Test
    fun `le fond de la barre passe d'une couleur à l'autre pendant le glissement`() {
        afficher()
        compose.onNodeWithTag("pages").performTouchInput {
            down(Offset(width * 0.9f, height / 2f))
            repeat(5) { moveBy(Offset(-width * 0.06f, 0f)) }
        }
        compose.runOnIdle {
            assertNotEquals(Color.Yellow, pages.fondEntre(::fond))
            assertNotEquals(Color.Blue, pages.fondEntre(::fond))
            assertEquals(Onglet.AUJOURDHUI, pages.ongletPose)
        }
        compose.onNodeWithTag("pages").performTouchInput { up() }
    }
}
