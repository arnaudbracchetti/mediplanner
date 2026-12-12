package app.mediplanner.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Coins irréguliers de DESIGN.md (rounded.*). Chaque coin a un rayon horizontal et un rayon vertical,
 * comme la notation CSS "h1 h2 h3 h4 / v1 v2 v3 v4" (haut gauche, haut droite, bas droite, bas gauche).
 */
class Coins private constructor(private val rayons: (Size, Density) -> List<CornerRadius>) {

    fun roundRect(size: Size, density: Density): RoundRect {
        val (hg, hd, bd, bg) = rayons(size, density)
        return RoundRect(0f, 0f, size.width, size.height, hg, hd, bd, bg)
    }

    companion object {
        private fun dp(h: List<Int>, v: List<Int>) = Coins { _, d ->
            h.indices.map { with(d) { CornerRadius(h[it].dp.toPx(), v[it].dp.toPx()) } }
        }

        val Carte = dp(listOf(22, 16, 24, 18), listOf(18, 24, 16, 22))
        val Grande = dp(listOf(28, 34, 26, 32), listOf(32, 26, 34, 28))
        val Etiquette = dp(listOf(10, 6, 12, 8), listOf(10, 6, 12, 8))
        val Pilule = Coins { s, _ -> List(4) { CornerRadius(min(s.width, s.height) / 2) } }

        /** Disque irrégulier de la pastille : 50 % 47 % 52 % 49 % / 49 % 52 % 47 % 50 %. */
        val Disque = Coins { s, _ ->
            val h = listOf(.50f, .47f, .52f, .49f)
            val v = listOf(.49f, .52f, .47f, .50f)
            h.indices.map { CornerRadius(s.width * h[it], s.height * v[it]) }
        }

        fun dp(hg: Int, hd: Int, bd: Int, bg: Int) = dp(listOf(hg, hd, bd, bg), listOf(hg, hd, bd, bg))
    }
}

/**
 * Contour tracé à main levée : le bord ondule de 1 à 1,5 dp autour des coins irréguliers.
 * La graine fixe le dessin, pour qu'il ne bouge pas d'un affichage à l'autre.
 */
class ContourTremble(
    private val coins: Coins,
    private val graine: Int = 0,
    private val amplitude: Dp = 1.2.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val base = Path().apply { addRoundRect(coins.roundRect(size, density)) }
        return Outline.Generic(trembler(base, graine, with(density) { amplitude.toPx() }, with(density) { 5.dp.toPx() }))
    }
}

/** Déplace chaque point du tracé le long de sa normale, avec un bruit périodique (le tracé se referme sans raccord). */
internal fun trembler(base: Path, graine: Int, amplitude: Float, pas: Float): Path {
    val mesure = PathMeasure().apply { setPath(base, false) }
    val longueur = mesure.length
    if (longueur <= 0f) return base
    val n = max(16, (longueur / pas).toInt())
    val phase1 = (graine * 1.7f) % (2 * PI).toFloat()
    val phase2 = (graine * 2.9f + 1.3f) % (2 * PI).toFloat()
    val points = List(n) { i ->
        val t = i.toFloat() / n
        val p = mesure.getPosition(t * longueur)
        val tangente = mesure.getTangent(t * longueur)
        val bruit = 0.6f * sin(2 * PI * 3 * t + phase1).toFloat() + 0.4f * sin(2 * PI * 7 * t + phase2).toFloat()
        p + Offset(-tangente.y, tangente.x) * (bruit * amplitude)
    }
    fun milieu(a: Offset, b: Offset) = (a + b) / 2f
    return Path().apply {
        moveTo(milieu(points[0], points[1]).x, milieu(points[0], points[1]).y)
        for (i in 1..n) {
            val p = points[i % n]
            val m = milieu(p, points[(i + 1) % n])
            quadraticTo(p.x, p.y, m.x, m.y)
        }
        close()
    }
}

/**
 * Anneau de focus clavier : trait d'encre de 3 dp, décalé de 3 dp autour de l'élément (DESIGN.md, Buttons > États).
 */
fun Modifier.anneauFocus(visible: Boolean, coins: Coins = Coins.Carte): Modifier = drawBehind {
    if (!visible) return@drawBehind
    val ecart = 3.dp.toPx() + 1.5.dp.toPx()
    val agrandi = Size(size.width + 2 * ecart, size.height + 2 * ecart)
    val contour = Path().apply { addRoundRect(coins.roundRect(agrandi, this@drawBehind)) }
    translate(-ecart, -ecart) { drawPath(contour, Couleurs.Encre, style = Stroke(3.dp.toPx())) }
}

/** Ombre d'encre pleine, sans flou, décalée vers le bas à droite (DESIGN.md, Shadow Vocabulary). */
data class Ombre(val dx: Dp, val dy: Dp) {
    companion object {
        val Aucune = Ombre(0.dp, 0.dp)
        val Petite = Ombre(2.dp, 3.dp)
        val Moyenne = Ombre(3.dp, 4.dp)
        val Grande = Ombre(5.dp, 6.dp)
    }
}

/**
 * Le trait dessiné : ombre d'encre décalée, aplat de couleur, contour d'encre de 2,5 dp qui tremble.
 * [enfoncement] (0 à 1) fait glisser l'élément sur son ombre, comme un tampon qu'on presse.
 */
fun Modifier.encre(
    fond: Color,
    coins: Coins = Coins.Carte,
    ombre: Ombre = Ombre.Moyenne,
    graine: Int = 0,
    contour: Boolean = true,
    encre: Color = Couleurs.Encre,
    enfoncement: () -> Float = { 0f },
): Modifier {
    val forme = ContourTremble(coins, graine)
    return this
        .graphicsLayer {
            val e = enfoncement()
            translationX = e * max(0f, ombre.dx.toPx() - 1.dp.toPx())
            translationY = e * max(0f, ombre.dy.toPx() - 1.dp.toPx())
        }
        .drawBehind {
            val contourForme = forme.createOutline(size, layoutDirection, this)
            val e = enfoncement()
            val dx = ombre.dx.toPx() - e * max(0f, ombre.dx.toPx() - 1.dp.toPx())
            val dy = ombre.dy.toPx() - e * max(0f, ombre.dy.toPx() - 1.dp.toPx())
            if (ombre != Ombre.Aucune) translate(dx, dy) { drawOutline(contourForme, encre) }
            drawOutline(contourForme, fond)
            if (contour) drawOutline(contourForme, encre, style = Stroke(2.5.dp.toPx()))
        }
}
