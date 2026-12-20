package app.mediplanner.ui.ordonnances

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Devenir
import app.mediplanner.core.BoiteId
import app.mediplanner.ui.composants.BoutonEncre
import app.mediplanner.ui.composants.BoutonPetit
import app.mediplanner.ui.composants.FeuilleDuBas
import app.mediplanner.ui.composants.OptionFeuille
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Typo

/**
 * La feuille « Que deviennent ces boîtes ? » : une rangée par prescription qui perd ses boîtes, et sous elle chaque boîte avec
 * ses choix ; le bouton encre du geste, bloqué tant qu'une boîte attend un choix ; « Annuler », comme le voile et le retour, annule le geste lui-même.
 */
@Composable
fun FeuilleDevenirEcran(
    etat: FeuilleDevenirEtat,
    onChoisir: (BoiteId, Devenir) -> Unit,
    onValider: () -> Unit,
    onAnnuler: () -> Unit,
) {
    FeuilleDuBas(etat.titre, onAnnuler) {
        etat.mention?.let { Texte(it, Typo.hand, Modifier.padding(bottom = 12.dp)) }
        etat.rangees.forEach { r ->
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Texte(r.libelle, Typo.title, Modifier.semantics { heading() })
                Texte(r.detail, Typo.small, Modifier.padding(bottom = 8.dp))
                r.boites.forEach { b ->
                    Texte(b.texte, Typo.label, Modifier.padding(top = 4.dp, bottom = 6.dp))
                    b.sansCompatible?.let { Texte(it, Typo.handSm, Modifier.padding(bottom = 6.dp)) }
                    b.options.forEach { o -> OptionFeuille(o.texte, o.choisie, { onChoisir(b.boite, o.devenir) }) }
                }
            }
        }
        etat.avertissement?.let { Texte(it, Typo.hand, Modifier.padding(bottom = 16.dp)) }
        BoutonEncre(etat.bouton, onValider, Modifier.fillMaxWidth(), actif = etat.peutValider)
        BoutonPetit("Annuler", onAnnuler, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}
