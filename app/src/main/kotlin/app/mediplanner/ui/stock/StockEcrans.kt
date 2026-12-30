package app.mediplanner.ui.stock

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.dessins.DessinAspect
import app.mediplanner.core.LigneId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.ChampTexte
import app.mediplanner.ui.composants.Confirmation
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * L'onglet Stock (fond pervenche, posé par l'appli), variante D : ligne de contexte, titre, bandeau orange des prescriptions
 * bientôt épuisées, « Le reste du traitement », et le bouton rond citron « Entrer des boîtes » qui lance le scan.
 * [confirmation] : « N boîtes entrées », en bas, après une entrée.
 */
@Composable
fun OngletStockEcran(etat: OngletStockEtat, confirmation: String?, onEntrer: () -> Unit, onCarte: (LigneId) -> Unit = {}) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
            Texte(etat.contexte, Typo.action, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp))
            Texte("Stock", Typo.headline, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp).semantics { heading() })
            // la clé des cartes, dite une fois : ce que compte le chiffre, ce que marque le pointillé
            etat.legende?.let { Texte(it, Typo.handSm, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp)) }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                etat.vide?.let { Texte(it, Typo.hand, Modifier.padding(top = 4.dp)) }
                etat.alerte?.let { Bandeau(it, onCarte) }
                if (etat.reste.isNotEmpty()) {
                    Row(
                        Modifier.padding(top = if (etat.alerte == null) 4.dp else 8.dp, bottom = 10.dp).semantics(mergeDescendants = true) { heading() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Texte(etat.titreReste.uppercase(), Typo.label.copy(fontWeight = FontWeight(750), letterSpacing = 0.8.sp))
                        Texte("${etat.reste.size}", Typo.handSm.copy(fontWeight = FontWeight(700)))
                    }
                    etat.reste.forEachIndexed { i, carte -> Carte(carte, i, onClick = { onCarte(carte.ligne) }) }
                }
            }
            // la place du bouton rond, pour que la dernière carte ne passe pas dessous
            Spacer(Modifier.height(88.dp))
        }
        Column(Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.End) {
            BoutonScan(onEntrer)
            if (confirmation != null) Bandeau(confirmation, Modifier.padding(top = 12.dp))
        }
    }
}

/** Le bandeau orange, légèrement penché : icône « boîte ! », « Bientôt épuisés » et la précision manuscrite, puis les cartes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bandeau(alerte: BandeauStockBas, onCarte: (LigneId) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .rotate(-.6f)
            .encre(Couleurs.Orange, Coins.Carte, Ombre.Moyenne, graine = 31)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp),
    ) {
        // la précision passe entière à la ligne quand la place manque (grande police), jamais coupée en deux
        FlowRow(
            Modifier.padding(bottom = 10.dp).semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.ic_stock_alert), null, Modifier.size(24.dp))
                Texte(alerte.titre, Typo.action.copy(fontWeight = FontWeight(750)))
            }
            Texte(alerte.precision, Typo.hand)
        }
        alerte.cartes.forEachIndexed { i, carte -> Carte(carte, i + 20, Modifier.rotate(.6f)) { onCarte(carte.ligne) } }
    }
}

@Composable
private fun Carte(carte: CarteStock, graine: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            // la carte glisse sur son ombre, comme un tampon qu'on presse (DESIGN.md, The Enfoncé Rule)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = graine + 5, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.Button, onClickLabel = "Voir le détail", onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // le comprimé de la boîte décomptée ; en pointillé tant qu'un produit en stock n'a pas d'aspect, sans badge ni compteur
            carte.dessin?.let { d ->
                val decrit = if (d.aspect == null) Modifier.semantics { contentDescription = "aspect à régler" } else Modifier
                DessinAspect(d.silhouette, d.aspect, Modifier.padding(bottom = 2.dp).size(22.dp).then(decrit))
            }
            Texte(carte.libelle, Typo.item, Modifier.weight(1f))
            Texte(carte.couverture, Typo.handLg.copy(fontSize = Typo.title.fontSize))
            Texte(carte.unite, Typo.handSm, Modifier.padding(bottom = 2.dp))
        }
        if (carte.detail.isNotEmpty()) Texte(carte.detail, Typo.label, Modifier.padding(top = 4.dp))
        JaugeCouverture(carte.jauge, graine)
        if (carte.mentions.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                carte.mentions.forEachIndexed { i, m -> Mention(m, graine * 3 + i) }
            }
        }
    }
}

/** Jauge de 14 dp : remplissage menthe (orange en stock bas) et pointillé d'encre au seuil. La carte lit déjà les chiffres. */
@Composable
private fun JaugeCouverture(jauge: Jauge, graine: Int) {
    val trait = with(LocalDensity.current) { 2.dp.toPx() }
    val tirets = remember(trait) { PathEffect.dashPathEffect(floatArrayOf(trait * 2, trait * 1.5f)) }
    Box(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .height(14.dp)
            .encre(Couleurs.Papier, Coins.dp(8, 6, 9, 5), Ombre.Aucune, graine = graine + 40)
            .drawWithContent {
                // le remplissage reste à l'intérieur du contour
                val largeur = (size.width - trait) * jauge.remplissage
                if (largeur > trait) {
                    drawRoundRect(
                        if (jauge.bas) Couleurs.Orange else Couleurs.Menthe,
                        Offset(trait, trait),
                        Size(largeur - trait, size.height - 2 * trait),
                        CornerRadius(trait * 2),
                    )
                    drawLine(Couleurs.Encre, Offset(largeur, trait), Offset(largeur, size.height - trait), trait)
                }
                jauge.seuil?.let { x ->
                    drawLine(Couleurs.Encre, Offset(size.width * x, 0f), Offset(size.width * x, size.height), trait, pathEffect = tirets)
                }
                drawContent()
            },
    )
}

/** Étiquette manuscrite d'une prescription en stock bas : orange pour le stock, rose pour l'ordonnance expirée. */
@Composable
internal fun Mention(mention: MentionStock, graine: Int) {
    Texte(
        mention.libelle,
        Typo.label,
        Modifier
            .encre(if (mention == MentionStock.ORDONNANCE_EXPIREE) Couleurs.Rose else Couleurs.Orange, Coins.Etiquette, Ombre.Aucune, graine = graine)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Bouton rond citron de 64 dp, l'action principale de l'onglet : lancer le scan. */
@Composable
private fun BoutonScan(onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Box(
        Modifier
            .size(64.dp)
            .encre(Couleurs.Citron, Coins.Disque, Ombre.Moyenne, graine = 9, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Entrer des boîtes" },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_scan), null, Modifier.size(28.dp))
    }
}

/** Bandeau encre, texte papier, sans action : il dit ce qui vient de se passer. */
@Composable
private fun Bandeau(texte: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Encre, ombre = Ombre.Aucune, contour = false)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Texte(texte, Typo.small.copy(color = Couleurs.Papier))
    }
}

/**
 * Sous l'aperçu du scan en rafale : le bandeau de la dernière lecture, avec « Remettre en stock » quand [onRemettre] est donné
 * (une boîte vidée rescannée), ou « Annuler » quand [onAnnuler] l'est (la boîte qu'on vient d'ajouter), « Saisir à la main »
 * pour une boîte qui ne se scanne pas, puis « Voir le récapitulatif » dès la première boîte.
 */
@Composable
fun ColumnScope.BasDuScan(
    bandeau: String?,
    boites: Int,
    onRecapitulatif: () -> Unit,
    onRemettre: (() -> Unit)? = null,
    onSaisir: (() -> Unit)? = null,
    onAnnuler: (() -> Unit)? = null,
) {
    if (bandeau != null && onRemettre != null) {
        Confirmation(bandeau, onRemettre, Modifier.padding(bottom = 12.dp), action = "Remettre en stock")
    } else if (bandeau != null && onAnnuler != null) {
        Confirmation(bandeau, onAnnuler, Modifier.padding(bottom = 12.dp))
    } else if (bandeau != null) {
        Bandeau(bandeau, Modifier.padding(bottom = 12.dp))
    }
    onSaisir?.let { BoutonLien("Saisir à la main", it, Modifier.padding(bottom = 8.dp)) }
    // avant la première boîte, rien à récapituler : pas de grand bouton éteint qui prendrait la vedette
    if (boites > 0) BoutonPrincipal("Voir le récapitulatif ($boites)", onRecapitulatif, Modifier.fillMaxWidth())
}

/** Les gestes d'une rangée du récapitulatif, par index de rangée ; « Répartir » porte sur la rangée où il est ouvert. */
class GestesRecapitulatif(
    val onUnites: (Int, String) -> Unit,
    val onRatio: (Int, String) -> Unit,
    val onChoisir: (Int, LigneId) -> Unit,
    val onAction: (Int, ActionRangee) -> Unit,
    val onRestantes: (Int, String) -> Unit = { _, _ -> },
    val onMenu: (Int) -> Unit = {},
    val onRepartition: (String) -> Unit = {},
    val onRepartir: () -> Unit = {},
    val onFermerRepartition: () -> Unit = {},
    val onNom: (Int, String) -> Unit = { _, _ -> },
    val onSaisir: () -> Unit = {},
    val onCommencer: (OrdonnanceId) -> Unit = {},
    val onPasMaintenant: (OrdonnanceId) -> Unit = {},
)

/**
 * Le récapitulatif d'une entrée : une rangée par produit, « ×N », sa prescription et le champ des unités par boîte.
 * Une rangée « à choisir » montre ses prescriptions ; une rangée rattachée à la main, la phrase du ratio. En tête, le bandeau
 * pervenche de chaque ordonnance en attente que ces boîtes concernent propose de la commencer.
 * Rien n'entre en stock, ni ne commence, avant « Entrer en stock ». Le retour abandonne l'entrée.
 */
@Composable
fun RecapitulatifEntreeEcran(
    etat: RecapEntreeEtat,
    erreur: String?,
    gestes: GestesRecapitulatif,
    onScanner: () -> Unit,
    onValider: () -> Unit,
    onRetour: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        BarreRetour(
            etat.titre,
            onRetour,
            Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() },
            sousTitre = "vérifie le contenu de chaque boîte",
        )
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            etat.aCommencer.forEachIndexed { i, b -> BandeauCommencerEcran(b, i, gestes) }
            etat.rangees.forEachIndexed { i, r -> RangeeRecapitulatif(r, i, gestes) }
            BoutonLien("Scanner d'autres boîtes", onScanner)
            BoutonLien("Saisir à la main", gestes.onSaisir)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (erreur != null) Texte(erreur, Typo.handSm, Modifier.padding(bottom = 8.dp))
            BoutonPrincipal(etat.bouton, onValider, Modifier.fillMaxWidth(), actif = etat.boutonActif)
        }
    }
}

@Composable
private fun BandeauCommencerEcran(b: BandeauCommencer, index: Int, gestes: GestesRecapitulatif) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Pervenche, Coins.Carte, Ombre.Moyenne, graine = index + 31)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Texte(b.texte, Typo.label)
        BoutonEncre(b.commencer, { gestes.onCommencer(b.ordonnance) }, Modifier.fillMaxWidth().padding(top = 10.dp))
        BoutonPetit(b.pasMaintenant, { gestes.onPasMaintenant(b.ordonnance) }, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun RangeeRecapitulatif(r: RangeeRecap, index: Int, gestes: GestesRecapitulatif) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = index + 2)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Texte(r.produit, Typo.item, Modifier.weight(1f))
            if (r.remise) Etiquette("remise en stock", index + 11) else if (r.entamee) Etiquette("entamée", index + 11)
            Texte(r.fois, Typo.handLg)
        }
        Texte(r.prescription, Typo.label, Modifier.padding(top = 2.dp))
        r.nom?.let { champ ->
            ChampTexte(champ.libelle, champ.valeur, { gestes.onNom(index, it) }, Modifier.padding(top = 10.dp), indication = "ex. Tahor 20 mg")
            champ.aide?.let { Texte(it, Typo.handSm, Modifier.padding(top = 6.dp)) }
        }
        r.message?.let { Texte(it, Typo.handSm, Modifier.padding(top = 6.dp)) }
        if (r.choix.isNotEmpty()) {
            Column(Modifier.padding(top = 10.dp)) {
                r.choix.forEach { o -> BoutonPrescription(o) { gestes.onChoisir(index, o.ligne) } }
            }
        }
        r.ratio?.let { phrase ->
            Texte(phrase.avant, Typo.small, Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChampNombre(phrase.valeur, phrase.aRemplir, index + 7, "équivalence, ${phrase.avant} ${phrase.apres}", KeyboardType.Decimal) {
                    gestes.onRatio(index, it)
                }
                Texte(phrase.apres, Typo.small, Modifier.weight(1f))
            }
        }
        // une boîte remise garde ses unités initiales : seules ses unités restantes se saisissent
        if (!r.remise) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChampNombre(r.unites, r.aRemplir, index, "${r.uniteParBoite}, ${r.produit}", KeyboardType.Number) { gestes.onUnites(index, it) }
                Texte(r.uniteParBoite, Typo.small)
            }
        }
        if (r.aRemplir) Texte("Compte les unités d'une boîte et écris-les ici.", Typo.handSm, Modifier.padding(top = 6.dp))
        r.restantes?.let { c ->
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texte(c.avant, Typo.small)
                ChampNombre(c.valeur, c.aRemplir, index + 13, "${c.apres} restants dans la boîte entamée, ${r.produit}", KeyboardType.Number) {
                    gestes.onRestantes(index, it)
                }
                Texte(c.apres, Typo.small)
            }
            c.aide?.let { Texte(it, Typo.handSm, Modifier.padding(top = 6.dp)) }
        }
        // le bouton « Rattacher » prend sa ligne : à côté des liens, il écraserait « Corriger »
        if (ActionRangee.RATTACHER in r.actions) {
            BoutonPetit(ActionRangee.RATTACHER.libelle, { gestes.onAction(index, ActionRangee.RATTACHER) }, Modifier.padding(top = 10.dp))
        }
        val liens = r.actions - ActionRangee.RATTACHER
        if (liens.isNotEmpty() || r.menu.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                liens.forEach { action ->
                    BoutonLien(action.libelle, { gestes.onAction(index, action) }, description = "${action.libelle}, ${r.produit}")
                }
                if (r.menu.isNotEmpty()) {
                    Spacer(Modifier.weight(1f))
                    BoutonLien(
                        if (r.menuOuvert) "Fermer" else "Corriger",
                        { gestes.onMenu(index) },
                        description = (if (r.menuOuvert) "Fermer le menu, " else "Corriger, ") + r.produit,
                    )
                }
            }
        }
        if (r.menuOuvert) {
            Column(Modifier.padding(top = 4.dp)) {
                r.menu.forEach { action -> BoutonLien(action.libelle, { gestes.onAction(index, action) }, description = "${action.libelle}, ${r.produit}") }
            }
        }
        r.repartition?.let { p ->
            Column(Modifier.padding(top = 10.dp)) {
                Texte(p.question, Typo.small)
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChampNombre(p.valeur, !p.permis, index + 17, "${p.question}, ${r.produit}", KeyboardType.Number, gestes.onRepartition)
                    BoutonEncre("Partager", gestes.onRepartir, actif = p.permis)
                    BoutonLien("Annuler", gestes.onFermerRepartition)
                }
            }
        }
    }
}

/** L'étiquette « entamée » d'une rangée, comme le statut d'une boîte dans le détail. */
@Composable
private fun Etiquette(texte: String, graine: Int) {
    Texte(
        texte,
        Typo.label,
        // un état sans couleur à lui : l'encre et un mot (DESIGN.md, Un Rôle Une Couleur)
        Modifier.encre(Couleurs.Blanc, Coins.Etiquette, Ombre.Aucune, graine = graine).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** « Une entrée est en cours » : la reprendre, ou recommencer à zéro. */
@Composable
fun FeuilleReprise(etat: FeuilleRepriseEtat, onReprendre: () -> Unit, onRecommencer: () -> Unit, onFermer: () -> Unit) {
    FeuilleDuBas(etat.titre, onFermer) {
        BoutonPrincipal(etat.reprendre, onReprendre, Modifier.fillMaxWidth())
        BoutonLien(etat.recommencer, onRecommencer, Modifier.padding(top = 8.dp))
    }
}

/** Le champ d'un nombre à confirmer : orange quand il est à remplir. */
@Composable
internal fun ChampNombre(valeur: String, aRemplir: Boolean, graine: Int, description: String, clavier: KeyboardType, onValeur: (String) -> Unit) {
    BasicTextField(
        value = valeur,
        onValueChange = onValeur,
        singleLine = true,
        textStyle = Typo.handLg.copy(textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Couleurs.Encre),
        keyboardOptions = KeyboardOptions(keyboardType = clavier),
        modifier = Modifier.width(72.dp).semantics { contentDescription = description },
        decorationBox = { champ ->
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .encre(if (aRemplir) Couleurs.Orange else Couleurs.Papier, Coins.Etiquette, Ombre.Aucune, graine = graine)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { champ() }
        },
    )
}

/**
 * Une prescription à toucher : son libellé, son ordonnance (médecin, date), puis ce qui lui est déjà affecté du produit.
 * La prescription choisie est pervenche.
 */
@Composable
internal fun BoutonPrescription(o: OptionPrescription, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .heightIn(min = 52.dp)
            .encre(
                if (o.choisie) Couleurs.Pervenche else Couleurs.Papier, Coins.Carte, Ombre.Petite,
                graine = o.libelle.length + o.ordonnance.length, enfoncement = { if (appuye) 1f else 0f },
            )
            .selectable(o.choisie, interactions, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Texte(o.libelle, Typo.body.copy(fontWeight = FontWeight(700)))
        Texte(o.ordonnance, Typo.label)
        o.deja?.let { Texte(it, Typo.handSm) }
    }
}

/** La feuille « Pour quelle prescription est cette boîte ? » : les probables d'abord, puis les autres prescriptions. */
@Composable
fun FeuilleRattachement(etat: FeuilleRattachementEtat, onChoisir: (LigneId) -> Unit, onFermer: () -> Unit) {
    FeuilleDuBas(etat.titre, onFermer) {
        Texte(etat.produit, Typo.small, Modifier.padding(bottom = 12.dp))
        if (etat.probables.isNotEmpty()) {
            Texte("Probables", Typo.label, Modifier.padding(bottom = 6.dp))
            etat.probables.forEach { BoutonPrescription(it) { onChoisir(it.ligne) } }
        }
        if (etat.autres.isNotEmpty()) {
            if (etat.probables.isNotEmpty()) Texte("Autres prescriptions", Typo.label, Modifier.padding(top = 8.dp, bottom = 6.dp))
            etat.autres.forEach { BoutonPrescription(it) { onChoisir(it.ligne) } }
        }
    }
}
