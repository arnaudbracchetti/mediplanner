package app.mediplanner.ui.composants

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.unit.offset
import app.mediplanner.R
import app.mediplanner.ui.accueil.EtatPastille
import app.mediplanner.ui.accueil.Humeur
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/**
 * La pastille : disque blanc avec la mascotte, orange quand il est trop tôt pour un « si besoin ». Un appui long de 1,1 s remplit l'anneau, puis [onNoter].
 * [jauge] : la couleur de l'anneau pendant l'appui, et [epaisseurJauge] son trait, dans une grille de 236.
 * [debordLibelle] : ce que [libelle] peut dépasser de chaque côté du disque sans élargir la pastille.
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
    debordLibelle: Dp = 0.dp,
) {
    val notee = etat.notee
    val appui = rememberAppuiLong(if (notee) 1f else 0f)
    val progres = appui.progres
    val saut = remember { Animatable(0f) }
    val noter by rememberUpdatedState(onNoter)
    val interactions = remember { MutableInteractionSource() }
    val focus by interactions.collectIsFocusedAsState()

    LaunchedEffect(notee) {
        progres.snapTo(if (notee) 1f else 0f)
        if (notee) saut.animateTo(1f, keyframes { durationMillis = 600 }).also { saut.snapTo(0f) }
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
                // notée, elle laisse le toucher à la prise qui l'entoure (« Modifier »)
                .maintenir(appui, etat.active, interactions, onNoter),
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
        Texte(libelle, Typo.label.copy(fontWeight = FontWeight(750), textAlign = TextAlign.Center), Modifier.deborder(debordLibelle))
    }
}

/** Laisse au contenu [debord] de plus de chaque côté, sans que ce qui l'entoure le voie. */
private fun Modifier.deborder(debord: Dp) = layout { mesurable, contraintes ->
    val d = debord.roundToPx()
    val contenu = mesurable.measure(contraintes.offset(horizontal = 2 * d))
    val largeur = (contenu.width - 2 * d).coerceAtLeast(0)
    layout(largeur, contenu.height) { contenu.place((largeur - contenu.width) / 2, 0) }
}
