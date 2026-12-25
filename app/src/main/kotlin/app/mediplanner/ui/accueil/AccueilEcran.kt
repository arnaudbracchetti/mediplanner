package app.mediplanner.ui.accueil

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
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
import app.mediplanner.core.FiabiliteRappels
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseId
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.FormeEtiquette
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import app.mediplanner.ui.composants.BoutonIcone
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.Confirmation
import app.mediplanner.ui.composants.EtiquetteEtat
import app.mediplanner.ui.composants.Frise
import app.mediplanner.ui.composants.GestesPetitesPastilles
import app.mediplanner.ui.composants.Pastille
import app.mediplanner.ui.composants.PetitesPastilles
import app.mediplanner.ui.composants.TEXTE_PETITES_DESSOUS
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.Tuiles
import app.mediplanner.ui.composants.deborder
import app.mediplanner.ui.theme.Typo

/**
 * Écran Aujourd'hui (maquette de référence docs/design/maquettes/accueil.html), sans la barre du bas.
 * Sans état : tout vient de [etat], les gestes remontent par les callbacks. [onOrdonnances] ne sert que sans aucune prise, les
 * ordonnances s'ouvrent sinon par l'onglet Pharmacie. [fiabilite] : bloqués, les rappels ont un bandeau qui ouvre les réglages ;
 * fragiles, seulement une pastille sur l'icône des réglages.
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
    gestesPetitesPastilles: GestesPetitesPastilles = GestesPetitesPastilles({}, {}),
    fiabilite: FiabiliteRappels = FiabiliteRappels.SURE,
) {
    Box(modifier.fillMaxSize()) {
        if (!pret) {
            // première lecture des prises en cours : rien plutôt qu'un « aucune prise » qui clignote
        } else if (etat == null) {
            // aucune prise aujourd'hui
            Column(Modifier.align(Alignment.Center).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Texte("Aucune prise prévue aujourd'hui.", Typo.hand.copy(textAlign = TextAlign.Center))
                // rien à prendre du tout : c'est ici qu'on vient saisir sa première ordonnance
                BoutonPetit("Mes ordonnances", onOrdonnances, Modifier.padding(top = 16.dp), icone = R.drawable.ic_doc)
            }
            Column(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars), horizontalAlignment = Alignment.End) {
                AccesReglages(onReglages, fiabilite, Modifier.padding(end = 8.dp).deborder(vertical = 10.dp))
                if (fiabilite == FiabiliteRappels.BLOQUEE) RappelsBloques(onReglages, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp))
            }
        } else {
            Contenu(etat, onBasculer, onNoter, onModifier, onChoisir, onJourPrecedent, onAujourdhui, onReglages, onFermerAnnonce, gestesPetitesPastilles, fiabilite)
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
    onReglages: () -> Unit,
    onFermerAnnonce: () -> Unit,
    gestesPetitesPastilles: GestesPetitesPastilles,
    fiabilite: FiabiliteRappels,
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
            AccesReglages(onReglages, fiabilite, Modifier.offset(x = 12.dp).deborder(vertical = 10.dp))
        }
        if (fiabilite == FiabiliteRappels.BLOQUEE) RappelsBloques(onReglages, Modifier.padding(top = 6.dp))
        etat.annonce?.let { Annonce(it, onFermerAnnonce, Modifier.padding(top = 6.dp)) }
        if (prise != null) {
            // une prise réglée se touche n'importe où pour la modifier, sauf sur une petite pastille
            val interactions = remember { MutableInteractionSource() }
            val focus by interactions.collectIsFocusedAsState()
            Column(
                if (!prise.pastille.notee) Modifier else Modifier
                    .anneauFocus(focus)
                    .clickable(interactions, indication = null, role = Role.Button, onClickLabel = "modifier") { onModifier(prise.id) },
            ) { BlocPrise(prise, etat.petitesPastilles, onBasculer, onNoter, onChoisir, gestesPetitesPastilles) }
            // la consigne tient sur une ligne juste au-dessus de la frise ; elle laisse sa place même quand elle ne sert plus
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Texte(if (actives) "Touche ce que tu n'as pas pris." else "", Typo.handSm, Modifier.weight(1f), maxLignes = 1)
                LienHier(etat.frise, onJourPrecedent)
            }
        } else {
            // il ne reste que des prises manquées : elles sont dans la frise. Sans tuiles, pas de consigne : « Hier » suit la phrase
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Texte("Rien à prendre pour l'instant.", Typo.hand, Modifier.weight(1f))
                LienHier(etat.frise, onJourPrecedent)
            }
            // « Hier » descend plus bas que la phrase : à plusieurs, la dernière colonne s'arrête avant lui
            PetitesPastilles(etat.petitesPastilles, gestesPetitesPastilles, libreADroite = 52.dp)
        }
        Frise(etat.frise, onChoisir, onModifier, onJourPrecedent, onAujourdhui, Modifier.padding(top = 6.dp).testTag("frise"))
        // place pour la snackbar quand elle recouvre le bas
        Spacer(Modifier.height(72.dp))
    }
}

/** « Hier », au bout de la ligne au-dessus de la frise d'aujourd'hui ; un jour passé, la frise porte ses propres liens. */
@Composable
private fun LienHier(frise: FriseEtat, onJourPrecedent: () -> Unit) {
    val texte = frise.precedent?.takeIf { !frise.passe } ?: return
    // le lien garde sa zone tactile de 48 dp sans pousser la frise sous la barre du bas
    BoutonLien(texte, onJourPrecedent, Modifier.widthIn(min = 48.dp).deborder(vertical = 14.dp), style = Typo.small, alignement = Alignment.CenterEnd)
}

/** La prise affichée : son moment, son heure, la pastille qui la note et ses médicaments en tuiles ; les petites pastilles « si besoin » sous le moment. */
@Composable
private fun BlocPrise(
    prise: PriseAffichee,
    petites: List<PetitePastille>,
    onBasculer: (LigneId) -> Unit,
    onNoter: () -> Unit,
    onChoisir: (PriseId) -> Unit,
    gestesPetitesPastilles: GestesPetitesPastilles,
) {
    // un texte agrandi ne laisse pas la place de trois noms à côté de la grande pastille : les petites passent dessous, sur toute la largeur
    val dessous = petites.size > 1 && LocalDensity.current.fontScale > TEXTE_PETITES_DESSOUS
    // la pastille a déjà du vide autour de son disque : 4 dp suffisent, et « Coucher », « pris à 22h45 » tient sans passer dessous
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            MomentEtHeure(prise)
            prise.puis?.let { puis ->
                LienPuis(puis, auDessusDesPetites = petites.isNotEmpty()) { onChoisir(puis.prise) }
            }
            if (prise.avantLHeure) AvantLHeure(if (petites.isEmpty()) Modifier.padding(top = 6.dp) else Modifier.padding(vertical = 2.dp))
            if (!dessous) PetitesPastilles(petites, gestesPetitesPastilles, libreADroite = 5.dp)
        }
        Pastille(
            etat = prise.pastille,
            humeur = prise.humeur,
            libelle = prise.libellePastille,
            description = prise.descriptionPastille,
            onNoter = onNoter,
            modifier = Modifier.width(126.dp),
            taille = 126.dp,
            // « Maintiens pour sauter (0/1) » déborde sous le disque au lieu de serrer l'en-tête ; un texte agrandi le met sur deux lignes
            debordLibelle = 14.dp,
        )
    }
    if (dessous) PetitesPastilles(petites, gestesPetitesPastilles, Modifier.padding(top = 4.dp))
    Tuiles(prise.tuiles, prise.descriptionTuiles, actives = prise.pastille.active, onBasculer = onBasculer, modifier = Modifier.padding(top = 12.dp))
}

/**
 * « puis Coucher 21h30 ». [auDessusDesPetites] : il garde ses 48 dp à toucher, mais il ne prend que la place de son texte et sa
 * zone monte sur le moment, qui ne se touche pas, au lieu de descendre sur les petites pastilles.
 */
@Composable
private fun LienPuis(puis: Puis, auDessusDesPetites: Boolean, onClick: () -> Unit) {
    val ligne = with(LocalDensity.current) { (Typo.handSm.fontSize * Typo.handSm.lineHeight.value).toDp() }
    val modifier = if (!auDessusDesPetites) Modifier else Modifier.deborder(haut = (46.dp - ligne).coerceAtLeast(0.dp), bas = (-6).dp)
    val alignement = if (auDessusDesPetites) Alignment.BottomStart else Alignment.CenterStart
    Row(modifier, verticalAlignment = if (auDessusDesPetites) Alignment.Bottom else Alignment.CenterVertically) {
        Texte("puis ", Typo.handSm)
        BoutonLien(puis.texte, onClick, description = "puis ${puis.texte}, afficher", style = Typo.handSm, alignement = alignement)
    }
}

/**
 * Le moment et, à sa droite, l'heure prévue avec l'écart dessous. S'il n'y a pas la place (texte du système agrandi), l'heure
 * et l'écart passent sous le moment, côte à côte ou l'un sous l'autre. L'ordre de lecture reste moment, heure, écart.
 */
@Composable
private fun MomentEtHeure(prise: PriseAffichee) {
    Layout(
        content = {
            // « Coucher » ne tient à côté de l'heure qu'en plus petit
            Texte(prise.moment, if (prise.moment == Moment.COUCHER.libelle) Typo.headline else Typo.display, Modifier.semantics { heading() })
            Texte(prise.heure, Typo.hand.copy(lineHeight = 1.15.em))
            EtiquetteEtat(prise.etiquette, serree = true)
        },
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

/** Bandeau orange : les rappels ne peuvent pas sonner. Le toucher n'importe où ouvre la section « Rappels », en haut des réglages. */
@Composable
private fun RappelsBloques(onCorriger: () -> Unit, modifier: Modifier = Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val focus by interactions.collectIsFocusedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .anneauFocus(focus)
            .encre(Couleurs.Orange, Coins.Carte, Ombre.Petite, graine = 37)
            .clickable(interactions, LocalIndication.current, role = Role.Button, onClick = onCorriger)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Texte(
            buildAnnotatedString {
                append("Les rappels ne peuvent pas sonner, ")
                withStyle(SpanStyle(fontWeight = FontWeight(800), textDecoration = TextDecoration.Underline)) { append("corriger") }
            },
            Typo.small,
        )
    }
}

/** Accès aux réglages, discret, au bout de l'en-tête ; une pastille orange « ! » quand un réglage des rappels est à revoir. */
@Composable
private fun AccesReglages(onClick: () -> Unit, fiabilite: FiabiliteRappels, modifier: Modifier = Modifier) {
    val aRevoir = fiabilite != FiabiliteRappels.SURE
    Box(modifier) {
        BoutonIcone(R.drawable.ic_settings, if (aRevoir) "Réglages, rappels à vérifier" else "Réglages", onClick)
        if (aRevoir) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 3.dp).size(18.dp)
                    .background(Couleurs.Orange, CircleShape).border(2.dp, Couleurs.Encre, CircleShape)
                    .clearAndSetSemantics { testTag = "pastille-reglages" }
                    .drawBehind {
                        // dessiné, pas écrit : il garde sa taille avec un texte agrandi
                        val x = size.width / 2
                        drawLine(Couleurs.Encre, Offset(x, size.height * .27f), Offset(x, size.height * .55f), 2.dp.toPx(), StrokeCap.Round)
                        drawCircle(Couleurs.Encre, 1.2.dp.toPx(), Offset(x, size.height * .73f))
                    },
            )
        }
    }
}
