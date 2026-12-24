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

    private val midi = ExemplePrises.prise(Moment.MIDI)
    private val a1300 = ExemplePrises.a(13)

    @Composable
    private fun Ecran(etat: AccueilEtat?, confirmation: String? = null) {
        Column(Modifier.fillMaxSize().background(Couleurs.JaunePastille)) {
            Box(Modifier.weight(1f)) { AccueilEcran(etat, confirmation, {}, {}, {}, {}, {}, {}, {}, {}) }
            BarreNavigation(Onglet.AUJOURDHUI, Couleurs.JaunePastille, lignesEnStockBas = 1, onChoisir = {})
        }
    }

    private fun capture(nom: String, contenu: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent(contenu)
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/$nom.png")
    }

    /** Six médicaments tiennent sans défiler, au-dessus de la frise. */
    @Test
    fun midiEnRetard() = capture("accueil-1-midi-en-retard") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, a1300))
    }

    @Test
    fun ramiprilDecoche() = capture("accueil-2-ramipril-decoche") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, a1300, mapOf(midi to setOf(ExemplePrises.RAMIPRIL, ExemplePrises.KARDEGIC))))
    }

    @Test
    fun priseNotee() {
        val notee = ExemplePrises.matinNote.noter(midi, setOf(ExemplePrises.RAMIPRIL), a1300).prises
        capture("accueil-3-prise-notee") {
            Ecran(ExemplePrises.etat(notee, a1300), messageConfirmation(notee.prise(midi)!!, ExemplePrises.ordonnances))
        }
    }

    /** Retour après deux jours téléphone éteint : l'annonce des prises créées après coup, au-dessus du moment. */
    @Test
    fun prisesRattrapees() = capture("accueil-5-prises-rattrapees") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote.copy(aAnnoncer = 3), a1300))
    }

    @Test
    fun priseSautee() {
        val toutes = ExemplePrises.journee.prise(midi)!!.prescriptions.map { it.ligne }.toSet()
        val sautee = ExemplePrises.matinNote.noter(midi, toutes, a1300).prises
        capture("accueil-4-prise-sautee") {
            Ecran(ExemplePrises.etat(sautee, a1300), messageConfirmation(sautee.prise(midi)!!, ExemplePrises.ordonnances))
        }
    }

    /** Soir et coucher attendent tous deux : « puis Coucher 21h30 » sous l'heure. */
    @Test
    fun priseSuivante() = capture("accueil-6-prise-suivante") {
        Ecran(ExemplePrises.etat(ExemplePrises.soireeRapprochee, ExemplePrises.a(21, 40)))
    }

    /** Le soir touché dans la frise à 15h00 : « dans 4 h 30 » et l'avertissement avant l'heure. */
    @Test
    fun avantLHeure() = capture("accueil-7-avant-l-heure") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(15), choisie = ExemplePrises.prise(Moment.SOIR)))
    }

    /** La frise basculée sur lundi 21, fond blanc, matin figé ; dimanche n'a rien de modifiable : seulement « Aujourd'hui ». */
    @Test
    fun hier() = capture("accueil-8-hier") {
        Ecran(ExemplePrises.etat(ExemplePrises.avecHier, ExemplePrises.a(12, 20), jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)))
    }

    /** À 22h00, matin, midi et soir oubliés, pas de coucher : plus rien à afficher, la frise garde les prises manquées. */
    @Test
    fun toutManque() = capture("accueil-9-tout-manque") {
        val sansCoucher = app.mediplanner.core.Prises(ExemplePrises.journee.liste.filter { it.moment != Moment.COUCHER })
        Ecran(ExemplePrises.etat(sansCoucher, ExemplePrises.a(22)))
    }

    /**
     * Après un rattrapage de samedi à mardi matin, la frise remontée jusqu'à dimanche 20 : prises manquées encore
     * modifiables, « Jour précédent » vers samedi et « Aujourd'hui ».
     */
    @Test
    fun jourPrecedent() = capture("accueil-10-jour-precedent") {
        val dimanche = JourFrise(kotlinx.datetime.LocalDate(2026, 12, 20), ExemplePrises.MARDI)
        Ecran(ExemplePrises.etat(ExemplePrises.apresRattrapage, ExemplePrises.a(9, 5), jourFrise = dimanche))
    }

    /** Avec un « si besoin » au traitement : la piste de 6h à minuit et l'heure actuelle, à côté du lien « Hier ». */
    @Test
    fun pisteSiBesoin() = capture("accueil-11-piste-si-besoin") {
        Ecran(ExemplePrises.etat(ExemplePrises.avecHier, ExemplePrises.a(12, 20), ordonnances = ExemplePrises.avecSiBesoin()))
    }

    /** Hier avec la piste : le jour est écrit dessous, sans heure actuelle. */
    @Test
    fun hierPisteSiBesoin() = capture("accueil-12-hier-piste-si-besoin") {
        val lundi = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        Ecran(ExemplePrises.etat(ExemplePrises.avecHier, ExemplePrises.a(12, 20), jourFrise = lundi, ordonnances = ExemplePrises.avecSiBesoin()))
    }
}
