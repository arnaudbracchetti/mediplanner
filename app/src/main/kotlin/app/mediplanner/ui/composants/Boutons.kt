package app.mediplanner.ui.composants

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/** Bouton principal : citron, 56 dp, un seul par écran. Désactivé = encre à 40 %. */
@Composable
fun BoutonPrincipal(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, actif: Boolean = true) =
    Bouton(texte, Couleurs.Citron, Typo.button, 56, Ombre.Moyenne, null, actif, onClick, modifier)

/** Bouton encre : fond encre, texte jaune pastille, sans ombre. Pour valider dans une feuille du bas. */
@Composable
fun BoutonEncre(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, actif: Boolean = true) =
    Bouton(texte, Couleurs.Encre, Typo.button.copy(color = Couleurs.JaunePastille), 56, Ombre.Aucune, null, actif, onClick, modifier)

/** Petit bouton : papier, 48 dp, icône à gauche possible. Désactivé = encre à 40 %. */
@Composable
fun BoutonPetit(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, icone: Int? = null, actif: Boolean = true) =
    Bouton(texte, Couleurs.Papier, Typo.action, 48, Ombre.Moyenne, icone, actif, onClick, modifier)

@Composable
private fun Bouton(
    texte: String,
    fond: Color,
    style: TextStyle,
    hauteur: Int,
    ombre: Ombre,
    icone: Int?,
    actif: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Row(
        modifier
            .heightIn(min = hauteur.dp)
            .alpha(if (actif) 1f else .4f)
            .anneauFocus(focus)
            .encre(fond, Coins.Carte, ombre, graine = texte.length, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, enabled = actif, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (hauteur >= 56) 24.dp else 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Image(painterResource(icone), null, Modifier.size(22.dp))
        Texte(texte, style.copy(textAlign = TextAlign.Center))
    }
}

/**
 * Bouton compact : comme le petit, mais son dessin ne fait que 34 dp de haut. Il prend cette place seulement ; sa zone tactile
 * garde 48 dp et déborde de 7 dp au-dessus et au-dessous, où il ne faut donc rien d'autre à toucher.
 */
@Composable
fun BoutonCompact(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, icone: Int? = null) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Box(
        modifier
            .deborder(vertical = 7.dp)
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = 7.dp),
    ) {
        Row(
            Modifier
                .heightIn(min = 34.dp)
                .anneauFocus(focus)
                .encre(Couleurs.Papier, Coins.Carte, Ombre.Petite, graine = texte.length, enfoncement = { if (appuye) 1f else 0f })
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icone != null) Image(painterResource(icone), null, Modifier.size(18.dp))
            Texte(texte, Typo.small)
        }
    }
}

/**
 * Lien : action de repli en texte souligné de 2 dp (DESIGN.md), 48 dp de haut.
 * Le trait prend la couleur du [style]. [description] remplace le texte pour la lecture d'écran, pour nommer ce sur quoi porte l'action.
 */
@Composable
fun BoutonLien(
    texte: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = texte,
    style: TextStyle = Typo.action,
    alignement: Alignment = Alignment.CenterStart,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = alignement,
    ) {
        Texte(
            texte,
            style,
            Modifier.drawBehind {
                val y = size.height + 1.dp.toPx()
                drawLine(style.color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
            },
        )
    }
}

/** Bouton rond d'un compteur (+ ou −) : posologie, heure d'une prise. 48 dp, avec une icône dessinée. */
@Composable
fun BoutonRond(icone: Int, description: String, actif: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Box(
        modifier
            .size(48.dp)
            .alpha(if (actif) 1f else .4f)
            .encre(Couleurs.Papier, Coins.Disque, Ombre.Petite, graine = icone, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, enabled = actif, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icone), null, Modifier.size(24.dp))
    }
}

/** Icône seule à toucher, sans fond, 48 dp : pour un accès discret dans un en-tête. [description] la nomme. */
@Composable
fun BoutonIcone(icone: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icone), null, Modifier.size(24.dp))
    }
}

/** Barre du haut d'un écran secondaire : retour, puis titre, avec un [sousTitre] en petit dessous. */
@Composable
fun BarreRetour(titre: String, onRetour: () -> Unit, modifier: Modifier = Modifier, sousTitre: String? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoutonRetour(onRetour)
        Column(Modifier.padding(start = 4.dp).weight(1f)) {
            Texte(titre, Typo.headline, maxLignes = 2)
            if (sousTitre != null) Texte(sousTitre, Typo.handSm)
        }
    }
}

/** Barre du haut dont le titre se modifie sur place, avec un [sousTitre] en petit dessous. */
@Composable
fun BarreRetourModifiable(
    titre: String,
    onTitre: (String) -> Unit,
    onRetour: () -> Unit,
    modifier: Modifier = Modifier,
    sousTitre: String? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoutonRetour(onRetour)
        Column(Modifier.padding(start = 4.dp).weight(1f)) {
            BasicTextField(
                value = titre,
                onValueChange = onTitre,
                textStyle = Typo.headline,
                maxLines = 2,
                cursorBrush = SolidColor(Couleurs.Encre),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Libellé de la ligne" },
            )
            if (sousTitre != null) Texte(sousTitre, Typo.handSm)
        }
    }
}

@Composable
private fun BoutonRetour(onRetour: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClickLabel = "Retour", onClick = onRetour)
            .semantics { contentDescription = "Retour" },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_arrow), null, Modifier.size(26.dp).rotate(180f))
    }
}
