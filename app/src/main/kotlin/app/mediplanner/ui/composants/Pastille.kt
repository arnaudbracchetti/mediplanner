package app.mediplanner.ui.composants

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.accueil.EtatPastille
import app.mediplanner.ui.accueil.Humeur
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Durée de l'appui long qui note la prise (DESIGN.md, La pastille). */
const val DUREE_APPUI_MS = 1100

/**
 * La pastille : disque blanc avec la mascotte, orange quand il est trop tôt pour un « si besoin ». Un appui long de 1,1 s remplit l'anneau, puis [onNoter].
 * [jauge] : la couleur de l'anneau pendant l'appui, et [epaisseurJauge] son trait, dans une grille de 236.
 * Au clavier, Entrée ou Espace maintenus. Les lecteurs d'écran passent par l'action "appui long".
 */
@Composable
fun Pastille(
    etat: EtatPastille,
    humeur: Humeur,
    libelle: String,
    description: String,
    onNoter: () -> Unit,
    modifier: Modifier = Modifier,
    taille: Dp = 150.dp,
    jauge: Color = Couleurs.Encre,
    epaisseurJauge: Float = 11f,
) {
    val notee = etat.notee
    val progres = remember { Animatable(if (notee) 1f else 0f) }
    val saut = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val noter by rememberUpdatedState(onNoter)
    // tâche de l'appui en cours (un seul à la fois)
    val appuiEnCours = remember { arrayOfNulls<Job>(1) }
    val interactions = remember { MutableInteractionSource() }
    val focus by interactions.collectIsFocusedAsState()

    LaunchedEffect(notee) {
        progres.snapTo(if (notee) 1f else 0f)
        if (notee) saut.animateTo(1f, keyframes { durationMillis = 600 }).also { saut.snapTo(0f) }
    }

    fun commencer() {
        if (!etat.active || appuiEnCours[0]?.isActive == true) return
        appuiEnCours[0] = scope.launch {
            // L'anneau suit l'échelle d'animation du système (instantané si les animations sont coupées),
            // la durée de l'appui, elle, reste de 1,1 s : c'est elle qui évite les validations par erreur.
            launch { progres.animateTo(1f, tween(DUREE_APPUI_MS, easing = LinearEasing)) }
            delay(DUREE_APPUI_MS.toLong())
            noter()
        }
    }

    fun relacher() {
        val appui = appuiEnCours[0]
        if (appui != null && appui.isActive) {
            appui.cancel()
            scope.launch { progres.snapTo(0f) }
        }
    }

    val couleurAnneau = when {
        etat.enPartie -> Couleurs.Orange
        notee -> Couleurs.Menthe
        else -> jauge
    }
    val mascotte = when (humeur) {
        Humeur.ATTENTE -> R.drawable.mascotte_gelule_attente
        Humeur.INQUIETE -> R.drawable.mascotte_gelule_inquiete
        Humeur.CONTENTE -> R.drawable.mascotte_gelule_contente
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(taille)
                .anneauFocus(focus, Coins.Pilule)
                // un nœud à elle : la feuille du bas, qui se touche aussi, l'absorberait
                .semantics(mergeDescendants = etat.active) {
                    contentDescription = description
                    role = Role.Button
                    if (etat.active) onLongClick("Noter la prise") { noter(); true }
                }
                .onKeyEvent { e ->
                    if (e.key != Key.Enter && e.key != Key.Spacebar && e.key != Key.NumPadEnter) return@onKeyEvent false
                    when (e.type) {
                        KeyEventType.KeyDown -> commencer()
                        KeyEventType.KeyUp -> relacher()
                    }
                    true
                }
                .focusable(interactionSource = interactions)
                .pointerInput(etat.active) {
                    // notée, elle laisse le toucher à la prise qui l'entoure (« Modifier »)
                    if (!etat.active) return@pointerInput
                    detectTapGestures(onPress = {
                        commencer()
                        tryAwaitRelease()
                        relacher()
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(taille * 0.07f)
                    .encre(if (etat == EtatPastille.TROP_TOT) Couleurs.Orange else Couleurs.Blanc, Coins.Disque, Ombre.Grande, graine = 3),
            )
            Canvas(Modifier.fillMaxSize()) {
                // anneau : cercle de rayon 112, dans une grille de 236 (maquette)
                val echelle = size.minDimension / 236f
                val epaisseur = epaisseurJauge * echelle
                val rayon = 112f * echelle
                if (progres.value > 0f) {
                    drawArc(
                        color = couleurAnneau,
                        startAngle = -90f,
                        sweepAngle = 360f * progres.value,
                        useCenter = false,
                        topLeft = Offset(center.x - rayon, center.y - rayon),
                        size = Size(rayon * 2, rayon * 2),
                        style = Stroke(epaisseur, cap = StrokeCap.Round),
                    )
                }
            }
            Image(
                painterResource(mascotte),
                contentDescription = null,
                modifier = Modifier
                    .size(taille * 0.66f)
                    .graphicsLayer {
                        // saut de la mascotte contente : monte en penchant, puis revient
                        val t = saut.value
                        val monte = if (t < 0.35f) t / 0.35f else 1f - (t - 0.35f) / 0.65f
                        translationY = -14.dp.toPx() * monte
                        rotationZ = when {
                            t < 0.35f -> -6f * t / 0.35f
                            t < 0.7f -> -6f + 9f * (t - 0.35f) / 0.35f
                            else -> 3f * (1f - (t - 0.7f) / 0.3f)
                        }
                    },
            )
        }
        Texte(libelle, Typo.label.copy(fontWeight = FontWeight(750), textAlign = TextAlign.Center))
    }
}
