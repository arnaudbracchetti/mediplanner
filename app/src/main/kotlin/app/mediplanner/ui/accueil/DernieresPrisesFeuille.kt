package app.mediplanner.ui.accueil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.PriseId
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.BoutonRond
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.Rond
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.dessins.DessinDeLaDose
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes de la feuille « Dernières prises » ; [onBasculerAnnulation] : « Supprimer », puis « Garder ». */
class GestesDernieresPrises(
    val onPlusTot: (PriseId) -> Unit,
    val onPlusTard: (PriseId) -> Unit,
    val onMoins: (PriseId) -> Unit,
    val onPlus: (PriseId) -> Unit,
    val onBasculerAnnulation: (PriseId) -> Unit,
    val onEnregistrer: () -> Unit,
    val onFermer: () -> Unit,
)

/**
 * La feuille « Dernières prises » (prototype si-besoin-espacement, variante B), par-dessus l'accueil et la barre du bas : une
 * carte par prise « si besoin », avec son heure et sa dose, et un seul « Enregistrer ». Rien ne change avant.
 */
@Composable
fun DernieresPrisesFeuille(etat: DernieresPrisesEtat, gestes: GestesDernieresPrises) {
    FeuilleDuBas(etat.titre, gestes.onFermer, avantTitre = { Rond(RondFrise.SI_BESOIN, affichee = false) }) {
        // l'ombre déborde des cartes, et la colonne qui défile la rognerait
        Column(Modifier.padding(start = 3.dp, end = 6.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            etat.cartes.forEachIndexed { i, c -> Carte(c, gestes, graine = i) }
        }
        if (etat.enregistrable) {
            BoutonEncre("Enregistrer", gestes.onEnregistrer, Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp))
        } else {
            BoutonPetit("Fermer", gestes.onFermer, Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp, bottom = 6.dp))
        }
    }
}

@Composable
private fun Carte(c: CartePrise, gestes: GestesDernieresPrises, graine: Int) {
    val nom = c.tuile.nom
    Column(
        Modifier
            .fillMaxWidth()
            .encre(if (c.annulee) Couleurs.Papier else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = graine)
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = if (c.reglage == null) 4.dp else 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DessinDeLaDose(c.tuile.silhouette, c.tuile.aspect, c.tuile.dessin, 28.dp)
            Column(Modifier.weight(1f)) {
                Texte(
                    nom,
                    Typo.small.copy(
                        fontWeight = FontWeight(750),
                        letterSpacing = Typo.item.letterSpacing,
                        textDecoration = if (c.annulee) TextDecoration.LineThrough else null,
                    ),
                    maxLignes = 2,
                )
                c.precision?.let { Texte(it, Typo.handXs) }
            }
            if (!c.figee) {
                BoutonLien(
                    if (c.annulee) "Garder" else "Supprimer",
                    { gestes.onBasculerAnnulation(c.prise) },
                    Modifier.widthIn(min = 48.dp),
                    description = if (c.annulee) "Garder la prise de $nom" else "Supprimer la prise de $nom",
                    style = if (c.annulee) Typo.label else Typo.label.copy(color = Couleurs.RougeTexte),
                )
            }
        }
        c.reglage?.let { Reglages(c.prise, nom, it, gestes) }
    }
}

/** L'heure à gauche et la dose à droite, chacune entre - et + ; la dose passe dessous si le texte agrandi ne laisse plus la place. */
@Composable
private fun Reglages(prise: PriseId, nom: String, r: ReglagePrise, gestes: GestesDernieresPrises) {
    val valeur = Typo.handLg.copy(textAlign = TextAlign.Center)
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            BoutonRond(R.drawable.ic_minus, "5 minutes plus tôt, $nom", r.peutPlusTot, { gestes.onPlusTot(prise) })
            Column(
                Modifier.widthIn(min = 52.dp).clearAndSetSemantics {
                    contentDescription = listOfNotNull(r.jour, r.heure).joinToString(" ")
                    liveRegion = LiveRegionMode.Polite
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                r.jour?.let { Texte(it, Typo.handXs, maxLignes = 1) }
                Texte(r.heure, valeur, maxLignes = 1)
            }
            BoutonRond(R.drawable.ic_plus, "5 minutes plus tard, $nom", r.peutPlusTard, { gestes.onPlusTard(prise) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            BoutonRond(R.drawable.ic_minus, "Moins de $nom", r.peutMoins, { gestes.onMoins(prise) })
            Texte(
                r.dose,
                valeur,
                Modifier.widthIn(min = 28.dp).clearAndSetSemantics {
                    contentDescription = r.doseEnMots
                    liveRegion = LiveRegionMode.Polite
                },
                maxLignes = 1,
            )
            BoutonRond(R.drawable.ic_plus, "Plus de $nom", r.peutPlus, { gestes.onPlus(prise) })
        }
    }
}
