package app.mediplanner.ui.accueil

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** L'en-tête de l'accueil : l'heure et l'écart à côté du moment, sans rien couper ni pousser. Avec les vraies polices. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AccueilEnTeteTest {
    @get:Rule val compose = createComposeRule()

    private val midi = ExemplePrises.prise(Moment.MIDI)
    private val soir = ExemplePrises.prise(Moment.SOIR)
    private val coucher = ExemplePrises.prise(Moment.COUCHER)

    private val enRetard = ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(13))!!
    private val soirEnAvance = ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(15), choisie = soir)!!
    private val matinEnAvance = ExemplePrises.etat(ExemplePrises.journee, ExemplePrises.a(0, 30))!!
    private val coucherEnRetard = ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(23, 15))!!
    private val coucherEnAvance = ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(20, 30), choisie = coucher)!!
    private val notee = ExemplePrises.etat(ExemplePrises.matinNote.noter(midi, emptySet(), ExemplePrises.a(13)).prises, ExemplePrises.a(13))!!
    private val avecPuis = ExemplePrises.etat(ExemplePrises.soireeRapprochee, ExemplePrises.a(21, 40))!!
    private val aSauter = ExemplePrises.etat(ExemplePrises.soireeRapprochee, ExemplePrises.a(21, 40), mapOf(soir to setOf(ExemplePrises.METFORMINE)))!!

    private fun AccueilEtat.avec(etiquette: Etiquette) = copy(prise = prise!!.copy(etiquette = etiquette))

    /** Les textes les plus longs, à la taille normale. */
    private val lesPlusLongs = listOf(
        matinEnAvance.avec(Etiquette.Avance("dans 7 h 30")),
        coucherEnAvance.avec(Etiquette.Avance("dans 1 h 30")),
        coucherEnRetard.avec(Etiquette.Retard("+1h45")),
        coucherEnRetard.avec(Etiquette.Retard("+1 h 45")),
        matinEnAvance.avec(Etiquette.Pris("pris à 10h08")),
        coucherEnRetard.avec(Etiquette.Pris("pris à 22h08")),
        notee, avecPuis, aSauter,
    )

    private var etat: AccueilEtat by mutableStateOf(enRetard)
    private var texte: Float by mutableStateOf(1f)
    private val choisies = mutableListOf<PriseId>()

    private fun afficher(e: AccueilEtat = enRetard) {
        etat = e
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, texte)) {
                AccueilEcran(etat, null, {}, {}, {}, {}, { choisies += it }, {}, {}, {}, {})
            }
        }
    }

    private fun passer(e: AccueilEtat, taille: Float = 1f) {
        etat = e
        texte = taille
        compose.waitForIdle()
    }

    private val Etiquette.mots get() = when (this) {
        Etiquette.Aucune -> error("sans écart")
        is Etiquette.Retard -> texte
        is Etiquette.Pris -> texte
        is Etiquette.Avance -> texte
        is Etiquette.Neutre -> texte
    }

    /** Le premier : la frise, plus bas, répète le moment et l'heure. */
    private fun noeud(texte: String) = compose.onAllNodesWithText(texte, useUnmergedTree = true).onFirst()
    private fun moment() = noeud(etat.prise!!.moment)
    private fun heure() = noeud(etat.prise!!.heure)
    private fun ecart() = noeud(etat.prise!!.etiquette.mots)
    private fun pastille() = compose.onNodeWithContentDescription(etat.prise!!.descriptionPastille, useUnmergedTree = true)
    private fun SemanticsNodeInteraction.cadre() = getUnclippedBoundsInRoot()

    private fun SemanticsNodeInteraction.miseEnPage(): TextLayoutResult = mutableListOf<TextLayoutResult>().also {
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it)
    }.single()

    private fun verifierEntier(noeud: SemanticsNodeInteraction, cas: String) {
        val page = noeud.miseEnPage()
        assertEquals(1, page.lineCount, cas)
        // hasVisualOverflow est vrai dès qu'un texte est plus étroit que la place offerte : on compare au texte sans contrainte
        assertTrue(page.multiParagraph.maxIntrinsicWidth <= page.size.width && !page.didOverflowHeight, "$cas est coupé : ${page.layoutInput.text}")
        assertTrue(noeud.cadre().right <= pastille().cadre().left, "$cas passe sous la pastille")
    }

    @Test
    fun `l'heure est à droite du moment, l'écart dessous, sans rien couper à 360 dp`() {
        afficher()
        for (e in listOf(enRetard, soirEnAvance) + lesPlusLongs) {
            passer(e)
            val cas = "${e.prise!!.moment} ${e.prise.etiquette}"
            val (m, h, x) = listOf(moment(), heure(), ecart()).map { it.cadre() }
            assertTrue(m.right <= h.left && m.right <= x.left, "$cas : à droite du moment")
            assertTrue(h.bottom <= x.top, "$cas : l'écart sous l'heure")
            assertTrue(h.top < m.bottom && m.top < x.bottom, "$cas : à la hauteur du moment")
            for (n in listOf(moment(), heure(), ecart())) verifierEntier(n, cas)
        }
    }

    @Test
    fun `à l'heure, il n'y a que l'heure à côté du moment`() {
        afficher(ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(12, 30))!!)
        assertEquals(Etiquette.Aucune, etat.prise!!.etiquette)
        assertTrue(moment().cadre().right <= heure().cadre().left)
    }

    @Test
    fun `« Coucher » est plus petit que les autres moments`() {
        afficher()
        assertEquals(40f, moment().miseEnPage().layoutInput.style.fontSize.value)
        passer(coucherEnRetard)
        assertEquals(28f, moment().miseEnPage().layoutInput.style.fontSize.value)
    }

    @Test
    fun `texte du système agrandi, l'heure passe sous le moment plutôt que d'être coupée`() {
        afficher()
        for (taille in listOf(1.15f, 1.3f, 1.5f, 2f)) for (e in lesPlusLongs) {
            passer(e, taille)
            for (n in listOf(moment(), heure(), ecart())) verifierEntier(n, "$taille ${e.prise!!.moment} ${e.prise.etiquette}")
        }
        passer(coucherEnAvance.avec(Etiquette.Avance("dans 1 h 30")), 1.5f)
        assertTrue(moment().cadre().bottom <= heure().cadre().top)
    }

    /** Où commençait « Mes ordonnances » avant que l'heure passe à côté du moment, selon la taille du texte. */
    @Test
    fun `l'écran n'est pas plus haut qu'avant`() {
        val avant = listOf(
            Triple("en retard", enRetard, listOf(582.5.dp, 720.dp, 934.5.dp, 1428.5.dp)),
            Triple("soir en avance", soirEnAvance, listOf(417.5.dp, 512.5.dp, 613.dp, 1098.5.dp)),
            Triple("matin en avance", matinEnAvance, listOf(424.5.dp, 486.dp, 599.5.dp, 1057.5.dp)),
            Triple("coucher en avance, avec puis", coucherEnAvance, listOf(449.5.dp, 560.5.dp, 661.dp, 1170.dp)),
            Triple("coucher en retard", coucherEnRetard, listOf(417.5.dp, 462.dp, 544.5.dp, 865.dp)),
            Triple("notée", notee, listOf(582.5.dp, 720.dp, 912.5.dp, 1428.5.dp)),
            Triple("avec puis", avecPuis, listOf(417.5.dp, 462.dp, 572.dp, 1015.5.dp)),
            Triple("à sauter", aSauter, listOf(417.5.dp, 502.5.dp, 821.5.dp, 1795.dp)),
        )
        afficher()
        for ((nom, e, hauteurs) in avant) for ((taille, hauteur) in listOf(1f, 1.3f, 1.5f, 2f).zip(hauteurs)) {
            passer(e, taille)
            val haut: Dp = compose.onNodeWithText("Mes ordonnances").cadre().top
            assertTrue(haut <= hauteur, "$nom, texte $taille : $haut, $hauteur avant")
        }
    }

    @Test
    fun `choisie en avance, l'avertissement tient sur une ligne`() {
        afficher(soirEnAvance)
        verifierEntier(noeud("Avant l'heure, sans rappel"), "l'avertissement")
    }

    @Test
    fun `« puis » garde son lien et sa zone tactile de 48 dp`() {
        afficher(avecPuis)
        compose.onNodeWithContentDescription("puis Coucher 21h30, afficher").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(coucher), choisies)
        assertTrue(ecart().cadre().bottom <= compose.onNodeWithContentDescription("puis Coucher 21h30, afficher").cadre().bottom)
    }

    @Test
    fun `les lecteurs d'écran disent le moment, l'heure puis l'écart`() {
        fun SemanticsNode.textes(): List<String> =
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + children.flatMap { it.textes() }
        afficher()
        for (e in listOf(enRetard, soirEnAvance, coucherEnAvance, notee)) {
            passer(e)
            val p = e.prise!!
            val textes = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().textes()
            val debut = textes.indexOf(p.moment)
            assertEquals(listOf(p.moment, p.heure, p.etiquette.mots), textes.subList(debut, debut + 3))
            assertTrue(isHeading().matches(moment().fetchSemanticsNode()), "le moment est un titre")
        }
    }
}
