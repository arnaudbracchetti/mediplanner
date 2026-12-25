package app.mediplanner.ui.accueil

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.LigneId
import app.mediplanner.core.PriseId
import app.mediplanner.ui.composants.AxeDuTemps
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonRond
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.LigneDeTemps
import app.mediplanner.ui.composants.Pastille
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.deborder
import app.mediplanner.ui.composants.tracerPointsDeSeparation
import app.mediplanner.ui.dessins.DessinDeLaDose
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Shantell
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/** Les gestes de la feuille « Si besoin » ; [onCorriger] : « Corriger une prise », sur ces dernières prises. */
class GestesSiBesoin(
    val onBasculer: (LigneId) -> Unit,
    val onMoins: (LigneId) -> Unit,
    val onPlus: (LigneId) -> Unit,
    val onNoter: () -> Unit,
    val onCorriger: (List<PriseId>) -> Unit,
    val onFermer: () -> Unit,
)

/**
 * La feuille « Si besoin » (prototype si-besoin-espacement, variante B), par-dessus l'accueil et la barre du bas : une carte,
 * une rangée par médicament avec sa ligne de temps. On touche ce qu'on prend, on ajuste la dose, on maintient la pastille ;
 * trop tôt, elle passe en orange et dit de combien, sans rien bloquer.
 */
@Composable
fun SiBesoinFeuille(etat: SiBesoinEtat, gestes: GestesSiBesoin) {
    FeuilleDuBas(
        "Si besoin",
        gestes.onFermer,
        // le lien garde sa zone tactile de 48 dp sans agrandir la feuille : trois médicaments tiennent sans défiler
        apresTitre = if (etat.dernieres.isEmpty()) null else {
            { BoutonLien("Corriger une prise", { gestes.onCorriger(etat.dernieres) }, Modifier.deborder(vertical = 12.dp), style = Typo.label) }
        },
    ) {
        Column(
            // l'ombre déborde de la carte, et la colonne qui défile la rognerait
            Modifier
                .padding(start = 3.dp, end = 6.dp, top = 3.dp)
                .fillMaxWidth()
                .encre(Couleurs.Blanc, graine = 7)
                .semantics { contentDescription = "Médicaments si besoin" }
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
        ) {
            // chaque rangée dit déjà ses heures aux lecteurs d'écran
            AxeDuTemps(etat.axe, Modifier.clearAndSetSemantics {})
            etat.rangees.forEachIndexed { i, r -> Rangee(r, premiere = i == 0, gestes) }
        }
        Pastille(
            etat = etat.pastille,
            humeur = if (etat.pastille == EtatPastille.TROP_TOT) Humeur.INQUIETE else Humeur.ATTENTE,
            libelle = etat.libellePastille,
            description = etat.descriptionPastille,
            onNoter = gestes.onNoter,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp),
            taille = 126.dp,
        )
        etat.tropTot.forEach { Texte(it, Typo.handSm.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth()) }
    }
}

/** Une prescription : la toucher n'importe où la coche, sur fond citron, et fait venir le compteur de sa dose. */
@Composable
private fun Rangee(r: RangeeSiBesoin, premiere: Boolean, gestes: GestesSiBesoin) {
    val tuile = r.dose.tuile
    val interactions = remember { MutableInteractionSource() }
    val appuyee by interactions.collectIsPressedAsState()
    val focus by interactions.collectIsFocusedAsState()
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!premiere) tracerPointsDeSeparation()
                // le citron déborde sur la marge de la carte, sans toucher les pointillés
                if (tuile.cochee || appuyee) {
                    val marge = 8.dp.toPx()
                    val haut = 3.dp.toPx()
                    val fond = Path().apply { addRoundRect(FOND_RANGEE.roundRect(Size(size.width + 2 * marge, size.height - 2 * haut), this@drawBehind)) }
                    translate(-marge, haut) { drawPath(fond, Couleurs.Citron, alpha = if (tuile.cochee) 1f else .4f) }
                }
            }
            .anneauFocus(focus)
            .toggleable(tuile.cochee, interactions, indication = null, role = Role.Checkbox, onValueChange = { gestes.onBasculer(tuile.id) })
            .semantics(mergeDescendants = true) {
                contentDescription = listOf(tuile.nom, tuile.quantite, r.delai, r.derniere).distinct().joinToString(", ")
                liveRegion = LiveRegionMode.Polite
            }
            .padding(top = 9.dp, bottom = 5.dp),
    ) {
        Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DessinDeLaDose(tuile.silhouette, tuile.aspect, tuile.dessin, 28.dp)
            Column(Modifier.weight(1f)) {
                Texte(tuile.nom, Typo.small.copy(fontWeight = FontWeight(750), letterSpacing = Typo.item.letterSpacing), maxLignes = 2)
                Texte(tuile.quantite, Typo.label.copy(fontFamily = Shantell, fontWeight = FontWeight(700), lineHeight = Typo.label.fontSize * 1.2f))
                Texte(r.delai, Typo.handXs)
            }
            if (tuile.cochee) {
                BoutonRond(R.drawable.ic_minus, "Moins de ${tuile.nom}", r.dose.peutMoins, { gestes.onMoins(tuile.id) })
                BoutonRond(R.drawable.ic_plus, "Plus de ${tuile.nom}", r.dose.peutPlus, { gestes.onPlus(tuile.id) })
            }
        }
        LigneDeTemps(r.ligneDeTemps, tuile.cochee, Modifier.padding(top = 2.dp))
    }
}

private val FOND_RANGEE = Coins.dp(14, 10, 16, 12)
