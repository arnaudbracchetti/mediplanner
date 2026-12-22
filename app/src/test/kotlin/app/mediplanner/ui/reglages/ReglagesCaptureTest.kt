package app.mediplanner.ui.reglages

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import app.mediplanner.donnees.EtatBaseMedicaments
import app.mediplanner.donnees.PublicationBase
import app.mediplanner.donnees.ResultatMiseAJour
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Capture de l'écran Réglages, de sa section « Heures des moments » et de sa section « Base médicaments ».
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class ReglagesCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val base = EtatBaseMedicaments(
        PublicationBase("base-v1-20261217-1945", LocalDate(2026, 12, 14), "ANSM Open Data (data.gouv.fr), extrait transformé"),
        derniereVerification = LocalDateTime(2026, 12, 17, 21, 3),
        dernierResultat = ResultatMiseAJour.AJour,
        appliTropAncienne = false,
    )

    private fun capturer(etat: ReglagesEtat, fichier: String, heures: SectionHeures? = null) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ReglagesEcran(etat, onRetour = {}, onMettreAJour = {}, onMoinsSeuil = {}, onPlusSeuil = {}, onMoinsHorizon = {}, onPlusHorizon = {}, onBasculerRappels = {}, heures = heures)
        }
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/$fichier")
    }

    @Test
    fun baseMedicaments() = capturer(reglagesEtat(base), "reglages-1-base-medicaments.png")

    @Test
    fun verificationEnCours() = capturer(reglagesEtat(base, enCours = true), "reglages-2-verification-en-cours.png")

    @Test
    fun echec() = capturer(
        reglagesEtat(base.copy(dernierResultat = ResultatMiseAJour.EchecTelechargement), resultat = ResultatMiseAJour.EchecTelechargement),
        "reglages-3-echec.png",
    )

    @Test
    fun appliTropAncienne() = capturer(
        reglagesEtat(base.copy(dernierResultat = ResultatMiseAJour.AppliTropAncienne, appliTropAncienne = true), resultat = ResultatMiseAJour.AppliTropAncienne),
        "reglages-4-appli-trop-ancienne.png",
    )

    @Test
    fun heuresDesMoments() = capturer(reglagesEtat(base), "reglages-5-heures-des-moments.png", sectionHeures(HeuresReglees()))

    @Test
    fun heuresAlternatives() {
        val heures = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!
        capturer(reglagesEtat(base), "reglages-6-heures-alternatives.png", sectionHeures(heures, RefusHeure(Moment.MIDI, alternative = false)))
    }
}
