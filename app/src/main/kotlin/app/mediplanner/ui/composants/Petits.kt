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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.accueil.Etiquette
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/** Étiquette d'état manuscrite : corail pour le retard, menthe pour "pris". */
@Composable
fun EtiquetteEtat(etiquette: Etiquette, modifier: Modifier = Modifier) {
    val (texte, fond) = when (etiquette) {
        Etiquette.Aucune -> return
        is Etiquette.Retard -> etiquette.texte to Couleurs.Corail
        is Etiquette.Pris -> etiquette.texte to Couleurs.Menthe
    }
    Texte(
        texte,
        Typo.handTag,
        maxLignes = 1,
        modifier = modifier
            .background(fond, FormeEtiquette)
            .border(2.dp, Couleurs.Encre, FormeEtiquette)
            .padding(horizontal = 9.dp, vertical = 1.dp),
    )
}

/**
 * Autocollant rose d'une ordonnance qui expire (DESIGN.md, sticker-ordonnance) : icône ordonnance,
 * [titre] en gras, [texte] dessous. Sans fusion d'accessibilité : dans une carte cliquable, la carte lit tout.
 */
@Composable
fun AutocollantOrdonnance(titre: String, texte: String, modifier: Modifier = Modifier, graine: Int = 0) {
    Row(
        modifier
            .encre(Couleurs.Rose, Coins.Carte, Ombre.Moyenne, graine = graine)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_doc), null, Modifier.size(24.dp))
        Column {
            Texte(titre, Typo.small.copy(fontWeight = FontWeight(750)))
            Texte(texte, Typo.small)
        }
    }
}

/** Sélecteur de contenant : pilule blanche avec chevron. Ouvrira la liste des contenants. */
@Composable
fun SelecteurContenant(nom: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Row(
        modifier
            .heightIn(min = 44.dp)
            .anneauFocus(focus, Coins.Pilule)
            .encre(Couleurs.Blanc, Coins.Pilule, Ombre.Petite, graine = 5, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.Button, onClickLabel = "Choisir le contenant", onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(nom, Typo.small.copy(fontWeight = FontWeight(650)))
        Image(painterResource(R.drawable.ic_chev), null, Modifier.size(16.dp))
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
