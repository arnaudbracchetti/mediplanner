package app.mediplanner.ui.ordonnances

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BarreRetourModifiable
import app.mediplanner.ui.composants.BoutonPetit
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

@Composable
fun ListeOrdonnancesEcran(
    cartes: List<CarteOrdonnance>,
    onNouvelle: () -> Unit,
    onOuvrir: (OrdonnanceId) -> Unit,
    onRetour: () -> Unit,
) = Page("Ordonnances", onRetour, action = { BoutonPrincipal("Nouvelle ordonnance", onNouvelle, Modifier.fillMaxWidth()) }) {
    if (cartes.isEmpty()) {
        Texte(
            "Aucune ordonnance pour l'instant. Saisis la première pour que l'appli connaisse ton traitement.",
            Typo.hand,
            Modifier.padding(top = 8.dp),
        )
    }
    cartes.forEachIndexed { i, carte ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = i + 3)
                .clickable(role = Role.Button, onClickLabel = "Ouvrir l'ordonnance") { onOuvrir(carte.id) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Texte(carte.prescripteur, Typo.item, Modifier.weight(1f))
                Texte(carte.statut, Typo.handTag)
            }
            Texte(carte.detail, Typo.label, Modifier.padding(top = 4.dp))
            Texte(carte.validite, Typo.handSm, Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
fun FicheOrdonnanceEcran(etat: FicheOrdonnanceEtat, onRetour: () -> Unit) = Page(etat.prescripteur, onRetour) {
    Texte(etat.detail, Typo.body)
    Row(Modifier.padding(top = 4.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Texte(etat.validite, Typo.handSm)
        Texte("· ${etat.statut}", Typo.handSm)
    }
    Texte("Lignes", Typo.title, Modifier.padding(bottom = 12.dp).semantics { heading() })
    etat.lignes.forEachIndexed { i, ligne -> CarteLigne(ligne, i) }
}

@Composable
fun SaisieEnTeteEcran(
    etat: SaisieEtat,
    date: LocalDate,
    finDeValidite: LocalDate?,
    onDate: (LocalDate) -> Unit,
    onPrescripteur: (String) -> Unit,
    onFinDeValidite: (LocalDate) -> Unit,
    onAjouterLigne: () -> Unit,
    onValider: () -> Unit,
    onRetour: () -> Unit,
) = Page(
    "Nouvelle ordonnance",
    onRetour,
    sousTitre = "à renouveler",
    action = {
        if (etat.aide != null) {
            Texte(etat.aide, Typo.handSm.copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }
        BoutonPrincipal("Valider l'ordonnance", onValider, Modifier.fillMaxWidth(), actif = etat.peutValider)
    },
) {
    PanneauChamps {
        RangeeDate("Date", etat.date, date, date, onDate)
        Filet()
        RangeeTexte("Prescripteur", etat.prescripteur, onPrescripteur, indication = "Dr Martin")
        Filet()
        RangeeDate("Valable jusqu'au", etat.finDeValidite, finDeValidite, date, onFinDeValidite)
    }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte("Lignes", Typo.title, Modifier.weight(1f).semantics { heading() })
        BoutonPetit("Ajouter", onAjouterLigne, icone = R.drawable.ic_plus)
    }
    if (etat.lignes.isEmpty()) {
        Texte("Aucune ligne pour l'instant. Ajoute les médicaments de l'ordonnance un par un.", Typo.handSm)
    } else {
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
}

@Composable
fun RechercheEcran(
    texte: String,
    etat: RechercheEtat,
    onTaper: (String) -> Unit,
    onChoisir: (EntreeMedicament) -> Unit,
    onTelQuel: () -> Unit,
    onRetour: () -> Unit,
) = Page("Ajouter une ligne", onRetour) {
    ChampTexte(
        "Médicament",
        texte,
        onTaper,
        indication = "Nom tel qu'écrit sur l'ordonnance",
        focusAuDemarrage = true,
        onValider = onTelQuel,
    )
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

@Composable
fun PosologieEcran(
    etat: PosologieEtat,
    onLibelle: (String) -> Unit,
    onPlus: (Moment) -> Unit,
    onMoins: (Moment) -> Unit,
    onAjouter: () -> Unit,
    onRetour: () -> Unit,
) = Page(
    etat.libelle,
    onRetour,
    action = { BoutonPrincipal("Ajouter la ligne", onAjouter, Modifier.fillMaxWidth(), actif = etat.peutAjouter) },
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        etat.colonnes.forEachIndexed { i, colonne ->
            Column(
                Modifier
                    .weight(1f)
                    .encre(if (colonne.active) Couleurs.Citron else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = i + 11)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Texte(colonne.nom, Typo.caption)
                BoutonRond(R.drawable.ic_plus, "Plus ${colonne.nom.lowercase()}", true, { onPlus(colonne.moment) })
                Texte(
                    colonne.valeur,
                    Typo.handLg.copy(color = Couleurs.Encre.copy(alpha = if (colonne.active) 1f else .4f)),
                    Modifier.semantics { contentDescription = colonne.description },
                )
                BoutonRond(R.drawable.ic_minus, "Moins ${colonne.nom.lowercase()}", colonne.moinsActif, { onMoins(colonne.moment) })
            }
        }
    }
    Texte("Tous les jours", Typo.body, Modifier.padding(top = 20.dp))
    Texte(etat.resume, Typo.hand, Modifier.padding(top = 8.dp))
    Spacer(Modifier.heightIn(min = 8.dp))
}
