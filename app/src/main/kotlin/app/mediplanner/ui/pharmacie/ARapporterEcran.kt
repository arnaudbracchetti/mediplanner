package app.mediplanner.ui.pharmacie

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.BoiteId
import app.mediplanner.core.LigneId
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.Confirmation
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes de l'écran « À rapporter en pharmacie ». */
class GestesARapporter(
    val onCocher: (BoiteId) -> Unit,
    val onToutCocher: () -> Unit,
    val onRapporter: () -> Unit,
    val onGarder: () -> Unit,
    val onRemettre: (BoiteId, LigneId) -> Unit,
)

/**
 * L'écran « À rapporter en pharmacie », ouvert depuis l'onglet Pharmacie : les boîtes hors traitement groupées par ordonnance
 * d'origine, à cocher. En bas, « Rapportées en pharmacie » (encre, il écrit) et « Garder hors suivi » (papier). [bandeau] : le
 * bandeau « Annuler » qui suit un geste ; [erreur] : un enregistrement échoué.
 */
@Composable
fun ARapporterEcran(
    etat: ARapporterEtat,
    gestes: GestesARapporter,
    onRetour: () -> Unit,
    bandeau: String? = null,
    onAnnuler: () -> Unit = {},
    erreur: String? = null,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            BarreRetour(etat.titre, onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() }, sousTitre = etat.sousTitre)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
                erreur?.let { Texte(it, Typo.handSm, Modifier.padding(bottom = 12.dp)) }
                etat.vide?.let { Texte(it, Typo.hand, Modifier.padding(top = 4.dp)) }
                if (etat.groupes.isNotEmpty()) BoutonLien(etat.toutCocher, gestes.onToutCocher, Modifier.align(Alignment.End))
                etat.groupes.forEachIndexed { g, groupe -> Groupe(groupe, g, gestes) }
            }
            if (etat.groupes.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BoutonEncre(etat.rapporter, gestes.onRapporter, Modifier.fillMaxWidth(), actif = etat.peutSortir)
                    BoutonPetit(etat.garder, gestes.onGarder, Modifier.fillMaxWidth(), actif = etat.peutSortir)
                }
            }
        }
        Confirmation(
            bandeau,
            onAnnuler,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

/** Une ordonnance d'origine : son titre, sa mention, puis la carte de ses boîtes. */
@Composable
private fun Groupe(g: GroupeARapporter, graine: Int, gestes: GestesARapporter) {
    Column(Modifier.padding(top = 12.dp, bottom = 8.dp).semantics(mergeDescendants = true) { heading() }) {
        Texte(g.titre, Typo.action)
        Texte(
            g.mention,
            Typo.label,
            Modifier
                .padding(top = 4.dp)
                .encre(Couleurs.Papier, Coins.Etiquette, Ombre.Aucune, graine = graine + 40)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine + 5)
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        g.boites.forEachIndexed { i, b -> RangeeBoite(b, graine * 10 + i, gestes) }
    }
}

/** Une boîte : la case, le produit, son statut et sa péremption ; dessous, « la remettre dans le traitement » quand c'est possible. */
@Composable
private fun RangeeBoite(b: BoiteARapporter, graine: Int, gestes: GestesARapporter) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = b.cochee, role = Role.Checkbox, onValueChange = { gestes.onCocher(b.id) })
                .semantics(mergeDescendants = true) {
                    contentDescription = listOfNotNull(b.produit, b.statut, b.peremption).joinToString(", ")
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Case(b.cochee, graine)
            Column(Modifier.weight(1f)) {
                Texte(b.produit, Typo.item)
                Texte(listOfNotNull(b.statut, b.peremption).joinToString(" · "), Typo.label, Modifier.padding(top = 2.dp))
            }
        }
        b.remettre?.let { r ->
            BoutonPetit(r.texte, { gestes.onRemettre(b.id, r.ligne) }, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp))
        }
    }
}

/** La case à cocher, cerclée d'encre : vide, ou avec la coche à l'encre. */
@Composable
private fun Case(cochee: Boolean, graine: Int) {
    Box(
        Modifier.size(26.dp).encre(Couleurs.Blanc, Coins.Etiquette, Ombre.Aucune, graine = graine),
        contentAlignment = Alignment.Center,
    ) {
        if (cochee) Image(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp))
    }
}
