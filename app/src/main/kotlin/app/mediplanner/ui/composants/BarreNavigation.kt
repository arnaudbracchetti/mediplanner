package app.mediplanner.ui.composants

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

enum class Onglet(val libelle: String, val icone: Int) {
    AUJOURDHUI("Aujourd'hui", R.drawable.ic_today),
    STOCK("Stock", R.drawable.ic_stock),
    PHARMACIE("Pharmacie", R.drawable.ic_pharma),
    HISTORIQUE("Historique", R.drawable.ic_histo),
}

/**
 * Barre du bas : 4 onglets sur le fond de l'écran, filet d'encre au-dessus.
 * L'onglet actif a une tache citron. Quand des lignes passent sous le seuil de couverture,
 * l'onglet Stock passe en alerte : icône "boîte !", tache orange, "Stock bas", compteur corail.
 */
@Composable
fun BarreNavigation(
    actif: Onglet,
    fond: Color,
    lignesEnStockBas: Int,
    onChoisir: (Onglet) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(fond)
            .drawBehind {
                val trait = 2.5.dp.toPx()
                drawLine(Couleurs.Encre, Offset(0f, trait / 2), Offset(size.width, trait / 2), trait)
            }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(72.dp)
            .padding(start = 8.dp, end = 8.dp, top = 6.dp),
    ) {
        Onglet.entries.forEach { onglet ->
            val alerte = onglet == Onglet.STOCK && lignesEnStockBas > 0
            Element(
                onglet = onglet,
                actif = onglet == actif,
                alerte = if (alerte) lignesEnStockBas else 0,
                onClick = { onChoisir(onglet) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Element(onglet: Onglet, actif: Boolean, alerte: Int, onClick: () -> Unit, modifier: Modifier) {
    val libelle = if (alerte > 0) "Stock bas" else onglet.libelle
    val description = if (alerte > 0) {
        "Stock : $alerte médicament${if (alerte > 1) "s" else ""} bientôt épuisé${if (alerte > 1) "s" else ""}"
    } else {
        onglet.libelle
    }
    // l'icône d'alerte remue deux fois à l'ouverture, puis reste immobile
    val remue = remember { Animatable(0f) }
    LaunchedEffect(alerte > 0) {
        if (alerte > 0) repeat(2) {
            remue.snapTo(0f)
            remue.animateTo(1f, keyframes { durationMillis = 1600; delayMillis = if (it == 0) 800 else 0 })
        }
    }
    Column(
        modifier
            .heightIn(min = 48.dp)
            .selectable(selected = actif, role = Role.Tab, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Tab
                selected = actif
                onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(38.dp).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            when {
                alerte > 0 -> Box(
                    Modifier
                        .offset(y = 5.dp - 6.dp)
                        .size(50.dp, 34.dp)
                        .rotate(5f)
                        .encre(Couleurs.Orange, Coins.dp(18, 14, 20, 12), Ombre.Aucune, graine = 21),
                )
                actif -> Box(
                    Modifier
                        .size(58.dp, 30.dp)
                        .rotate(-4f)
                        .encre(Couleurs.Citron, Coins.dp(16, 22, 14, 20), Ombre.Aucune, graine = 17, contour = false),
                )
            }
            Image(
                painterResource(if (alerte > 0) R.drawable.ic_stock_alert else onglet.icone),
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(26.dp)
                    .graphicsLayer {
                        val t = remue.value
                        val (angle, echelle) = when {
                            t < .12f -> -14f * t / .12f to 1f + .1f * t / .12f
                            t < .24f -> -14f + 25f * (t - .12f) / .12f to 1.1f
                            t < .36f -> 11f - 18f * (t - .24f) / .12f to 1.1f - .1f * (t - .24f) / .12f
                            t < .48f -> -7f + 7f * (t - .36f) / .12f to 1f
                            else -> 0f to 1f
                        }
                        rotationZ = angle
                        scaleX = echelle
                        scaleY = echelle
                    },
            )
            if (alerte > 0) {
                Texte(
                    "$alerte",
                    Typo.caption.copy(fontWeight = FontWeight(800), textAlign = TextAlign.Center),
                    Modifier
                        .offset(x = 24.dp, y = (-6).dp)
                        .widthIn(min = 20.dp)
                        .height(20.dp)
                        .background(Couleurs.Corail, RoundedCornerShape(10.dp))
                        .border(2.dp, Couleurs.Encre, RoundedCornerShape(10.dp))
                        .padding(horizontal = 5.dp),
                )
            }
        }
        Texte(libelle, Typo.caption.copy(fontWeight = FontWeight(if (alerte > 0) 800 else 650)), maxLignes = 1)
    }
}
