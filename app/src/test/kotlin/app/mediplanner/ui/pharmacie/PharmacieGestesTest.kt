package app.mediplanner.ui.pharmacie

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** « Mes ordonnances », en haut de l'onglet Pharmacie. Avec les vraies polices. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class PharmacieGestesTest {
    @get:Rule val compose = createComposeRule()

    private val vide = OngletPharmacieEtat("Sam. 19 déc.", "pour les 30 prochains jours", "Rien à demander", emptyList(), emptyList(), emptyList(), "Aucune ordonnance en cours : ajoute d'abord tes ordonnances.")
    private var texte: Float by mutableStateOf(1f)
    private var ouvertes = 0

    private fun afficher() = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, texte)) {
            OngletPharmacieEcran(vide, onOrdonnances = { ouvertes++ })
        }
    }

    private fun bouton() = compose.onNodeWithText("Mes ordonnances")

    @Test
    fun `« Mes ordonnances » est à droite du titre, avec 48 dp à toucher, même sans ordonnance`() {
        afficher()
        bouton().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, ouvertes)
        val titre = compose.onNodeWithText("Pharmacie").getUnclippedBoundsInRoot()
        val cadre = bouton().getUnclippedBoundsInRoot()
        assertTrue(cadre.left >= titre.right + 8.dp && cadre.right <= 340.5.dp, "$titre $cadre")
        assertTrue(cadre.top < titre.bottom && cadre.bottom > titre.top)
    }

    @Test
    fun `texte du système agrandi, il passe sous le titre plutôt que d'être coupé`() {
        afficher()
        texte = 2f
        compose.waitForIdle()
        val titre = compose.onNodeWithText("Pharmacie").getUnclippedBoundsInRoot()
        val cadre = bouton().getUnclippedBoundsInRoot()
        assertTrue(cadre.right <= 340.5.dp && (cadre.left >= titre.right || cadre.bottom > titre.bottom + 40.dp), "$titre $cadre")
    }
}
