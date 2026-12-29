package app.mediplanner.ui.composants

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.absoluteValue
import kotlin.math.sign

@Composable
fun rememberPagesOnglets(): PagerState = rememberPagerState { Onglet.entries.size }

/** L'onglet le plus visible : il change à mi-chemin d'un glissement. */
val PagerState.onglet: Onglet get() = Onglet.entries[currentPage]

/** L'onglet où l'on est arrêté : il ne change qu'une fois le glissement fini. */
val PagerState.ongletPose: Onglet get() = Onglet.entries[settledPage]

/** Va droit à [onglet], sans faire défiler ceux du milieu. Marche aussi quand les onglets ne sont pas affichés. */
fun PagerState.ouvrir(onglet: Onglet) = requestScrollToPage(onglet.ordinal)

/** Le fond de la barre du bas : pendant un glissement, il passe peu à peu d'une couleur d'onglet à l'autre. */
fun PagerState.fondEntre(fond: (Onglet) -> Color): Color {
    val ecart = currentPageOffsetFraction
    val voisin = Onglet.entries.getOrNull(currentPage + ecart.sign.toInt()) ?: onglet
    return lerp(fond(onglet), fond(voisin), ecart.absoluteValue)
}

/** Les onglets côte à côte, dans l'ordre de la barre du bas : glisser à gauche ou à droite passe au voisin si [glissable]. */
@Composable
fun PagesOnglets(
    pages: PagerState,
    glissable: Boolean,
    fond: (Onglet) -> Color,
    modifier: Modifier = Modifier,
    contenu: @Composable (Onglet) -> Unit,
) {
    HorizontalPager(pages, modifier, userScrollEnabled = glissable, key = { Onglet.entries[it] }) { page ->
        val onglet = Onglet.entries[page]
        Box(Modifier.fillMaxSize().background(fond(onglet))) { contenu(onglet) }
    }
}
