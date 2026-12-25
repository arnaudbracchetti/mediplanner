package app.mediplanner.ui.accueil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.LigneId
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.BoutonRond
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.Rond
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.Tuiles
import app.mediplanner.ui.composants.TuilesDose
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes de la feuille « Modifier ». */
class GestesModification(
    val onPlusTot: () -> Unit,
    val onPlusTard: () -> Unit,
    val onBasculer: (LigneId) -> Unit,
    val onEnregistrer: () -> Unit,
    val onAnnuler: () -> Unit,
    val onFermer: () -> Unit,
    val onMoinsDose: (LigneId) -> Unit = {},
    val onPlusDose: (LigneId) -> Unit = {},
)

/**
 * La feuille « Modifier » (prototype frise-modification, variante A), par-dessus l'accueil et la barre du bas : l'heure
 * réelle, les médicaments en tuiles compactes, « Enregistrer » et « Annuler la prise ». Six médicaments tiennent sans
 * défiler. Une prise figée ne dit que pourquoi, et « Fermer ».
 */
@Composable
fun ModificationFeuille(etat: ModificationEtat, gestes: GestesModification) {
    FeuilleDuBas(etat.titre, gestes.onFermer, avantTitre = { Rond(etat.rond, affichee = false) }) {
        Texte(etat.etat, Typo.handSm)
        val saisie = etat.saisie
        if (saisie == null) {
            Texte(
                "Figée : on ne peut plus la modifier. Pour corriger une boîte, passe par Stock, puis « Corriger ».",
                Typo.small,
                Modifier.padding(top = 12.dp),
            )
            BoutonPetit("Fermer", gestes.onFermer, Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp, bottom = 6.dp))
            return@FeuilleDuBas
        }
        ReglageHeure(saisie, gestes, Modifier.padding(top = 12.dp))
        // le trait rouge et l'ombre débordent des tuiles, et la colonne qui défile les rognerait
        val place = Modifier.padding(top = 14.dp, start = 6.dp, end = 6.dp)
        if (saisie.doses.isEmpty()) {
            Tuiles(saisie.tuiles, saisie.descriptionTuiles, actives = true, onBasculer = gestes.onBasculer, modifier = place, compactes = true)
        } else {
            TuilesDose(saisie.doses, saisie.descriptionTuiles, onBasculer = null, gestes.onMoinsDose, gestes.onPlusDose, place)
        }
        BoutonEncre("Enregistrer", gestes.onEnregistrer, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp))
        if (saisie.annulable) {
            BoutonLien(
                "Annuler la prise", gestes.onAnnuler, Modifier.align(Alignment.CenterHorizontally),
                style = Typo.action.copy(color = Couleurs.RougeTexte),
            )
        }
    }
}

/** « Pris à 13h00 », par pas de 5 min ; la borne atteinte est dite sous le libellé. */
@Composable
private fun ReglageHeure(saisie: SaisieModification, gestes: GestesModification, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(end = 3.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = 9)
            .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Texte(saisie.libelleHeure, Typo.label)
            Texte(saisie.precisionHeure, Typo.handXs, Modifier.alpha(.78f))
        }
        BoutonRond(R.drawable.ic_minus, "5 minutes plus tôt", saisie.peutPlusTot, gestes.onPlusTot)
        Texte(
            saisie.heure,
            Typo.handTitle.copy(textAlign = TextAlign.Center),
            Modifier.widthIn(min = 76.dp).semantics { liveRegion = LiveRegionMode.Polite },
            maxLignes = 1,
        )
        BoutonRond(R.drawable.ic_plus, "5 minutes plus tard", saisie.peutPlusTard, gestes.onPlusTard)
    }
}
