package app.mediplanner.ui.reglages

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
                sectionRappels(SAMSUNG_NEUF, retardAVerifier = true, essai),
                ActionsRappels({ gestes += it.name }, { gestes += "c'est vérifié" }, { gestes += "essayer" }),
            )
        }
    }

    @Test
    fun `chaque ligne ouvre son réglage, le retard se confirme, et l'alarme s'essaie`() {
        afficher()
        compose.onNodeWithContentDescription("Autoriser : Notifications").performClick()
        compose.onNodeWithContentDescription("Autoriser : Batterie sans restriction").performClick()
        compose.onNodeWithContentDescription("Ouvrir la liste : Applis en veille").performClick()
        compose.onNodeWithContentDescription("C'est vérifié : Applis en veille").performClick()
        compose.onNodeWithText("Essayer l'alarme").performClick()
        assertEquals(listOf("NOTIFICATIONS", "BATTERIE", "VEILLE_SAMSUNG", "c'est vérifié", "essayer"), gestes)
    }

    @Test
    fun `sans prise, l'essai ne se touche pas`() {
        afficher(essai = EtatEssai.SANS_PRISE)
        compose.onNodeWithText("Essayer l'alarme").assertIsNotEnabled()
    }
}
