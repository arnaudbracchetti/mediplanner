package app.mediplanner.ui.composants

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.ui.accueil.MomentFrise
import app.mediplanner.ui.accueil.RondFrise
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * Frise de la journée : un rond par prise du jour, dans l'ordre des moments, avec le moment, l'heure prévue et ce qui s'est
 * passé. Menthe + coche = effectuée, moitié menthe moitié orange = en partie, corail = à l'heure ou en retard, encre + « ! »
 * = manquée, pointillé + croix = sautée, blanc = à venir. La prise affichée sur l'accueil est entourée de citron. Un moment
 * sans prise ce jour-là n'a pas de rond. Chaque état est aussi dit en mots aux lecteurs d'écran.
 */
@Composable
fun Frise(moments: List<MomentFrise>, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Papier, ombre = Ombre(4.dp, 5.dp), graine = 11)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        moments.forEach { m ->
            Column(
                Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = "${m.nom} ${m.heure}, ${enMots(m.rond)}, ${m.detail}" + if (m.affichee) ", affichée" else ""
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Rond(m.rond, m.affichee)
                Texte(m.nom, Typo.caption.copy(fontWeight = FontWeight(700)))
                Texte(m.heure, Typo.handXs)
                Texte(m.detail, Typo.handXs.copy(textAlign = TextAlign.Center), maxLignes = 2)
            }
        }
    }
}

@Composable
private fun Rond(rond: RondFrise, affichee: Boolean) {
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
}
