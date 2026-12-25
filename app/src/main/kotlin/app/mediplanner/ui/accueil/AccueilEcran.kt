package app.mediplanner.ui.accueil

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.anneauFocus
import app.mediplanner.ui.theme.encre
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import app.mediplanner.ui.composants.serre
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
    onModifierNotee: () -> Unit,
    onModifier: (PriseId) -> Unit,
    onChoisir: (PriseId) -> Unit,
    onJourPrecedent: () -> Unit,
    onAujourdhui: () -> Unit,
    onOrdonnances: () -> Unit,
    onReglages: () -> Unit,
    modifier: Modifier = Modifier,
    pret: Boolean = true,
    onFermerAnnonce: () -> Unit = {},
    onSiBesoin: () -> Unit = {},
    onDernieresPrises: (List<PriseId>) -> Unit = {},
) {
    Box(modifier.fillMaxSize()) {
        if (!pret) {
            // première lecture des prises en cours : rien plutôt qu'un « aucune prise » qui clignote
        } else if (etat == null) {
            // aucune prise aujourd'hui
            Column(Modifier.align(Alignment.Center).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Texte("Aucune prise prévue aujourd'hui.", Typo.hand.copy(textAlign = TextAlign.Center))
                LienOrdonnances(onOrdonnances, Modifier.padding(top = 16.dp))
            }
            AccesReglages(
                onReglages,
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(end = 8.dp).serre(10.dp),
            )
        } else {
            Contenu(etat, onBasculer, onNoter, onModifier, onChoisir, onJourPrecedent, onAujourdhui, onOrdonnances, onReglages, onFermerAnnonce, onSiBesoin, onDernieresPrises)
        }
        Confirmation(
            confirmation,
            onModifierNotee,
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
    onModifier: (PriseId) -> Unit,
    onChoisir: (PriseId) -> Unit,
    onJourPrecedent: () -> Unit,
    onAujourdhui: () -> Unit,
    onOrdonnances: () -> Unit,
    onReglages: () -> Unit,
    onFermerAnnonce: () -> Unit,
    onSiBesoin: () -> Unit,
    onDernieresPrises: (List<PriseId>) -> Unit,
) {
    val prise = etat.prise
    val actives = prise?.pastille?.active == true
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Texte(etat.date, Typo.action, Modifier.weight(1f))
            Texte(etat.resume, Typo.handSm)
            // l'icône est centrée dans sa cible de 48 dp : on la décale pour l'aligner sur la marge, et la cible déborde de la
            // ligne pour ne pas prendre de hauteur
            AccesReglages(onReglages, Modifier.offset(x = 12.dp).serre(10.dp))
        }
        etat.annonce?.let { Annonce(it, onFermerAnnonce, Modifier.padding(top = 6.dp)) }
        if (prise != null) {
            // une prise réglée se touche n'importe où pour la modifier
            val interactions = remember { MutableInteractionSource() }
            val focus by interactions.collectIsFocusedAsState()
            Column(
                if (!prise.pastille.notee) Modifier else Modifier
                    .anneauFocus(focus)
                    .clickable(interactions, indication = null, role = Role.Button, onClickLabel = "modifier") { onModifier(prise.id) },
            ) { BlocPrise(prise, onBasculer, onNoter, onChoisir) }
        } else {
            // il ne reste que des prises manquées : elles sont dans la frise
            Texte("Rien à prendre pour l'instant.", Typo.hand, Modifier.padding(top = 24.dp, bottom = 12.dp))
        }
        // la consigne tient sur une ligne juste au-dessus de la frise ; elle laisse sa place même quand elle ne sert plus
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(if (actives) "Touche ce que tu n'as pas pris." else "", Typo.handSm, Modifier.weight(1f), maxLignes = 1)
            // le lien garde sa zone tactile de 48 dp sans pousser la frise sous la barre du bas
            if (etat.siBesoin) BoutonLien("+ Si besoin", onSiBesoin, Modifier.serre(14.dp), description = "Noter une prise si besoin", style = Typo.small)
        }
        Frise(etat.frise, onChoisir, onModifier, onJourPrecedent, onAujourdhui, onDernieresPrises, Modifier.padding(top = 6.dp))
        LienOrdonnances(onOrdonnances, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
        // place pour la snackbar quand elle recouvre le bas
        Spacer(Modifier.height(72.dp))
    }
}

/** La prise affichée : son moment, son heure, la pastille qui la note et ses médicaments en tuiles. */
@Composable
private fun BlocPrise(prise: PriseAffichee, onBasculer: (LigneId) -> Unit, onNoter: () -> Unit, onChoisir: (PriseId) -> Unit) {
    // la pastille a déjà du vide autour de son disque : 4 dp suffisent, et « Coucher », « pris à 22h45 » tient sans passer dessous
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            MomentEtHeure(prise)
            prise.puis?.let { puis ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Texte("puis ", Typo.handSm)
                    BoutonLien(puis.texte, { onChoisir(puis.prise) }, description = "puis ${puis.texte}, afficher", style = Typo.handSm)
                }
            }
            if (prise.avantLHeure) AvantLHeure(Modifier.padding(top = 6.dp))
        }
        Pastille(
            etat = prise.pastille,
            humeur = prise.humeur,
            libelle = prise.libellePastille,
            description = prise.descriptionPastille,
            onNoter = onNoter,
            // un texte agrandi met « Maintiens pour sauter (0/1) » sur deux lignes au lieu d'écraser l'en-tête
            modifier = Modifier.widthIn(max = 160.dp),
            taille = 126.dp,
        )
    }
    Tuiles(prise.tuiles, prise.descriptionTuiles, actives = prise.pastille.active, onBasculer = onBasculer, modifier = Modifier.padding(top = 12.dp))
}

/**
 * Le moment et, à sa droite, l'heure prévue avec l'écart dessous. S'il n'y a pas la place (texte du système agrandi), l'heure
 * et l'écart passent sous le moment, côte à côte ou l'un sous l'autre. L'ordre de lecture reste moment, heure, écart.
 */
@Composable
private fun MomentEtHeure(prise: PriseAffichee, modifier: Modifier = Modifier) {
    Layout(
        content = {
            // « Coucher » ne tient à côté de l'heure qu'en plus petit
            Texte(prise.moment, if (prise.moment.length > 6) Typo.headline else Typo.display, Modifier.semantics { heading() })
            Texte(prise.heure, Typo.hand.copy(lineHeight = 1.15.em))
            EtiquetteEtat(prise.etiquette, serree = true)
        },
        modifier = modifier,
    ) { mesurables, contraintes ->
        val libres = contraintes.copy(minWidth = 0, minHeight = 0)
        val textes = mesurables.map { it.measure(libres) }
        val moment = textes.first()
        val reste = textes.drop(1)
        val largeurReste = reste.maxOf { it.width }
        val place = contraintes.maxWidth - moment.width - largeurReste
        if (place >= 4.dp.roundToPx()) {
            val x = moment.width + place.coerceAtMost(8.dp.roundToPx())
            val interligne = 1.dp.roundToPx()
            val hauteurReste = reste.sumOf { it.height } + interligne * (reste.size - 1)
            val hauteur = maxOf(moment.height, hauteurReste)
            layout(contraintes.maxWidth, hauteur) {
                moment.placeRelative(0, (hauteur - moment.height) / 2)
                var y = (hauteur - hauteurReste) / 2
                reste.forEach { it.placeRelative(x, y); y += it.height + interligne }
            }
        } else {
            val ecart = 8.dp.roundToPx()
            val haut = moment.height + 4.dp.roundToPx()
            val coteACote = reste.sumOf { it.width } + ecart * (reste.size - 1) <= contraintes.maxWidth
            val hauteurReste = if (coteACote) reste.maxOf { it.height } else reste.sumOf { it.height }
            layout(contraintes.maxWidth, haut + hauteurReste) {
                moment.placeRelative(0, 0)
                var x = 0
                var y = haut
                reste.forEach {
                    if (coteACote) {
                        it.placeRelative(x, haut + (hauteurReste - it.height) / 2)
                        x += it.width + ecart
                    } else {
                        it.placeRelative(0, y)
                        y += it.height
                    }
                }
            }
        }
    }
}

/** Sous l'heure d'une prise choisie avant l'heure : la noter maintenant coupe ses rappels. Cadre en pointillé, comme le prototype. */
@Composable
private fun AvantLHeure(modifier: Modifier = Modifier) {
    Texte(
        "Avant l'heure, sans rappel",
        Typo.handXs,
        modifier
            .background(Couleurs.Papier, FormeEtiquette)
            .drawBehind {
                drawRoundRect(
                    Couleurs.Encre,
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .padding(horizontal = 5.dp, vertical = 2.dp),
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
        BoutonLien("OK", onFermer, Modifier.widthIn(min = 48.dp), description = "OK, fermer l'annonce", style = Typo.small.copy(fontWeight = FontWeight(800)))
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
