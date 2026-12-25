package app.mediplanner.ui.alarme

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.ID_ESSAI
import app.mediplanner.core.PriseId
import app.mediplanner.ui.accueil.EtatPastille
import app.mediplanner.ui.accueil.Etiquette
import app.mediplanner.ui.accueil.Humeur
import app.mediplanner.ui.accueil.TuileEtat
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.EtiquetteEtat
import app.mediplanner.ui.composants.Pastille
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.dessins.DessinDeLaDose
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Shantell
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre

/**
 * L'alarme plein écran, par-dessus l'écran verrouillé (DESIGN.md, Alarme plein écran). Sans état : tout vient de [etat].
 * [onNoter] : la pastille d'une prise maintenue ; [onOuvrir] : un cartouche touché, pour déverrouiller et décocher ;
 * [onReporter] : le bouton du bas, qui ferme l'alarme si c'est un essai.
 */
@Composable
fun AlarmeEcran(etat: AlarmeEtat, onNoter: (PriseId) -> Unit, onOuvrir: (PriseId) -> Unit, onReporter: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .background(Couleurs.Corail)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // les cartouches défilent s'il le faut ; « Reporter » reste sous le pouce
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 26.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Texte(etat.heure, Typo.horloge, Modifier.semantics { heading() }, maxLignes = 1)
            etat.essai?.let { BandeauEssai(it) }
            etat.titre?.let { Texte(it, Typo.hand, Modifier.padding(top = 6.dp)) }
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                etat.cartouches.forEachIndexed { i, c ->
                    key(c.prise) {
                        when (c) {
                            is CartoucheAlarme.EnAttente -> Cartouche(c, graine = i, { onNoter(c.prise) }, { onOuvrir(c.prise) })
                            is CartoucheAlarme.Reglee -> LigneReglee(c.texte, graine = i)
                        }
                    }
                }
            }
        }
        BoutonPetit(etat.reporter, onReporter, Modifier.fillMaxWidth())
        Texte(
            if (etat.essai == null) "Pas tout pris ? Touche une prise pour déverrouiller." else "Maintenir « pris » ferme aussi l'essai.",
            Typo.handSm.copy(textAlign = TextAlign.Center),
            Modifier.padding(top = 12.dp, bottom = 16.dp),
        )
    }
}

/** Pour ne jamais prendre l'essai pour une vraie prise à faire. */
@Composable
private fun BandeauEssai(texte: String) = Texte(
    texte,
    Typo.action.copy(textAlign = TextAlign.Center),
    Modifier
        .padding(top = 12.dp)
        .fillMaxWidth()
        .encre(Couleurs.Pervenche, Coins.Carte, Ombre.Petite, graine = 41)
        .padding(horizontal = 14.dp, vertical = 10.dp),
)

/** Une prise qui attend : à gauche, ce qu'il faut prendre, à toucher pour déverrouiller ; à droite, sa pastille. */
@Composable
private fun Cartouche(c: CartoucheAlarme.EnAttente, graine: Int, onNoter: () -> Unit, onOuvrir: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focus by interactions.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = graine).padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .anneauFocus(focus)
                .clickable(interactions, LocalIndication.current, role = Role.Button, onClickLabel = if (c.prise == ID_ESSAI) "fermer l'essai" else "déverrouiller pour dire ce que tu n'as pas pris", onClick = onOuvrir)
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // en grande police, l'étiquette passe à la ligne plutôt que d'être coupée
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texte(c.moment, Typo.action.copy(fontWeight = FontWeight(800)))
                Texte(c.heurePrevue, Typo.handSm)
                EtiquetteEtat(Etiquette.Retard(c.retard))
            }
            c.medicaments.forEach { Medicament(it) }
        }
        Pastille(
            etat = EtatPastille.A_NOTER,
            humeur = Humeur.INQUIETE,
            libelle = "pris",
            description = c.descriptionPastille,
            onNoter = onNoter,
            modifier = Modifier.padding(vertical = 8.dp),
            taille = 84.dp,
            // l'encre disparaîtrait sur l'ombre de la pastille
            jauge = Couleurs.Menthe,
            epaisseurJauge = 16f,
        )
    }
}

@Composable
private fun Medicament(m: TuileEtat) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DessinDeLaDose(m.silhouette, m.aspect, m.dessin, 28.dp)
        Column {
            Texte(m.nom, Typo.small.copy(fontWeight = FontWeight(750), letterSpacing = Typo.item.letterSpacing), maxLignes = 2)
            Texte(m.quantite, Typo.label.copy(fontFamily = Shantell, fontWeight = FontWeight(700), lineHeight = Typo.label.fontSize * 1.2f))
        }
    }
}

/** Une prise réglée pendant l'alarme : « Soir pris à 21h30 ». */
@Composable
private fun LigneReglee(texte: String, graine: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .encre(Couleurs.Menthe, Coins.Carte, Ombre.Moyenne, graine = graine)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp))
        Texte(texte, Typo.small.copy(fontWeight = FontWeight(750)))
    }
}
