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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.encre
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.LigneId
import app.mediplanner.core.PriseId
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.FormeEtiquette
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import app.mediplanner.ui.composants.BoutonIcone
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.Confirmation
import app.mediplanner.ui.composants.EtiquetteEtat
import app.mediplanner.ui.composants.Frise
import app.mediplanner.ui.composants.Pastille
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
    onBasculer: (LigneId) -> Unit,
    onNoter: () -> Unit,
    onModifier: () -> Unit,
    onChoisir: (PriseId) -> Unit,
    onBasculerJour: () -> Unit,
    onOrdonnances: () -> Unit,
    onReglages: () -> Unit,
    modifier: Modifier = Modifier,
    pret: Boolean = true,
    onFermerAnnonce: () -> Unit = {},
) {
    Box(modifier.fillMaxSize()) {
        if (!pret) {
            // première lecture des prises en cours : rien plutôt qu'un « aucune prise » qui clignote
        } else if (etat == null) {
            Column(Modifier.align(Alignment.Center).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Texte("Aucune prise prévue aujourd'hui.", Typo.hand.copy(textAlign = TextAlign.Center))
                LienOrdonnances(onOrdonnances, Modifier.padding(top = 16.dp))
            }
            AccesReglages(
                onReglages,
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 6.dp, end = 8.dp),
            )
        } else {
            Contenu(etat, onBasculer, onNoter, onChoisir, onBasculerJour, onOrdonnances, onReglages, onFermerAnnonce)
        }
        Confirmation(
            confirmation,
            onModifier,
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 12.dp),
            action = "Modifier",
        )
    }
}

@Composable
private fun Contenu(
    etat: AccueilEtat,
    onBasculer: (LigneId) -> Unit,
    onNoter: () -> Unit,
    onChoisir: (PriseId) -> Unit,
    onBasculerJour: () -> Unit,
    onOrdonnances: () -> Unit,
    onReglages: () -> Unit,
    onFermerAnnonce: () -> Unit,
) {
    val actives = etat.pastille.active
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
        etat.annonce?.let { Annonce(it, onFermerAnnonce, Modifier.padding(top = 6.dp)) }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Texte(etat.moment, Typo.display, Modifier.semantics { heading() })
                FlowRow(Modifier.padding(top = 6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Texte("${etat.heure} · ", Typo.hand)
                    EtiquetteEtat(etat.etiquette)
                }
                etat.puis?.let { puis ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Texte("puis ", Typo.handSm)
                        BoutonLien(puis.texte, { onChoisir(puis.prise) }, description = "puis ${puis.texte}, afficher", style = Typo.handSm, hauteurMin = 40.dp)
                    }
                }
                if (etat.avantLHeure) AvantLHeure(Modifier.padding(top = 6.dp))
            }
            Pastille(
                etat = etat.pastille,
                humeur = etat.humeur,
                libelle = etat.libellePastille,
                description = etat.descriptionPastille,
                onNoter = onNoter,
                taille = 126.dp,
            )
        }
        Tuiles(etat.tuiles, etat.descriptionTuiles, actives = actives, onBasculer = onBasculer, modifier = Modifier.padding(top = 12.dp))
        // la consigne tient sur une ligne juste au-dessus de la frise ; elle laisse sa place même quand elle ne sert plus
        Texte(
            if (actives) "Touche ce que tu n'as pas pris." else "",
            Typo.handSm,
            Modifier.fillMaxWidth().padding(top = 10.dp),
            maxLignes = 1,
        )
        Frise(etat.frise, onChoisir, onBasculerJour, Modifier.padding(top = 6.dp))
        LienOrdonnances(onOrdonnances, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
        // place pour la snackbar quand elle recouvre le bas
        Spacer(Modifier.height(72.dp))
    }
}

/** Sous l'heure d'une prise choisie avant l'heure : la noter maintenant coupe ses rappels. Cadre en pointillé, comme le prototype. */
@Composable
private fun AvantLHeure(modifier: Modifier = Modifier) {
    Texte(
        "Avant l'heure : pas de rappel pour celle-ci.",
        Typo.handSm,
        modifier
            .background(Couleurs.Papier, FormeEtiquette)
            .drawBehind {
                drawRoundRect(
                    Couleurs.Encre,
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Bandeau d'information pervenche : les prises créées après coup, annoncées une fois, jusqu'à « OK ». */
@Composable
private fun Annonce(texte: String, onFermer: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Pervenche, Coins.Carte, Ombre.Petite, graine = 17)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(texte, Typo.small, Modifier.weight(1f))
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onFermer)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Texte("OK", Typo.small.copy(fontWeight = FontWeight(800)))
        }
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
