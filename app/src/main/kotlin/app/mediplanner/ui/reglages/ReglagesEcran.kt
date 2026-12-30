package app.mediplanner.ui.reglages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonRond
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * Écran Réglages, ouvert depuis l'en-tête d'Aujourd'hui. Une section par réglage : « Rappels » ([rappels], gestes dans
 * [actionsRappels]), « Heures des prises » ([heures], null
 * tant qu'elles ne sont pas lues, gestes dans [actionsHeures]), « Stock », puis « Base médicaments ».
 * Sans état : tout vient de [etat] (null tant que les réglages ne sont pas lus) ; [onMettreAJour] lance une vérification
 * de la base, [onMoinsSeuil] et [onPlusSeuil] changent le seuil de couverture, [onMoinsHorizon] et [onPlusHorizon] l'horizon de
 * la liste pharmacie, [onBasculerRappels] active ou coupe les rappels de stock bas, [onBasculerBip] le bip au scan des boîtes.
 */
@Composable
fun ReglagesEcran(
    etat: ReglagesEtat?,
    onRetour: () -> Unit,
    onMettreAJour: () -> Unit,
    onMoinsSeuil: () -> Unit,
    onPlusSeuil: () -> Unit,
    onMoinsHorizon: () -> Unit,
    onPlusHorizon: () -> Unit,
    onBasculerRappels: () -> Unit,
    modifier: Modifier = Modifier,
    heures: SectionHeures? = null,
    actionsHeures: ActionsHeures = ActionsHeures(),
    rappels: SectionRappels? = null,
    actionsRappels: ActionsRappels = ActionsRappels(),
    onBasculerBip: () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxSize()
            .background(Couleurs.Papier)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        BarreRetour("Réglages", onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() })
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (rappels != null) SectionDesRappels(rappels, actionsRappels)
            if (heures != null) SectionHeuresDesMoments(heures, actionsHeures)
            if (etat != null) {
                SectionStock(etat.stock, onMoinsSeuil, onPlusSeuil, onMoinsHorizon, onPlusHorizon, onBasculerRappels, onBasculerBip)
                SectionBase(etat.baseMedicaments, onMettreAJour)
            }
        }
    }
}

@Composable
private fun SectionStock(
    section: SectionStock,
    onMoins: () -> Unit,
    onPlus: () -> Unit,
    onMoinsHorizon: () -> Unit,
    onPlusHorizon: () -> Unit,
    onBasculerRappels: () -> Unit,
    onBasculerBip: () -> Unit,
) {
    Texte("Stock", Typo.title, Modifier.padding(bottom = 10.dp).semantics { heading() })
    Reglage("Seuil de stock bas", "Seuil", "un jour", section.seuil, section.explication, section.moinsActif, section.plusActif, onMoins, onPlus, graine = 7)
    Reglage(
        "Horizon de la liste pharmacie", "Horizon", "5 jours", section.horizon, section.explicationHorizon,
        section.moinsHorizonActif, section.plusHorizonActif, onMoinsHorizon, onPlusHorizon, graine = 11,
    )
    ReglageInterrupteur("Rappels de stock bas", section.rappels, section.explicationRappels, onBasculerRappels, graine = 13)
    ReglageInterrupteur("Bip au scan des boîtes", section.bip, section.explicationBip, onBasculerBip, graine = 37)
}

/** Une carte de réglage tout ou rien : toute la carte bascule l'interrupteur, pervenche quand il est [actif]. */
@Composable
internal fun ReglageInterrupteur(titre: String, actif: Boolean, explication: String, onBasculer: () -> Unit, graine: Int, bas: Dp = 24.dp) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = bas)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine)
            .toggleable(value = actif, role = Role.Switch, onValueChange = { onBasculer() })
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Texte(titre, Typo.item, Modifier.weight(1f))
            Box(
                Modifier.size(width = 52.dp, height = 30.dp).encre(if (actif) Couleurs.Pervenche else Couleurs.Papier, Coins.Pilule, Ombre.Petite, graine = graine),
                contentAlignment = if (actif) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(Modifier.padding(horizontal = 5.dp).size(20.dp).background(if (actif) Couleurs.Blanc else Couleurs.Encre.copy(alpha = .35f), CircleShape))
            }
        }
        Texte(explication, Typo.small, Modifier.padding(top = 8.dp))
    }
}

/** Une carte de réglage en jours, avec ses boutons − et + qui la changent de [pas] (« un jour », « 5 jours »). */
@Composable
private fun Reglage(
    titre: String,
    nom: String,
    pas: String,
    valeur: String,
    explication: String,
    moinsActif: Boolean,
    plusActif: Boolean,
    onMoins: () -> Unit,
    onPlus: () -> Unit,
    graine: Int,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Texte(titre, Typo.item)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonRond(R.drawable.ic_minus, "$nom : $pas de moins", moinsActif, onMoins)
            Box(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "$nom : $valeur" }, contentAlignment = Alignment.Center) {
                Texte(valeur, Typo.handLg)
            }
            BoutonRond(R.drawable.ic_plus, "$nom : $pas de plus", plusActif, onPlus)
        }
        Texte(explication, Typo.small, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun SectionBase(section: SectionBaseMedicaments, onMettreAJour: () -> Unit) {
    Texte("Base médicaments", Typo.title, Modifier.padding(bottom = 10.dp).semantics { heading() })
    Column(
        Modifier
            .fillMaxWidth()
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = 3)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Texte(section.donnees, Typo.item)
        Texte(section.credit, Typo.small, Modifier.padding(top = 8.dp))
        Texte(section.licence, Typo.small, Modifier.padding(top = 4.dp))
    }
    Texte(section.derniereVerification, Typo.body, Modifier.padding(top = 16.dp))
    if (section.appliTropAncienne != null) {
        Texte(
            section.appliTropAncienne,
            Typo.body,
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .encre(Couleurs.JaunePastille, Coins.Carte, Ombre.Aucune, graine = 5)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
    BoutonPrincipal(section.bouton, onMettreAJour, Modifier.padding(top = 16.dp).fillMaxWidth(), actif = section.boutonActif)
    Box(Modifier.padding(top = 12.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (section.message != null) Texte(section.message, Typo.body)
    }
}
