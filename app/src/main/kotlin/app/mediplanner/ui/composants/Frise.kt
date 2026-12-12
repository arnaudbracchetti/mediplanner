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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mediplanner.R
import app.mediplanner.core.EtatFrise
import app.mediplanner.ui.accueil.MomentFrise
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre

/**
 * Frise de la journée : les 4 moments. Menthe + coche = pris, moitié menthe moitié orange = pris en partie,
 * corail = maintenant, encre = manquée, blanc = à venir. Chaque état est aussi dit en mots aux lecteurs d'écran.
 */
@Composable
fun Frise(moments: List<MomentFrise>, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .encre(Couleurs.Papier, ombre = Ombre(4.dp, 5.dp), graine = 11)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        moments.forEach { m ->
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${m.nom} ${m.heure}, ${enMots(m.etat)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Rond(m.etat)
                Texte(m.nom, Typo.caption.copy(fontWeight = FontWeight(700)))
                Texte(m.heure, Typo.handXs)
            }
        }
    }
}

@Composable
private fun Rond(etat: EtatFrise) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(28.dp)) {
            val bord = 2.5.dp.toPx()
            val r = size.minDimension / 2
            when (etat) {
                EtatFrise.PRIS_EN_PARTIE -> {
                    drawArc(Couleurs.Menthe, 90f, 180f, true, Offset.Zero, Size(r * 2, r * 2))
                    drawArc(Couleurs.Orange, -90f, 180f, true, Offset.Zero, Size(r * 2, r * 2))
                }
                else -> drawCircle(
                    when (etat) {
                        EtatFrise.PRIS -> Couleurs.Menthe
                        EtatFrise.MAINTENANT -> Couleurs.Corail
                        EtatFrise.MANQUEE -> Couleurs.Encre
                        else -> Couleurs.Blanc
                    },
                )
            }
            drawCircle(Couleurs.Encre, r - bord / 2, style = Stroke(bord))
        }
        if (etat == EtatFrise.PRIS) Image(painterResource(R.drawable.ic_check), null, Modifier.size(15.dp))
    }
}

private fun enMots(etat: EtatFrise) = when (etat) {
    EtatFrise.PRIS -> "pris"
    EtatFrise.PRIS_EN_PARTIE -> "pris en partie"
    EtatFrise.MAINTENANT -> "à prendre maintenant"
    EtatFrise.MANQUEE -> "manqué"
    EtatFrise.A_VENIR -> "à venir"
}
