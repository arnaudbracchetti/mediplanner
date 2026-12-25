package app.mediplanner.ui.composants

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mediplanner.R
import app.mediplanner.core.PriseId
import app.mediplanner.ui.accueil.FriseEtat
import app.mediplanner.ui.accueil.MomentFrise
import app.mediplanner.ui.accueil.RangeesDelais
import app.mediplanner.ui.accueil.RepereSiBesoin
import app.mediplanner.ui.accueil.RondFrise
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre
import kotlin.math.roundToInt

/**
 * Frise de la journée (prototype frise-modification, variante A) : un rond par prise du jour, dans l'ordre des moments, avec le moment, l'heure prévue et ce qui s'est
 * passé. Menthe + coche = effectuée, moitié menthe moitié orange = en partie, corail = à l'heure ou en retard, encre + « ! »
 * = manquée, pointillé + croix = sautée, blanc = à venir. La prise affichée sur l'accueil est entourée de citron. Un moment
 * sans prise ce jour-là n'a pas de rond ; une prise figée est atténuée. Chaque état est aussi dit en mots aux lecteurs d'écran.
 *
 * Toucher une prise qui attend l'affiche sur l'accueil ([onChoisir]) ; réglée, manquée ou figée, elle ouvre la feuille
 * « Modifier » ([onModifier]). Sous les ronds, si le traitement a une prescription « si besoin » ou le jour une prise « si besoin », la piste en pointillé de
 * 6h à minuit porte un trait corail à l'heure actuelle et, à leur heure, les prises « si besoin » en petits ronds pervenche,
 * qui ouvrent « Dernières prises » ; au bout, le lien vers le jour d'avant, « Hier » puis « Jour précédent »,
 * quand ce jour a encore une prise modifiable ([onJourPrecedent]). Un jour passé, la frise passe sur fond blanc,
 * dit le jour sous les ronds et « Aujourd'hui » ramène au jour courant ([onAujourdhui]).
 *
 * Avec un seul médicament « si besoin », la piste porte aussi la zone hachurée de sa dernière prise (prototype
 * si-besoin-espacement, variante B). Avec plusieurs, ou de minuit à 6h, une rangée par médicament la remplace : toute la zone
 * ouvre « Dernières prises » ([onDernieresPrises]).
 */
@Composable
fun Frise(
    frise: FriseEtat,
    onChoisir: (PriseId) -> Unit,
    onModifier: (PriseId) -> Unit,
    onJourPrecedent: () -> Unit,
    onAujourdhui: () -> Unit,
    onDernieresPrises: (List<PriseId>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .encre(if (frise.passe) Couleurs.Blanc else Couleurs.Papier, ombre = Ombre(4.dp, 5.dp), graine = 11)
            .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 2.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (frise.moments.isEmpty() && frise.reperes.isEmpty()) {
                Texte(if (frise.passe) "Aucune prise ce jour-là." else "Aucune prise prévue aujourd'hui.", Typo.handSm, Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
            }
            frise.moments.forEach { m -> Moment(m, { if (m.choisissable) onChoisir(m.prise) else onModifier(m.prise) }, Modifier.weight(1f)) }
        }
        if (!frise.piste && frise.rangees == null && frise.titre == null && frise.precedent == null && frise.aujourdhui == null) {
            Spacer(Modifier.height(8.dp))
            return@Column
        }
        // sous les repères, il n'y a plus de place pour le jour : il passe au-dessus de la piste
        if (frise.reperes.isNotEmpty()) frise.titre?.let { Titre(it, Modifier.padding(horizontal = 6.dp)) }
        val rangees = frise.rangees
        Row(Modifier.fillMaxWidth().serre(8.dp), verticalAlignment = if (rangees != null) Alignment.Bottom else Alignment.CenterVertically) {
            val place = Modifier.weight(1f).padding(horizontal = 6.dp)
            when {
                rangees != null -> Rangees(rangees, { onDernieresPrises(rangees.dernieres) }, place)
                frise.piste -> Piste(frise, onModifier, place)
                else -> Box(place) { frise.titre?.let { Titre(it) } }
            }
            frise.precedent?.let { BoutonLien(it, onJourPrecedent, Modifier.padding(horizontal = 4.dp), style = Typo.caption) }
            frise.aujourdhui?.let { BoutonLien(it, onAujourdhui, Modifier.padding(horizontal = 4.dp), style = Typo.caption) }
        }
        // les heures sous la piste ne touchent pas le bord
        if (frise.aDesHeures) Spacer(Modifier.height(4.dp))
    }
}

/** Sous la piste, des heures : celles des repères, ou la fin du délai. */
private val FriseEtat.aDesHeures get() = reperes.isNotEmpty() || delai != null

/**
 * Retire [marge] de hauteur en haut et en bas sans réduire le contenu, qui déborde d'autant : les liens gardent leur zone
 * tactile de 48 dp, et la frise tient au-dessus de la barre de navigation avec six médicaments.
 */
internal fun Modifier.serre(marge: Dp) = layout { mesurable, contraintes ->
    val contenu = mesurable.measure(contraintes)
    val m = marge.roundToPx()
    layout(contenu.width, (contenu.height - 2 * m).coerceAtLeast(0)) { contenu.place(0, -m) }
}

@Composable
private fun Moment(m: MomentFrise, onToucher: () -> Unit, modifier: Modifier) {
    val geste = if (m.choisissable) "afficher" else if (m.figee) "ouvrir" else "modifier"
    Column(
        modifier
            .clickable(role = Role.Button, onClickLabel = geste, onClick = onToucher)
            .clearAndSetSemantics {
                contentDescription = "${m.nom} ${m.heure}, ${enMots(m.rond)}, ${m.detail}" + if (m.affichee) ", affichée" else ""
                onClick(geste) { onToucher(); true }
            }
            .alpha(if (m.figee) 0.45f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Rond(m.rond, m.affichee)
        Texte(m.nom, Typo.caption.copy(fontWeight = FontWeight(700)))
        Texte(m.heure, Typo.handXs)
        Texte(m.detail, Typo.handXs.copy(textAlign = TextAlign.Center), maxLignes = 2)
    }
}

/**
 * Piste en pointillé de 6h à minuit : le jour affiché (un jour passé) ou le trait corail de l'heure actuelle, et les repères
 * des prises « si besoin », avec la zone du délai.
 */
@Composable
private fun Piste(frise: FriseEtat, onModifier: (PriseId) -> Unit, modifier: Modifier) {
    if (frise.aDesHeures) return PisteAvecHeures(frise, onModifier, modifier)
    Box(modifier.height(30.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val y = 11.dp.toPx()
            tracerFil(y)
            frise.maintenant?.let { tracerMaintenant(it, y, y) }
        }
        frise.titre?.let { Titre(it, Modifier.padding(top = 15.dp)) }
    }
}

/** La zone tactile d'un repère, et l'écart au moins entre deux : l'heure de chacun reste lisible. */
private val LARGEUR_REPERE = 48.dp
private val ECART_REPERES = 36.dp

/** Les heures s'écartent quand elles se touchent, celle de la fin du délai comprise, sans déplacer les ronds ni la zone. */
@Composable
private fun PisteAvecHeures(frise: FriseEtat, onModifier: (PriseId) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.height(48.dp)) {
        val densite = LocalDensity.current
        val largeur = constraints.maxWidth.toFloat()
        val centres = placerReperes(frise.reperes.map { it.place * largeur }, largeur, with(densite) { ECART_REPERES.toPx() })
        Canvas(Modifier.matchParentSize()) {
            val y = 18.dp.toPx()
            tracerFil(y)
            frise.delai?.zone?.let { zone ->
                // au bord gauche, le rond de la dernière prise a pu s'écarter vers la droite : la zone part de lui
                val rond = centres.lastOrNull()?.takeIf { frise.reperes.last().place == zone.debut }
                tracerZoneDelai(rond ?: (zone.debut * size.width), zone.fin * size.width, y)
            }
            frise.maintenant?.let { tracerMaintenant(it, y, 11.dp.toPx()) }
        }
        val heures = frise.reperes.mapIndexed { i, r -> Etiquette(r.heure, centres[i] / largeur, attenuee = r.figee) }
        val fin = frise.delai?.zone?.let { Etiquette(it.heure, it.fin, forte = true) }
        // chaque repère dit déjà son heure aux lecteurs d'écran
        Etiquettes(
            heures + listOfNotNull(fin),
            Modifier.padding(top = 27.dp).clearAndSetSemantics { frise.delai?.let { contentDescription = it.description } },
        )
        Layout({ frise.reperes.forEach { Repere(it) { onModifier(it.prise) } } }, Modifier.matchParentSize()) { mesurables, contraintes ->
            val places = mesurables.map { it.measure(Constraints.fixed(LARGEUR_REPERE.roundToPx(), contraintes.maxHeight)) }
            layout(contraintes.maxWidth, contraintes.maxHeight) {
                places.forEachIndexed { i, p -> p.place((centres[i] - p.width / 2f).roundToInt(), 0) }
            }
        }
    }
}

/** Une prise « si besoin » : un petit rond pervenche ; le toucher, ou son heure dessous, ouvre « Dernières prises » sur cette prise. */
@Composable
private fun Repere(r: RepereSiBesoin, onToucher: () -> Unit) {
    val geste = if (r.figee) "ouvrir" else "modifier"
    Box(
        Modifier
            .clickable(role = Role.Button, onClickLabel = geste, onClick = onToucher)
            .clearAndSetSemantics {
                contentDescription = "Si besoin à ${r.heure}, ${r.nom}" + if (r.figee) ", figée" else ""
                onClick(geste) { onToucher(); true }
            }
            .alpha(if (r.figee) 0.45f else 1f)
            .padding(top = 9.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.size(18.dp)) { tracerPriseSiBesoin(center) }
    }
}

/**
 * Une rangée par médicament « si besoin » : son carré, son nom et son délai. Un seul bouton pour toute la zone, inactif tant
 * que rien n'a été pris. Les délais s'alignent entre eux et passent avant les noms, qui
 * se coupent s'ils sont trop longs, sans leur prendre toute la place quand le texte est agrandi.
 */
@Composable
private fun Rangees(rangees: RangeesDelais, onToucher: () -> Unit, modifier: Modifier) {
    val actif = rangees.dernieres.isNotEmpty()
    val geste = "ouvrir les dernières prises"
    BoxWithConstraints(
        modifier
            .clickable(enabled = actif, role = Role.Button, onClickLabel = geste, onClick = onToucher)
            .clearAndSetSemantics {
                contentDescription = rangees.description
                role = Role.Button
                if (actif) onClick(geste) { onToucher(); true } else disabled()
            }
            .drawBehind { tracerPointsDeSeparation(12.dp.toPx()) }
            .heightIn(min = 48.dp)
            .padding(top = 15.dp, bottom = 9.dp),
    ) {
        // les trois colonnes gardent la même hauteur de rangée, même quand le texte est agrandi
        val rangee = Modifier.height(with(LocalDensity.current) { maxOf(22.dp, 18.sp.toDp()) })
        val pourLeDelai = maxWidth * .68f
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                rangees.liste.forEach { r -> Box(rangee, contentAlignment = Alignment.Center) { Canvas(Modifier.size(14.dp, 12.dp)) { tracerCarreDelai(r.carre) } } }
            }
            Column(Modifier.weight(1f, fill = false)) {
                rangees.liste.forEach { r ->
                    Box(rangee, contentAlignment = Alignment.CenterStart) { Texte(r.nom, Typo.caption.copy(fontWeight = FontWeight(700)), maxLignes = 1) }
                }
            }
            Column(Modifier.widthIn(max = pourLeDelai)) {
                rangees.liste.forEach { r ->
                    Row(rangee, verticalAlignment = Alignment.CenterVertically) {
                        r.reste?.let { Texte("$it ", Typo.handXs.copy(fontWeight = FontWeight(700)), maxLignes = 1) }
                        Texte(r.texte, Typo.handXs, maxLignes = 1)
                    }
                }
            }
        }
    }
}

/**
 * Le centre de chaque repère sur une piste de cette [largeur], d'après sa place [voulus] (dans l'ordre des heures) : deux
 * repères trop proches s'écartent d'au moins [ecart], vers la gauche pour rester avant l'heure actuelle, puis vers la droite
 * au bord. S'ils ne tiennent pas tous, ils se serrent à intervalles égaux.
 */
internal fun placerReperes(voulus: List<Float>, largeur: Float, ecart: Float): List<Float> {
    if (voulus.isEmpty()) return emptyList()
    val pas = if (voulus.size == 1) ecart else minOf(ecart, largeur / (voulus.size - 1))
    val centres = voulus.toMutableList()
    for (i in centres.lastIndex - 1 downTo 0) centres[i] = minOf(centres[i], centres[i + 1] - pas)
    centres[0] = maxOf(centres[0], 0f)
    for (i in 1..centres.lastIndex) centres[i] = maxOf(centres[i], centres[i - 1] + pas)
    return centres
}

/** Le jour affiché, un jour passé : « hier, lundi 21 ». */
@Composable
private fun Titre(titre: String, modifier: Modifier = Modifier) = Texte(titre, Typo.handXs, modifier.alpha(0.78f), maxLignes = 1)

/** Le rond d'une prise ; [affichee], entouré de l'anneau citron. */
@Composable
fun Rond(rond: RondFrise, affichee: Boolean) {
    // 28 dp de rond, et la place de l'anneau citron autour
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(40.dp)) {
            val bord = 2.5.dp.toPx()
            val r = 14.dp.toPx()
            val c = center
            if (affichee) {
                drawCircle(Couleurs.Encre, r + 6.5.dp.toPx())
                drawCircle(Couleurs.Citron, r + 4.dp.toPx())
            }
            val haut = Offset(c.x - r, c.y - r)
            when (rond) {
                RondFrise.EN_PARTIE -> {
                    drawArc(Couleurs.Menthe, 90f, 180f, true, haut, Size(r * 2, r * 2))
                    drawArc(Couleurs.Orange, -90f, 180f, true, haut, Size(r * 2, r * 2))
                }
                else -> drawCircle(
                    when (rond) {
                        RondFrise.EFFECTUEE -> Couleurs.Menthe
                        RondFrise.MAINTENANT -> Couleurs.Corail
                        RondFrise.MANQUEE -> Couleurs.Encre
                        RondFrise.SAUTEE -> Couleurs.Papier
                        RondFrise.SI_BESOIN -> Couleurs.Pervenche
                        else -> Couleurs.Blanc
                    },
                    r,
                )
            }
            val tirets = if (rond == RondFrise.SAUTEE) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null
            drawCircle(Couleurs.Encre, r - bord / 2, style = Stroke(bord, pathEffect = tirets))
            if (rond == RondFrise.SAUTEE) {
                // croix tracée à la main : deux traits un peu inégaux
                val d = 5.dp.toPx()
                val trait = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Couleurs.Encre, Offset(c.x - d, c.y - d), Offset(c.x + d, c.y + d * 0.9f), trait.width, StrokeCap.Round)
                drawLine(Couleurs.Encre, Offset(c.x + d * 0.9f, c.y - d), Offset(c.x - d, c.y + d), trait.width, StrokeCap.Round)
            }
        }
        when (rond) {
            RondFrise.EFFECTUEE -> Image(painterResource(R.drawable.ic_check), null, Modifier.size(15.dp))
            RondFrise.MANQUEE -> Texte("!", Typo.caption.copy(color = Couleurs.Papier, fontWeight = FontWeight(800)))
            else -> Unit
        }
    }
}

private fun enMots(rond: RondFrise) = when (rond) {
    RondFrise.EFFECTUEE -> "effectuée"
    RondFrise.EN_PARTIE -> "effectuée en partie"
    RondFrise.MAINTENANT -> "à prendre maintenant"
    RondFrise.MANQUEE -> "manquée"
    RondFrise.SAUTEE -> "sautée"
    RondFrise.A_VENIR -> "à venir"
    RondFrise.SI_BESOIN -> "si besoin"
}
