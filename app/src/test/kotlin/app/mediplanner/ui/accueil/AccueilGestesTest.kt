package app.mediplanner.ui.accueil

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.composants.BarreNavigation
import app.mediplanner.ui.composants.DUREE_APPUI_MS
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.theme.Couleurs
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Ce qui ouvre les feuilles « Modifier » et « Dernières prises » depuis l'accueil et la frise, et les gestes des feuilles « si besoin ». */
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
                ExemplePrises.etat(prises, ExemplePrises.a(13), ordonnances = ExemplePrises.avecSiBesoin(seulement = setOf(ExemplePrises.DOLIPRANE))),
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
    fun `des prises « si besoin » de la même heure restent toutes touchables sur la piste, chacune ouvre la sienne`() {
        val ensemble = listOf(ExemplePrises.DOLIPRANE, ExemplePrises.SPASFON, ExemplePrises.KARDEGIC)
            .mapIndexed { i, ligne -> ExemplePrises.declaree("d$i", ExemplePrises.a(10, 15), ligne) }
        compose.setContent {
            AccueilEcran(
                ExemplePrises.etat(ExemplePrises.matinNote.copy(declarees = ensemble), ExemplePrises.a(13), ordonnances = ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE)),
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

    private val ouvertes = mutableListOf<List<PriseId>>()

    /** L'accueil de 13h00 et la barre du bas : midi à faire, ou noté sans tout, et la veille à portée de « Hier ». */
    private fun accueilAvecDelais(vararg declarees: PriseDeclaree, midiNote: Boolean = false, seulement: Set<LigneId>? = null) {
        val hier = ExemplePrises.avecHier
        val idMidi = hier.du(ExemplePrises.MARDI).single { it.moment == Moment.MIDI }.id
        val prises = if (midiNote) hier.noter(idMidi, setOf(ExemplePrises.RAMIPRIL), ExemplePrises.a(12, 52)).prises else hier
        val o = seulement?.let { ExemplePrises.avecDelais(seulement = it) } ?: ExemplePrises.avecDelais()
        compose.setContent {
            Column {
                Box(Modifier.weight(1f).testTag("écran")) {
                    AccueilEcran(
                        ExemplePrises.etat(prises.copy(declarees = declarees.toList()), ExemplePrises.a(13), ordonnances = o),
                        null, {}, {}, {}, { modifiees += it }, { choisies += it }, {}, {}, {}, {}, onDernieresPrises = { ouvertes += it },
                    )
                }
                BarreNavigation(Onglet.AUJOURDHUI, Couleurs.JaunePastille, lignesEnStockBas = 0, onChoisir = {})
            }
        }
    }

    @Test
    fun `les rangées des délais sont un seul bouton, qui ouvre la dernière prise de chaque médicament déjà pris`() {
        accueilAvecDelais(
            ExemplePrises.declaree("d1", ExemplePrises.a(4)), ExemplePrises.declaree("d2", ExemplePrises.a(11, 40)),
            ExemplePrises.declaree("s", LocalDateTime(2026, 12, 3, 18, 5), ExemplePrises.SPASFON),
        )
        val zone = compose.onNodeWithContentDescription("Si besoin. Doliprane : encore 4 h 40 (17h40). Ibuprofène : jamais prise. Spasfon : prise 3 déc. 18h05")
        zone.assertHeightIsAtLeast(48.dp).assertIsEnabled()
        assertEquals("ouvrir les dernières prises", zone.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        zone.performTouchInput { click(centerLeft + Offset(20f, 0f)) }
        zone.performTouchInput { click(bottomRight - Offset(4f, 4f)) }
        assertEquals(List(2) { listOf(PriseId("d2"), PriseId("s")) }, ouvertes)
    }

    @Test
    fun `rien n'a jamais été pris, la zone est inactive`() {
        accueilAvecDelais()
        val zone = compose.onNodeWithContentDescription("Si besoin. Doliprane : jamais prise", substring = true)
        zone.assertIsNotEnabled().performTouchInput { click() }
        assertEquals(emptyList(), ouvertes)
    }

    @Test
    fun `une seule rangée garde un bouton de 48 dp`() {
        compose.setContent {
            AccueilEcran(
                ExemplePrises.etat(Prises(), ExemplePrises.a(0, 30), ordonnances = ExemplePrises.avecDelais(seulement = setOf(ExemplePrises.DOLIPRANE))),
                null, {}, {}, {}, {}, {}, {}, {}, {}, {},
            )
        }
        compose.onNodeWithContentDescription("Si besoin. Doliprane : jamais prise").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `un seul médicament, la piste dit son délai et le rond ouvre sa prise`() {
        accueilAvecDelais(ExemplePrises.declaree("d", ExemplePrises.a(11, 40)), seulement = setOf(ExemplePrises.DOLIPRANE))
        compose.onNodeWithContentDescription("Doliprane 1000 mg, pas avant 17h40").assertExists()
        compose.onNodeWithContentDescription("Si besoin à 11h40, Doliprane 1000 mg").performTouchInput { click() }
        assertEquals(listOf(PriseId("d")), modifiees)
    }

    @Test
    fun `six tuiles et trois rangées tiennent sans défiler au-dessus de la barre du bas`() {
        // midi noté sans Ramipril : la frise a une ligne de plus que midi à faire
        accueilAvecDelais(ExemplePrises.declaree("d", ExemplePrises.a(11, 40)), midiNote = true)
        compose.onNodeWithContentDescription("Kardégic 75 mg, 1 sachet").assertIsDisplayed()
        compose.onNodeWithText("Hier").assertIsDisplayed()
        val zone = compose.onNodeWithContentDescription("Si besoin. Doliprane", substring = true).getUnclippedBoundsInRoot()
        val barre = compose.onNodeWithTag("écran").getUnclippedBoundsInRoot().bottom
        // le cadre de la frise dépasse un peu la zone, avec son ombre
        assertTrue(zone.bottom + 8.dp <= barre, "la zone finit à ${zone.bottom}, la barre commence à $barre")
    }
}
