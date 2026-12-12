package app.mediplanner.ui.composants

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** Texte simple, sans Material : le style vient toujours de Typo. */
@Composable
fun Texte(
    texte: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLignes: Int = Int.MAX_VALUE,
) = BasicText(texte, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLignes)

@Composable
fun Texte(texte: AnnotatedString, style: TextStyle, modifier: Modifier = Modifier) =
    BasicText(texte, modifier, style)
