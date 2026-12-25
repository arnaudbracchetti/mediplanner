package app.mediplanner.ui.reglages

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.composants.BoutonCompact
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.Filet
import app.mediplanner.ui.composants.FormeEtiquette
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.deborder
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes de la section « Rappels ». Par défaut, aucun (captures). */
class ActionsRappels(
    /** Le bouton d'une ligne : ouvre le dialogue ou l'écran d'Android. */
    val onOuvrir: (ReglageRappel) -> Unit = {},
    /** « C'est fait », sur la ligne Samsung. */
    val onBasculerVeille: () -> Unit = {},
    val onEssayer: () -> Unit = {},
)

/** La section « Rappels » : une seule carte pour la liste de contrôle, puis « Essayer l'alarme ». */
@Composable
internal fun SectionDesRappels(section: SectionRappels, actions: ActionsRappels) {
    Texte("Rappels", Typo.title, Modifier.padding(bottom = 10.dp).semantics { heading() })
    Column(
        Modifier
            .fillMaxWidth()
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = 43)
            .padding(horizontal = 14.dp, vertical = 2.dp),
    ) {
        section.lignes.forEachIndexed { i, ligne ->
            if (i > 0) Filet()
            Ligne(ligne, actions)
        }
    }
    BoutonPetit("Essayer l'alarme", actions.onEssayer, Modifier.padding(top = 16.dp).fillMaxWidth(), actif = section.essaiActif)
    Texte(section.texteEssai, Typo.small, Modifier.padding(top = 8.dp, bottom = 24.dp).semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Ligne(ligne: LigneRappel, actions: ActionsRappels) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Texte(ligne.titre, Typo.item, Modifier.weight(1f))
            Texte(
                ligne.etat,
                Typo.handTag,
                Modifier
                    .background(if (ligne.fait) Couleurs.Menthe else Couleurs.Orange, FormeEtiquette)
                    .border(2.dp, Couleurs.Encre, FormeEtiquette)
                    .padding(horizontal = 9.dp, vertical = 1.dp),
                maxLignes = 1,
            )
        }
        Texte(ligne.explication, Typo.small, Modifier.padding(top = 4.dp))
        FlowRow(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            // « Ouvrir » ne dit pas quoi à qui n'entend que le bouton
            BoutonCompact(ligne.bouton, { actions.onOuvrir(ligne.reglage) }, Modifier.semantics { contentDescription = "${ligne.bouton} : ${ligne.titre}" })
            ligne.cochee?.let { CestFait(it, actions.onBasculerVeille) }
        }
    }
}

/** La case « C'est fait » : 48 dp à toucher, qui débordent de la ligne comme le bouton à côté. */
@Composable
private fun CestFait(cochee: Boolean, onBasculer: () -> Unit) {
    Row(
        Modifier
            .deborder(vertical = 7.dp)
            .heightIn(min = 48.dp)
            .toggleable(cochee, role = Role.Checkbox, onValueChange = { onBasculer() }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(30.dp).encre(if (cochee) Couleurs.Citron else Couleurs.Blanc, Coins.dp(8, 6, 9, 7), Ombre.Petite, graine = 47), contentAlignment = Alignment.Center) {
            if (cochee) Image(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp))
        }
        Texte("C'est fait", Typo.small)
    }
}
