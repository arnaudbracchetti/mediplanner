package app.mediplanner.ui.accueil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.composants.BoutonIcone
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.Confirmation
import app.mediplanner.ui.composants.EtiquetteEtat
import app.mediplanner.ui.composants.Frise
import app.mediplanner.ui.composants.Pastille
import app.mediplanner.ui.composants.SelecteurContenant
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.Tuiles
import app.mediplanner.ui.theme.Typo

/**
 * Écran Aujourd'hui (maquette de référence docs/design/maquettes/accueil.html), sans la barre du bas.
 * Sans état : tout vient de [etat], les gestes remontent par les callbacks.
 */
@Composable
fun AccueilEcran(
    etat: AccueilEtat?,
    confirmation: String?,
    onBasculer: (String) -> Unit,
    onNoter: () -> Unit,
    onAnnuler: () -> Unit,
    onOrdonnances: () -> Unit,
    onReglages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        if (etat == null) {
            Column(Modifier.align(Alignment.Center).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Texte("Aucune prise prévue aujourd'hui.", Typo.hand.copy(textAlign = TextAlign.Center))
                LienOrdonnances(onOrdonnances, Modifier.padding(top = 16.dp))
            }
            AccesReglages(
                onReglages,
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 6.dp, end = 8.dp),
            )
        } else {
            Contenu(etat, onBasculer, onNoter, onOrdonnances, onReglages)
        }
        Confirmation(
            confirmation,
            onAnnuler,
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun Contenu(
    etat: AccueilEtat,
    onBasculer: (String) -> Unit,
    onNoter: () -> Unit,
    onOrdonnances: () -> Unit,
    onReglages: () -> Unit,
) {
    val notee = etat.pastille.notee
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Texte(etat.date, Typo.action, Modifier.weight(1f))
            Texte(etat.resume, Typo.handSm)
            // l'icône est centrée dans sa cible de 48 dp : on la décale pour l'aligner sur la marge
            AccesReglages(onReglages, Modifier.offset(x = 12.dp))
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texte(etat.moment, Typo.display, Modifier.semantics { heading() })
                FlowRow(Modifier.padding(top = 6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Texte("${etat.heure} · ", Typo.hand)
                    EtiquetteEtat(etat.etiquette)
                }
                SelecteurContenant("Pilulier maison", onClick = {}, Modifier.padding(top = 10.dp))
            }
            Pastille(
                etat = etat.pastille,
                humeur = etat.humeur,
                libelle = etat.libellePastille,
                description = etat.descriptionPastille,
                onNoter = onNoter,
            )
        }
        Tuiles(etat.tuiles, etat.descriptionTuiles, actives = !notee, onBasculer = onBasculer, modifier = Modifier.padding(top = 16.dp))
        Texte(
            "Touche un médicament que tu n'as pas pris.",
            Typo.handSm.copy(textAlign = TextAlign.Center),
            Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Frise(etat.frise, Modifier.padding(top = 18.dp))
        LienOrdonnances(onOrdonnances, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
        // place pour la snackbar quand elle recouvre le bas
        Spacer(Modifier.height(72.dp))
    }
}

/** Accès aux réglages, discret, au bout de l'en-tête. */
@Composable
private fun AccesReglages(onClick: () -> Unit, modifier: Modifier = Modifier) =
    BoutonIcone(R.drawable.ic_settings, "Réglages", onClick, modifier)

/** Accès aux ordonnances, sous la frise : la saisie est rare, elle ne prend pas la place de la prise. */
@Composable
private fun LienOrdonnances(onClick: () -> Unit, modifier: Modifier = Modifier) =
    BoutonPetit("Mes ordonnances", onClick, modifier, icone = R.drawable.ic_doc)
