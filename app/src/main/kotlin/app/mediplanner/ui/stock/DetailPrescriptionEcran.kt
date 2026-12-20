package app.mediplanner.ui.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import app.mediplanner.core.BoiteId
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.ChampTexte
import app.mediplanner.ui.composants.Confirmation
import app.mediplanner.ui.composants.Filet
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import app.mediplanner.R
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonLien
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/** Les gestes du détail d'une prescription : « Ajuster » et son panneau, « Boîtes vides », « Remettre en stock ». */
data class GestesDetail(
    val onJournal: () -> Unit,
    val onAjuster: (BoiteId) -> Unit,
    val onRaison: (RaisonAjustement) -> Unit,
    val onQuantite: (String) -> Unit,
    val onNote: (String) -> Unit,
    val onEnregistrer: () -> Unit,
    val onFermerAjustement: () -> Unit,
    val onVides: () -> Unit,
    val onRemettre: (BoiteId) -> Unit,
)

/**
 * Le détail d'une prescription, tout sur un écran (variante D) : en tête le stock et la couverture, puis les boîtes rangées
 * par produit, chacune avec « Ajuster » déplié dans sa carte, puis les derniers mouvements et « Tout le journal », enfin les
 * boîtes vides repliées. [bandeau] : le bandeau « Annuler » qui suit un ajustement ; [erreur] : un enregistrement échoué.
 */
@Composable
fun DetailPrescriptionEcran(
    etat: DetailPrescriptionEtat,
    gestes: GestesDetail,
    onRetour: () -> Unit,
    bandeau: String? = null,
    onAnnuler: () -> Unit = {},
    erreur: String? = null,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            BarreRetour(etat.titre, onRetour, Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() }, sousTitre = etat.sousTitre)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Resume(etat)
                erreur?.let { Texte(it, Typo.handSm, Modifier.padding(bottom = 12.dp)) }
                Section(etat.sectionBoites.titre, etat.sectionBoites.nombre)
                etat.aucuneBoite?.let { Texte(it, Typo.hand, Modifier.padding(bottom = 12.dp)) }
                etat.produits.forEachIndexed { p, groupe ->
                    Texte(groupe.nom, Typo.item, Modifier.padding(top = 4.dp, bottom = 8.dp).semantics { heading() })
                    groupe.boites.forEachIndexed { i, b -> CarteDeBoite(b, p * 10 + i, gestes) }
                }
                Section("Mouvements")
                Journal(etat, gestes.onJournal)
                etat.vides?.let { BoitesVidesRepliees(it, gestes) }
                // de quoi faire défiler la dernière carte au-dessus du bandeau
                if (bandeau != null) Box(Modifier.heightIn(min = 72.dp))
            }
        }
        Confirmation(
            bandeau,
            onAnnuler,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun Resume(etat: DetailPrescriptionEtat) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = 3)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Texte(etat.stock, Typo.handLg.copy(fontSize = Typo.title.fontSize))
        Texte(etat.couverture, Typo.label, Modifier.padding(top = 2.dp))
        if (etat.mentions.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                etat.mentions.forEachIndexed { i, m -> Mention(m, 70 + i) }
            }
        }
    }
}

/** La carte d'une boîte : statut, unités restantes sur initiales, entrée et péremption ; « Ajuster », ou son panneau déplié. */
@Composable
private fun CarteDeBoite(b: CarteBoite, graine: Int, gestes: GestesDetail) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine + 11)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Texte(
                    b.statut,
                    Typo.label,
                    Modifier
                        // un état sans couleur à lui : l'encre et un mot (DESIGN.md, Un Rôle Une Couleur)
                        .encre(Couleurs.Blanc, Coins.Etiquette, Ombre.Aucune, graine = graine + 3)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Texte(b.quantite, Typo.handLg)
            }
            Texte(b.detail, Typo.label, Modifier.padding(top = 4.dp))
        }
        val panneau = b.ajustement
        if (panneau == null) {
            BoutonPetit("Ajuster", { gestes.onAjuster(b.id) }, Modifier.padding(top = 10.dp).semantics { contentDescription = "Ajuster cette boîte, ${b.quantite}" })
        } else {
            Panneau(panneau, gestes, graine)
        }
    }
}

/** Le panneau « Ajuster » déplié dans une carte : « Pourquoi ? » et les raisons, puis la question, la note, « Enregistrer ». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Panneau(p: PanneauAjustement, gestes: GestesDetail, graine: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Filet()
        if (p.raisons.isNotEmpty()) {
            Texte("Pourquoi ?", Typo.label, Modifier.padding(top = 10.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.raisons.forEach { r -> Raison(r, graine) { gestes.onRaison(r.raison) } }
            }
        }
        p.question?.let { q ->
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Texte(q, Typo.small.copy(fontWeight = FontWeight(650)))
                ChampQuantite(p.quantite, "$q, en ${p.unite}", graine, gestes.onQuantite)
                Texte(p.unite, Typo.small)
            }
        }
        p.phrase?.let { Texte(it, Typo.hand, Modifier.padding(top = 12.dp)) }
        p.note?.let { ChampTexte("Note (facultative)", it, gestes.onNote, Modifier.padding(top = 12.dp)) }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoutonLien("Annuler", gestes.onFermerAjustement, description = "Ne pas ajuster cette boîte")
            if (p.raisonChoisie) {
                // encre : valider ce qui écrit ; désactivé tant que la quantité n'est pas permise
                BoutonEncre("Enregistrer", gestes.onEnregistrer, actif = p.peutEnregistrer)
            }
        }
    }
}

/** Une raison : pilule blanche, pervenche quand elle est choisie (sélection secondaire, DESIGN.md). */
@Composable
private fun Raison(r: ChoixRaison, graine: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .encre(if (r.choisie) Couleurs.Pervenche else Couleurs.Blanc, Coins.Pilule, Ombre.Petite, graine = graine + r.libelle.length)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = r.choisie; contentDescription = "Raison : ${r.libelle}" }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Texte(r.libelle, Typo.small.copy(fontWeight = FontWeight(650)))
    }
}

/** Le champ d'une quantité, décimales permises : clavier numérique avec virgule. */
@Composable
private fun ChampQuantite(valeur: String, description: String, graine: Int, onValeur: (String) -> Unit) {
    BasicTextField(
        value = valeur,
        onValueChange = onValeur,
        singleLine = true,
        textStyle = Typo.handLg.copy(textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Couleurs.Encre),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.width(80.dp).semantics { contentDescription = description },
        decorationBox = { champ ->
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .encre(Couleurs.Papier, Coins.Etiquette, Ombre.Aucune, graine = graine + 29)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { champ() }
        },
    )
}

/** « Boîtes vides (N) » replié en bas du détail ; déplié, chaque boîte vide et « Remettre en stock ». */
@Composable
private fun BoitesVidesRepliees(v: BoitesVides, gestes: GestesDetail) {
    val deplie = v.boites.isNotEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = if (deplie) "Replier" else "Déplier", onClick = gestes.onVides)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(v.titre.uppercase(), Typo.label.copy(fontWeight = FontWeight(750), letterSpacing = 0.8.sp))
        Texte(v.nombre, Typo.handSm.copy(fontWeight = FontWeight(700)))
        Box(Modifier.weight(1f))
        Image(painterResource(R.drawable.ic_chev), null, Modifier.size(18.dp).rotate(if (deplie) 180f else 0f))
    }
    if (!deplie) return
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 16.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = 61)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        v.boites.forEachIndexed { i, b ->
            if (i > 0) Filet()
            Column(Modifier.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Texte(b.nom, Typo.small.copy(fontWeight = FontWeight(700)))
                        Texte(b.detail, Typo.label)
                    }
                    if (b.remise == null) BoutonPetit(b.action, { gestes.onRemettre(b.id) })
                }
                b.remise?.let { Panneau(it, gestes, 61 + i) }
            }
        }
    }
}

@Composable
private fun Section(titre: String, nombre: String? = null) {
    Row(
        Modifier.padding(top = 8.dp, bottom = 10.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(titre.uppercase(), Typo.label.copy(fontWeight = FontWeight(750), letterSpacing = 0.8.sp))
        nombre?.let { Texte(it, Typo.handSm.copy(fontWeight = FontWeight(700))) }
    }
}

/** Les mouvements par jour, le plus récent d'abord : type, produit et raison, variation en unités de la boîte. */
@Composable
private fun Journal(etat: DetailPrescriptionEtat, onJournal: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = 51)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        etat.journalVide?.let { Texte(it, Typo.handSm) }
        etat.mouvements.forEachIndexed { j, jour ->
            Texte(jour.jour, Typo.handSm.copy(fontWeight = FontWeight(700)), Modifier.padding(top = if (j == 0) 0.dp else 12.dp, bottom = 4.dp))
            jour.mouvements.forEach { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Texte(m.type, Typo.label.copy(fontWeight = FontWeight(750)), Modifier.width(86.dp))
                    Texte(m.texte, Typo.label, Modifier.weight(1f))
                    Texte(m.variation, Typo.handLg.copy(fontSize = Typo.action.fontSize))
                }
            }
        }
        etat.lienJournal?.let { BoutonLien(it, onJournal) }
    }
}

