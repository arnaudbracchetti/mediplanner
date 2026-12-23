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
import app.mediplanner.core.LigneId
import app.mediplanner.core.ProduitId
import app.mediplanner.ui.composants.FeuilleDuBas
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import app.mediplanner.R
import app.mediplanner.ui.dessins.DessinAspect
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

/**
 * Les gestes du détail d'une prescription : « Ajuster » et son panneau, « Boîtes vides », « Remettre en stock » ;
 * « Changer de prescription » ; sur un produit équivalent, « Modifier l'équivalence » et « Ce n'est pas ce
 * médicament », avec ses boîtes à régler.
 */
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
    val onAutrePrescription: (BoiteId) -> Unit = {},
    val onModifierRatio: (ProduitId) -> Unit = {},
    val onRatio: (String) -> Unit = {},
    val onEnregistrerRatio: () -> Unit = {},
    val onFermerRatio: () -> Unit = {},
    val onPasCeMedicament: (ProduitId) -> Unit = {},
    val onFermerPasCeMedicament: () -> Unit = {},
    val onChangerDePrescription: (BoiteId) -> Unit = {},
    val onSortirDuStock: (BoiteId) -> Unit = {},
    val onConfirmerPasCeMedicament: () -> Unit = {},
    val onAspect: (ProduitId) -> Unit = {},
)

/**
 * Le détail d'une prescription, tout sur un écran (variante D) : en tête le stock et la couverture, puis les boîtes rangées
 * par produit, chacune avec « Ajuster » déplié dans sa carte, puis les derniers mouvements et « Tout le journal », enfin les
 * boîtes vides repliées. [bandeau] : le bandeau « Annuler » qui suit un geste ;
 * [erreur] : un enregistrement échoué.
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
                    Row(Modifier.padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        groupe.dessin?.let { DessinDuProduit(it, groupe.nom, p, gestes.onAspect) }
                        Column(Modifier.weight(1f).padding(start = if (groupe.dessin != null) 12.dp else 0.dp).semantics(mergeDescendants = true) { heading() }) {
                            Texte(groupe.nom, Typo.item)
                            groupe.ratio?.let { Texte(it, Typo.label, Modifier.padding(top = 2.dp)) }
                        }
                    }
                    groupe.boites.forEachIndexed { i, b -> CarteDeBoite(b, p * 10 + i, gestes) }
                }
                if (etat.equivalents.isNotEmpty()) {
                    Section(etat.titreEquivalents, majuscules = false)
                    Equivalents(etat.equivalents, gestes)
                }
                Section("Historique des boîtes")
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

/**
 * Le dessin du produit, ou sa silhouette en pointillé, dans un petit cadre qui s'enfonce sous le doigt, comme les cartes :
 * le toucher ouvre « Choisir son aspect ».
 */
@Composable
private fun DessinDuProduit(d: DessinProduit, nom: String, graine: Int, onAspect: (ProduitId) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Box(
        Modifier
            .size(60.dp)
            .encre(Couleurs.Blanc, Coins.Etiquette, Ombre.Petite, graine = graine + 40, enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.Button) { onAspect(d.produit) }
            .semantics { contentDescription = "${d.action} : $nom" },
        contentAlignment = Alignment.Center,
    ) {
        DessinAspect(d.silhouette, d.aspect, Modifier.size(42.dp))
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
        // en tête ce qui décide : combien de jours il reste ; le compte d'unités le précise
        val (gros, petit) = if (etat.enJours) etat.couverture to etat.stock else etat.stock to etat.couverture
        Texte(gros, Typo.handLg.copy(fontSize = Typo.title.fontSize))
        Texte(petit, Typo.small, Modifier.padding(top = 2.dp))
        if (etat.mentions.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                etat.mentions.forEachIndexed { i, m -> Mention(m, 70 + i) }
            }
        }
    }
}

/** La carte d'une boîte : statut, unités restantes sur initiales, entrée et péremption ; « Ajuster », ou son panneau déplié. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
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
            // deux actions rares : des liens côte à côte, pour que la quantité reste ce qu'on voit (DESIGN.md)
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                BoutonLien("Corriger", { gestes.onAjuster(b.id) }, description = "Corriger cette boîte, ${b.quantite}")
                BoutonLien(b.autrePrescription, { gestes.onAutrePrescription(b.id) })
            }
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
            BoutonLien("Annuler", gestes.onFermerAjustement, description = "Ne pas corriger cette boîte")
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
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .encre(
                if (r.choisie) Couleurs.Pervenche else Couleurs.Blanc, Coins.Pilule, Ombre.Petite,
                graine = graine + r.libelle.length, enfoncement = { if (appuye) 1f else 0f },
            )
            .clickable(interactions, indication = null, role = Role.RadioButton, onClick = onClick)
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

/** Les produits équivalents : nom, équivalence en clair, « Modifier l'équivalence » et « Ce n'est pas ce médicament », dépliés sur place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Equivalents(equivalents: List<ProduitEquivalent>, gestes: GestesDetail) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .encre(Couleurs.Papier, Coins.Carte, Ombre.Moyenne, graine = 41)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        equivalents.forEachIndexed { i, e ->
            if (i > 0) Filet()
            Column(Modifier.padding(vertical = 8.dp)) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Texte(e.nom, Typo.small.copy(fontWeight = FontWeight(700)))
                    Texte(e.ratio, Typo.label, Modifier.padding(top = 2.dp))
                }
                val ratio = e.ratioOuvert
                val retrait = e.retrait
                when {
                    ratio != null -> PanneauDuRatio(ratio, gestes, 43 + i)
                    retrait != null -> PanneauRetrait(e.nom, retrait, gestes)
                    else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BoutonLien(e.modifier, { gestes.onModifierRatio(e.produit) }, description = "${e.modifier}, ${e.nom}")
                        BoutonLien(e.pasCeMedicament, { gestes.onPasCeMedicament(e.produit) }, description = "${e.pasCeMedicament} : ${e.nom}")
                    }
                }
            }
        }
    }
}

/** « Modifier le ratio » ouvert : la phrase et son champ, « Annuler », « Enregistrer ». */
@Composable
private fun PanneauDuRatio(p: PanneauRatio, gestes: GestesDetail, graine: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        PhraseDuRatio(p.phrase, graine, gestes.onRatio)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            BoutonLien("Annuler", gestes.onFermerRatio, description = "Garder l'équivalence")
            BoutonEncre("Enregistrer", gestes.onEnregistrerRatio, actif = p.peutEnregistrer)
        }
    }
}

/** La phrase du ratio : « 1 comprimé de X = », le champ, « comprimé(s) de Y ». */
@Composable
private fun PhraseDuRatio(phrase: PhraseRatio, graine: Int, onValeur: (String) -> Unit) {
    Texte(phrase.avant, Typo.small)
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChampNombre(phrase.valeur, phrase.aRemplir, graine, "équivalence, ${phrase.avant} ${phrase.apres}", KeyboardType.Decimal, onValeur)
        Texte(phrase.apres, Typo.small, Modifier.weight(1f))
    }
}

/** « Ce n'est pas ce médicament » ouvert : chaque boîte à régler et ses deux gestes, ou « Confirmer » quand il n'en reste pas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanneauRetrait(nom: String, p: PanneauPasCeMedicament, gestes: GestesDetail) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Texte(p.phrase, Typo.hand)
        p.boites.forEach { b ->
            Column(Modifier.padding(top = 10.dp)) {
                Texte(b.texte, Typo.label)
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BoutonPetit(p.changer, { gestes.onChangerDePrescription(b.id) }, Modifier.semantics { contentDescription = "${p.changer}, $nom, ${b.texte}" })
                    BoutonPetit(p.sortir, { gestes.onSortirDuStock(b.id) }, Modifier.semantics { contentDescription = "${p.sortir}, $nom, ${b.texte}" })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            BoutonLien("Annuler", gestes.onFermerPasCeMedicament, description = "Garder ce médicament")
            if (p.peutConfirmer) BoutonEncre("Confirmer", gestes.onConfirmerPasCeMedicament)
        }
    }
}

/**
 * La feuille « Pour quelle prescription est cette boîte ? » : les probables d'abord, puis les autres prescriptions ; une fois
 * choisie une prescription sans équivalence avec le produit, la phrase du ratio et « Enregistrer ».
 */
@Composable
fun FeuilleReaffectation(
    etat: FeuilleReaffectationEtat,
    onChoisir: (LigneId) -> Unit,
    onRatio: (String) -> Unit,
    onEnregistrer: () -> Unit,
    onFermer: () -> Unit,
) {
    FeuilleDuBas(etat.titre, onFermer) {
        Texte(etat.produit, Typo.small, Modifier.padding(bottom = 12.dp))
        val ratio = etat.ratio
        val choisie = etat.choisie
        if (ratio != null && choisie != null) {
            Texte("pour ${choisie.libelle} · ${choisie.ordonnance}", Typo.label, Modifier.padding(bottom = 10.dp))
            PhraseDuRatio(ratio, 17, onRatio)
            BoutonEncre("Enregistrer", onEnregistrer, Modifier.fillMaxWidth().padding(top = 16.dp), actif = etat.peutEnregistrer)
            return@FeuilleDuBas
        }
        if (etat.probables.isEmpty() && etat.autres.isEmpty()) {
            Texte("Aucune autre prescription dans tes ordonnances en cours.", Typo.hand)
        }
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
                    val action = b.action
                    if (b.remise == null && action != null) BoutonPetit(action, { gestes.onRemettre(b.id) })
                }
                b.remise?.let { Panneau(it, gestes, 61 + i) }
            }
        }
    }
}

@Composable
private fun Section(titre: String, nombre: String? = null, majuscules: Boolean = true) {
    Row(
        Modifier.padding(top = 8.dp, bottom = 10.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // un titre qui nomme un médicament garde sa casse : « 10 MG » se lit mal
        Texte(if (majuscules) titre.uppercase() else titre, Typo.label.copy(fontWeight = FontWeight(750), letterSpacing = if (majuscules) 0.8.sp else 0.sp))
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

