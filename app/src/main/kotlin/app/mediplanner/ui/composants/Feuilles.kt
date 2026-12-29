package app.mediplanner.ui.composants

import android.app.TimePickerDialog
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre
import kotlinx.datetime.LocalTime

/**
 * Feuille du bas (DESIGN.md) : un voile sur l'écran, puis un panneau papier posé à plat en bas.
 * Toucher le voile ou le retour système la ferme. Le [contenu] défile si la feuille est plus haute que l'écran.
 * [avantTitre] : un dessin facultatif devant le titre. [apresTitre] : un lien facultatif à sa droite, au bout de la ligne.
 * Elle s'ouvre souvent pendant une saisie : elle ferme le clavier, qui la cacherait, et reste au-dessus s'il revient.
 */
@Composable
fun FeuilleDuBas(
    titre: String,
    onFermer: () -> Unit,
    avantTitre: (@Composable () -> Unit)? = null,
    apresTitre: (@Composable () -> Unit)? = null,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onFermer)
    val clavier = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) {
        focus.clearFocus()
        clavier?.hide()
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Couleurs.Encre.copy(alpha = .35f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Fermer", onClick = onFermer),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 24.dp)
                .fillMaxWidth()
                .encre(Couleurs.Papier, Coins.Grande, Ombre.Aucune, graine = titre.length)
                // le panneau ne se ferme pas quand on le touche
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {})
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        ) {
            Row(
                Modifier.padding(bottom = if (avantTitre == null) 12.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                avantTitre?.invoke()
                Texte(titre, Typo.title, Modifier.weight(1f, fill = apresTitre != null).semantics { heading() })
                apresTitre?.invoke()
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = contenu)
        }
    }
}

/** Rangée d'une liste de choix dans une feuille du bas : 52 dp, citron si [choisie]. */
@Composable
fun OptionFeuille(texte: String, choisie: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .heightIn(min = 52.dp)
            .encre(if (choisie) Couleurs.Citron else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = texte.length)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = choisie }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Texte(texte, Typo.body.copy(fontWeight = FontWeight(700)))
    }
}

/** Valeur manuscrite d'une grille de choix (choix fin d'une dose) : 56 dp, citron si [choisie]. */
@Composable
fun BoutonValeur(texte: String, choisie: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Box(
        modifier
            .heightIn(min = 56.dp)
            .encre(if (choisie) Couleurs.Citron else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = texte.hashCode(), enfoncement = { if (appuye) 1f else 0f })
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { selected = choisie },
        contentAlignment = Alignment.Center,
    ) {
        Texte(texte, Typo.handTitle.copy(textAlign = TextAlign.Center))
    }
}

/**
 * Pilule blanche avec chevron, qui ouvre une liste de choix (unité, contenant).
 * [aChoisir] : rien n'est encore choisi ; la pilule est un cadre en pointillé et [texte] l'indication, comme une date à saisir.
 */
@Composable
fun PiluleChoix(texte: String, onClickLabel: String, onClick: () -> Unit, modifier: Modifier = Modifier, aChoisir: Boolean = false) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Row(
        modifier
            .heightIn(min = 48.dp)
            .then(
                if (aChoisir) Modifier.padding(vertical = 4.dp).cadrePointille(20.dp)
                else Modifier.encre(Couleurs.Blanc, Coins.Pilule, Ombre.Petite, graine = 5, enfoncement = { if (appuye) 1f else 0f }),
            )
            .clickable(interactions, indication = null, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Texte(texte, if (aChoisir) Typo.handSm else Typo.small.copy(fontWeight = FontWeight(650)))
        Image(painterResource(R.drawable.ic_chev), null, Modifier.size(16.dp))
    }
}

/** Sélecteur d'heure d'Android, en 24 h. */
fun choisirHeure(context: Context, heure: LocalTime, onChoisir: (LocalTime) -> Unit) =
    TimePickerDialog(context, { _, h, m -> onChoisir(LocalTime(h, m)) }, heure.hour, heure.minute, true).show()
