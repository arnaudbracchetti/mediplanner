package app.mediplanner.ui.composants

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.mediplanner.R
import app.mediplanner.ui.accueil.Etiquette
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/**
 * Étiquette d'état manuscrite : corail pour le retard, menthe pour "pris". « dans 3 h 30 » s'écrit sans cadre : rien à rattraper.
 * [serree] : à côté du moment, sur l'accueil, où la place manque ; « pris à 22h45 », le plus long, y passe au plus petit texte.
 */
@Composable
fun EtiquetteEtat(etiquette: Etiquette, modifier: Modifier = Modifier, serree: Boolean = false) {
    val reduite = Typo.handTag.copy(fontSize = Typo.label.fontSize)
    val a = when (etiquette) {
        Etiquette.Aucune -> return
        is Etiquette.Retard -> AllureEtiquette(etiquette.texte, Couleurs.Corail, reduite)
        is Etiquette.Neutre -> AllureEtiquette(etiquette.texte, Couleurs.Papier, reduite)
        is Etiquette.Avance -> AllureEtiquette(etiquette.texte, null, Typo.handXs.copy(fontSize = Typo.label.fontSize))
        is Etiquette.Pris ->
            AllureEtiquette(etiquette.texte, Couleurs.Menthe, Typo.handXs.copy(fontWeight = FontWeight(600), letterSpacing = (-0.03).em), margeSerree = 4.dp)
    }
    Texte(
        a.texte,
        if (serree) a.styleSerre else Typo.handTag,
        maxLignes = 1,
        modifier = if (a.fond == null) modifier else modifier
            .background(a.fond, FormeEtiquette)
            .border(2.dp, Couleurs.Encre, FormeEtiquette)
            .padding(horizontal = if (serree) a.margeSerree else 9.dp, vertical = 1.dp),
    )
}

/** Ce qui change d'une étiquette à l'autre ; sans [fond], pas de cadre. */
private class AllureEtiquette(val texte: String, val fond: Color?, val styleSerre: TextStyle, val margeSerree: Dp = 6.dp)

/**
 * Autocollant rose d'une ordonnance qui expire (DESIGN.md, sticker-ordonnance) : icône ordonnance,
 * [titre] en gras, [texte] dessous. Sans fusion d'accessibilité : dans une carte cliquable, la carte lit tout.
 */
@Composable
fun AutocollantOrdonnance(titre: String, texte: String, modifier: Modifier = Modifier, graine: Int = 0, fleche: Boolean = false) {
    Row(
        modifier
            .encre(Couleurs.Rose, Coins.Carte, Ombre.Moyenne, graine = graine)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_doc), null, Modifier.size(24.dp))
        Column(Modifier.weight(1f, fill = fleche)) {
            Texte(titre, Typo.small.copy(fontWeight = FontWeight(750)))
            Texte(texte, Typo.small)
        }
        // [fleche] : l'autocollant se touche et mène quelque part
        if (fleche) Image(painterResource(R.drawable.ic_chev), null, Modifier.size(20.dp).rotate(-90f))
    }
}

/** Message de confirmation : fond encre, texte papier, son [action] ("Annuler" par défaut) en citron. */
@Composable
fun Confirmation(message: String?, onAnnuler: () -> Unit, modifier: Modifier = Modifier, action: String = "Annuler") {
    // garde le texte pendant l'animation de sortie, quand message est déjà null
    val dernier = remember { mutableStateOf("") }
    if (message != null) dernier.value = message
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut() + slideOutVertically { it / 3 },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .encre(Couleurs.Encre, ombre = Ombre.Aucune, contour = false)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Texte(dernier.value, Typo.small.copy(color = Couleurs.Papier), Modifier.weight(1f))
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onAnnuler)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Texte(action, Typo.small.copy(color = Couleurs.Citron, fontWeight = FontWeight(800)))
            }
        }
    }
}
