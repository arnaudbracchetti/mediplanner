package app.mediplanner.ui.composants

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.mediplanner.ui.accueil.TuileEtat
import app.mediplanner.ui.dessins.comprime
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Shantell
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

val FormeEtiquette = RoundedCornerShape(10.dp, 6.dp, 12.dp, 8.dp)

/**
 * Les lignes de la prise en tuiles sur deux colonnes. Tout est coché par défaut :
 * on touche ce qu'on n'a pas pris. Un nombre impair laisse la dernière tuile sur toute la largeur.
 */
@Composable
fun Tuiles(tuiles: List<TuileEtat>, description: String, actives: Boolean, onBasculer: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        tuiles.chunked(2).forEachIndexed { rang, paire ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                paire.forEachIndexed { i, t ->
                    Tuile(t, actives, { onBasculer(t.id) }, Modifier.weight(1f).fillMaxHeight(), graine = rang * 2 + i)
                }
            }
        }
    }
}

@Composable
private fun Tuile(t: TuileEtat, active: Boolean, onBasculer: () -> Unit, modifier: Modifier, graine: Int) {
    val dessin = remember(t.apparence) { comprime(t.apparence) }
    // Prise notée : tuiles à 70 %. Couleurs mélangées vers le fond plutôt qu'un calque d'opacité,
    // qui rognerait l'ombre et l'étiquette "pas pris" qui débordent de la tuile.
    val c = { couleur: Color -> if (active) couleur else lerp(couleur, Couleurs.JaunePastille, 0.3f) }
    val encre = c(Couleurs.Encre)
    val interactions = remember { MutableInteractionSource() }
    val appuyee by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Box(
        modifier
            .heightIn(min = 62.dp)
            .anneauFocus(focus)
            .encre(
                c(if (t.cochee) Couleurs.Blanc else Couleurs.JaunePastille),
                ombre = Ombre.Moyenne,
                graine = graine,
                encre = encre,
                enfoncement = { if (appuyee) 1f else 0f },
            )
            .toggleable(
                value = t.cochee,
                enabled = active,
                role = Role.Checkbox,
                interactionSource = interactions,
                indication = null, // le retour visuel est l'effet "enfoncé" du trait d'encre
                onValueChange = { onBasculer() },
            )
            // l'état coché est annoncé par le rôle Checkbox : la description ne le répète pas
            .semantics { contentDescription = "${t.nom} ${t.dosage}" },
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            Image(rememberVectorPainter(dessin), null, Modifier.size(28.dp).alpha(if (!t.cochee) 0.3f else if (active) 1f else 0.7f))
            Column(Modifier.padding(start = 8.dp)) {
                Texte(
                    t.nom,
                    Typo.small.copy(
                        color = encre,
                        fontWeight = FontWeight(750),
                        letterSpacing = Typo.item.letterSpacing,
                        textDecoration = if (t.cochee) null else TextDecoration.LineThrough,
                    ),
                    maxLignes = 1,
                )
                Texte(
                    buildAnnotatedString {
                        append("${t.dosage} · ")
                        withStyle(SpanStyle(fontFamily = Shantell, fontWeight = FontWeight(700))) { append(t.quantite) }
                    },
                    Typo.label.copy(color = encre, lineHeight = Typo.label.fontSize * 1.2f),
                )
            }
        }
        if (!t.cochee) {
            Texte(
                "pas pris",
                Typo.handXs.copy(color = encre, fontWeight = FontWeight(700)),
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-10).dp)
                    .rotate(6f)
                    .background(c(Couleurs.Corail), FormeEtiquette)
                    .border(2.dp, encre, FormeEtiquette)
                    .padding(horizontal = 6.dp),
            )
        }
    }
}
