package app.mediplanner.ui.alarme

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.priseDEssai
import app.mediplanner.ui.accueil.ExemplePrises
import app.mediplanner.ui.accueil.noter
import app.mediplanner.ui.composants.DUREE_APPUI_MS
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals

/** L'alarme plein écran, à comparer avec le prototype de la branche prototype/alarme-groupee (variante A) ; et ses gestes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AlarmeCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val soir = ExemplePrises.prise(Moment.SOIR)
    private val coucher = ExemplePrises.prise(Moment.COUCHER)
    private val gestes = mutableListOf<String>()

    private fun afficher(prises: Prises, maintenant: LocalDateTime, vues: Set<PriseId> = emptySet()) {
        val etat = alarmeEtat(prises, vues, ExemplePrises.ordonnances, { _, ligne -> ExemplePrises.produitsRamipril10[ligne.id] }, maintenant)!!
        compose.setContent {
            AlarmeEcran(etat, { gestes += "noter ${it.valeur}" }, { gestes += "ouvrir ${it.valeur}" }, { gestes += "reporter" })
        }
    }

    private fun capture(nom: String) = compose.onRoot().captureRoboImage("src/test/captures/$nom.png")

    /** Une seule prise, avec les six médicaments du midi. */
    @Test
    fun unePrise() {
        afficher(ExemplePrises.matinNote, ExemplePrises.a(13))
        capture("alarme-1-une-prise")
    }

    @Test
    fun deuxPrises() {
        afficher(SOIREE_EN_ALARME, ExemplePrises.a(21, 30))
        capture("alarme-2-deux-prises")
    }

    @Test
    fun uneValidee() {
        afficher(SOIREE_EN_ALARME.noter(soir, emptySet(), ExemplePrises.a(21, 30)).prises, ExemplePrises.a(21, 30), vues = setOf(soir, coucher))
        capture("alarme-3-une-validee")
    }

    @Test
    fun essai() {
        val a = ExemplePrises.a(14, 2)
        val etat = alarmeDEssaiEtat(ExemplePrises.soireeRapprochee.liste.priseDEssai(a)!!, ExemplePrises.ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, a)!!
        compose.setContent { AlarmeEcran(etat, {}, {}, {}) }
        capture("alarme-5-essai")
    }

    /** La jauge verte, aux deux tiers de l'appui. */
    @Test
    fun appuiEnCours() {
        compose.mainClock.autoAdvance = false
        afficher(SOIREE_EN_ALARME, ExemplePrises.a(21, 30))
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("Maintenir pour noter toute la prise du soir").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(DUREE_APPUI_MS * 2L / 3)
        capture("alarme-4-appui-en-cours")
        assertEquals(emptyList(), gestes)
    }

    @Test
    fun `chaque prise a sa pastille, son cartouche s'ouvre, et un seul bouton les reporte`() {
        afficher(SOIREE_EN_ALARME, ExemplePrises.a(21, 30))
        compose.onNodeWithContentDescription("Maintenir pour noter toute la prise du coucher").performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText("Metformine 1000 mg", substring = true).performClick()
        compose.onNodeWithText("Reporter les 2 prises 15 min").performClick()
        assertEquals(listOf("noter ${coucher.valeur}", "ouvrir ${soir.valeur}", "reporter"), gestes)
    }
}
