package app.mediplanner.ui.dessins

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import app.mediplanner.core.Aspect
import app.mediplanner.core.Forme
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Teinte
import app.mediplanner.ui.theme.Couleurs

/** La couleur dessinée de chaque teinte de la palette ; « transparent » est un verre très pâle, pour rester visible. */
fun couleur(teinte: Teinte): Color = when (teinte) {
    Teinte.BLANC -> Color(0xFFFFFFFF)
    Teinte.JAUNE -> Color(0xFFFFD84A)
    Teinte.ROSE -> Color(0xFFFFA6C9)
    Teinte.ROUGE -> Color(0xFFE8483B)
    Teinte.ORANGE -> Color(0xFFFF8A3D)
    Teinte.BLEU -> Color(0xFF6FA8F5)
    Teinte.VERT -> Color(0xFF7FD08A)
    Teinte.BRUN -> Color(0xFFA0673F)
    Teinte.GRIS -> Color(0xFFB9B6AE)
    Teinte.VIOLET -> Color(0xFFA98BE8)
    Teinte.BEIGE -> Color(0xFFEBD9B4)
    Teinte.TRANSPARENT -> Color(0xFFE8F3F6)
}

/**
 * Le dessin d'un produit, repris des symboles p-* de docs/design/system/sprite.js (grille 32) pour les formes, dans le même
 * trait pour les pictogrammes. Sans [aspect], la [silhouette] en pointillé, sans couleur : l'aspect n'est pas encore connu.
 */
@Composable
fun DessinAspect(silhouette: Silhouette, aspect: Aspect?, modifier: Modifier = Modifier) {
    val traces = remember(silhouette) { traces(silhouette) }
    val a = aspect?.couleur?.let(::couleur)
    val b = (aspect?.couleurSecondaire ?: aspect?.couleur)?.let(::couleur)
    Canvas(modifier) {
        scale(size.width / 32f, size.height / 32f, pivot = Offset.Zero) {
            rotate(traces.rotation, Offset(16f, 16f)) {
                traces.pleins.forEachIndexed { i, chemin ->
                    if (a == null) {
                        drawPath(chemin, Couleurs.Encre, alpha = 0.75f, style = Stroke(2f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5f, 3f))))
                    } else {
                        drawPath(chemin, if (i == 1 && traces.deuxCouleurs) b!! else a)
                        drawPath(chemin, Couleurs.Encre, style = Stroke(2.4f, join = StrokeJoin.Round))
                    }
                }
                if (a != null) traces.traits.forEach { (chemin, alpha) -> trait(chemin, alpha) }
            }
        }
    }
}

private fun DrawScope.trait(chemin: Path, alpha: Float) =
    drawPath(chemin, Couleurs.Encre, alpha = alpha, style = Stroke(1.8f, cap = StrokeCap.Round))

/** Les chemins d'une silhouette : les [pleins] colorés, les [traits] de détail, et la [rotation] de l'ensemble. */
private class Traces(val pleins: List<Path>, val traits: List<Pair<Path, Float>> = emptyList(), val rotation: Float = 0f, val deuxCouleurs: Boolean = false)

private fun chemin(d: String): Path = PathParser().parsePathString(d).toPath()

private fun traces(silhouette: Silhouette): Traces = when (silhouette) {
    is Silhouette.DeForme -> when (silhouette.forme) {
        Forme.OVALE -> Traces(listOf(chemin("M4 16a12 7.5 0 1 0 24 0a12 7.5 0 1 0 -24 0z")), listOf(chemin("M16 9v14") to 0.5f), rotation = -30f)
        Forme.ROND -> Traces(listOf(chemin("M5.5 16a10.5 10.5 0 1 0 21 0a10.5 10.5 0 1 0 -21 0z")), listOf(chemin("M8.5 16h15") to 0.5f))
        Forme.GELULE -> Traces(
            listOf(chemin("M16 9.5H10a6.5 6.5 0 0 0 0 13h6z"), chemin("M16 9.5h6a6.5 6.5 0 0 1 0 13h-6z")),
            rotation = -35f,
            deuxCouleurs = true,
        )
        Forme.SACHET -> Traces(listOf(chemin("M8 5h16l-1 3 1 3v16H8V11l1-3z")), listOf(chemin("M8 11h16M12 17h8") to 1f))
    }
    is Silhouette.DePictogramme -> when (silhouette.pictogramme) {
        Pictogramme.FLACON -> Traces(
            listOf(chemin("M9 13a3 3 0 0 1 3 -3h8a3 3 0 0 1 3 3v14a2 2 0 0 1 -2 2H11a2 2 0 0 1 -2 -2z"), chemin("M13 4h6v6h-6z")),
            listOf(chemin("M9 17h14") to 0.5f),
        )
        Pictogramme.GOUTTE -> Traces(listOf(chemin("M16 4C16 4 7 14 7 20a9 9 0 0 0 18 0C25 14 16 4 16 4z")), listOf(chemin("M11.5 20a4.5 4.5 0 0 0 3 4.2") to 0.5f))
        Pictogramme.SPRAY -> Traces(
            listOf(chemin("M10 13a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v15a1 1 0 0 1 -1 1H11a1 1 0 0 1 -1 -1z"), chemin("M13 5h5v6h-5z")),
            listOf(chemin("M21 5.5h1.5M23 8h1.5M21 3h1.5") to 0.7f),
        )
        Pictogramme.TUBE -> Traces(
            listOf(chemin("M4 11h16l5 3v4l-5 3H4l1-5z"), chemin("M25 13.5h3v5h-3z")),
            listOf(chemin("M8 11v10") to 0.5f),
            rotation = -20f,
        )
    }
}
