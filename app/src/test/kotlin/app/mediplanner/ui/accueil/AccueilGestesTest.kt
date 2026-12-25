package app.mediplanner.ui.accueil

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.composants.DUREE_APPUI_MS
import app.mediplanner.ui.composants.GestesPetitesPastilles
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Ce qui ouvre les feuilles « Modifier » et « Dernières prises » depuis l'accueil et la frise, et les gestes des feuilles « si besoin ». */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AccueilGestesTest {
    @get:Rule val compose = createComposeRule()

    private val midi = ExemplePrises.prise(Moment.MIDI)
    private val modifiees = mutableListOf<PriseId>()
    private val choisies = mutableListOf<PriseId>()
    private val hier = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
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

    private val notes = mutableListOf<LigneId>()
    private val details = mutableListOf<LigneId>()

    /** L'accueil de 13h00, trois « si besoin » au traitement, le Doliprane pris à 11h40. */
    private fun accueilSiBesoin(prises: Prises = ExemplePrises.matinNote, jourFrise: JourFrise? = null, ordonnances: Ordonnances = ExemplePrises.avecDelais()) = compose.setContent {
        AccueilEcran(
            ExemplePrises.etat(prises.copy(declarees = prises.declarees + doliprane1140.declarees), ExemplePrises.a(13), jourFrise = jourFrise, ordonnances = ordonnances),
            null, { basculees += it }, { notees++ }, {}, { modifiees += it }, { choisies += it }, { jours++ }, {}, {}, {},
            gestesPetitesPastilles = GestesPetitesPastilles({ notes += it }, { details += it }),
        )
    }
    private var jours = 0

    private fun petite(description: String) = compose.onNodeWithContentDescription(description)
    private fun SemanticsNodeInteraction.maintenir(ms: Long) = aLaMain {
        performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(ms)
        performTouchInput { up() }
        compose.mainClock.advanceTimeByFrame()
    }

    /** L'horloge à la main : sinon le test attend la fin de l'anneau, et tout appui va jusqu'au bout. */
    private fun aLaMain(gestes: () -> Unit) {
        compose.mainClock.autoAdvance = false
        gestes()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `maintenir une petite pastille la note une fois, même si son délai court, sans ouvrir la feuille`() {
        accueilSiBesoin()
        petite("Doliprane 1000 mg, 1 comprimé, pas avant 17h40").maintenir(DUREE_APPUI_MS + 1500L)
        assertEquals(listOf(ExemplePrises.DOLIPRANE), notes)
        // elle sert encore ensuite
        petite("Doliprane 1000 mg, 1 comprimé, pas avant 17h40").maintenir(DUREE_APPUI_MS + 100L)
        petite("Spasfon 80 mg, 2 comprimés").maintenir(DUREE_APPUI_MS + 100L)
        assertEquals(listOf(ExemplePrises.DOLIPRANE, ExemplePrises.DOLIPRANE, ExemplePrises.SPASFON), notes)
        assertEquals(emptyList(), details)
        assertEquals(0, notees)
    }

    @Test
    fun `relâcher avant la fin, ou glisser hors de la petite pastille, ne note rien et n'ouvre rien`() {
        accueilSiBesoin()
        val spasfon = petite("Spasfon 80 mg, 2 comprimés")
        spasfon.maintenir(DUREE_APPUI_MS - 100L)
        assertEquals(emptyList(), notes + details, "relâchée juste avant la fin")
        spasfon.maintenir(600)
        assertEquals(emptyList(), notes + details, "relâchée au milieu")
        for (glisse in listOf(Offset(0f, 400f), Offset(200f, 0f))) aLaMain {
            spasfon.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(100)
            spasfon.performTouchInput { moveBy(glisse) }
            compose.mainClock.advanceTimeBy(DUREE_APPUI_MS + 500L)
            spasfon.performTouchInput { up() }
            compose.mainClock.advanceTimeByFrame()
        }
        assertEquals(emptyList(), notes + details, "glissée")
    }

    @Test
    fun `toucher une petite pastille ouvre son détail, sans rien noter`() {
        accueilSiBesoin()
        petite("Ibuprofène 400 mg, 1 comprimé").performTouchInput { click() }
        petite("Doliprane 1000 mg, 1 comprimé, pas avant 17h40").performTouchInput { click(bottomCenter - Offset(0f, 4f)) }
        assertEquals(listOf(ExemplePrises.IBUPROFENE, ExemplePrises.DOLIPRANE), details)
        compose.mainClock.advanceTimeBy(DUREE_APPUI_MS + 500L)
        assertEquals(emptyList(), notes)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `au clavier, Entrée ouvre le détail, et la maintenir note une seule fois`() {
        accueilSiBesoin()
        val spasfon = petite("Spasfon 80 mg, 2 comprimés")
        spasfon.requestFocus()
        spasfon.performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf(ExemplePrises.SPASFON), details)
        spasfon.performKeyInput { keyDown(Key.Enter); advanceEventTime(3 * DUREE_APPUI_MS.toLong()); keyUp(Key.Enter) }
        assertEquals(listOf(ExemplePrises.SPASFON), notes)
        assertEquals(1, details.size)
    }

    @Test
    fun `prise notée, les petites pastilles gardent leurs gestes et le reste ouvre « Modifier »`() {
        accueilSiBesoin(ExemplePrises.matinNote.noter(midi, emptySet(), ExemplePrises.a(13)).prises)
        petite("Spasfon 80 mg, 2 comprimés").performTouchInput { click() }
        petite("Spasfon 80 mg, 2 comprimés").maintenir(DUREE_APPUI_MS + 100L)
        assertEquals(listOf(ExemplePrises.SPASFON) to listOf(ExemplePrises.SPASFON), details to notes)
        assertEquals(emptyList(), modifiees)
        compose.onNodeWithText("pris à 13h00", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(listOf(midi), modifiees)
    }

    @Test
    fun `pour les lecteurs d'écran, une petite pastille a deux actions, noter la prise et ouvrir le détail`() {
        accueilSiBesoin()
        val actions = petite("Doliprane 1000 mg, 1 comprimé, pas avant 17h40").fetchSemanticsNode().config
        assertEquals("noter la prise", actions[SemanticsActions.OnLongClick].label)
        assertEquals("ouvrir le détail", actions[SemanticsActions.OnClick].label)
        compose.runOnUiThread {
            actions[SemanticsActions.OnLongClick].action!!()
            actions[SemanticsActions.OnClick].action!!()
        }
        assertEquals(listOf(ExemplePrises.DOLIPRANE) to listOf(ExemplePrises.DOLIPRANE), notes to details)
    }

    @Test
    fun `aujourd'hui, « Hier » est au bout de la consigne, au-dessus de la frise, et plus rien d'autre n'y parle de « si besoin »`() {
        accueilSiBesoin(ExemplePrises.avecHier)
        val lien = compose.onNodeWithText("Hier").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val consigne = compose.onNodeWithText("Touche ce que tu n'as pas pris.").getUnclippedBoundsInRoot()
        val cadre = lien.getUnclippedBoundsInRoot()
        assertTrue(cadre.top < consigne.bottom && consigne.top < cadre.bottom && cadre.left >= consigne.right)
        lien.performClick()
        assertEquals(1, jours)
        compose.onNodeWithText("+ Si besoin").assertDoesNotExist()
        compose.onNodeWithContentDescription("Si besoin à 11h40", substring = true).assertDoesNotExist()
    }

    @Test
    fun `sans prise à afficher, les petites pastilles restent, avec leurs gestes`() {
        accueilSiBesoin(Prises())
        compose.onNodeWithText("Rien à prendre pour l'instant.").assertIsDisplayed()
        petite("Spasfon 80 mg, 2 comprimés").assertIsDisplayed().maintenir(DUREE_APPUI_MS + 100L)
        assertEquals(listOf(ExemplePrises.SPASFON), notes)
    }

    private fun feuilleSiBesoin(prises: Prises, cochee: LigneId? = null) = compose.setContent {
        SiBesoinFeuille(
            siBesoinEtat(BrouillonSiBesoin(setOfNotNull(cochee)), prises, ExemplePrises.avecDelais(), { _, _ -> null }, ExemplePrises.a(13)),
            GestesSiBesoin({ basculees += it }, { moins += it }, { plus += it }, { notees++ }, { corrigees += it }, {}),
        )
    }
    private val moins = mutableListOf<LigneId>()
    private val plus = mutableListOf<LigneId>()
    private var notees = 0
    private val corrigees = mutableListOf<List<PriseId>>()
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // pour mesurer les vrais textes
    fun `« Corriger une prise », à droite du titre, ouvre la dernière prise de chaque médicament déjà pris, sans rien noter`() {
        val prises = Prises(declarees = listOf(ExemplePrises.declaree("s", ExemplePrises.a(9), ExemplePrises.SPASFON)) + doliprane1140.declarees)
        feuilleSiBesoin(prises, ExemplePrises.DOLIPRANE)
        val lien = compose.onNodeWithText("Corriger une prise").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val titre = compose.onNodeWithText("Si besoin", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(lien.getUnclippedBoundsInRoot().left >= titre.right)
        // toute la zone répond, même là où elle déborde de la ligne du titre
        lien.performTouchInput { click(topLeft + Offset(4f, 4f)) }
        lien.performTouchInput { click(bottomRight - Offset(4f, 4f)) }
        assertEquals(List(2) { listOf(PriseId("d"), PriseId("s")) }, corrigees)
        assertEquals(0, notees)
        assertEquals(emptyList(), basculees)
    }

    @Test
    fun `sans aucune prise « si besoin », pas de lien pour corriger`() {
        feuilleSiBesoin(Prises())
        compose.onNodeWithText("Corriger une prise").assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // pour mesurer les vrais textes
    fun `trois médicaments, dont un coché trop tôt, tiennent sans défiler sous le lien`() {
        feuilleSiBesoin(doliprane1140, ExemplePrises.DOLIPRANE)
        compose.onNodeWithText("Corriger une prise").assertIsDisplayed()
        compose.onNodeWithText("Doliprane : 4 h 40 trop tôt").assertIsDisplayed()
        val defilement = compose.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, defilement.maxValue())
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
    fun `des prises « si besoin » de la même heure restent toutes touchables sur la piste d'hier, chacune ouvre la sienne`() {
        val ensemble = listOf(ExemplePrises.DOLIPRANE, ExemplePrises.SPASFON, ExemplePrises.KARDEGIC)
            .mapIndexed { i, ligne -> ExemplePrises.declaree("d$i", LocalDateTime(2026, 12, 21, 14, 15), ligne) }
        compose.setContent {
            AccueilEcran(
                ExemplePrises.etat(ExemplePrises.matinNote.copy(declarees = ensemble), ExemplePrises.a(13), jourFrise = hier, ordonnances = ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE)),
                null, {}, {}, {}, { modifiees += it }, { choisies += it }, {}, {}, {}, {},
            )
        }
        for (nom in listOf("Doliprane 1000 mg", "Spasfon 80 mg", "Kardégic 75 mg")) {
            // un vrai toucher, au milieu du rond : le repère voisin pourrait le recouvrir
            compose.onNodeWithContentDescription("Si besoin à 14h15, $nom").performTouchInput { click() }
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
                dernieresPrisesEtat(brouillon, Prises(declarees = cartes.map { it.prise }), ExemplePrises.avecSiBesoin(), { _, _ -> null }, ExemplePrises.a(13)),
                GestesDernieresPrises(
                    { gestes += "plus tôt ${it.valeur}" }, { gestes += "plus tard ${it.valeur}" }, { gestes += "moins ${it.valeur}" },
                    { gestes += "plus ${it.valeur}" }, { gestes += "annulation ${it.valeur}" }, { gestes += "enregistrer" }, { gestes += "fermer" },
                ),
            )
        }
        val boutons = listOf(
            "5 minutes plus tôt, Doliprane 1000 mg", "5 minutes plus tard, Doliprane 1000 mg", "Moins de Doliprane 1000 mg", "Plus de Doliprane 1000 mg",
            "Supprimer la prise de Doliprane 1000 mg", "Garder la prise de Spasfon 80 mg",
        )
        for (nom in boutons) {
            compose.onNodeWithContentDescription(nom).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        }
        compose.onNodeWithText("Enregistrer").performClick()
        assertEquals(listOf("plus tôt d", "plus tard d", "moins d", "plus d", "annulation d", "annulation s", "enregistrer"), gestes)
    }
}
