package app.mediplanner.ui.composants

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.LigneId
import app.mediplanner.ui.accueil.TuileDose
import app.mediplanner.ui.accueil.TuileEtat
import app.mediplanner.ui.dessins.DessinDeLaDose
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Shantell
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

val FormeEtiquette = RoundedCornerShape(10.dp, 6.dp, 12.dp, 8.dp)

/**
 * Les prescriptions de la prise en tuiles sur deux colonnes, 62 dp de haut et 10 dp d'écart. Tout est coché par défaut :
 * on touche ce qu'on n'a pas pris. [compactes] : 52 dp de haut, pour la feuille « Modifier ». Un nombre impair laisse la dernière tuile sur toute la largeur.
 */
@Composable
fun Tuiles(tuiles: List<TuileEtat>, description: String, actives: Boolean, onBasculer: (LigneId) -> Unit, modifier: Modifier = Modifier, compactes: Boolean = false) {
    Column(
        modifier.semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tuiles.chunked(2).forEachIndexed { rang, paire ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                paire.forEachIndexed { i, t ->
                    Tuile(t, actives, { onBasculer(t.id) }, Modifier.weight(1f).fillMaxHeight(), graine = rang * 2 + i, compacte = compactes)
                }
            }
        }
    }
}

/**
 * Une tuile. Non prise, elle garde son fond, son texte et son dessin, et se barre d'un trait rouge à main levée, du coin
 * bas gauche au coin haut droit.
 */
@Composable
private fun Tuile(t: TuileEtat, active: Boolean, onBasculer: () -> Unit, modifier: Modifier, graine: Int, compacte: Boolean) {
    // Prise notée : tuiles à 70 %. Couleurs mélangées vers le fond plutôt qu'un calque d'opacité,
    // qui rognerait l'ombre et le trait qui débordent de la tuile.
    val c = { couleur: Color -> if (active) couleur else lerp(couleur, Couleurs.JaunePastille, 0.3f) }
    val encre = c(Couleurs.Encre)
    val interactions = remember { MutableInteractionSource() }
    val appuyee by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Box(
        modifier
            .heightIn(min = if (compacte) 52.dp else 62.dp)
            .anneauFocus(focus)
            .encre(
                c(Couleurs.Blanc),
                ombre = Ombre.Moyenne,
                graine = graine,
                encre = encre,
                enfoncement = { if (appuyee) 1f else 0f },
            )
            .then(
                if (active) {
                    Modifier.toggleable(
                        value = t.cochee,
                        role = Role.Checkbox,
                        interactionSource = interactions,
                        indication = null, // le retour visuel est l'effet "enfoncé" du trait d'encre
                        onValueChange = { onBasculer() },
                    )
                } else {
                    // une case désactivée avalerait le toucher : la prise réglée qui l'entoure s'ouvre dans « Modifier »
                    Modifier.semantics(mergeDescendants = true) {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(t.cochee)
                        disabled()
                    }
                },
            )
            // l'état coché est annoncé par le rôle Checkbox : la description ne le répète pas
            .semantics { contentDescription = "${t.nom}, ${t.quantite}" },
    ) {
        Row(Modifier.padding(horizontal = if (compacte) 8.dp else 10.dp, vertical = if (compacte) 4.dp else 8.dp).align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            DessinDeLaDose(t.silhouette, t.aspect, t.dessin, if (compacte) 24.dp else 28.dp, Modifier.alpha(if (active) 1f else 0.7f))
            Column(Modifier.padding(start = 8.dp)) {
                Texte(
                    t.nom,
                    Typo.small.copy(color = encre, fontWeight = FontWeight(750), letterSpacing = Typo.item.letterSpacing),
                    maxLignes = 2,
                )
                Texte(t.quantite, Typo.label.copy(color = encre, fontFamily = Shantell, fontWeight = FontWeight(700), lineHeight = Typo.label.fontSize * 1.2f))
            }
        }
        if (!t.cochee) TraitRouge(graine, Modifier.matchParentSize())
    }
}

/**
 * Les prescriptions « si besoin » en tuiles sur toute la largeur, chacune avec le compteur de sa dose. Rien n'est coché au
 * départ : une tuile cochée passe en citron, au lieu d'être barrée quand elle ne l'est pas. [onBasculer] null, dans la
 * feuille « Modifier » : les tuiles ne se décochent pas.
 */
@Composable
fun TuilesDose(
    tuiles: List<TuileDose>,
    description: String,
    onBasculer: ((LigneId) -> Unit)?,
    onMoins: (LigneId) -> Unit,
    onPlus: (LigneId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.semantics { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tuiles.forEachIndexed { i, t ->
            TuileDose(t, onBasculer?.let { { it(t.tuile.id) } }, { onMoins(t.tuile.id) }, { onPlus(t.tuile.id) }, graine = i)
        }
    }
}

@Composable
private fun TuileDose(t: TuileDose, onBasculer: (() -> Unit)?, onMoins: () -> Unit, onPlus: () -> Unit, graine: Int) {
    val tuile = t.tuile
    val interactions = remember { MutableInteractionSource() }
    val appuyee by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .anneauFocus(focus)
            .encre(
                if (onBasculer != null && tuile.cochee) Couleurs.Citron else Couleurs.Blanc,
                ombre = Ombre.Moyenne,
                graine = graine,
                enfoncement = { if (appuyee) 1f else 0f },
            )
            .then(
                if (onBasculer == null) Modifier
                else Modifier.toggleable(tuile.cochee, interactions, indication = null, role = Role.Checkbox, onValueChange = { onBasculer() }),
            )
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(tuile.nom, tuile.quantite, t.derniere).joinToString(", ")
                liveRegion = LiveRegionMode.Polite
            }
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DessinDeLaDose(tuile.silhouette, tuile.aspect, tuile.dessin, 28.dp)
        Column(Modifier.weight(1f)) {
            Texte(tuile.nom, Typo.small.copy(fontWeight = FontWeight(750), letterSpacing = Typo.item.letterSpacing), maxLignes = 2)
            Texte(tuile.quantite, Typo.label.copy(fontFamily = Shantell, fontWeight = FontWeight(700), lineHeight = Typo.label.fontSize * 1.2f))
            t.derniere?.let { Texte(it, Typo.handXs) }
        }
        BoutonRond(R.drawable.ic_minus, "Moins de ${tuile.nom}", t.peutMoins, onMoins)
        BoutonRond(R.drawable.ic_plus, "Plus de ${tuile.nom}", t.peutPlus, onPlus)
    }
}

/** Le trait qui barre une tuile non prise : légèrement courbe, il déborde un peu de la tuile, comme tracé au feutre. */
@Composable
private fun TraitRouge(graine: Int, modifier: Modifier) {
    Canvas(modifier) {
        val deborde = 5.dp.toPx()
        val courbe = if (graine % 2 == 0) 6.dp.toPx() else -5.dp.toPx()
        val chemin = Path().apply {
            moveTo(-deborde, size.height + deborde * 0.6f)
            quadraticTo(size.width / 2 + courbe, size.height / 2 + courbe, size.width + deborde, -deborde * 0.6f)
        }
        drawPath(chemin, Couleurs.Rouge, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    }
}
