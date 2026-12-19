package app.mediplanner.ui.stock

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * L'onglet Stock (fond pervenche, posé par l'appli) : ligne de contexte, titre, une carte par prescription, et le bouton rond
 * citron « Entrer des boîtes » qui lance le scan. [confirmation] : « N boîtes entrées », en bas, après une entrée.
 */
@Composable
fun OngletStockEcran(etat: OngletStockEtat, confirmation: String?, onEntrer: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
            Texte(etat.contexte, Typo.action, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp))
            Texte("Stock", Typo.headline, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp).semantics { heading() })
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                etat.vide?.let { Texte(it, Typo.hand, Modifier.padding(top = 4.dp)) }
                etat.cartes.forEachIndexed { i, carte -> Carte(carte, i) }
            }
            // la place du bouton rond, pour que la dernière carte ne passe pas dessous
            Spacer(Modifier.height(88.dp))
        }
        Column(Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.End) {
            BoutonScan(onEntrer)
            if (confirmation != null) Bandeau(confirmation, Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun Carte(carte: CarteStock, graine: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = graine + 5)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Texte(carte.libelle, Typo.item, Modifier.weight(1f))
            Texte(carte.couverture, Typo.handLg.copy(fontSize = Typo.title.fontSize))
            Texte(carte.unite, Typo.handXs, Modifier.padding(bottom = 3.dp))
        }
        Texte(carte.detail, Typo.label, Modifier.padding(top = 4.dp))
    }
}

/** Bouton rond citron de 64 dp, l'action principale de l'onglet : lancer le scan. */
@Composable
private fun BoutonScan(onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .encre(Couleurs.Citron, Coins.Disque, Ombre.Moyenne, graine = 9)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Entrer des boîtes" },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_scan), null, Modifier.size(28.dp))
    }
}

/** Bandeau encre, texte papier, sans action : il dit ce qui vient de se passer. */
@Composable
private fun Bandeau(texte: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Encre, ombre = Ombre.Aucune, contour = false)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Texte(texte, Typo.small.copy(color = Couleurs.Papier))
    }
}

/** Sous l'aperçu du scan en rafale : le bandeau de la dernière lecture, puis « Voir le récapitulatif » dès la première boîte. */
@Composable
fun ColumnScope.BasDuScan(bandeau: String?, boites: Int, onRecapitulatif: () -> Unit) {
    if (bandeau != null) Bandeau(bandeau, Modifier.padding(bottom = 12.dp))
    BoutonPrincipal(
        if (boites == 0) "Voir le récapitulatif" else "Voir le récapitulatif ($boites)",
        onRecapitulatif,
        Modifier.fillMaxWidth(),
        actif = boites > 0,
    )
}

/**
 * Le récapitulatif d'une entrée : une rangée par produit et par prescription, « ×N » et le champ des unités par boîte.
 * Rien n'entre en stock avant « Entrer en stock ». Le retour abandonne l'entrée.
 */
@Composable
fun RecapitulatifEntreeEcran(
    etat: RecapEntreeEtat,
    erreur: String?,
    onUnites: (Int, String) -> Unit,
    onScanner: () -> Unit,
    onValider: () -> Unit,
    onRetour: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        BarreRetour(
            etat.titre,
            onRetour,
            Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() },
            sousTitre = "vérifie les unités de chaque boîte",
        )
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            etat.rangees.forEachIndexed { i, r -> RangeeRecapitulatif(r, i) { onUnites(i, it) } }
            BoutonLien("Scanner d'autres boîtes", onScanner)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (erreur != null) Texte(erreur, Typo.handSm, Modifier.padding(bottom = 8.dp))
            BoutonPrincipal(etat.bouton, onValider, Modifier.fillMaxWidth(), actif = etat.boutonActif)
        }
    }
}

@Composable
private fun RangeeRecapitulatif(r: RangeeRecap, graine: Int, onUnites: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine + 2)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Texte(r.produit, Typo.item, Modifier.weight(1f))
            Texte(r.fois, Typo.handLg)
        }
        Texte(r.prescription, Typo.label, Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = r.unites,
                onValueChange = onUnites,
                singleLine = true,
                textStyle = Typo.handLg.copy(textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Couleurs.Encre),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(72.dp).semantics { contentDescription = "${r.uniteParBoite}, ${r.produit}" },
                decorationBox = { champ ->
                    Box(
                        Modifier
                            .heightIn(min = 44.dp)
                            .encre(if (r.aRemplir) Couleurs.Orange else Couleurs.Papier, Coins.Etiquette, Ombre.Aucune, graine = graine)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { champ() }
                },
            )
            Texte(r.uniteParBoite, Typo.small)
        }
        if (r.aRemplir) Texte("Compte les unités d'une boîte et écris-les ici.", Typo.handSm, Modifier.padding(top = 6.dp))
    }
}
