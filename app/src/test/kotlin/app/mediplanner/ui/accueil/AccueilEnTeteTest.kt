package app.mediplanner.ui.accueil

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.ui.composants.BarreNavigation
import app.mediplanner.ui.composants.GestesPetitesPastilles
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.theme.Couleurs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
    private val details = mutableListOf<LigneId>()
    private var jours = 0

    private fun afficher(e: AccueilEtat = enRetard) {
        etat = e
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, texte)) {
                AccueilEcran(etat, null, {}, {}, {}, {}, { choisies += it }, { jours++ }, {}, {}, {}, gestesPetitesPastilles = GestesPetitesPastilles({}, { details += it }))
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
        for (e in listOf(enRetard, soirEnAvance, coucherEnAvance, notee, avecPetites(3, a1300), avecPetites(3, a1300, prises = priseNotee))) {
            passer(e)
            val p = e.prise!!
            // l'arbre fusionné est celui que les lecteurs d'écran parcourent
            for (fusionne in listOf(false, true)) {
                val textes = compose.onRoot(useUnmergedTree = !fusionne).fetchSemanticsNode().textes()
                val debut = textes.indexOf(p.moment)
                assertEquals(listOf(p.moment, p.heure, p.etiquette.mots), textes.subList(debut, debut + 3), "fusionné : $fusionne")
            }
            assertTrue(isHeading().matches(moment().fetchSemanticsNode()), "le moment est un titre")
        }
    }

    @Test
    fun `une fois notée, la prise est un seul bouton, qui dit le moment, l'heure puis l'écart, et pas les petites pastilles`() {
        afficher(avecPetites(3, a1300, prises = priseNotee))
        val p = etat.prise!!
        val bouton = compose.onNode(hasText(p.moment) and hasText(p.etiquette.mots) and hasClickAction()).fetchSemanticsNode()
        assertEquals(listOf(p.moment, p.heure, p.etiquette.mots), bouton.config[SemanticsProperties.Text].take(3).map { it.text })
        assertEquals("modifier", bouton.config[SemanticsActions.OnClick].label)
        val dits = bouton.config[SemanticsProperties.Text].map { it.text } + bouton.config[SemanticsProperties.ContentDescription]
        for (petite in etat.petitesPastilles) {
            assertTrue(dits.none { petite.nom in it }, "$dits")
            compose.onNodeWithContentDescription(petite.description).assertHasClickAction()
        }
    }

    // Avec des petites pastilles « si besoin »

    /** Les [n] premières du prototype au traitement ; [attente] : toutes prises à [maintenant] moins 20 min, celles qui ont un délai attendent. */
    private fun avecPetites(
        n: Int, maintenant: LocalDateTime, attente: Boolean = true, prises: Prises = ExemplePrises.matinNote,
        choisie: PriseId? = null, decochees: Map<PriseId, Set<LigneId>> = emptyMap(), jourFrise: JourFrise? = null,
    ): AccueilEtat {
        val lignes = ExemplePrises.CINQ.take(n)
        val quand = LocalDateTime(maintenant.date, LocalTime(maintenant.hour - 1, 40))
        val declarees = if (attente) lignes.map { ExemplePrises.declaree("d$it", quand, it) } else emptyList()
        val o = ExemplePrises.avecDelais(seulement = lignes.toSet())
        return ExemplePrises.etat(prises.copy(declarees = declarees), maintenant, decochees, choisie, jourFrise, o)!!
    }

    private val a1300 = ExemplePrises.a(13)
    private val priseNotee = ExemplePrises.matinNote.noter(midi, setOf(ExemplePrises.RAMIPRIL), a1300).prises

    /** Midi, le soir en avance, le coucher en avance avec « puis », midi noté, le soir tout décoché : pour [n] médicaments. */
    private fun situations(n: Int) = listOf(
        avecPetites(n, a1300),
        avecPetites(n, ExemplePrises.a(15), choisie = soir),
        avecPetites(n, ExemplePrises.a(20, 30), choisie = coucher),
        avecPetites(n, a1300, prises = priseNotee),
        avecPetites(n, ExemplePrises.a(19, 40), decochees = mapOf(soir to setOf(ExemplePrises.METFORMINE))),
    )

    /** Plus rien à prendre, « Hier » au bout de la phrase ; puis aucune prise planifiée. */
    private fun sansPrise(n: Int, attente: Boolean = true) = listOf(
        avecPetites(n, ExemplePrises.a(22), attente, prises = ExemplePrises.plusRienAPrendre),
        avecPetites(n, a1300, attente, prises = Prises()),
    )

    private fun petite(p: PetitePastille) = compose.onNodeWithContentDescription(p.description, useUnmergedTree = true)

    @Test
    fun `trois petites pastilles tiennent sous le moment, à gauche de la grande, sans pousser l'heure`() {
        afficher()
        for (e in situations(3)) {
            passer(e)
            val cas = "${e.prise!!.moment} ${e.prise.libellePastille}"
            assertTrue(moment().cadre().right <= heure().cadre().left && heure().cadre().top < moment().cadre().bottom, "$cas : l'heure reste à droite du moment")
            for (n in listOf(moment(), heure(), ecart())) verifierEntier(n, cas)
            val cadres = e.petitesPastilles.map { petite(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).cadre() }
            assertEquals(1, cadres.map { it.top }.distinct().size, "$cas : une seule ligne")
            for (c in cadres) assertTrue(c.top >= moment().cadre().bottom && c.left >= 0.dp && c.right <= pastille().cadre().left, "$cas : $c")
        }
    }

    @Test
    fun `les libellés de deux petites pastilles voisines ne se touchent pas, ni celui de la grande, même quand tous les délais courent`() {
        afficher()
        // le Spasfon n'a pas de délai : la plus à droite est une pastille en attente quand on l'échange avec l'Ibuprofène
        for (taille in listOf(1f, 1.1f, 1.15f, 1.3f, 1.5f)) for (base in situations(3) + sansPrise(3)) for (ordre in listOf(listOf(0, 1, 2), listOf(0, 2, 1))) {
            passer(base.copy(petitesPastilles = ordre.map(base.petitesPastilles::get)), taille)
            val cas = "$taille ${base.prise?.moment} ${base.prise?.libellePastille}"
            val textes = etat.petitesPastilles.map { p ->
                listOfNotNull(p.nom to 1, p.attente?.let { "pas avant\n${it.heure}" to 2 }).map { (t, lignes) ->
                    // deux délais peuvent finir à la même heure : celui de cette pastille est sous son milieu
                    val milieu = petite(p).cadre().let { (it.left + it.right) / 2 }
                    val noeuds = compose.onAllNodesWithText(t, useUnmergedTree = true)
                    val n = List(noeuds.fetchSemanticsNodes().size, noeuds::get).single { it.cadre().run { left <= milieu && milieu <= right } }
                    assertEquals(lignes, n.miseEnPage().lineCount, "$cas : « $t »")
                    n.cadre()
                }
            }
            for ((a, b) in textes.zipWithNext()) assertTrue(a.maxOf { it.right } + 2.dp <= b.minOf { it.left }, "$cas : $a et $b se touchent")
            assertTrue(textes.first().all { it.left >= 0.dp } && textes.last().all { it.right <= 360.dp }, "$cas : hors de l'écran")
            val noeudLibelle = compose.onAllNodesWithText(base.prise?.libellePastille ?: continue, useUnmergedTree = true).onFirst()
            val libelle = noeudLibelle.cadre()
            // sur deux lignes, le texte ne va pas jusqu'aux bords de son cadre
            val gauche = libelle.left + noeudLibelle.miseEnPage().let { page -> with(page.layoutInput.density) { (0 until page.lineCount).minOf(page::getLineLeft).toDp() } }
            for (t in textes.last()) assertTrue(t.right + 2.dp <= gauche || t.bottom <= libelle.top || t.top >= libelle.bottom, "$cas : ${t.right} touche le libellé, $gauche")
            assertTrue(libelle.right <= 360.dp)
        }
    }

    /** Les plus longs noms d'un seul mot, parmi les dénominations courantes. */
    @Test
    fun `un nom courant d'un seul mot reste entier sous sa petite pastille`() {
        afficher()
        for (taille in listOf(1f, 1.15f)) for (nom in listOf(
            "Paracétamol", "Ibuprofène", "Kétoprofène", "Dompéridone", "Pantoprazole", "Racécadotril", "Prednisolone", "Acétylleucine",
            "Phloroglucinol", "Métoclopramide", "Chlorphénamine",
        )) {
            // avec un texte agrandi, 14 lettres ne tiennent plus, même au plus étroit : elles finissent par « … »
            if (taille > 1f && nom.length == 14 && nom != "Phloroglucinol") continue
            val base = avecPetites(3, a1300)
            passer(base.copy(petitesPastilles = base.petitesPastilles.map { it.copy(nom = nom, description = "$nom ${it.nom}") }), taille)
            for (n in noeuds(nom)) {
                val page = n.miseEnPage()
                assertTrue(page.lineCount == 1 && !page.isLineEllipsized(0) && !page.didOverflowHeight, "$taille : $nom est coupé")
            }
            for ((a, b) in noeuds(nom).map { it.cadre() }.zipWithNext()) assertTrue(a.right + 2.dp <= b.left, "$taille : deux $nom se touchent")
        }
    }

    private fun noeuds(texte: String) = compose.onAllNodesWithText(texte, useUnmergedTree = true).let { n -> List(n.fetchSemanticsNodes().size, n::get) }

    private fun DpRect.ecart(b: DpRect): Dp = maxOf(b.left - right, left - b.right, maxOf(b.top - bottom, top - b.bottom))

    /** Les liens « puis » et « Hier », s'ils sont là, et chaque petite pastille. */
    private fun cibles() = etat.petitesPastilles.map { compose.onNodeWithContentDescription(it.description) } +
        listOfNotNull(
            etat.prise?.puis?.let { compose.onNodeWithContentDescription("puis ${it.texte}, afficher") },
            etat.frise.precedent?.let { compose.onNodeWithText(it) },
        )

    @Test
    fun `les petites pastilles et les liens font 48 dp au moins, à 8 dp les uns des autres`() {
        afficher()
        for (taille in listOf(1f, 1.15f, 1.3f, 2f)) for (n in 1..5) for (attente in listOf(true, false)) {
            val puis = avecPetites(n, ExemplePrises.a(20, 30), attente, choisie = coucher)
            for (e in listOf(avecPetites(n, a1300, attente), puis, puis.copy(prise = puis.prise!!.copy(avantLHeure = false))) + sansPrise(n, attente)) {
                passer(e, taille)
                val cadres = cibles().map { it.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).cadre() }
                for ((i, a) in cadres.withIndex()) for (b in cadres.drop(i + 1)) assertTrue(a.ecart(b) >= 7.5.dp, "$taille, $n, ${e.prise?.moment} : $a et $b sont à ${a.ecart(b)}")
            }
        }
    }

    @Test
    fun `de vrais touchers aux bords de « puis », de « Hier » et des petites pastilles atteignent leur cible`() {
        afficher()
        fun bords(n: SemanticsNodeInteraction) = n.performTouchInput {
            for (y in listOf(top + 2f, centerY, bottom - 2f)) for (x in listOf(left + 2f, centerX, right - 2f)) click(Offset(x, y))
        }
        val puis = avecPetites(3, ExemplePrises.a(20, 30), choisie = coucher)
        for (e in listOf(puis, puis.copy(prise = puis.prise!!.copy(avantLHeure = false))) + sansPrise(3)) {
            passer(e)
            choisies.clear(); details.clear(); jours = 0
            e.prise?.puis?.let {
                bords(compose.onNodeWithContentDescription("puis ${it.texte}, afficher"))
                assertEquals(List(9) { _ -> it.prise }, choisies)
            }
            if (e.frise.precedent != null) {
                bords(compose.onNodeWithText("Hier"))
                assertEquals(9, jours)
            }
            assertEquals(emptyList(), details)
            for (p in e.petitesPastilles) bords(petite(p))
            assertEquals(e.petitesPastilles.flatMap { p -> List(9) { p.tuile.id } }, details)
        }
    }

    @Test
    fun `une seule petite pastille a son texte à droite, sur une ligne`() {
        afficher(avecPetites(1, a1300))
        val nom = noeud("Doliprane").cadre()
        val attente = noeud("pas avant 18h40")
        assertEquals(1, attente.miseEnPage().lineCount)
        assertTrue(nom.left >= petite(etat.petitesPastilles.single()).cadre().left + 50.dp && nom.bottom <= attente.cadre().top + 1.dp)
        assertTrue(attente.cadre().right <= pastille().cadre().left)
    }

    @Test
    fun `à partir de quatre, une seconde ligne, dans les mêmes colonnes`() {
        afficher(avecPetites(5, a1300))
        val c = etat.petitesPastilles.map { petite(it).cadre() }
        assertTrue(c[0].top == c[1].top && c[1].top == c[2].top && c[3].top == c[4].top)
        assertTrue(c.take(3).maxOf { it.bottom } <= c[3].top)
        assertEquals(c[0].left to c[1].left, c[3].left to c[4].left)
    }

    /**
     * Où commençait « Mes ordonnances » avant les petites pastilles (4f4a076), de un à cinq médicaments, et de combien on
     * dépasse encore (0 : pas plus haut qu'avant). Tous les délais courent, le cas le plus haut. Les dépassements connus sont
     * dits dans DESIGN.md : ils ne doivent pas grandir.
     */
    @Test
    fun `avec un à trois médicaments « si besoin », l'écran n'est pas plus haut qu'avant, et au-delà il ne dépasse pas plus que prévu`() {
        class Cas(val nom: String, val avant: List<Double>, val depasse: List<Double>, val etat: (Int) -> AccueilEtat)
        val rien = listOf(0.0, 0.0, 0.0, 0.0, 0.0)
        val soiree = ExemplePrises.a(21, 40)
        val coucherDuMardi = ExemplePrises.avecHier.du(ExemplePrises.MARDI).single { it.moment == Moment.COUCHER }.id
        val hier = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        val cas = listOf(
            Cas("midi en retard", listOf(611.5, 627.5, 649.5, 671.5, 693.5), rien) { situations(it)[0] },
            Cas("soir en avance", listOf(446.5, 462.5, 484.5, 506.5, 528.5), listOf(0.0, 0.0, 0.0, 0.0, 1.5)) { situations(it)[1] },
            Cas("coucher en avance, avec puis", listOf(446.5, 462.5, 484.5, 506.5, 528.5), listOf(0.0, 0.0, 0.0, 13.0, 21.0)) { situations(it)[2] },
            Cas("midi noté", listOf(626.0, 642.0, 664.0, 686.0, 708.0), rien) { situations(it)[3] },
            Cas("soir à sauter", listOf(446.5, 462.5, 484.5, 506.5, 528.5), rien) { situations(it)[4] },
            Cas("soir en retard, avec puis", listOf(446.5, 462.5, 484.5, 506.5, 528.5), listOf(0.0, 0.0, 0.0, 0.0, 5.0)) {
                avecPetites(it, soiree, prises = ExemplePrises.soireeRapprochee)
            },
            Cas("plus rien à prendre", listOf(292.5, 308.5, 330.5, 352.5, 374.5), listOf(0.0, 0.0, 0.0, 8.0, 16.0)) { sansPrise(it)[0] },
            Cas("aucune prise planifiée", listOf(189.5, 240.5, 262.5, 284.5, 306.5), listOf(0.0, 0.0, 0.0, 8.0, 16.0)) { sansPrise(it)[1] },
            // un jour passé, la frise garde sa piste : la hauteur des petites pastilles s'y ajoute
            Cas("frise d'hier, midi", List(5) { 607.5 }, listOf(0.0, 0.0, 0.0, 61.5, 91.5)) {
                avecPetites(it, a1300, prises = ExemplePrises.avecHier, jourFrise = hier)
            },
            Cas("frise d'hier, coucher en avance avec puis", List(5) { 442.5 }, listOf(0.0, 39.0, 39.0, 105.0, 135.0)) {
                avecPetites(it, ExemplePrises.a(20, 50), prises = ExemplePrises.avecHier, choisie = coucherDuMardi, jourFrise = hier)
            },
            Cas("frise d'hier, plus rien à prendre", List(5) { 288.5 }, listOf(0.0, 34.0, 34.0, 100.0, 130.0)) {
                avecPetites(it, ExemplePrises.a(22), prises = ExemplePrises.plusRienAPrendre, jourFrise = hier)
            },
        )
        afficher()
        for (c in cas) for (n in 1..5) {
            passer(c.etat(n))
            val depasse = compose.onNodeWithText("Mes ordonnances").cadre().top - c.avant[n - 1].dp
            assertTrue(depasse <= c.depasse[n - 1].dp, "${c.nom}, $n : dépasse de $depasse, ${c.depasse[n - 1]} connus")
        }
    }

    @Test
    fun `six tuiles et trois petites pastilles, dont une en attente, laissent « Mes ordonnances » en entier au-dessus de la barre du bas`() {
        val o = ExemplePrises.avecDelais()
        // midi noté sans Ramipril : la frise a une ligne de plus que midi à faire
        for (prises in listOf(ExemplePrises.matinNote, priseNotee)) {
            etat = ExemplePrises.etat(prises.copy(declarees = listOf(ExemplePrises.declaree("d", ExemplePrises.a(11, 40)))), a1300, ordonnances = o)!!
            if (prises === ExemplePrises.matinNote) compose.setContent {
                Column {
                    Box(Modifier.weight(1f).testTag("écran")) { AccueilEcran(etat, null, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
                    BarreNavigation(Onglet.AUJOURDHUI, Couleurs.JaunePastille, lignesEnStockBas = 0, onChoisir = {})
                }
            }
            compose.waitForIdle()
            val bouton = compose.onNodeWithText("Mes ordonnances").cadre()
            val barre = compose.onNodeWithTag("écran").cadre().bottom
            // la barre d'état du téléphone prend sa place en haut, absente ici : 40 dp de marge
            assertTrue(bouton.bottom + 40.dp <= barre, "le bouton finit à ${bouton.bottom}, la barre commence à $barre")
        }
    }

    @Test
    fun `texte du système agrandi, les noms et les heures des petites pastilles restent entiers`() {
        afficher()
        for (taille in listOf(1.3f, 1.5f, 2f)) for (n in listOf(1, 3)) {
            passer(avecPetites(n, a1300), taille)
            for (p in etat.petitesPastilles) for (t in listOfNotNull(p.nom, p.attente?.let { "pas avant${if (n == 1) " " else "\n"}${it.heure}" })) {
                val page = noeud(t).miseEnPage()
                assertTrue(!page.didOverflowHeight && page.multiParagraph.minIntrinsicWidth <= page.size.width, "$taille, $n : « $t » coupé")
            }
        }
    }
}
