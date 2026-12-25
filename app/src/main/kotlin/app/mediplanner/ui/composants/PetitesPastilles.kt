package app.mediplanner.ui.composants

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.mediplanner.core.LigneId
import app.mediplanner.ui.accueil.Attente
import app.mediplanner.ui.accueil.PetitePastille
import app.mediplanner.ui.accueil.pasAvant
import app.mediplanner.ui.dessins.DessinDeLaDose
import app.mediplanner.ui.theme.BricolageResserree
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/** Au-delà de cette taille de texte du système, trois noms ne tiennent plus à côté de la grande pastille : les petites passent dessous. */
const val TEXTE_PETITES_DESSOUS = 1.15f

/** Au-delà, trois noms ne tiennent plus sur la largeur de l'écran. */
private const val TEXTE_DEUX_PAR_LIGNE = 1.5f

/** Maintenir une petite pastille note la prise ([onNoter]) ; la toucher ouvre son détail, la feuille « Si besoin » ([onOuvrirDetail]). */
class GestesPetitesPastilles(val onNoter: (LigneId) -> Unit, val onOuvrirDetail: (LigneId) -> Unit)

/**
 * Les médicaments « si besoin » (prototype si-besoin-accueil, variante C) : une petite pastille chacun, trois par ligne ; un
 * seul a son texte à droite.
 * [libreADroite] : ce qu'il faut laisser à la grande pastille, ou à « Hier ». Elles mordent alors sur la marge gauche de l'écran,
 * pour que les noms ne se touchent pas ; null, elles prennent toute la largeur.
 */
@Composable
fun PetitesPastilles(pastilles: List<PetitePastille>, gestes: GestesPetitesPastilles, modifier: Modifier = Modifier, libreADroite: Dp? = null) {
    if (pastilles.isEmpty()) return
    val parLigne = if (LocalDensity.current.fontScale > TEXTE_DEUX_PAR_LIGNE) 2 else 3
    Column(modifier.semantics { contentDescription = "Si besoin" }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (pastilles.size == 1) {
            // le disque s'aligne sur la marge : sa zone tactile en dépasse
            UnePetitePastille(pastilles.single(), seule = true, gestes, Modifier.deborder(gauche = 4.dp))
        } else pastilles.chunked(parLigne).forEachIndexed { rang, ligne ->
            Row(if (libreADroite == null) Modifier.fillMaxWidth() else Modifier.deborder(gauche = 18.dp, droite = -libreADroite)) {
                ligne.forEachIndexed { i, p -> UnePetitePastille(p, seule = false, gestes, Modifier.weight(1f), graine = rang * parLigne + i) }
                repeat(parLigne - ligne.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun UnePetitePastille(p: PetitePastille, seule: Boolean, gestes: GestesPetitesPastilles, modifier: Modifier, graine: Int = 0) {
    val appui = rememberAppuiLong()
    val interactions = remember { MutableInteractionSource() }
    val focus by interactions.collectIsFocusedAsState()
    val noter = { gestes.onNoter(p.tuile.id) }
    val detail = { gestes.onOuvrirDetail(p.tuile.id) }
    val geste = Modifier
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
        Row(modifier.padding(top = 2.dp).then(geste).deborder(haut = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            disque()
            Column {
                Nom(p.nom, TextAlign.Start)
                p.attente?.let { PasAvant(it, " ") }
            }
        }
    } else {
        // 8 dp entre deux zones tactiles, les 2 dp entre deux lignes comptés : le nom et l'heure débordent de la zone, pas le disque
        Column(
            modifier.padding(start = 4.dp, top = 2.dp, end = 4.dp, bottom = 4.dp).then(geste).deborder(gauche = 4.dp, haut = 2.dp, droite = 4.dp, bas = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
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
            fun arc(couleur: Color, part: Float) = tracerAnneau(couleur, part, rayon = 23.dp.toPx(), epaisseur = 4.dp.toPx(), StrokeCap.Butt)
            p.attente?.let { arc(Couleurs.Orange, it.part) }
            arc(Couleurs.Encre, appui.progres.value)
        }
        val dessin = p.tuile.dessin
        val uneForme = dessin.fois == null && dessin.entiers + (if (dessin.morceau == null) 0 else 1) == 1
        DessinDeLaDose(p.tuile.silhouette, p.tuile.aspect, dessin, if (uneForme) 28.dp else 22.dp)
    }
}

/** Le nom entier : trop long, il se resserre en lettres plus étroites ; à plusieurs mots (« Doliprane 500 mg »), il passe sur deux lignes. */
@Composable
private fun Nom(nom: String, alignement: TextAlign, modifier: Modifier = Modifier) {
    val mesure = rememberTextMeasurer()
    val styles = BricolageResserree.map {
        Typo.caption.copy(fontFamily = it, fontWeight = FontWeight(750), letterSpacing = (-0.02).em, lineHeight = 1.15.em, textAlign = alignement)
    }
    BoxWithConstraints(modifier) {
        // la largeur du mot le plus long
        fun tient(style: TextStyle) = mesure.measure(nom, style).multiParagraph.minIntrinsicWidth <= constraints.maxWidth
        Texte(nom, styles.firstOrNull(::tient) ?: styles.last(), maxLignes = if (' ' in nom) 2 else 1)
    }
}

/** « pas avant 17h40 » sur fond orange, l'heure après [separateur] : tant que le délai court, et jamais autrement. */
@Composable
private fun PasAvant(attente: Attente, separateur: String) = Texte(
    pasAvant(attente.heure, separateur),
    Typo.handXs.copy(lineHeight = 1.15.em, letterSpacing = (-0.05).em, textAlign = TextAlign.Center),
    Modifier.background(Couleurs.Orange, RoundedCornerShape(5.dp, 3.dp, 6.dp, 4.dp)).padding(horizontal = 1.dp),
)
