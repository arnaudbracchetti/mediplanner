package app.mediplanner.ui.dessins

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Apparence
import app.mediplanner.core.Forme
import app.mediplanner.ui.theme.Couleurs

/**
 * Comprimés dessinés, repris des symboles p-* de docs/design/system/sprite.js (grille 32).
 * Ils ne passent pas par les Vector Drawables : leur couleur se règle par produit.
 * Les cercles et ellipses y sont écrits en arcs.
 */
fun comprime(apparence: Apparence): ImageVector {
    val a = Color(apparence.couleur)
    val b = Color(apparence.couleurSecondaire)
    return ImageVector.Builder("comprime", 32.dp, 32.dp, 32f, 32f).apply {
        when (apparence.forme) {
            Forme.OVALE -> group(rotate = -30f, pivotX = 16f, pivotY = 16f) {
                plein("M4 16a12 7.5 0 1 0 24 0a12 7.5 0 1 0 -24 0z", a)
                trait("M16 9v14", 1.6f, alpha = 0.5f)
            }
            Forme.ROND -> {
                plein("M5.5 16a10.5 10.5 0 1 0 21 0a10.5 10.5 0 1 0 -21 0z", a)
                trait("M8.5 16h15", 1.6f, alpha = 0.5f)
            }
            Forme.GELULE -> group(rotate = -35f, pivotX = 16f, pivotY = 16f) {
                plein("M16 9.5H10a6.5 6.5 0 0 0 0 13h6z", a)
                plein("M16 9.5h6a6.5 6.5 0 0 1 0 13h-6z", b)
            }
            Forme.DEMI -> {
                plein("M5 19a11 11 0 0 1 22 0z", a)
                // pointillé "2 3" du dessin d'origine, découpé à la main (pas de tirets dans un vecteur)
                trait("M8 24h2M13 24h2M18 24h2M23 24h1", 2f)
            }
            Forme.SACHET -> {
                plein("M8 5h16l-1 3 1 3v16H8V11l1-3z", a)
                trait("M8 11h16M12 17h8", 2f)
            }
        }
    }.build()
}

private fun ImageVector.Builder.plein(d: String, couleur: Color) = addPath(
    addPathNodes(d),
    fill = SolidColor(couleur),
    stroke = SolidColor(Couleurs.Encre),
    strokeLineWidth = 2.4f,
    strokeLineJoin = StrokeJoin.Round,
)

private fun ImageVector.Builder.trait(d: String, epaisseur: Float, alpha: Float = 1f) = addPath(
    addPathNodes(d),
    stroke = SolidColor(Couleurs.Encre),
    strokeAlpha = alpha,
    strokeLineWidth = epaisseur,
    strokeLineCap = StrokeCap.Round,
)
