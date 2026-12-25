package app.mediplanner.ui.composants

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.mediplanner.core.LigneId
import app.mediplanner.ui.accueil.Attente
import app.mediplanner.ui.accueil.PetitePastille
import app.mediplanner.ui.dessins.DessinDeLaDose
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/**
 * Les médicaments « si besoin » (prototype si-besoin-accueil, variante C) : une petite pastille chacun, trois par ligne ; un
 * seul a son texte à droite. La maintenir 1,1 s note la prise ([onNoter]), la toucher ouvre son détail ([onDetail]).
 * [serrees] : à côté de la grande pastille, elles mordent sur la marge de l'écran pour que les noms ne se touchent pas.
 */
@Composable
fun PetitesPastilles(
    pastilles: List<PetitePastille>,
    onNoter: (LigneId) -> Unit,
    onDetail: (LigneId) -> Unit,
    modifier: Modifier = Modifier,
    serrees: Boolean = false,
) {
    if (pastilles.isEmpty()) return
    // avec un texte du système très agrandi, trois noms ne tiennent plus sur la largeur de l'écran
    val parLigne = if (LocalDensity.current.fontScale > 1.6f) 2 else 3
    Column(modifier.semantics { contentDescription = "Si besoin" }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (pastilles.size == 1) {
            // le disque s'aligne sur la marge : sa zone tactile en dépasse
            Une(pastilles.single(), seule = true, onNoter, onDetail, Modifier.decaler(gauche = 4))
        } else pastilles.chunked(parLigne).forEachIndexed { rang, ligne ->
            Row(if (serrees) Modifier.decaler(gauche = 15, droite = 7) else Modifier.fillMaxWidth()) {
                ligne.forEachIndexed { i, p -> Une(p, seule = false, onNoter, onDetail, Modifier.weight(1f), graine = rang * parLigne + i) }
                repeat(parLigne - ligne.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Déborde de [gauche] dp dans la marge et s'arrête à [droite] dp du bord droit, sans que ce qui l'entoure le voie. */
private fun Modifier.decaler(gauche: Int, droite: Int = 0) = layout { mesurable, contraintes ->
    val x = gauche.dp.roundToPx()
    val contenu = mesurable.measure(contraintes.copy(minWidth = 0, maxWidth = contraintes.maxWidth + x - droite.dp.roundToPx()))
    layout(contraintes.maxWidth, contenu.height) { contenu.place(-x, 0) }
}

@Composable
private fun Une(p: PetitePastille, seule: Boolean, onNoter: (LigneId) -> Unit, onDetail: (LigneId) -> Unit, modifier: Modifier, graine: Int = 0) {
    val appui = rememberAppuiLong()
    val interactions = remember { MutableInteractionSource() }
    val focus by interactions.collectIsFocusedAsState()
    val noter = { onNoter(p.tuile.id) }
    val detail = { onDetail(p.tuile.id) }
    val geste = modifier
        .maintenir(appui, actif = true, interactions, onNoter = { noter(); appui.vider() }, onToucher = detail)
        // un nœud à elle : la prise notée, qui se touche aussi, l'absorberait
        .semantics(mergeDescendants = true) {
            contentDescription = p.description
            role = Role.Button
            onClick("ouvrir le détail") { detail(); true }
            onLongClick("noter la prise") { noter(); true }
        }
    val disque = @Composable { Disque(p, focus, appui, graine) }
    if (seule) {
        Row(geste, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            disque()
            Column {
                Nom(p.nom, TextAlign.Start)
                p.attente?.let { PasAvant(it, " ") }
            }
        }
    } else {
        Column(geste, horizontalAlignment = Alignment.CenterHorizontally) {
            disque()
            Nom(p.nom, TextAlign.Center, Modifier.padding(horizontal = 2.dp))
            p.attente?.let { PasAvant(it, "\n") }
        }
    }
}

/** Le disque de 42 dp et, autour, l'arc orange du délai qui reste, que l'anneau d'encre recouvre pendant l'appui. */
@Composable
private fun Disque(p: PetitePastille, focus: Boolean, appui: AppuiLong, graine: Int) {
    Box(Modifier.size(50.dp).anneauFocus(focus, Coins.Pilule), contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp).encre(Couleurs.Blanc, Coins.Disque, Ombre.Petite, graine = graine))
        Canvas(Modifier.fillMaxSize()) {
            p.attente?.let { tracerArc(Couleurs.Orange, it.part) }
            tracerArc(Couleurs.Encre, appui.progres.value)
        }
        val dessin = p.tuile.dessin
        val uneForme = dessin.fois == null && dessin.entiers + (if (dessin.morceau == null) 0 else 1) == 1
        DessinDeLaDose(p.tuile.silhouette, p.tuile.aspect, dessin, if (uneForme) 28.dp else 22.dp)
    }
}

private fun DrawScope.tracerArc(couleur: Color, part: Float) {
    if (part <= 0f) return
    val rayon = 23.dp.toPx()
    drawArc(
        couleur, startAngle = -90f, sweepAngle = 360f * part, useCenter = false,
        topLeft = Offset(center.x - rayon, center.y - rayon), size = Size(rayon * 2, rayon * 2),
        style = Stroke(4.dp.toPx(), cap = StrokeCap.Butt),
    )
}

/** Un nom d'un seul mot trop long se coupe ; à plusieurs mots (« Doliprane 500 mg »), il passe sur deux lignes. */
@Composable
private fun Nom(nom: String, alignement: TextAlign, modifier: Modifier = Modifier) = Texte(
    nom,
    Typo.caption.copy(fontWeight = FontWeight(750), letterSpacing = (-0.02).em, lineHeight = 1.15.em, textAlign = alignement),
    modifier,
    maxLignes = if (' ' in nom) 2 else 1,
)

/** « pas avant 17h40 » sur fond orange, l'heure après [separateur] : tant que le délai court, et jamais autrement. */
@Composable
private fun PasAvant(attente: Attente, separateur: String) = Texte(
    "pas avant$separateur${attente.heure}",
    Typo.handXs.copy(lineHeight = 1.15.em, letterSpacing = (-0.03).em, textAlign = TextAlign.Center),
    Modifier.background(Couleurs.Orange, RoundedCornerShape(5.dp, 3.dp, 6.dp, 4.dp)).padding(horizontal = 2.dp),
)
