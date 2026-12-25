package app.mediplanner.ui.pharmacie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mediplanner.R
import app.mediplanner.ui.composants.BoutonCompact
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * L'onglet Pharmacie, sur fond rose : la liste pharmacie, à consulter à la maison avant le passage. Ni cases à cocher ni bouton
 * de scan, la liste se recalcule à chaque lecture du stock. En bas, « À rapporter en pharmacie (N) » ouvre les boîtes hors
 * traitement ([onARapporter]). À droite du titre, « Mes ordonnances » ([onOrdonnances]) ; dessous si le texte est agrandi.
 */
@Composable
fun OngletPharmacieEcran(etat: OngletPharmacieEtat, onARapporter: () -> Unit = {}, onOrdonnances: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(etat.contexte, Typo.action, Modifier.weight(1f))
            Texte(etat.horizon, Typo.hand)
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Texte("Pharmacie", Typo.headline, Modifier.semantics { heading() })
            BoutonCompact("Mes ordonnances", onOrdonnances, icone = R.drawable.ic_doc)
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (etat.vide != null) {
                Texte(etat.vide, Typo.hand, Modifier.padding(top = 4.dp))
            } else {
                Texte(etat.entete, Typo.body.copy(fontWeight = FontWeight(800)), Modifier.padding(bottom = 4.dp))
            }
            etat.aDemander.forEachIndexed { i, g -> Groupe(g, i) }
            if (etat.rienADemander.isNotEmpty()) {
                Texte(
                    etat.titreRien.uppercase(),
                    Typo.label.copy(fontWeight = FontWeight(750), letterSpacing = 0.8.sp),
                    Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
                )
                Pointilles(Modifier.fillMaxWidth()) {
                    etat.rienADemander.forEachIndexed { i, g ->
                        if (i > 0) Separateur()
                        GroupeSansDemande(g)
                    }
                }
            }
            etat.expirees.forEachIndexed { i, g -> if (g.rien) Pointilles(Modifier.fillMaxWidth().padding(top = 16.dp)) { GroupeSansDemande(g) } else Groupe(g, i + 10) }
        }
        etat.aRapporter?.let { BoutonPrincipal(it, onARapporter, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) }
        Spacer(Modifier.height(24.dp))
    }
}

/** Une ordonnance qui a quelque chose à demander : son titre, ses mentions, puis la carte de ses prescriptions. */
@Composable
private fun Groupe(g: GroupePharmacie, graine: Int) {
    Texte(g.titre, Typo.action, Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() })
    Mentions(g.mentions)
    Column(
        Modifier
            .fillMaxWidth()
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = graine + 5)
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        g.rangees.forEachIndexed { i, r ->
            if (i > 0) Separateur()
            Rangee(r, graine * 7 + i)
        }
        g.pasBesoin?.let {
            Separateur()
            Texte(it, Typo.handSm, Modifier.padding(top = 8.dp, bottom = 10.dp))
        }
    }
}

/** Une ordonnance sans rien à demander, dans le cadre en pointillés : son titre, ses mentions et ce qu'il ne faut pas prendre. */
@Composable
private fun GroupeSansDemande(g: GroupePharmacie) {
    Column(Modifier.padding(vertical = 9.dp)) {
        Texte(g.titre, Typo.small)
        Mentions(g.mentions, Modifier.padding(top = 4.dp))
        g.pasBesoin?.let { Texte(it, Typo.handXs.copy(fontSize = Typo.label.fontSize), Modifier.padding(top = 2.dp)) }
    }
}

/** Une prescription à demander : tache orange si elle est en stock bas, libellé et détail des boîtes, étiquette encre penchée. */
@Composable
private fun Rangee(r: RangeePharmacie, graine: Int) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {
            if (r.stockBas) contentDescription = "${r.libelle}, stock bas : ${r.etiquette}"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // la place de la tache est gardée, pour que les libellés restent alignés
        Box(Modifier.size(14.dp).then(if (r.stockBas) Modifier.rotate(-12f).encre(Couleurs.Orange, Coins.Etiquette, Ombre.Aucune, graine = graine) else Modifier))
        Column(Modifier.weight(1f)) {
            Texte(r.libelle, Typo.item)
            Texte(r.detail, Typo.label, Modifier.padding(top = 2.dp))
        }
        Texte(
            r.etiquette,
            Typo.handTag.copy(color = Couleurs.Papier),
            Modifier
                .widthIn(max = 120.dp)
                .rotate(-3f)
                .encre(Couleurs.Encre, Coins.Etiquette, Ombre.Aucune, graine = graine + 1)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** « ordonnance expirée » en rose ; « renouvelée : prends la nouvelle » sur papier. */
@Composable
private fun Mentions(mentions: List<MentionOrdonnance>, modifier: Modifier = Modifier) {
    if (mentions.isEmpty()) return
    FlowRow(modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        mentions.forEachIndexed { i, m ->
            Texte(
                m.texte,
                Typo.label,
                Modifier
                    .encre(if (m.expiree) Couleurs.Rose else Couleurs.Papier, Coins.Etiquette, Ombre.Aucune, graine = 60 + i)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Séparateur : un pointillé d'encre atténuée, jamais un filet (DESIGN.md, The Jamais Droit Rule). */
@Composable
private fun Separateur() {
    val trait = with(LocalDensity.current) { 1.5.dp.toPx() }
    val tirets = remember(trait) { PathEffect.dashPathEffect(floatArrayOf(trait * 3, trait * 2)) }
    Box(
        Modifier.fillMaxWidth().height(2.dp).drawBehind {
            drawLine(Couleurs.Encre.copy(alpha = .35f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), trait, pathEffect = tirets)
        },
    )
}

/** Le cadre en pointillés de ce qui n'a rien à demander : atténué, sans fond ni ombre. */
@Composable
private fun Pointilles(modifier: Modifier = Modifier, contenu: @Composable () -> Unit) {
    val trait = with(LocalDensity.current) { 2.dp.toPx() }
    val tirets = remember(trait) { PathEffect.dashPathEffect(floatArrayOf(trait * 3, trait * 2)) }
    Column(
        modifier
            .drawBehind {
                val contour = Path().apply { addRoundRect(Coins.Carte.roundRect(size, this@drawBehind)) }
                drawPath(contour, Couleurs.Encre.copy(alpha = .5f), style = Stroke(trait, pathEffect = tirets))
            }
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) { contenu() }
}
