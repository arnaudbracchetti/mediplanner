package app.mediplanner.ui.accueil

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mediplanner.core.LigneId
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.Pastille
import app.mediplanner.ui.composants.TuilesDose

/** Les gestes de la liste « Si besoin ». */
class GestesSiBesoin(
    val onBasculer: (LigneId) -> Unit,
    val onMoins: (LigneId) -> Unit,
    val onPlus: (LigneId) -> Unit,
    val onNoter: () -> Unit,
    val onFermer: () -> Unit,
)

/**
 * La liste « Si besoin », par-dessus l'accueil et la barre du bas : on coche ce qu'on prend, on ajuste la dose, on maintient
 * la pastille.
 */
@Composable
fun SiBesoinFeuille(etat: SiBesoinEtat, gestes: GestesSiBesoin) {
    FeuilleDuBas("Si besoin", gestes.onFermer) {
        TuilesDose(
            etat.tuiles, "Médicaments si besoin", gestes.onBasculer, gestes.onMoins, gestes.onPlus,
            // l'ombre déborde des tuiles, et la colonne qui défile la rognerait
            Modifier.padding(start = 3.dp, end = 6.dp, top = 3.dp),
        )
        Pastille(
            etat = etat.pastille,
            humeur = Humeur.ATTENTE,
            libelle = etat.libellePastille,
            description = "Maintenir pour noter la prise si besoin",
            onNoter = gestes.onNoter,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp),
            taille = 126.dp,
        )
    }
}
