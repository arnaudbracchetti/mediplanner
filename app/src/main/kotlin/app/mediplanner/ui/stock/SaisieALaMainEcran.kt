package app.mediplanner.ui.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.ChampTexte
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes de « Saisir à la main ». */
class GestesSaisie(
    val onTexte: (String) -> Unit,
    val onOption: (String) -> Unit,
    val onVoirPlus: () -> Unit,
    val onHorsBase: () -> Unit,
    val onNom: (String) -> Unit,
    val onUnites: (String) -> Unit,
    val onAjouter: () -> Unit,
    val onRetour: () -> Unit,
)

/**
 * « Saisir à la main » (PRO-3) : la recherche par nom, puis les conditionnements de la spécialité touchée ; ou, par « Il
 * n'est pas dans la base », le nom et les unités d'un produit hors base, avec « Ajouter » comme seule action principale.
 * Le retour remonte d'une étape.
 */
@Composable
fun SaisieALaMainEcran(etat: SaisieEtat, gestes: GestesSaisie) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        BarreRetour(etat.titre, gestes.onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() }, sousTitre = etat.consigne)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            etat.recherche?.let { texte ->
                ChampTexte("Nom du médicament", texte, gestes.onTexte, Modifier.padding(bottom = 12.dp), indication = "ex. Doliprane", focusAuDemarrage = true)
            }
            etat.options.forEach { o -> Option(o) { gestes.onOption(o.cle) } }
            etat.vide?.let { Texte(it, Typo.hand, Modifier.padding(vertical = 8.dp)) }
            etat.horsBase?.let { f ->
                ChampTexte("Nom du produit", f.nom, gestes.onNom, Modifier.padding(bottom = 12.dp), focusAuDemarrage = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChampNombre(f.unites, f.unites.isEmpty(), 5, "unités par boîte, ${f.nom}", KeyboardType.Number, gestes.onUnites)
                    Texte("unités par boîte", Typo.small)
                }
            }
            etat.voirPlus?.let { BoutonPetit(it, gestes.onVoirPlus, Modifier.padding(top = 4.dp, bottom = 8.dp)) }
            etat.horsBaseLien?.let { BoutonLien(it, gestes.onHorsBase, Modifier.padding(top = 4.dp)) }
        }
        etat.horsBase?.let { f ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                BoutonPrincipal(f.bouton, gestes.onAjouter, Modifier.fillMaxWidth(), actif = f.permis)
            }
        }
    }
}

/** Une spécialité ou un conditionnement à toucher : le libellé en gras, puis le détail. */
@Composable
private fun Option(o: OptionSaisie, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .heightIn(min = 52.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Petite, graine = o.libelle.length + o.detail.length, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Texte(o.libelle, Typo.body.copy(fontWeight = FontWeight(700)))
        Texte(o.detail, Typo.label)
    }
}
