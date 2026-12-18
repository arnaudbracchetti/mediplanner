package app.mediplanner.ui.reglages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * Écran Réglages, ouvert depuis l'en-tête d'Aujourd'hui. Une section par réglage ; pour l'instant la seule
 * « Base médicaments ». Sans état : tout vient de [etat] (null tant que la base n'est pas lue) ; [onMettreAJour]
 * lance une vérification de la base.
 */
@Composable
fun ReglagesEcran(etat: ReglagesEtat?, onRetour: () -> Unit, onMettreAJour: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .background(Couleurs.Papier)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        BarreRetour("Réglages", onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() })
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (etat != null) SectionBase(etat.baseMedicaments, onMettreAJour)
        }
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
