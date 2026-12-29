package app.mediplanner.ui.composants

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.painterResource
import app.mediplanner.R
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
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

private fun choisirDate(context: Context, d: LocalDate, onChoisir: (LocalDate) -> Unit) =
    DatePickerDialog(
        context,
        { _, annee, mois, jour -> onChoisir(LocalDate(annee, mois + 1, jour)) },
        d.year, d.month.ordinal, d.day,
    ).show()

/**
 * Panneau de champs compact : une carte blanche, une rangée de 48 dp par champ, libellé à gauche et valeur à droite,
 * séparées par un filet. Pour les formulaires courts qu'on veut voir d'un coup d'oeil.
 */
@Composable
fun PanneauChamps(modifier: Modifier = Modifier, rangees: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = 7)
            .padding(horizontal = 14.dp, vertical = 2.dp),
        content = rangees,
    )
}

/** Filet entre deux rangées d'un panneau ou d'une liste dans une carte. */
@Composable
fun Filet() = Box(Modifier.fillMaxWidth().height(1.5.dp).background(Couleurs.Encre.copy(alpha = .12f)))

@Composable
private fun Rangee(libelle: String, modifier: Modifier = Modifier, valeur: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte(libelle, Typo.label, Modifier.width(112.dp))
        valeur()
    }
}

/** Cadre en pointillé d'une valeur encore à saisir ou à choisir, pour ne pas la prendre pour une valeur. */
fun Modifier.cadrePointille(rayon: Dp = 8.dp): Modifier = drawBehind {
    drawRoundRect(
        Couleurs.Encre,
        cornerRadius = CornerRadius(rayon.toPx()),
        style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * Rangée de nombre d'un [PanneauChamps] : − et + de part et d'autre du nombre, qui se tape aussi au clavier pour une
 * grande valeur. [facultatif] : − efface le nombre depuis 1, et [indication] dit alors qu'il n'y en a pas ; sinon − s'arrête à 1.
 */
@Composable
fun RangeeNombre(
    libelle: String,
    valeur: String,
    onChange: (String) -> Unit,
    indication: String = "",
    facultatif: Boolean = false,
    max: Int = 999,
) {
    val n = valeur.toIntOrNull()
    Rangee(libelle, Modifier.padding(vertical = 6.dp)) {
        BoutonRond(
            R.drawable.ic_minus, "$libelle : un de moins", actif = n != null && (facultatif || n > 1),
            onClick = { onChange(if (n == null || n <= 1) "" else (n - 1).toString()) },
        )
        BasicTextField(
            value = valeur,
            onValueChange = onChange,
            singleLine = true,
            textStyle = Typo.body.copy(textAlign = TextAlign.Center),
            cursorBrush = SolidColor(Couleurs.Encre),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).semantics { contentDescription = libelle },
            decorationBox = { champ ->
                Box(contentAlignment = Alignment.Center) {
                    if (valeur.isEmpty() && indication.isNotEmpty()) {
                        Texte(indication, Typo.body.copy(color = Couleurs.Encre.copy(alpha = .5f)))
                    }
                    champ()
                }
            },
        )
        BoutonRond(R.drawable.ic_plus, "$libelle : un de plus", actif = (n ?: 0) < max, onClick = { onChange(((n ?: 0) + 1).toString()) })
    }
}

/** Rangée de saisie de texte d'un [PanneauChamps]. [chiffres] : clavier numérique ; [fin] : posé à droite du champ. */
@Composable
fun RangeeTexte(
    libelle: String,
    valeur: String,
    onChange: (String) -> Unit,
    indication: String = "",
    chiffres: Boolean = false,
    fin: (@Composable RowScope.() -> Unit)? = null,
) {
    Rangee(libelle) {
        BasicTextField(
            value = valeur,
            onValueChange = onChange,
            singleLine = true,
            textStyle = Typo.body,
            cursorBrush = SolidColor(Couleurs.Encre),
            keyboardOptions = if (chiffres) KeyboardOptions(keyboardType = KeyboardType.Number)
            else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f).semantics { contentDescription = libelle },
            decorationBox = { champ ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (valeur.isEmpty() && indication.isNotEmpty()) {
                        Texte(indication, Typo.body.copy(color = Couleurs.Encre.copy(alpha = .5f)))
                    }
                    champ()
                }
            },
        )
        fin?.invoke(this)
    }
}

/**
 * Rangée de choix d'un [PanneauChamps] : des segments côte à côte sur toute la largeur, le segment choisi en pervenche
 * (DESIGN.md). [libelle] n'est pas affiché, il est lu avec chaque segment.
 */
@Composable
fun RangeeSegments(libelle: String, options: List<String>, choisie: Int, onChoisir: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, option ->
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .encre(if (i == choisie) Couleurs.Pervenche else Couleurs.Blanc, Coins.Pilule, Ombre.Petite, graine = i + option.length)
                    .clickable(role = Role.RadioButton) { onChoisir(i) }
                    .semantics {
                        selected = i == choisie
                        contentDescription = "$libelle : $option"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Texte(option, Typo.small)
            }
        }
    }
}

/** Rangée de date d'un [PanneauChamps] : toute la rangée ouvre le sélecteur de date d'Android. */
@Composable
fun RangeeDate(
    libelle: String,
    texte: String,
    date: LocalDate?,
    parDefaut: LocalDate,
    onChoisir: (LocalDate) -> Unit,
    indication: String = "Choisir",
) {
    val context = LocalContext.current
    Rangee(
        libelle,
        Modifier
            .clickable(role = Role.Button, onClickLabel = "Choisir la date") { choisirDate(context, date ?: parDefaut, onChoisir) }
            .semantics(mergeDescendants = true) { contentDescription = "$libelle : ${texte.ifEmpty { "à choisir" }}" },
    ) {
        if (texte.isEmpty()) {
            // date à saisir : l'indication dans un cadre en pointillé, pour ne pas la prendre pour une valeur
            Box(Modifier.weight(1f)) {
                Texte(
                    indication,
                    Typo.handSm,
                    Modifier
                        .cadrePointille()
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        } else {
            Texte(texte, Typo.body, Modifier.weight(1f))
        }
        Image(painterResource(R.drawable.ic_chev), null, Modifier.size(18.dp))
    }
}
