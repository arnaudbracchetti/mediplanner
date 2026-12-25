package app.mediplanner.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.mediplanner.R

private fun variable(res: Int, poids: Int) =
    Font(res, FontWeight(poids), variationSettings = FontVariation.Settings(FontVariation.weight(poids)))

/** [LARGEURS] : de la lettre normale à la plus étroite que la police sache dessiner. */
private val LARGEURS = listOf(100f, 85f, 75f)

private val POIDS = listOf(300, 500, 600, 650, 700, 750, 800)

/** Grotesque qui structure l'écran. */
val Bricolage = FontFamily(POIDS.map { variable(R.font.bricolage_grotesque, it) })

/**
 * La même en 750, de plus en plus étroite : un nom trop long pour sa petite pastille se resserre, parce que 12 sp est déjà le
 * minimum.
 */
val BricolageResserree = LARGEURS.map { largeur ->
    FontFamily(
        Font(
            R.font.bricolage_grotesque, FontWeight(750),
            variationSettings = FontVariation.Settings(FontVariation.weight(750), FontVariation.width(largeur)),
        ),
    )
}

/** Écriture au feutre : heures, quantités, consignes. Jamais pour un titre ni un bouton. */
val Shantell = FontFamily(POIDS.map { variable(R.font.shantell_sans, it) })

private fun style(famille: FontFamily, taille: Int, poids: Int, interligne: Double, espacement: Double = 0.0) =
    TextStyle(
        fontFamily = famille,
        fontSize = taille.sp,
        fontWeight = FontWeight(poids),
        lineHeight = interligne.em,
        letterSpacing = espacement.em,
        color = Couleurs.Encre,
    )

/** Les tailles de DESIGN.md (en-tête "typography"), toujours les mêmes, 12 sp minimum. */
object Typo {
    /** L'heure de l'alarme plein écran, lue de loin. Nulle part ailleurs. */
    val horloge = style(Bricolage, 58, 800, 1.0, -0.04)
    val display = style(Bricolage, 40, 800, 1.0, -0.03)
    val headline = style(Bricolage, 28, 800, 1.05, -0.03)
    val title = style(Bricolage, 22, 800, 1.1, -0.02)
    val button = style(Bricolage, 18, 750, 1.0, -0.01)
    val item = style(Bricolage, 17, 700, 1.15, -0.01)
    val body = style(Bricolage, 16, 500, 1.35)
    val action = style(Bricolage, 15, 700, 1.2)
    val small = style(Bricolage, 14, 600, 1.3)
    val label = style(Bricolage, 13, 650, 1.25)
    val caption = style(Bricolage, 12, 650, 1.2)

    /** Une valeur qu'on règle : dose, heure d'une prise. */
    val handTitle = style(Shantell, 22, 700, 1.1, -0.02)
    val handLg = style(Shantell, 17, 700, 1.2)
    val hand = style(Shantell, 16, 500, 1.4)
    val handTag = style(Shantell, 15, 700, 1.2)
    val handSm = style(Shantell, 14, 500, 1.4)
    val handXs = style(Shantell, 12, 500, 1.2)
}
