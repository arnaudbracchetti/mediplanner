package app.mediplanner.ui.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Forme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Teinte
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.dessins.DessinAspect
import app.mediplanner.ui.dessins.couleur
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes de « Choisir son aspect ». */
data class GestesAspect(
    val onForme: (Forme) -> Unit,
    val onTeinte: (Teinte) -> Unit,
    val onTeinteSecondaire: (Teinte) -> Unit,
    val onEnregistrer: () -> Unit,
    val onRetour: () -> Unit,
)

/**
 * « Choisir son aspect », ouvert depuis le détail d'une prescription en touchant un produit : l'aperçu en grand avec le vrai
 * dessin, les formes (aucune pour un pictogramme fixe), la palette, la deuxième couleur d'une gélule, puis « Enregistrer ».
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ChoisirAspectEcran(etat: ChoisirAspectEtat, gestes: GestesAspect, erreur: String? = null) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
        BarreRetour(etat.titre, gestes.onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() }, sousTitre = etat.produit)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = 11)
                    .semantics { contentDescription = description(etat.apercu) }
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                DessinAspect(etat.apercu.silhouette, etat.apercu.aspect, Modifier.size(132.dp))
            }
            Texte(etat.portee, Typo.handSm, Modifier.padding(top = 10.dp, bottom = 4.dp))
            if (etat.formes.isNotEmpty()) {
                Titre("Forme")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    etat.formes.forEachIndexed { i, f -> Choix(f.libelle, f.choisie, "Forme : ${f.libelle}", 20 + i, { gestes.onForme(f.forme) }) {
                        DessinAspect(Silhouette.DeForme(f.forme), etat.apercu.aspect?.let { a -> a.copy(silhouette = Silhouette.DeForme(f.forme), couleurSecondaire = a.couleurSecondaire.takeIf { Silhouette.DeForme(f.forme).deuxCouleurs }) }, Modifier.size(24.dp))
                    } }
                }
            }
            PaletteDeTeintes(etat.couleurs, 40, gestes.onTeinte)
            etat.deuxiemeCouleur?.let { PaletteDeTeintes(it, 60, gestes.onTeinteSecondaire) }
            erreur?.let { Texte(it, Typo.handSm, Modifier.padding(top = 12.dp)) }
        }
        BoutonEncre("Enregistrer", gestes.onEnregistrer, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), actif = etat.peutEnregistrer)
    }
}

private fun description(a: Apercu): String = a.aspect?.let { aspect ->
    listOfNotNull(aspect.couleur.libelle, aspect.couleurSecondaire?.libelle).joinToString(" et ").let { "Aperçu : $it" }
} ?: "Aperçu : aspect pas encore choisi"

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PaletteDeTeintes(p: Palette, graine: Int, onTeinte: (Teinte) -> Unit) {
    Titre(p.titre)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        p.teintes.forEachIndexed { i, t ->
            Choix(t.libelle, t.choisie, "${p.titre} : ${t.libelle}", graine + i, { onTeinte(t.teinte) }) {
                Box(Modifier.size(20.dp).encre(couleur(t.teinte), Coins.Pilule, Ombre.Aucune, graine = graine + i))
            }
        }
    }
}

@Composable
private fun Titre(texte: String) =
    Texte(texte, Typo.label.copy(fontWeight = FontWeight(750)), Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() })

/** Une pastille à choisir, pervenche une fois choisie, avec son petit dessin à gauche. */
@Composable
private fun Choix(libelle: String, choisi: Boolean, description: String, graine: Int, onClick: () -> Unit, dessin: @Composable () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .encre(if (choisi) Couleurs.Pervenche else Couleurs.Blanc, Coins.Pilule, Ombre.Petite, graine = graine, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = choisi; contentDescription = description }
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        dessin()
        Texte(libelle, Typo.small.copy(fontWeight = FontWeight(650)))
    }
}
