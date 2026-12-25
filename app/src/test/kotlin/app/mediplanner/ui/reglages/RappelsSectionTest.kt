package app.mediplanner.ui.reglages

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.mediplanner.core.VeilleSamsung
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** Les gestes de la section « Rappels ». */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class RappelsSectionTest {
    @get:Rule val compose = createComposeRule()
    private val gestes = mutableListOf<String>()

    private fun afficher(essai: EtatEssai = EtatEssai.POSSIBLE) = compose.setContent {
        Column {
            SectionDesRappels(
                sectionRappels(SAMSUNG_NEUF, VeilleSamsung.A_FAIRE, essai),
                ActionsRappels({ gestes += it.name }, { gestes += "c'est fait" }, { gestes += "essayer" }),
            )
        }
    }

    @Test
    fun `chaque ligne ouvre son réglage, la ligne Samsung se coche, et l'alarme s'essaie`() {
        afficher()
        compose.onNodeWithContentDescription("Autoriser : Notifications").performClick()
        compose.onNodeWithContentDescription("Autoriser : Batterie sans restriction").performClick()
        compose.onNodeWithContentDescription("Ouvrir la liste : Jamais en veille").performClick()
        compose.onNode(isToggleable()).assertIsOff().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Essayer l'alarme").performClick()
        assertEquals(listOf("NOTIFICATIONS", "BATTERIE", "VEILLE_SAMSUNG", "c'est fait", "essayer"), gestes)
    }

    @Test
    fun `sans prise, l'essai ne se touche pas`() {
        afficher(essai = EtatEssai.SANS_PRISE)
        compose.onNodeWithText("Essayer l'alarme").assertIsNotEnabled()
    }
}
