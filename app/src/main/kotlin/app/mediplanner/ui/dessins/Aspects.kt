package app.mediplanner.ui.dessins

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import app.mediplanner.core.Aspect
import app.mediplanner.core.DessinDose
import app.mediplanner.core.Forme
import app.mediplanner.core.Morceau
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Teinte
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Shantell
import app.mediplanner.ui.theme.Typo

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
    Canvas(modifier) { forme(traces, silhouette, aspect, Offset.Zero, size.width) }
}

/**
 * Ce qu'il faut sortir de la boîte, sur [largeur] : une à trois formes, la dernière coupée quand la [dose] a une fraction, en
 * quinconce pour rester sur une colonne étroite ; ou une seule et « ×N » dessous. Même dessin que [DessinAspect].
 */
@Composable
fun DessinDeLaDose(silhouette: Silhouette, aspect: Aspect?, dose: DessinDose, largeur: Dp, modifier: Modifier = Modifier) {
    val entiere = remember(silhouette) { traces(silhouette) }
    val coupee = remember(silhouette, dose.morceau) { dose.morceau?.let { couper(entiere, silhouette, it) } }
    val formes = List(dose.entiers) { entiere } + listOfNotNull(coupee)
    val pose = POSES.getValue(formes.size)
    Column(modifier.width(largeur), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(largeur, largeur * pose.hauteur)) {
            formes.zip(pose.places).forEach { (f, place) -> forme(f, silhouette, aspect, place * size.width, size.width * pose.taille) }
        }
        // déborde sans se couper : « ×3½ » est plus large que le dessin
        dose.fois?.let {
            Texte("×${it.affichage()}", Typo.label.copy(fontFamily = Shantell, fontWeight = FontWeight(700)), Modifier.wrapContentWidth(unbounded = true), maxLignes = 1)
        }
    }
}

/** Où se posent 1, 2 ou 3 formes : leurs [places], leur [taille] et la [hauteur] de l'ensemble, en part de la largeur. */
private class Pose(val taille: Float, val hauteur: Float, val places: List<Offset>)

private val POSES = mapOf(
    1 to Pose(1f, 1f, listOf(Offset.Zero)),
    2 to Pose(0.79f, 1.41f, listOf(Offset.Zero, Offset(0.21f, 0.62f))),
    3 to Pose(0.66f, 1.5f, listOf(Offset.Zero, Offset(0.34f, 0.42f), Offset(0f, 0.84f))),
)

/** Une forme de la grille 32, dessinée à [place] sur [cote] pixels. */
private fun DrawScope.forme(traces: Traces, silhouette: Silhouette, aspect: Aspect?, place: Offset, cote: Float) {
    val a = aspect?.couleur?.let(::couleur)
    val b = (aspect?.couleurSecondaire ?: aspect?.couleur)?.let(::couleur)
    withTransform({
        translate(place.x, place.y)
        scale(cote / 32f, cote / 32f, pivot = Offset.Zero)
        rotate(traces.rotation, Offset(16f, 16f))
        translate(traces.recentrage.x, traces.recentrage.y)
    }) {
        // un morceau est petit : des tirets nets et serrés, pour qu'on en lise les coins
        val pointille = if (traces.decoupe == null) {
            Stroke(2f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5f, 3f)))
        } else {
            Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 1.6f)))
        }
        traces.pleins.forEachIndexed { i, chemin ->
            if (a == null) {
                drawPath(chemin, Couleurs.Encre, alpha = 0.75f, style = pointille)
            } else {
                drawPath(chemin, if (i == 1 && silhouette.deuxCouleurs) b!! else a)
                drawPath(chemin, Couleurs.Encre, style = Stroke(2.4f, join = StrokeJoin.Round))
            }
        }
        if (a != null) {
            val traits = { traces.traits.forEach { (chemin, alpha) -> trait(chemin, alpha) } }
            if (traces.decoupe == null) traits() else clipPath(traces.decoupe) { traits() }
        }
    }
}

private fun DrawScope.trait(chemin: Path, alpha: Float) =
    drawPath(chemin, Couleurs.Encre, alpha = alpha, style = Stroke(1.8f, cap = StrokeCap.Round))

/**
 * Les chemins d'une silhouette : les [pleins] colorés, les [traits] de détail, la [rotation] de l'ensemble. Pour
 * un morceau, la [decoupe] où tiennent les traits, et le [recentrage], puisqu'il n'occupe qu'un côté de la grille.
 */
private class Traces(
    val pleins: List<Path>,
    val traits: List<Pair<Path, Float>> = emptyList(),
    val rotation: Float = 0f,
    val decoupe: Path? = null,
    val recentrage: Offset = Offset.Zero,
)

/**
 * Le [morceau] d'une forme, fermé par la coupe et recentré. Un comprimé se coupe sur sa barre de sécabilité, une gélule entre
 * tête et corps, un sachet dans la hauteur.
 */
private fun couper(entiere: Traces, silhouette: Silhouette, morceau: Morceau): Traces {
    val quart = Rect(0f, 0f, 16f, 16f)
    val garde = Path().apply {
        when (morceau) {
            Morceau.QUART -> addRect(quart)
            Morceau.DEMI -> addRect(if (silhouette == Silhouette.DeForme(Forme.ROND)) Rect(0f, 0f, 32f, 16f) else Rect(0f, 0f, 16f, 32f))
            Morceau.TROIS_QUARTS -> op(Path().apply { addRect(Rect(0f, 0f, 32f, 32f)) }, Path().apply { addRect(quart) }, PathOperation.Difference)
        }
    }
    // la tête et le corps d'une gélule gardent leur rang, donc leur couleur : un quart ou une moitié n'a que la tête
    val pleins = entiere.pleins.map { Path.combine(PathOperation.Intersect, it, garde) }.filterNot { it.isEmpty }
    val bords = pleins.map { it.getBounds() }.reduce { x, y -> Rect(minOf(x.left, y.left), minOf(x.top, y.top), maxOf(x.right, y.right), maxOf(x.bottom, y.bottom)) }
    return Traces(pleins, entiere.traits, entiere.rotation, decoupe = garde, recentrage = Offset(16f, 16f) - bords.center)
}

private fun chemin(d: String): Path = PathParser().parsePathString(d).toPath()

private fun traces(silhouette: Silhouette): Traces = when (silhouette) {
    is Silhouette.DeForme -> when (silhouette.forme) {
        Forme.OVALE -> Traces(listOf(chemin("M4 16a12 7.5 0 1 0 24 0a12 7.5 0 1 0 -24 0z")), listOf(chemin("M16 9v14") to 0.5f), rotation = -30f)
        Forme.ROND -> Traces(listOf(chemin("M5.5 16a10.5 10.5 0 1 0 21 0a10.5 10.5 0 1 0 -21 0z")), listOf(chemin("M8.5 16h15") to 0.5f))
        Forme.GELULE -> Traces(
            listOf(chemin("M16 9.5H10a6.5 6.5 0 0 0 0 13h6z"), chemin("M16 9.5h6a6.5 6.5 0 0 1 0 13h-6z")),
            rotation = -35f,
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
