package app.mediplanner.ui.accueil

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.unit.dp
import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.ui.composants.DUREE_APPUI_MS
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Ce qui ouvre la feuille « Modifier » depuis l'accueil et la frise. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AccueilGestesTest {
    @get:Rule val compose = createComposeRule()

    private val midi = ExemplePrises.prise(Moment.MIDI)
    private val modifiees = mutableListOf<PriseId>()
    private val choisies = mutableListOf<PriseId>()
    private val basculees = mutableListOf<LigneId>()

    private fun afficher(prises: Prises, h: Int) = compose.setContent {
        AccueilEcran(ExemplePrises.etat(prises, ExemplePrises.a(h)), null, { basculees += it }, {}, {}, { modifiees += it }, { choisies += it }, {}, {}, {}, {})
    }

    @Test
    fun `une prise réglée se touche sur son moment, sa pastille ou une tuile pour la modifier`() {
        afficher(ExemplePrises.matinNote.noter(midi, emptySet(), ExemplePrises.a(13)).prises, 13)
        compose.onNodeWithText("pris à 13h00", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(listOf(midi), modifiees, "le moment")
        compose.onNodeWithContentDescription("Maintenir pour noter la prise du midi").performTouchInput { click() }
        assertEquals(listOf(midi, midi), modifiees, "la pastille")
        compose.onNodeWithContentDescription("Ramipril 5 mg, ½ comprimé").performTouchInput { click() }
        assertEquals(listOf(midi, midi, midi), modifiees, "une tuile")
        assertEquals(emptyList(), basculees)
    }

    @Test
    fun `une prise qui attend ne s'ouvre pas en la touchant, ses tuiles se décochent`() {
        afficher(ExemplePrises.matinNote, 13)
        compose.onNodeWithContentDescription("Ramipril 5 mg, ½ comprimé").performClick()
        assertEquals(listOf(ExemplePrises.RAMIPRIL), basculees)
        assertEquals(emptyList(), modifiees)
    }

    @Test
    fun `dans la frise, une prise réglée ou manquée s'ouvre pour la modifier, une prise qui attend s'affiche`() {
        afficher(ExemplePrises.matinNote, 15)
        compose.onNodeWithContentDescription("Matin 8h00", substring = true).performClick()
        compose.onNodeWithContentDescription("Midi 12h30", substring = true).performClick()
        compose.onNodeWithContentDescription("Soir 19h30", substring = true).performClick()
        assertEquals(listOf(ExemplePrises.prise(Moment.MATIN), midi), modifiees)
        assertEquals(listOf(ExemplePrises.prise(Moment.SOIR)), choisies)
    }

    @Test
    fun `un repère « si besoin » de la frise s'ouvre pour le modifier, et « + Si besoin » ouvre la liste`() {
        var ouvertures = 0
        val prises = ExemplePrises.matinNote.copy(declarees = listOf(ExemplePrises.declaree("d", ExemplePrises.a(10, 15))))
        compose.setContent {
            AccueilEcran(
                ExemplePrises.etat(prises, ExemplePrises.a(13), ordonnances = ExemplePrises.avecSiBesoin()),
                null, {}, {}, {}, { modifiees += it }, { choisies += it }, {}, {}, {}, {}, onSiBesoin = { ouvertures++ },
            )
        }
        compose.onNodeWithContentDescription("Si besoin à 10h15, Doliprane 1000 mg").performClick()
        compose.onNodeWithContentDescription("Noter une prise si besoin").performClick()
        assertEquals(listOf(PriseId("d")), modifiees)
        assertEquals(1, ouvertures)
    }

    private fun feuilleSiBesoin(prises: Prises, cochee: LigneId? = null) = compose.setContent {
        SiBesoinFeuille(
            siBesoinEtat(BrouillonSiBesoin(setOfNotNull(cochee)), prises, ExemplePrises.avecDelais(), { _, _ -> null }, ExemplePrises.a(13)),
            GestesSiBesoin({ basculees += it }, { moins += it }, { plus += it }, { notees++ }, {}),
        )
    }
    private val moins = mutableListOf<LigneId>()
    private val plus = mutableListOf<LigneId>()
    private var notees = 0
    private val doliprane1140 = Prises(declarees = listOf(ExemplePrises.declaree("d", ExemplePrises.a(11, 40))))

    @Test
    fun `dans la feuille « si besoin », la rangée se coche, sans compteur tant qu'elle ne l'est pas`() {
        feuilleSiBesoin(doliprane1140)
        compose.onNodeWithContentDescription("Plus de Doliprane 1000 mg").assertDoesNotExist()
        compose.onNodeWithContentDescription("Doliprane 1000 mg, 1 comprimé, pas avant 17h40, dernière prise aujourd'hui 11h40").performClick()
        compose.onNodeWithContentDescription("Ibuprofène 400 mg, 1 comprimé, jamais prise").performClick()
        compose.onNodeWithContentDescription("Spasfon 80 mg, 2 comprimés, pas de délai saisi, jamais prise").performClick()
        assertEquals(listOf(ExemplePrises.DOLIPRANE, ExemplePrises.IBUPROFENE, ExemplePrises.SPASFON), basculees)
    }

    @Test
    fun `le compteur d'une rangée cochée ne la décoche pas`() {
        feuilleSiBesoin(doliprane1140, ExemplePrises.DOLIPRANE)
        compose.onNodeWithContentDescription("Plus de Doliprane 1000 mg").performClick()
        compose.onNodeWithContentDescription("Moins de Doliprane 1000 mg").performClick()
        assertEquals(listOf(ExemplePrises.DOLIPRANE) to listOf(ExemplePrises.DOLIPRANE), plus to moins)
        assertEquals(emptyList(), basculees)
    }

    @Test
    fun `trop tôt, la pastille prévient et l'appui long note quand même`() {
        feuilleSiBesoin(doliprane1140, ExemplePrises.DOLIPRANE)
        compose.onNodeWithText("Maintiens quand même").assertExists()
        compose.onNodeWithText("Doliprane : 4 h 40 trop tôt").assertExists()
        val pastille = compose.onNodeWithContentDescription("Maintenir quand même pour noter la prise si besoin. Doliprane : 4 h 40 trop tôt")
        pastille.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(DUREE_APPUI_MS + 100L)
        pastille.performTouchInput { up() }
        assertEquals(1, notees)
    }

    @Test
    fun `des prises « si besoin » de la même heure restent toutes touchables sur la piste, chacune ouvre la sienne`() {
        val ensemble = listOf(ExemplePrises.DOLIPRANE, ExemplePrises.SPASFON, ExemplePrises.KARDEGIC)
            .mapIndexed { i, ligne -> ExemplePrises.declaree("d$i", ExemplePrises.a(10, 15), ligne) }
        compose.setContent {
            AccueilEcran(
                ExemplePrises.etat(ExemplePrises.matinNote.copy(declarees = ensemble), ExemplePrises.a(13), ordonnances = ExemplePrises.avecSiBesoin()),
                null, {}, {}, {}, { modifiees += it }, { choisies += it }, {}, {}, {}, {},
            )
        }
        for (nom in listOf("Doliprane 1000 mg", "Spasfon 80 mg", "Kardégic 75 mg")) {
            // un vrai toucher, au milieu du rond : le repère voisin pourrait le recouvrir
            compose.onNodeWithContentDescription("Si besoin à 10h15, $nom").performTouchInput { click() }
        }
        assertEquals(ensemble.map { it.id }, modifiees)
    }

    @Test
    fun `dans « Dernières prises », chaque bouton agit sur sa carte et un seul enregistre`() {
        val gestes = mutableListOf<String>()
        val cartes = listOf(ExemplePrises.declaree("d", ExemplePrises.a(10)), ExemplePrises.declaree("s", ExemplePrises.a(10), ExemplePrises.SPASFON))
            .map(BrouillonPriseDeclaree::de)
        val brouillon = BrouillonDernieresPrises(listOf(cartes[0], cartes[1].basculerAnnulation()))
        compose.setContent {
            DernieresPrisesFeuille(
                dernieresPrisesEtat(brouillon, ExemplePrises.avecSiBesoin(), { _, _ -> null }, ExemplePrises.a(13)),
                GestesDernieresPrises(
                    { gestes += "plus tôt ${it.valeur}" }, { gestes += "plus tard ${it.valeur}" }, { gestes += "moins ${it.valeur}" },
                    { gestes += "plus ${it.valeur}" }, { gestes += "annulation ${it.valeur}" }, { gestes += "enregistrer" }, { gestes += "fermer" },
                ),
            )
        }
        val boutons = listOf(
            "5 minutes plus tôt, Doliprane 1000 mg", "5 minutes plus tard, Doliprane 1000 mg", "Moins de Doliprane 1000 mg", "Plus de Doliprane 1000 mg",
            "Annuler la prise de Doliprane 1000 mg", "Garder la prise de Spasfon 80 mg",
        )
        for (nom in boutons) {
            compose.onNodeWithContentDescription(nom).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        }
        compose.onNodeWithText("Enregistrer").performClick()
        assertEquals(listOf("plus tôt d", "plus tard d", "moins d", "plus d", "annulation d", "annulation s", "enregistrer"), gestes)
    }
}
