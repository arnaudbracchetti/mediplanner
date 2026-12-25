package app.mediplanner.ui.composants

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/**
 * Laisse le contenu dépasser de sa place d'autant de chaque côté, sans que ce qui l'entoure le voie. Un lien garde ainsi sa zone
 * tactile de 48 dp sans pousser ses voisins ; mis après le geste, c'est le dessin qui dépasse de la zone tactile. Un débord
 * négatif laisse une marge.
 */
internal fun Modifier.deborder(gauche: Dp = 0.dp, haut: Dp = 0.dp, droite: Dp = 0.dp, bas: Dp = 0.dp) = layout { mesurable, contraintes ->
    val (g, h) = gauche.roundToPx() to haut.roundToPx()
    val largeur = g + droite.roundToPx()
    val hauteur = h + bas.roundToPx()
    val contenu = mesurable.measure(contraintes.offset(largeur, hauteur))
    layout((contenu.width - largeur).coerceAtLeast(0), (contenu.height - hauteur).coerceAtLeast(0)) { contenu.place(-g, -h) }
}

internal fun Modifier.deborder(horizontal: Dp = 0.dp, vertical: Dp = 0.dp) = deborder(horizontal, vertical, horizontal, vertical)
