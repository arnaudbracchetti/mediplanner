package app.mediplanner.ui.ordonnances

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.Duree
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Demarrage
import app.mediplanner.core.EntreeMedicament
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.ui.composants.AutocollantOrdonnance
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BarreRetourModifiable
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.RangeeSegments
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.BoutonRond
import app.mediplanner.ui.composants.Filet
import app.mediplanner.ui.composants.PanneauChamps
import app.mediplanner.ui.composants.RangeeDate
import app.mediplanner.ui.composants.RangeeTexte
import app.mediplanner.ui.composants.ChampTexte
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import app.mediplanner.core.Quantite
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
import app.mediplanner.ui.composants.BoutonValeur
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.OptionFeuille
import app.mediplanner.ui.composants.PiluleChoix
import kotlinx.datetime.DayOfWeek

/** Écran secondaire : barre de retour, contenu qui défile, action principale fixe en bas. */
@Composable
private fun Page(
    titre: String,
    onRetour: () -> Unit,
    action: (@Composable () -> Unit)? = null,
    sousTitre: String? = null,
    barre: @Composable () -> Unit = {
        BarreRetour(titre, onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() }, sousTitre)
    },
    contenu: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        barre()
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            content = contenu,
        )
        if (action != null) Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) { action() }
    }
}

/** Carte blanche d'une ligne : libellé et posologie manuscrite. */
@Composable
private fun CarteLigne(ligne: LigneEtat, graine: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Texte(ligne.libelle, Typo.item)
        Texte(ligne.posologie, Typo.handSm, Modifier.padding(top = 2.dp))
    }
}

/**
 * Liste des ordonnances actives et en attente. Chaque carte porte un tampon de couleur qui dit son état ;
 * une ordonnance en attente est empilée sous celle qu'elle remplace. Les archivées sont derrière le bouton
 * « Archives » de l'en-tête, qui n'apparaît que s'il y en a.
 */
@Composable
fun ListeOrdonnancesEcran(
    etat: ListeOrdonnancesEtat,
    onNouvelle: () -> Unit,
    onOuvrir: (OrdonnanceId) -> Unit,
    onArchives: () -> Unit,
    onRetour: () -> Unit,
) = Page(
    "Ordonnances",
    onRetour,
    action = { BoutonPrincipal("Nouvelle ordonnance", onNouvelle, Modifier.fillMaxWidth()) },
    barre = {
        Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BarreRetour("Ordonnances", onRetour, Modifier.weight(1f).semantics { heading() })
            if (etat.archivees > 0) BoutonArchives(etat.archivees, onArchives)
        }
    },
) {
    if (etat.cartes.isEmpty()) {
        Texte(
            if (etat.archivees == 0) "Aucune ordonnance pour l'instant. Saisis la première pour que l'appli connaisse ton traitement."
            else "Aucune ordonnance en cours. Les anciennes sont dans les archives.",
            Typo.hand,
            Modifier.padding(top = 8.dp),
        )
    }
    etat.cartes.forEachIndexed { i, carte ->
        val suivante = carte.suivante
        if (suivante == null) {
            CarteListe(carte, i, onOuvrir, Modifier.padding(bottom = 18.dp))
        } else {
            Box(Modifier.padding(bottom = 22.dp)) {
                Column {
                    CarteListe(carte, i, onOuvrir)
                    CarteSuivanteListe(suivante, i, onOuvrir)
                }
                FlecheSuivante(Modifier.align(Alignment.BottomStart).padding(start = 2.dp, bottom = 30.dp))
            }
        }
    }
}

@Composable
private fun CarteListe(carte: CarteOrdonnance, graine: Int, onOuvrir: (OrdonnanceId) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine + 3)
            .clickable(role = Role.Button, onClickLabel = "Ouvrir l'ordonnance") { onOuvrir(carte.id) },
    ) {
        // le tampon ne prend que la place de la première ligne
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 13.dp)) {
            Texte(carte.prescripteur, Typo.item, Modifier.padding(end = 104.dp))
            Texte(carte.detail, Typo.label, Modifier.padding(top = 6.dp))
            Texte(carte.suite, Typo.handSm, Modifier.padding(top = 2.dp))
        }
        TamponEtat(carte.tampon, carte.texteTampon, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 10.dp))
    }
}

@Composable
private fun CarteSuivanteListe(suivante: CarteSuivante, graine: Int, onOuvrir: (OrdonnanceId) -> Unit) {
    Box(
        Modifier
            .padding(start = 22.dp)
            .offset(y = (-6).dp)
            .rotate(-1f)
            .fillMaxWidth()
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = graine + 11)
            .clickable(role = Role.Button, onClickLabel = "Ouvrir l'ordonnance en attente") { onOuvrir(suivante.id) },
    ) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Texte(suivante.titre, Typo.item, Modifier.padding(end = 104.dp))
            Texte(suivante.detail, Typo.label, Modifier.padding(top = 6.dp))
        }
        TamponEtat(Tampon.EN_ATTENTE, "en attente", Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 10.dp))
    }
}

/** Petite flèche dessinée qui va de l'ordonnance remplacée à celle en attente. */
@Composable
private fun FlecheSuivante(modifier: Modifier) {
    Box(
        modifier.size(width = 22.dp, height = 30.dp).drawBehind {
            val trait = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val x = size.width / 22f
            val y = size.height / 30f
            drawPath(Path().apply { moveTo(5 * x, 2 * y); cubicTo(5 * x, 11 * y, 6 * x, 18 * y, 16 * x, 22 * y) }, Couleurs.Encre, style = trait)
            drawPath(Path().apply { moveTo(11 * x, 17 * y); lineTo(16 * x, 22 * y); lineTo(10 * x, 25 * y) }, Couleurs.Encre, style = trait)
        },
    )
}

/** Tampon d'état, un peu de travers, en capitales manuscrites. En attente : fond blanc et contour en tirets. */
@Composable
private fun TamponEtat(tampon: Tampon, texte: String, modifier: Modifier = Modifier) {
    val (fond, angle) = when (tampon) {
        Tampon.EXPIREE -> Couleurs.Corail to -7f
        Tampon.BIENTOT -> Couleurs.Rose to 6f
        Tampon.RENOUVELEE -> Couleurs.Pervenche to 5f
        Tampon.EN_ATTENTE -> Couleurs.Blanc to 4f
        Tampon.ACTIVE -> Couleurs.Menthe to -4f
    }
    val tirets = tampon == Tampon.EN_ATTENTE
    Texte(
        texte.uppercase(),
        Typo.handTag.copy(fontSize = 11.sp, fontWeight = FontWeight(800)),
        maxLignes = 1,
        modifier = modifier
            .rotate(angle)
            .drawBehind {
                val forme = RoundRect(Rect(Offset.Zero, size), CornerRadius(7.dp.toPx()))
                val contour = Path().apply { addRoundRect(forme) }
                drawPath(contour, fond)
                drawPath(
                    contour,
                    Couleurs.Encre,
                    style = Stroke(2.5.dp.toPx(), pathEffect = if (tirets) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null),
                )
            }
            .padding(horizontal = 7.dp, vertical = 4.dp),
    )
}

/** Bouton « Archives » de l'en-tête : boîte dessinée, nombre d'archivées en pastille. */
@Composable
private fun BoutonArchives(nombre: Int, onClick: () -> Unit) {
    Column(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Archives, $nombre ordonnance${if (nombre > 1) "s" else ""}" }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Image(painterResource(R.drawable.ic_box), null, Modifier.padding(top = 6.dp, end = 10.dp).size(26.dp))
            Texte(
                "$nombre",
                Typo.handXs.copy(fontWeight = FontWeight(700)),
                Modifier
                    .align(Alignment.TopEnd)
                    .background(Couleurs.Blanc, RoundedCornerShape(50))
                    .border(2.dp, Couleurs.Encre, RoundedCornerShape(50))
                    .padding(horizontal = 5.dp),
            )
        }
        Texte("Archives", Typo.caption)
    }
}

/** Les ordonnances archivées, par année, avec une recherche par médecin ou par médicament. */
@Composable
fun ArchivesEcran(
    annees: List<AnneeArchives>,
    total: Int,
    recherche: String,
    onRecherche: (String) -> Unit,
    onOuvrir: (OrdonnanceId) -> Unit,
    onRetour: () -> Unit,
) = Page("Archives", onRetour, sousTitre = "$total ordonnance${if (total > 1) "s" else ""} terminée${if (total > 1) "s" else ""}") {
    ChampTexte("Chercher", recherche, onRecherche, Modifier.padding(bottom = 16.dp), indication = "Médecin, médicament…")
    if (annees.isEmpty()) Texte("Aucune ordonnance archivée ne correspond.", Typo.hand)
    annees.forEach { annee ->
        Texte("${annee.annee}", Typo.handLg, Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() })
        annee.lignes.forEach { ligne ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClickLabel = "Ouvrir l'ordonnance") { onOuvrir(ligne.id) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Texte(ligne.prescripteur, Typo.action)
                    Texte(ligne.detail, Typo.label)
                }
                Texte(ligne.fin, Typo.handXs, Modifier.widthIn(max = 124.dp))
            }
            Filet()
        }
    }
}

/**
 * « Prolonger » sur la fiche d'une ponctuelle archivée à la fin de sa durée : la durée [proposee] à l'ouverture de la feuille,
 * l'[etat] de la feuille pour une durée, et le geste.
 */
class ProlongerFiche(val proposee: Duree, val etat: (Duree) -> ProlongerEtat, val onProlonger: (Duree) -> Unit)

/**
 * Fiche d'une ordonnance. Active : « Modifier » et « Archiver ». En attente : « Commencer », « Modifier », et « Supprimer »
 * après confirmation. Archivée : lecture seule. Archiver et Commencer n'ont pas de confirmation : pendant 24 h, le bandeau
 * du geste propose de l'annuler, ou de prolonger une ponctuelle arrivée au bout de sa durée (ADR 0019).
 * [erreur] : la commande n'a pas pu être enregistrée. [information] : les boîtes passées sans question sur l'ordonnance qui
 * vient de commencer.
 */
@Composable
fun FicheOrdonnanceEcran(
    etat: FicheOrdonnanceEtat,
    erreur: String?,
    onModifier: () -> Unit,
    onArchiver: () -> Unit,
    onRetour: () -> Unit,
    onCommencer: () -> Unit = {},
    onSupprimer: () -> Unit = {},
    suppressionInitiale: Boolean = false,
    information: String? = null,
    onRenouveler: () -> Unit = {},
    onVoirNouvelle: (OrdonnanceId) -> Unit = {},
    onAnnulerGeste: () -> Unit = {},
    prolonger: ProlongerFiche? = null,
    feuilleProlongerInitiale: Boolean = false,
) {
    var suppression by rememberSaveable { mutableStateOf(suppressionInitiale) }
    var feuilleProlonger by rememberSaveable { mutableStateOf(feuilleProlongerInitiale) }
    Box(Modifier.fillMaxSize()) {
        Page(
            etat.prescripteur,
            onRetour,
            action = if (!etat.peutArchiver && !etat.peutModifier && !etat.peutCommencer) null else {
                {
                    if (erreur != null) {
                        Texte(erreur, Typo.handSm.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(bottom = 8.dp))
                    }
                    val archiver = onArchiver
                    val nouvelle = etat.nouvelle
                    if (etat.peutCommencer) {
                        BoutonPrincipal("Commencer", onCommencer, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                        if (etat.peutModifier) BoutonPetit("Modifier", onModifier, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                    } else if (etat.peutModifier && etat.peutArchiver && etat.renouveler != Renouveler.AUCUN) {
                        // l'action principale suit l'état de l'ordonnance, les deux autres passent côte à côte dessous
                        when {
                            etat.renouveler == Renouveler.CONSEILLE -> {
                                BoutonPrincipal("Renouveler", onRenouveler, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                                DeuxBoutons("Modifier", onModifier, "Archiver", archiver)
                            }
                            etat.renouveler == Renouveler.DEJA_FAIT && nouvelle != null -> {
                                BoutonPrincipal("Voir la nouvelle", { onVoirNouvelle(nouvelle) }, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                                DeuxBoutons("Modifier", onModifier, "Archiver", archiver)
                            }
                            else -> {
                                BoutonPrincipal("Modifier", onModifier, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                                DeuxBoutons("Renouveler", onRenouveler, "Archiver", archiver)
                            }
                        }
                    } else {
                        if (etat.peutModifier) BoutonPrincipal("Modifier", onModifier, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                        if (etat.peutArchiver) BoutonPetit("Archiver", archiver, Modifier.fillMaxWidth())
                    }
                    if (etat.peutSupprimer) BoutonPetit("Supprimer", { suppression = true }, Modifier.fillMaxWidth())
                }
            },
        ) {
            information?.let { Texte(it, Typo.hand, Modifier.padding(bottom = 16.dp)) }
            Texte(etat.detail, Typo.body)
            Texte(etat.validite, Typo.handSm, Modifier.padding(top = 4.dp))
            Texte(etat.statut, Typo.handSm, Modifier.padding(top = 2.dp, bottom = if (etat.remplace == null) 20.dp else 2.dp))
            etat.remplace?.let { Texte(it, Typo.handSm, Modifier.padding(bottom = 20.dp)) }
            etat.geste?.let { g ->
                val action = when (g.action) {
                    ActionGeste.ANNULER -> onAnnulerGeste
                    ActionGeste.PROLONGER -> { { feuilleProlonger = true } }
                    null -> null
                }
                BandeauGeste(g, action, Modifier.fillMaxWidth().padding(bottom = 20.dp))
            }
            val bandeau = etat.bandeauRenouveler
            val renouvelee = etat.renouvelee
            when {
                bandeau != null -> AutocollantOrdonnance(
                    bandeau.titre,
                    bandeau.texte,
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                        .clickable(role = Role.Button, onClickLabel = "Renouveler l'ordonnance", onClick = onRenouveler),
                    graine = 9,
                    fleche = true,
                )
                renouvelee != null -> BandeauRenouvelee(renouvelee, Modifier.fillMaxWidth().padding(bottom = 20.dp))
                else -> etat.alerte?.let { AutocollantOrdonnance(it.titre, it.texte, Modifier.fillMaxWidth().padding(bottom = 20.dp), graine = 9) }
            }
            Texte("Médicaments", Typo.title, Modifier.padding(bottom = 12.dp).semantics { heading() })
            etat.lignes.forEachIndexed { i, ligne -> CarteLigne(ligne, i) }
        }
        if (suppression && etat.peutSupprimer) {
            val fermer = { suppression = false }
            Confirmation(etat.confirmationSuppression, etat.consequenceSuppression, "Supprimer l'ordonnance", fermer) { fermer(); onSupprimer() }
        }
        if (feuilleProlonger && prolonger != null && etat.geste?.action == ActionGeste.PROLONGER) {
            FeuilleProlonger(prolonger, onFermer = { feuilleProlonger = false })
        }
    }
}

/**
 * Bandeau pervenche d'une ordonnance archivée ou commencée depuis moins de 24 h : quand, jusqu'à quand on peut revenir
 * dessus, et le lien du geste ([action] null : démarrage figé par une prise notée).
 */
@Composable
private fun BandeauGeste(etat: GesteFicheEtat, action: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .encre(Couleurs.Pervenche, Coins.Carte, Ombre.Moyenne, graine = 9)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_doc), null, Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
            Texte(etat.titre, Typo.small.copy(fontWeight = FontWeight(750)))
            etat.texte?.let { Texte(it, Typo.small) }
        }
        if (etat.bouton != null && action != null) BoutonLien(etat.bouton, action)
    }
}

/** « Prolonger le traitement » : la nouvelle durée totale, au compteur, et le dernier jour qu'elle donne. */
@Composable
private fun FeuilleProlonger(prolonger: ProlongerFiche, onFermer: () -> Unit) {
    var nombre by rememberSaveable { mutableStateOf(prolonger.proposee.nombre) }
    val etat = prolonger.etat(prolonger.proposee.copy(nombre = nombre))
    FeuilleDuBas("Prolonger le traitement", onFermer) {
        Texte("Recopie la durée écrite par le médecin, comptée depuis la date de l'ordonnance.", Typo.body, Modifier.padding(bottom = 16.dp))
        Compteur("Durée du traitement", etat.compteur, "Un de plus", "Un de moins", { nombre++ }, { if (etat.compteur.moinsActif) nombre-- }, graine = 13)
        Texte(etat.jusqua, Typo.hand, Modifier.padding(top = 10.dp, bottom = 20.dp))
        BoutonEncre("Prolonger", { onFermer(); prolonger.onProlonger(etat.duree) }, Modifier.fillMaxWidth())
        BoutonPetit("Annuler", onFermer, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/** Deux petits boutons de même largeur, côte à côte, sous l'action principale de la fiche. */
@Composable
private fun DeuxBoutons(premier: String, onPremier: () -> Unit, second: String, onSecond: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BoutonPetit(premier, onPremier, Modifier.weight(1f))
        BoutonPetit(second, onSecond, Modifier.weight(1f))
    }
}

/** Bandeau pervenche d'une ordonnance déjà renouvelée : la nouvelle attend le passage en pharmacie. */
@Composable
private fun BandeauRenouvelee(etat: AlerteEtat, modifier: Modifier = Modifier) {
    Row(
        modifier
            .encre(Couleurs.Pervenche, Coins.Carte, Ombre.Moyenne, graine = 9)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.ic_pharma), null, Modifier.size(24.dp))
        Column {
            Texte(etat.titre, Typo.small.copy(fontWeight = FontWeight(750)))
            Texte(etat.texte, Typo.small)
        }
    }
}

@Composable
private fun Confirmation(titre: String, consequence: String, bouton: String, onFermer: () -> Unit, onConfirmer: () -> Unit) {
    FeuilleDuBas(titre, onFermer) {
        Texte(consequence, Typo.body, Modifier.padding(bottom = 20.dp))
        BoutonEncre(bouton, onConfirmer, Modifier.fillMaxWidth())
        BoutonPetit("Annuler", onFermer, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/**
 * En-tête de la saisie : nature, date, prescripteur et durée, puis les lignes.
 * La pilule de l'unité de durée ouvre une feuille du bas ; [feuilleUniteInitiale] sert aux captures.
 */
@Composable
fun SaisieEnTeteEcran(
    etat: SaisieEtat,
    date: LocalDate,
    onDate: (LocalDate) -> Unit,
    onPrescripteur: (String) -> Unit,
    onPonctuelle: (Boolean) -> Unit,
    onDuree: (String) -> Unit,
    onUniteDuree: (UniteDuree) -> Unit,
    onAjouterLigne: () -> Unit,
    onValider: () -> Unit,
    onRetour: () -> Unit,
    feuilleUniteInitiale: Boolean = false,
    remplacement: ActionsRemplacement = ActionsRemplacement({}, {}, {}),
    reprises: ActionsRevue = ActionsRevue({}, {}, {}, {}),
) {
    var feuilleUnite by rememberSaveable { mutableStateOf(feuilleUniteInitiale) }
    Box(Modifier.fillMaxSize()) {
        Page(
            etat.titre,
            onRetour,
            sousTitre = etat.sousTitre,
            action = {
                if (etat.aide != null) {
                    Texte(etat.aide, Typo.handSm.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(bottom = 8.dp))
                }
                BoutonPrincipal(etat.bouton, onValider, Modifier.fillMaxWidth(), actif = etat.peutValider)
            },
        ) {
            ChampsEnTete(etat, date, ActionsEnTete(onDate, onPrescripteur, onPonctuelle, onDuree, onUniteDuree), { feuilleUnite = true })
            val question = etat.question
            val lignesReprises = etat.reprises
            if (question != null) {
                QuestionRemplacement(question, remplacement)
            } else if (lignesReprises != null) {
                // depuis la fiche, le sous-titre nomme déjà l'ordonnance remplacée, qui ne se change pas
                if (etat.remplacementModifiable) {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texte(etat.remplace.orEmpty(), Typo.handSm, Modifier.weight(1f))
                        BoutonLien("Changer", remplacement.onChanger, description = "Changer l'ordonnance remplacée")
                    }
                }
                TitreLignes(reprises.onAjouter)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = 5)
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                ) {
                    lignesReprises.forEachIndexed { i, ligne ->
                        if (i > 0) Filet()
                        LigneRevue(ligne, { reprises.onModifier(i) }, { reprises.onRetirer(i) }, { reprises.onRemettre(i) })
                    }
                }
            } else {
                LignesSaisies(etat, onAjouterLigne)
            }
        }
        if (feuilleUnite) FeuilleUniteDuree(etat, onUniteDuree) { feuilleUnite = false }
    }
}

/** Ce que fait la question « Elle remplace laquelle ? » : choisir une ordonnance, « Aucune », puis « Changer » la réponse. */
class ActionsRemplacement(
    val onChoisir: (OrdonnanceId) -> Unit,
    val onAucune: () -> Unit,
    val onChanger: () -> Unit,
)

/** Une carte par ordonnance remplaçable, « Aucune, elle s'ajoute » en dernier. */
@Composable
private fun QuestionRemplacement(options: List<OptionRemplacement>, actions: ActionsRemplacement) {
    Texte("Elle remplace laquelle ?", Typo.title, Modifier.padding(top = 20.dp, bottom = 12.dp).semantics { heading() })
    options.forEachIndexed { i, option ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = i + 3)
                .clickable(role = Role.Button, onClickLabel = "Remplacer cette ordonnance") { actions.onChoisir(option.id) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Texte(option.prescripteur, Typo.item)
            Texte(option.detail, Typo.handSm, Modifier.padding(top = 2.dp))
        }
    }
    BoutonPetit("Aucune, elle s'ajoute", actions.onAucune, Modifier.fillMaxWidth())
}

/** Les lignes ajoutées à une ordonnance qui ne remplace rien. */
@Composable
private fun LignesSaisies(etat: SaisieEtat, onAjouterLigne: () -> Unit) {
    TitreLignes(onAjouterLigne)
    if (etat.lignes.isEmpty()) {
        Texte("Aucun médicament pour l'instant. Ajoute-les un par un, comme sur l'ordonnance.", Typo.handSm)
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = 5)
            .padding(horizontal = 14.dp, vertical = 2.dp),
    ) {
        etat.lignes.forEachIndexed { i, ligne ->
            if (i > 0) Filet()
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Texte(ligne.libelle, Typo.item)
                Texte(ligne.posologie, Typo.handSm, Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Ce que l'en-tête d'une ordonnance fait de chaque geste, à la saisie comme à la modification. */
class ActionsEnTete(
    val onDate: (LocalDate) -> Unit,
    val onPrescripteur: (String) -> Unit,
    val onPonctuelle: (Boolean) -> Unit,
    val onDuree: (String) -> Unit,
    val onUniteDuree: (UniteDuree) -> Unit,
)

/** Nature, date, prescripteur et durée, puis le dernier jour que donne la durée. La pilule de l'unité appelle [onChoisirUnite]. */
@Composable
private fun ChampsEnTete(etat: SaisieEtat, date: LocalDate, actions: ActionsEnTete, onChoisirUnite: () -> Unit) {
    PanneauChamps {
        if (etat.natureModifiable) {
            RangeeSegments("Nature", listOf("À renouveler", "Ponctuelle"), if (etat.ponctuelle) 1 else 0) { actions.onPonctuelle(it == 1) }
            Filet()
        }
        RangeeDate("Date", etat.date, date, date, actions.onDate, indication = "à saisir")
        Filet()
        RangeeTexte("Prescripteur", etat.prescripteur, actions.onPrescripteur, indication = "Dr Martin")
        Filet()
        RangeeTexte(etat.libelleDuree, etat.duree, actions.onDuree, indication = etat.indicationDuree, chiffres = true) {
            PiluleChoix(etat.uniteDuree, "Choisir l'unité de la durée", onChoisirUnite, Modifier.padding(vertical = 6.dp))
        }
    }
    if (etat.echeance != null) Texte(etat.echeance, Typo.handSm, Modifier.padding(start = 14.dp, top = 8.dp))
}

@Composable
private fun TitreLignes(onAjouter: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte("Médicaments", Typo.title, Modifier.weight(1f).semantics { heading() })
        BoutonPetit("Ajouter", onAjouter, icone = R.drawable.ic_plus)
    }
}

@Composable
private fun FeuilleUniteDuree(etat: SaisieEtat, onUniteDuree: (UniteDuree) -> Unit, onFermer: () -> Unit) {
    FeuilleDuBas("Durée en", onFermer) {
        etat.unitesDuree.forEach { option ->
            OptionFeuille(option.libelle, option.choisie, { onUniteDuree(option.unite); onFermer() })
        }
    }
}

/** Ce que la revue fait de « Ajouter », et de « Modifier », « Retirer » ou « Remettre » sur la ligne à cette position. */
class ActionsRevue(
    val onAjouter: () -> Unit,
    val onModifier: (Int) -> Unit,
    val onRetirer: (Int) -> Unit,
    val onRemettre: (Int) -> Unit,
)

/**
 * Modification d'une ordonnance active : l'en-tête comme à la saisie, puis la revue des lignes avec leur mention.
 * Une ligne retirée est barrée, avec « Remettre ». Rien ne change avant la validation du récapitulatif.
 */
@Composable
fun RevueEcran(
    etat: RevueEtat,
    date: LocalDate,
    enTete: ActionsEnTete,
    lignes: ActionsRevue,
    onContinuer: () -> Unit,
    onRetour: () -> Unit,
) {
    var feuilleUnite by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Page(
            "Modifier l'ordonnance",
            onRetour,
            sousTitre = etat.enTete.nature,
            action = {
                if (etat.aide != null) {
                    Texte(etat.aide, Typo.handSm.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(bottom = 8.dp))
                }
                BoutonPrincipal("Voir les changements", onContinuer, Modifier.fillMaxWidth(), actif = etat.peutContinuer)
            },
        ) {
            ChampsEnTete(etat.enTete, date, enTete, { feuilleUnite = true })
            TitreLignes(lignes.onAjouter)
            Column(
                Modifier
                    .fillMaxWidth()
                    .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = 5)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
            ) {
                etat.lignes.forEachIndexed { i, ligne ->
                    if (i > 0) Filet()
                    LigneRevue(ligne, { lignes.onModifier(i) }, { lignes.onRetirer(i) }, { lignes.onRemettre(i) })
                }
            }
        }
        if (feuilleUnite) FeuilleUniteDuree(etat.enTete, enTete.onUniteDuree) { feuilleUnite = false }
    }
}

@Composable
private fun LigneRevue(ligne: LigneRevueEtat, onModifier: () -> Unit, onRetirer: () -> Unit, onRemettre: () -> Unit) {
    val barre = if (ligne.barree) TextStyle(textDecoration = TextDecoration.LineThrough, color = Couleurs.Encre.copy(alpha = .5f)) else TextStyle()
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Texte(ligne.libelle, Typo.item.merge(barre), Modifier.weight(1f))
            Texte(ligne.mention, Typo.handTag, Modifier.padding(start = 8.dp))
        }
        Texte(ligne.posologie, Typo.handSm.merge(barre), Modifier.padding(top = 2.dp))
        if (ligne.changements != null) Texte(ligne.changements, Typo.handSm.copy(fontWeight = FontWeight(700)), Modifier.padding(top = 2.dp))
        // DESIGN.md : 8 dp entre deux cibles, ici élargis pour séparer les deux liens à l'œil
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (ligne.barree) {
                BoutonLien("Remettre", onRemettre, description = "Remettre ${ligne.libelle}")
            } else {
                BoutonLien("Modifier", onModifier, description = "Modifier ${ligne.libelle}")
                BoutonLien("Retirer", onRetirer, description = "Retirer ${ligne.libelle}")
            }
        }
    }
}

/**
 * Les seuls changements de la modification ou du renouvellement, puis le bouton de validation. [erreur] : l'enregistrement a échoué.
 * Pour un renouvellement ([RecapitulatifEtat.demarrage]), le bouton ouvre « Elle commence quand ? » : « Dès maintenant » par défaut,
 * ou « Quand j'aurai les médicaments » pour l'enregistrer en attente. [onValider] reçoit la réponse ([Demarrage.DES_MAINTENANT]
 * pour une modification). [demarrageInitial] et [choixInitial] servent aux captures.
 */
@Composable
fun RecapitulatifEcran(
    etat: RecapitulatifEtat,
    erreur: String?,
    onValider: (Demarrage) -> Unit,
    onRetour: () -> Unit,
    demarrageInitial: Boolean = false,
    choixInitial: Demarrage = Demarrage.DES_MAINTENANT,
) {
    var demarrage by rememberSaveable { mutableStateOf(demarrageInitial) }
    var choix by rememberSaveable { mutableStateOf(choixInitial) }
    Box(Modifier.fillMaxSize()) {
        ContenuRecapitulatif(etat, erreur, if (etat.demarrage) { { demarrage = true } } else { { onValider(Demarrage.DES_MAINTENANT) } }, onRetour)
        if (demarrage && etat.demarrage) {
            FeuilleDuBas("Elle commence quand ?", { demarrage = false }) {
                OptionFeuille("Dès maintenant", choix == Demarrage.DES_MAINTENANT, { choix = Demarrage.DES_MAINTENANT })
                OptionFeuille("Quand j'aurai les médicaments", choix == Demarrage.PLUS_TARD, { choix = Demarrage.PLUS_TARD }, Modifier.padding(bottom = 20.dp))
                BoutonEncre(
                    if (choix == Demarrage.DES_MAINTENANT) "Commencer" else "Enregistrer en attente",
                    { demarrage = false; onValider(choix) },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ContenuRecapitulatif(etat: RecapitulatifEtat, erreur: String?, onValider: () -> Unit, onRetour: () -> Unit) = Page(
    "Récapitulatif",
    onRetour,
    sousTitre = "seuls les changements",
    action = {
        if (erreur != null) Texte(erreur, Typo.handSm.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(bottom = 8.dp))
        BoutonPrincipal(etat.bouton, onValider, Modifier.fillMaxWidth())
    },
) {
    if (etat.enTete.isNotEmpty()) {
        Texte("Ordonnance", Typo.title, Modifier.padding(bottom = 12.dp).semantics { heading() })
        etat.enTete.forEach { Texte(it, Typo.hand, Modifier.padding(bottom = 6.dp)) }
        Spacer(Modifier.heightIn(min = 14.dp))
    }
    if (etat.lignes.isNotEmpty()) {
        Texte("Médicaments", Typo.title, Modifier.padding(bottom = 12.dp).semantics { heading() })
        etat.lignes.forEachIndexed { i, ligne -> CarteLigne(ligne, i) }
    }
    if (etat.sansChangement != null) Texte(etat.sansChangement, Typo.hand, Modifier.padding(bottom = 6.dp))
    if (etat.avertissement != null) {
        AutocollantOrdonnance("Attention", etat.avertissement, Modifier.fillMaxWidth().padding(top = 8.dp), graine = 9)
    }
}

/**
 * Une ligne ajoutée correspond à une ligne retirée pendant la modification, ou à une ligne reprise retirée pendant un renouvellement ([reprise]) :
 * la remettre garde son stock.
 */
@Composable
fun PropositionRemettre(onRemettre: () -> Unit, onNouvelle: () -> Unit, onFermer: () -> Unit, reprise: Boolean = false) {
    FeuilleDuBas("Ce médicament a été retiré", onFermer) {
        Texte(
            if (reprise) "Tu viens de le retirer des médicaments repris. Le remettre garde son stock, avec la posologie saisie."
            else "Tu viens de le retirer de l'ordonnance. Le remettre garde son stock et son historique, avec la posologie saisie.",
            Typo.body,
            Modifier.padding(bottom = 20.dp),
        )
        BoutonEncre("Remettre ce médicament", onRemettre, Modifier.fillMaxWidth())
        BoutonPetit("L'ajouter comme nouveau médicament", onNouvelle, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

/**
 * Le médicament qu'on ajoute est déjà sur une autre ordonnance active ([libelle] : la ligne de cette ordonnance).
 * Le choix mis en avant ne l'ajoute pas, pour ne pas compter deux fois le même médicament.
 */
@Composable
fun AvertissementDoublon(prescripteur: String, libelle: String, onNePasAjouter: () -> Unit, onAjouter: () -> Unit, onFermer: () -> Unit) {
    FeuilleDuBas("Déjà prescrit par le $prescripteur", onFermer) {
        Texte("Son ordonnance porte déjà « $libelle ». Si c'est le même médicament, l'ajouter ici le compterait deux fois.", Typo.body, Modifier.padding(bottom = 20.dp))
        BoutonEncre("C'est le même, ne pas l'ajouter", onNePasAjouter, Modifier.fillMaxWidth())
        BoutonPetit("L'ajouter quand même", onAjouter, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
fun RechercheEcran(
    texte: String,
    etat: RechercheEtat,
    onTaper: (String) -> Unit,
    onChoisir: (EntreeMedicament) -> Unit,
    onTelQuel: () -> Unit,
    onScanner: () -> Unit,
    onRetour: () -> Unit,
) = Page("Ajouter un médicament", onRetour) {
    ChampTexte(
        "Médicament",
        texte,
        onTaper,
        indication = "Nom tel qu'écrit sur l'ordonnance",
        // au retour d'un scan non reconnu, le clavier ne cache pas le message
        focusAuDemarrage = etat.message == null,
        onValider = onTelQuel,
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (etat.message != null) Texte(etat.message, Typo.hand, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        BoutonPetit("Scanner une boîte", onScanner, icone = R.drawable.ic_scan)
    }
    // DESIGN.md : 8 dp entre deux cibles
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        etat.resultats.forEach { r ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = { onChoisir(r.entree) })
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Texte(r.affichage, Typo.item)
                if (r.detail.isNotEmpty()) Texte(r.detail, Typo.caption.copy(color = Couleurs.Encre.copy(alpha = .6f)))
            }
        }
        if (etat.telQuel != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onTelQuel)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Texte(etat.telQuel, Typo.action)
            }
        }
    }
}

/**
 * Après le scan d'un produit d'un groupe générique ou d'une dénomination commune : choisir le nom écrit sur l'ordonnance,
 * le nom sans laboratoire en tête (le groupe ou la dénomination commune), puis les marques. Toucher un médicament le
 * sélectionne, le bouton principal valide.
 */
@Composable
fun SubstituablesEcran(
    etat: SubstituablesEtat,
    filtre: String,
    onFiltrer: (String) -> Unit,
    onSelectionner: (EntreeMedicament) -> Unit,
    onChoisir: () -> Unit,
    onRetour: () -> Unit,
) = Page(
    "Quel nom sur l'ordonnance ?",
    onRetour,
    sousTitre = etat.sousTitre,
    action = { BoutonPrincipal(etat.bouton, onChoisir, Modifier.fillMaxWidth(), actif = etat.peutChoisir) },
) {
    ChampTexte("Filtrer", filtre, onFiltrer, indication = "Nom, dosage ou laboratoire")
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        etat.options.forEachIndexed { i, o ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .encre(if (o.choisie) Couleurs.Citron else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = i + 11)
                    .clickable(role = Role.RadioButton, onClick = { onSelectionner(o.entree) })
                    .semantics { selected = o.choisie }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Texte(o.libelle, Typo.item)
                Texte(o.detail, Typo.handSm)
            }
        }
        if (etat.siVide != null) Texte(etat.siVide, Typo.handSm)
    }
}

/** Feuille ouverte sur l'écran de posologie : l'unité de ligne, le rythme, ou le choix fin d'un moment ([moment] null : par prise). */
sealed interface FeuillePosologie {
    data object Unite : FeuillePosologie
    data object Rythme : FeuillePosologie
    data class ChoixFin(val moment: Moment?) : FeuillePosologie
}

/** La feuille ouverte se garde à la rotation de l'écran, sous forme de texte. */
private val SauvegardeFeuille = Saver<FeuillePosologie?, String>(
    save = { f ->
        when (f) {
            null -> ""
            FeuillePosologie.Unite -> "unite"
            FeuillePosologie.Rythme -> "rythme"
            is FeuillePosologie.ChoixFin -> f.moment?.name ?: "prise"
        }
    },
    restore = { t ->
        when (t) {
            "" -> null
            "unite" -> FeuillePosologie.Unite
            "rythme" -> FeuillePosologie.Rythme
            "prise" -> FeuillePosologie.ChoixFin(null)
            else -> FeuillePosologie.ChoixFin(Moment.valueOf(t))
        }
    },
)

/** Ce que l'écran de posologie fait de chaque toucher sur le rythme et les compteurs du si besoin. */
class ActionsRythme(
    val onRythme: (ChoixRythme) -> Unit,
    val onJour: (DayOfWeek) -> Unit,
    val onPlusParPrise: () -> Unit,
    val onMoinsParPrise: () -> Unit,
    val onChoisirParPrise: (Quantite) -> Unit,
    val onPlusDelai: () -> Unit,
    val onMoinsDelai: () -> Unit,
    val onSeuil: (String) -> Unit,
    val onUniteSeuil: (UniteSeuil) -> Unit,
)

/**
 * Écran de posologie d'une ligne, variante « A repliée » (#7) : il tient sans défiler sur 360 × 780.
 * [choixFin] donne la feuille du choix fin d'un moment, ou du compteur par prise pour null ; [feuilleInitiale] sert aux captures.
 * Le rythme se replie dans une pilule ; en si besoin, les compteurs « par prise » et « espacer d'au moins » remplacent les 4 colonnes.
 */
@Composable
fun PosologieEcran(
    etat: PosologieEtat,
    choixFin: (Moment?) -> ChoixFinEtat,
    onLibelle: (String) -> Unit,
    onUnite: (UniteLigne) -> Unit,
    onPlus: (Moment) -> Unit,
    onMoins: (Moment) -> Unit,
    onChoisir: (Moment, Quantite) -> Unit,
    rythme: ActionsRythme,
    onAjouter: () -> Unit,
    onRetour: () -> Unit,
    feuilleInitiale: FeuillePosologie? = null,
) {
    var feuille by rememberSaveable(stateSaver = SauvegardeFeuille) { mutableStateOf(feuilleInitiale) }
    Box(Modifier.fillMaxSize()) {
        Page(
            etat.libelle,
            onRetour,
            action = { BoutonPrincipal(etat.bouton, onAjouter, Modifier.fillMaxWidth(), actif = etat.peutAjouter) },
            barre = {
                BarreRetourModifiable(
                    etat.libelle,
                    onLibelle,
                    onRetour,
                    Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() },
                    sousTitre = etat.rattachement,
                )
            },
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Texte("Combien, et quand ?", Typo.item, Modifier.weight(1f).semantics { heading() })
                // l'unité d'une ligne déjà sur l'ordonnance ne change pas : pour changer de médicament, on retire la ligne
                if (etat.uniteModifiable) PiluleChoix(etat.unite, "Choisir l'unité", { feuille = FeuillePosologie.Unite })
                else Texte(etat.unite, Typo.small.copy(fontWeight = FontWeight(650)), Modifier.padding(horizontal = 14.dp))
            }
            if (etat.siBesoin) {
                CompteurParPrise(etat.parPrise, rythme.onPlusParPrise, rythme.onMoinsParPrise, onValeur = { feuille = FeuillePosologie.ChoixFin(null) })
                etat.delai?.let { DelaiEntrePrisesChamp(it, rythme.onPlusDelai, rythme.onMoinsDelai) }
                etat.seuil?.let { SeuilMinimumChamps(it, rythme.onSeuil, rythme.onUniteSeuil) }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    etat.colonnes.forEachIndexed { i, colonne ->
                        ColonneMoment(
                            colonne,
                            graine = i + 11,
                            onPlus = { onPlus(colonne.moment) },
                            onMoins = { onMoins(colonne.moment) },
                            onValeur = { feuille = FeuillePosologie.ChoixFin(colonne.moment) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Texte("Rythme", Typo.item, Modifier.weight(1f))
                PiluleChoix(etat.rythme, "Choisir le rythme", { feuille = FeuillePosologie.Rythme })
            }
            Texte(etat.resume, Typo.hand, Modifier.padding(top = 8.dp))
            Spacer(Modifier.heightIn(min = 8.dp))
        }
        when (val f = feuille) {
            null -> Unit
            FeuillePosologie.Unite -> FeuilleDuBas("Unité", { feuille = null }) {
                etat.unites.forEach { option ->
                    OptionFeuille(option.libelle, option.choisie, { onUnite(option.unite); feuille = null })
                }
            }
            // Tous les jours et Si besoin ferment la feuille ; Certains jours la garde ouverte pour cocher les jours
            FeuillePosologie.Rythme -> FeuilleDuBas("Rythme", { feuille = null }) {
                etat.rythmes.forEach { option ->
                    OptionFeuille(option.libelle, option.choisie, {
                        rythme.onRythme(option.choix)
                        if (option.choix != ChoixRythme.CERTAINS_JOURS) feuille = null
                    })
                }
                if (etat.rythmes.any { it.choisie && it.choix == ChoixRythme.CERTAINS_JOURS }) {
                    Grille(etat.jours, Modifier.padding(top = 4.dp)) { j, modifier ->
                        BoutonValeur(j.court, j.coche, { rythme.onJour(j.jour) }, modifier.semantics { contentDescription = j.nom })
                    }
                }
            }
            is FeuillePosologie.ChoixFin -> {
                val choix = choixFin(f.moment)
                FeuilleDuBas(choix.titre, { feuille = null }) {
                    Grille(choix.valeurs) { v, modifier ->
                        BoutonValeur(v.texte, v.choisie, {
                            val m = f.moment
                            if (m == null) rythme.onChoisirParPrise(v.quantite) else onChoisir(m, v.quantite)
                            feuille = null
                        }, modifier)
                    }
                }
            }
        }
    }
}

/** Grille de 4 boutons par rangée, 8 dp entre deux cibles (DESIGN.md). */
@Composable
private fun <T> Grille(elements: List<T>, modifier: Modifier = Modifier, bouton: @Composable (T, Modifier) -> Unit) {
    Column(modifier) {
        elements.chunked(4).forEach { rangee ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rangee.forEach { bouton(it, Modifier.weight(1f)) }
                repeat(4 - rangee.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Le seuil minimum facultatif d'un « si besoin » : sous lui, la prescription passe en stock bas. */
@Composable
private fun SeuilMinimumChamps(seuil: SeuilEtat, onSeuil: (String) -> Unit, onUnite: (UniteSeuil) -> Unit) {
    PanneauChamps(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        RangeeTexte("Prévenir sous", seuil.valeur, onSeuil, indication = "facultatif", chiffres = true)
        RangeeSegments("Prévenir sous", seuil.unites.map { it.libelle }, seuil.unites.indexOfFirst { it.choisie }) { onUnite(seuil.unites[it].unite) }
    }
}

/** Le délai facultatif entre deux prises d'un « si besoin ». L'appli n'en propose pas : elle dit où le trouver. */
@Composable
private fun DelaiEntrePrisesChamp(delai: CompteurSiBesoin, onPlus: () -> Unit, onMoins: () -> Unit) {
    Compteur(
        "Espacer d'au moins", delai, "Une heure de plus entre deux prises", "Une heure de moins entre deux prises", onPlus, onMoins,
        Modifier.padding(top = 12.dp), graine = 12,
    )
    Texte("Recopie le délai écrit sur l'ordonnance. S'il n'y en a pas, demande à ton pharmacien.", Typo.handSm, Modifier.padding(top = 10.dp))
}

/** La dose par prise d'une ligne si besoin. Citron quand elle n'est pas nulle ; toucher la valeur ouvre le choix fin. */
@Composable
private fun CompteurParPrise(compteur: CompteurSiBesoin, onPlus: () -> Unit, onMoins: () -> Unit, onValeur: () -> Unit) {
    Compteur(
        "Par prise", compteur, "Plus par prise", "Moins par prise", onPlus, onMoins,
        fond = if (compteur.active) Couleurs.Citron else Couleurs.Blanc,
        opacite = if (compteur.active) 1f else .4f,
        valeur = Modifier.clickable(role = Role.Button, onClickLabel = "Choisir la dose", onClick = onValeur),
        graine = 11,
    )
}

/** Un compteur d'une ligne si besoin : −, valeur, +, sous son [titre]. [opacite] et [valeur] s'appliquent à la valeur. */
@Composable
private fun Compteur(
    titre: String,
    compteur: CompteurSiBesoin,
    plus: String,
    moins: String,
    onPlus: () -> Unit,
    onMoins: () -> Unit,
    modifier: Modifier = Modifier,
    fond: Color = Couleurs.Blanc,
    opacite: Float = 1f,
    valeur: Modifier = Modifier,
    graine: Int,
) {
    Column(
        modifier
            .fillMaxWidth()
            .encre(fond, Coins.Carte, Ombre.Petite, graine = graine)
            .padding(vertical = 10.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Texte(titre, Typo.caption)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoutonRond(R.drawable.ic_minus, moins, compteur.moinsActif, onMoins)
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .then(valeur)
                    .semantics(mergeDescendants = true) { contentDescription = compteur.description },
                contentAlignment = Alignment.Center,
            ) {
                Texte(compteur.valeur, Typo.handLg.copy(color = Couleurs.Encre.copy(alpha = opacite)))
            }
            BoutonRond(R.drawable.ic_plus, plus, compteur.plusActif, onPlus)
        }
    }
}

/** Une colonne de moment : nom, heure, +, valeur, −. Citron quand le moment a une dose. */
@Composable
private fun ColonneMoment(
    colonne: ColonneDose,
    graine: Int,
    onPlus: () -> Unit,
    onMoins: () -> Unit,
    onValeur: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nom = colonne.nom.lowercase()
    Column(
        modifier
            .encre(if (colonne.active) Couleurs.Citron else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = graine)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // DESIGN.md : 8 dp entre deux cibles
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(colonne.nom, Typo.caption)
        // l'heure du moment, réglée dans Réglages : elle ne se change pas ici
        Texte(
            colonne.heure,
            Typo.hand.copy(color = Couleurs.Encre.copy(alpha = if (colonne.active) 1f else .6f)),
            Modifier.semantics { contentDescription = "Heure du $nom : ${colonne.heure}" },
        )
        BoutonRond(R.drawable.ic_plus, "Plus $nom", colonne.plusActif, onPlus)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = "Choisir la dose", onClick = onValeur)
                .semantics { contentDescription = colonne.description },
            contentAlignment = Alignment.Center,
        ) {
            Texte(colonne.valeur, Typo.handLg.copy(color = Couleurs.Encre.copy(alpha = if (colonne.active) 1f else .4f)))
        }
        BoutonRond(R.drawable.ic_minus, "Moins $nom", colonne.moinsActif, onMoins)
    }
}
