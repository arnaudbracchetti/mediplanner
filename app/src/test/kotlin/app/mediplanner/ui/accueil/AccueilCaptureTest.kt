package app.mediplanner.ui.accueil

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.Moment
import app.mediplanner.ui.composants.BarreNavigation
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.theme.Couleurs
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures de l'écran Aujourd'hui, à comparer avec docs/design/maquettes/accueil.html.
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AccueilCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val jour = Demo.journee()
    private val a1241 = LocalDateTime(jour.date, LocalTime(12, 41))

    @Composable
    private fun Ecran(etat: AccueilEtat?, confirmation: String? = null) {
        Column(Modifier.fillMaxSize().background(Couleurs.JaunePastille)) {
            Box(Modifier.weight(1f)) { AccueilEcran(etat, confirmation, {}, {}, {}, {}, {}) }
            BarreNavigation(Onglet.AUJOURDHUI, Couleurs.JaunePastille, lignesEnStockBas = 1, onChoisir = {})
        }
    }

    private fun capture(nom: String, contenu: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent(contenu)
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/$nom.png")
    }

    @Test
    fun midiEnRetard() = capture("accueil-1-midi-en-retard") {
        Ecran(accueilEtat(jour, emptyMap(), a1241))
    }

    @Test
    fun ramiprilDecoche() = capture("accueil-2-ramipril-decoche") {
        Ecran(accueilEtat(jour, mapOf(Moment.MIDI to setOf(Demo.RAMIPRIL)), a1241))
    }

    @Test
    fun priseNotee() {
        val notee = jour.valider(Moment.MIDI, setOf(Demo.RAMIPRIL), a1241)
        capture("accueil-3-prise-notee") {
            Ecran(accueilEtat(notee, emptyMap(), a1241), messageConfirmation(notee.prise(Moment.MIDI)!!))
        }
    }
}
