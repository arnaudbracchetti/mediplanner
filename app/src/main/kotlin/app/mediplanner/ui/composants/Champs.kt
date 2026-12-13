package app.mediplanner.ui.composants

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre
import kotlinx.datetime.LocalDate

/**
 * Champ texte (DESIGN.md, Inputs) : contour et ombre petite du sélecteur, fond blanc, libellé au-dessus.
 * [focusAuDemarrage] place le curseur dedans et ouvre le clavier dès l'affichage.
 */
@Composable
fun ChampTexte(
    libelle: String,
    valeur: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    indication: String = "",
    focusAuDemarrage: Boolean = false,
    onValider: (() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val clavier = LocalSoftwareKeyboardController.current
    if (focusAuDemarrage) {
        LaunchedEffect(Unit) {
            focus.requestFocus()
            clavier?.show()
        }
    }
    Column(modifier) {
        Texte(libelle, Typo.label, Modifier.padding(bottom = 6.dp))
        BasicTextField(
            value = valeur,
            onValueChange = onChange,
            singleLine = true,
            textStyle = Typo.body,
            cursorBrush = SolidColor(Couleurs.Encre),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (onValider != null) ImeAction.Done else ImeAction.Default,
            ),
            keyboardActions = KeyboardActions(onDone = { onValider?.invoke() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = libelle },
            decorationBox = { champ ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .encre(Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = libelle.length)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (valeur.isEmpty() && indication.isNotEmpty()) {
                        Texte(indication, Typo.body.copy(color = Couleurs.Encre.copy(alpha = .5f)))
                    }
                    champ()
                }
            },
        )
    }
}

/** Champ date : affiche [texte] (vide = [indication]) et ouvre le sélecteur de date d'Android. */
@Composable
fun ChampDate(
    libelle: String,
    texte: String,
    date: LocalDate?,
    parDefaut: LocalDate,
    onChoisir: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    indication: String = "Choisir une date",
) {
    val context = LocalContext.current
    Column(modifier) {
        Texte(libelle, Typo.label, Modifier.padding(bottom = 6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .encre(Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = libelle.length)
                .clickable(role = Role.Button, onClickLabel = "Choisir la date") {
                    val d = date ?: parDefaut
                    DatePickerDialog(
                        context,
                        { _, annee, mois, jour -> onChoisir(LocalDate(annee, mois + 1, jour)) },
                        d.year, d.month.ordinal, d.day,
                    ).show()
                }
                .semantics { contentDescription = "$libelle : ${texte.ifEmpty { "à choisir" }}" }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (texte.isEmpty()) {
                Texte(indication, Typo.body.copy(color = Couleurs.Encre.copy(alpha = .5f)))
            } else {
                Texte(texte, Typo.body)
            }
        }
    }
}
