package app.mediplanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mediplanner.ui.accueil.AccueilEcran
import app.mediplanner.ui.accueil.AccueilViewModel
import app.mediplanner.ui.accueil.Demo
import app.mediplanner.ui.composants.BarreNavigation
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Typo
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Heure locale du téléphone (ADR 0010). */
fun heureDuTelephone(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

@Composable
fun MediplannerApp() {
    var onglet by rememberSaveable { mutableStateOf(Onglet.AUJOURDHUI) }
    // Chaque onglet a son fond plein. Seul celui d'Aujourd'hui est défini dans DESIGN.md pour l'instant.
    val fond = if (onglet == Onglet.AUJOURDHUI) Couleurs.JaunePastille else Couleurs.Papier
    Column(Modifier.fillMaxSize().background(fond)) {
        Box(Modifier.weight(1f)) {
            when (onglet) {
                Onglet.AUJOURDHUI -> Accueil()
                else -> EcranProvisoire(onglet.libelle)
            }
        }
        BarreNavigation(onglet, fond, Demo.LIGNES_EN_STOCK_BAS, onChoisir = { onglet = it })
    }
}

@Composable
private fun Accueil() {
    val vm = viewModel { AccueilViewModel(::heureDuTelephone, Demo.journee(heureDuTelephone().date)) }
    val etat by vm.etat.collectAsStateWithLifecycle()
    val confirmation by vm.confirmation.collectAsStateWithLifecycle()
    AccueilEcran(etat, confirmation, vm::basculer, vm::noter, vm::annuler)
}

@Composable
private fun EcranProvisoire(titre: String) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(20.dp)) {
        Texte(titre, Typo.headline)
        Texte("Bientôt ici.", Typo.handSm, Modifier.padding(top = 8.dp))
    }
}
