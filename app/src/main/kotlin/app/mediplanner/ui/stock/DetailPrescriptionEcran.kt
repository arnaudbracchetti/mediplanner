package app.mediplanner.ui.stock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * Le détail d'une prescription, tout sur un écran (variante D) : en tête le stock et la couverture, puis les boîtes rangées
 * par produit, puis les derniers mouvements et « Tout le journal ».
 */
@Composable
fun DetailPrescriptionEcran(etat: DetailPrescriptionEtat, onJournal: () -> Unit, onRetour: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
        BarreRetour(etat.titre, onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() }, sousTitre = etat.sousTitre)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Resume(etat)
            Section(etat.sectionBoites.titre, etat.sectionBoites.nombre)
            etat.aucuneBoite?.let { Texte(it, Typo.hand, Modifier.padding(bottom = 12.dp)) }
            etat.produits.forEachIndexed { p, groupe ->
                Texte(groupe.nom, Typo.item, Modifier.padding(top = 4.dp, bottom = 8.dp).semantics { heading() })
                groupe.boites.forEachIndexed { i, b -> CarteDeBoite(b, p * 10 + i) }
            }
            Section("Mouvements")
            Journal(etat, onJournal)
        }
    }
}

@Composable
private fun Resume(etat: DetailPrescriptionEtat) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = 3)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Texte(etat.stock, Typo.handLg.copy(fontSize = Typo.title.fontSize))
        Texte(etat.couverture, Typo.label, Modifier.padding(top = 2.dp))
        if (etat.mentions.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                etat.mentions.forEachIndexed { i, m -> Mention(m, 70 + i) }
            }
        }
    }
}

/** La carte d'une boîte : statut, unités restantes sur initiales, entrée et péremption. */
@Composable
private fun CarteDeBoite(b: CarteBoite, graine: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine + 11)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texte(
                    b.statut,
                    Typo.label,
                    Modifier
                        // un état sans couleur à lui : l'encre et un mot (DESIGN.md, Un Rôle Une Couleur)
                        .encre(Couleurs.Blanc, Coins.Etiquette, Ombre.Aucune, graine = graine + 3)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Texte(b.quantite, Typo.handLg)
            }
            Texte(b.detail, Typo.label, Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun Section(titre: String, nombre: String? = null) {
    Row(
        Modifier.padding(top = 8.dp, bottom = 10.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(titre.uppercase(), Typo.label.copy(fontWeight = FontWeight(750), letterSpacing = 0.8.sp))
        nombre?.let { Texte(it, Typo.handSm.copy(fontWeight = FontWeight(700))) }
    }
}

/** Les mouvements par jour, le plus récent d'abord : type, produit et raison, variation en unités de la boîte. */
@Composable
private fun Journal(etat: DetailPrescriptionEtat, onJournal: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = 51)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        etat.journalVide?.let { Texte(it, Typo.handSm) }
        etat.mouvements.forEachIndexed { j, jour ->
            Texte(jour.jour, Typo.handSm.copy(fontWeight = FontWeight(700)), Modifier.padding(top = if (j == 0) 0.dp else 12.dp, bottom = 4.dp))
            jour.mouvements.forEach { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Texte(m.type, Typo.label.copy(fontWeight = FontWeight(750)), Modifier.width(86.dp))
                    Texte(m.texte, Typo.label, Modifier.weight(1f))
                    Texte(m.variation, Typo.handLg.copy(fontSize = Typo.action.fontSize))
                }
            }
        }
        etat.lienJournal?.let { BoutonLien(it, onJournal) }
    }
}

