package app.mediplanner.ui.composants

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.mediplanner.ui.accueil.AxeSiBesoin
import app.mediplanner.ui.accueil.CarreDelai
import app.mediplanner.ui.accueil.LigneDeTempsEtat
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Typo
import kotlin.math.roundToInt

/** En tête de la feuille « Si besoin » : « maintenant » au milieu, et l'heure 8 h avant et 8 h après. */
@Composable
fun AxeDuTemps(axe: AxeSiBesoin, modifier: Modifier = Modifier) = Etiquettes(
    listOf(Etiquette(axe.avant, AxeSiBesoin.PLACE_AVANT), Etiquette("maintenant", 0.5f, forte = true), Etiquette(axe.apres, AxeSiBesoin.PLACE_APRES)),
    modifier,
)

/**
 * La piste d'une prescription « si besoin », centrée sur maintenant : un rond pervenche par prise avec son heure, la zone
 * hachurée du délai et son heure de fin en gras. Une prescription [cochee] y pose la prise à venir, un rond en pointillé sur
 * maintenant, et son délai plus clair : « puis 19h00 » prend alors la place de l'heure de fin.
 */
@Composable
fun LigneDeTemps(etat: LigneDeTempsEtat, cochee: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(48.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val y = 16.dp.toPx()
            fun x(place: Float) = place * size.width
            tracerFil(y)
            // le délai qui court reste net par-dessus celui à venir
            etat.suivante?.let { tracerZoneDelai(x(it.debut), x(it.fin), y, aVenir = true) }
            etat.zone?.let { tracerZoneDelai(x(it.debut), x(it.fin), y) }
            tracerMaintenant(0.5f, y, 16.dp.toPx())
            etat.prises.forEach { tracerPriseSiBesoin(Offset(x(it.place), y)) }
            if (cochee) tracerPriseAVenir(Offset(x(0.5f), y))
        }
        Etiquettes(
            etat.prises.map { Etiquette(it.heure, it.place) } +
                listOfNotNull((etat.suivante ?: etat.zone)?.let { Etiquette(it.heure, it.fin, forte = true) }),
            Modifier.padding(top = 29.dp),
        )
    }
}

/** Un [texte] sous une piste, centré sur sa [place] de 0 à 1 ; [forte], en gras ; [attenuee], pour une prise figée. */
internal class Etiquette(val texte: String, val place: Float, val forte: Boolean = false, val attenuee: Boolean = false)

@Composable
internal fun Etiquettes(etiquettes: List<Etiquette>, modifier: Modifier = Modifier) {
    Layout(
        {
            etiquettes.forEach {
                val style = if (it.forte) Typo.handXs.copy(fontWeight = FontWeight(700)) else Typo.handXs
                Texte(it.texte, style, Modifier.alpha(if (it.attenuee) 0.45f else 1f), maxLignes = 1)
            }
        },
        modifier.fillMaxWidth(),
    ) { mesurables, contraintes ->
        val largeur = contraintes.maxWidth
        val places = mesurables.map { it.measure(Constraints(maxWidth = largeur)) }
        val centres = placerEtiquettes(etiquettes.map { it.place * largeur }, places.map { it.width.toFloat() }, largeur.toFloat(), 4.dp.toPx())
        layout(largeur, places.maxOfOrNull { it.height } ?: 0) {
            places.forEachIndexed { i, p -> p.place((centres[i] - p.width / 2f).roundToInt(), 0) }
        }
    }
}

/**
 * Le centre de chaque étiquette sur une piste de cette [largeur], d'après sa place [voulus] et sa largeur ([largeurs]), dans
 * l'ordre des heures : entière dans la piste, à [ecart] au moins de la voisine. Comme pour [placerReperes], elles s'écartent vers
 * la gauche, puis vers la droite au bord ; s'il n'y a pas la place, elles se serrent à intervalles égaux.
 */
internal fun placerEtiquettes(voulus: List<Float>, largeurs: List<Float>, largeur: Float, ecart: Float): List<Float> {
    if (voulus.isEmpty()) return emptyList()
    val premier = largeurs.first() / 2
    val dernier = largeur - largeurs.last() / 2
    if (voulus.size > 1 && largeurs.sum() + ecart * (voulus.size - 1) > largeur) {
        return voulus.indices.map { premier + (dernier - premier) * it / voulus.lastIndex }
    }
    fun pas(i: Int) = (largeurs[i] + largeurs[i + 1]) / 2 + ecart
    val centres = voulus.toMutableList()
    centres[centres.lastIndex] = minOf(centres.last(), dernier)
    for (i in centres.lastIndex - 1 downTo 0) centres[i] = minOf(centres[i], centres[i + 1] - pas(i))
    centres[0] = maxOf(centres[0], premier)
    for (i in 1..centres.lastIndex) centres[i] = maxOf(centres[i], centres[i - 1] + pas(i - 1))
    return centres
}

/** Le pointillé d'une piste, à la hauteur [y]. */
internal fun DrawScope.tracerFil(y: Float) = drawLine(
    Couleurs.Encre.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
)

/** Les points d'encre qui séparent deux rangées, à la hauteur [y]. */
internal fun DrawScope.tracerPointsDeSeparation(y: Float = 0f) = drawLine(
    Couleurs.Encre.copy(alpha = .4f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round,
    PathEffect.dashPathEffect(floatArrayOf(.1f, 4.dp.toPx())),
)

/** Le trait corail de l'heure actuelle, à sa [place] de 0 à 1, qui dépasse la piste de [demiHauteur] de chaque côté. */
internal fun DrawScope.tracerMaintenant(place: Float, y: Float, demiHauteur: Float) {
    val x = place * size.width
    drawLine(Couleurs.Corail, Offset(x, y - demiHauteur), Offset(x, y + demiHauteur), 2.5.dp.toPx())
}

/** Une prise « si besoin » : un rond pervenche de 18 dp cerclé d'encre. */
internal fun DrawScope.tracerPriseSiBesoin(centre: Offset) {
    val bord = 2.dp.toPx()
    drawCircle(Couleurs.Pervenche, 9.dp.toPx(), centre)
    drawCircle(Couleurs.Encre, 9.dp.toPx() - bord / 2, centre, style = Stroke(bord))
}

/** La prise qu'on noterait maintenant : un rond blanc de 22 dp, en pointillé. */
private fun DrawScope.tracerPriseAVenir(centre: Offset) {
    val bord = 2.dp.toPx()
    drawCircle(Couleurs.Blanc, 11.dp.toPx(), centre)
    drawCircle(
        Couleurs.Encre, 11.dp.toPx() - bord / 2, centre,
        style = Stroke(bord, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * Le temps à laisser passer, de [debut] à [fin] en pixels : 16 dp de haut, hachures orange sur papier, cerclé d'encre.
 * [aVenir] : le délai d'une prise pas encore notée, plus clair et cerclé en pointillé.
 */
internal fun DrawScope.tracerZoneDelai(debut: Float, fin: Float, y: Float, aVenir: Boolean = false) {
    val demi = 8.dp.toPx()
    // une zone presque sortie de la piste garde de quoi se voir
    val zone = Rect(debut, y - demi, maxOf(fin, debut + 4.dp.toPx()), y + demi)
    fun coin(rayon: Int) = CornerRadius(rayon.dp.toPx())
    val contour = Path().apply { addRoundRect(RoundRect(zone, coin(8), coin(6), coin(9), coin(7))) }
    val opacite = if (aVenir) 0.55f else 1f
    hachurer(contour, zone, bande = 5.dp.toPx(), opacite)
    val tirets = if (aVenir) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null
    drawPath(contour, Couleurs.Encre, opacite, Stroke(2.dp.toPx(), pathEffect = tirets))
}

/** Des bandes orange sur papier, larges de [bande], dans le [contour] que [zone] entoure. */
private fun DrawScope.hachurer(contour: Path, zone: Rect, bande: Float, opacite: Float = 1f) = clipPath(contour) {
    drawRect(Couleurs.Papier, zone.topLeft, zone.size, opacite)
    // pour 5 dp de bande, une tous les 9 dp, mesurés en travers, penchées à 55°
    val penche = zone.height * 0.7f
    val pas = bande * 1.8f / 0.82f
    var x = zone.left
    while (x < zone.right + penche) {
        drawLine(Couleurs.Orange, Offset(x - penche, zone.bottom), Offset(x, zone.top), bande, alpha = opacite)
        x += pas
    }
}

/** Le carré d'une rangée de la frise, sur toute la surface : hachuré comme la zone du délai, menthe, ou en pointillé. */
internal fun DrawScope.tracerCarreDelai(carre: CarreDelai) {
    val bord = 1.5.dp.toPx()
    val zone = Rect(Offset(bord / 2, bord / 2), Size(size.width - bord, size.height - bord))
    fun coin(rayon: Int) = CornerRadius(rayon.dp.toPx())
    val contour = Path().apply { addRoundRect(RoundRect(zone, coin(4), coin(3), coin(5), coin(4))) }
    when (carre) {
        CarreDelai.EN_COURS -> hachurer(contour, zone, bande = 3.dp.toPx())
        CarreDelai.PASSE -> drawPath(contour, Couleurs.Menthe)
        CarreDelai.SANS_DELAI -> Unit
    }
    val tirets = if (carre == CarreDelai.SANS_DELAI) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())) else null
    drawPath(contour, Couleurs.Encre, style = Stroke(bord, pathEffect = tirets))
}
