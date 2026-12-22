package app.mediplanner.ui.reglages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Moment
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.choisirHeure
import app.mediplanner.ui.ordonnances.OptionJour
import app.mediplanner.ui.theme.Coins
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Ombre
import app.mediplanner.ui.theme.Typo
import app.mediplanner.ui.theme.encre
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

/** Les gestes de la section « Heures des moments ». Par défaut, aucun (captures). */
class ActionsHeures(
    /** L'heure choisie au sélecteur pour un moment, habituelle ou alternative. */
    val onHeure: (moment: Moment, alternative: Boolean, heure: LocalTime) -> Unit = { _, _, _ -> },
    val onBasculerAlternatives: () -> Unit = {},
    val onJour: (DayOfWeek) -> Unit = {},
)

/**
 * La section « Heures des moments » : une carte des heures habituelles, une ligne par moment qui ouvre le sélecteur
 * d'heure ; le message d'une heure refusée ; l'interrupteur « Autres heures certains jours » et, activé, les jours à cocher
 * et la carte des heures alternatives.
 */
@Composable
internal fun SectionHeuresDesMoments(section: SectionHeures, actions: ActionsHeures) {
    Texte("Heures des moments", Typo.title, Modifier.padding(bottom = 10.dp).semantics { heading() })
    CarteHeures(section.habituelles, alternative = false, actions, graine = 17)
    Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (section.message != null) {
            Texte(
                section.message,
                Typo.body,
                Modifier
                    .padding(bottom = 16.dp)
                    .fillMaxWidth()
                    .encre(Couleurs.JaunePastille, Coins.Carte, Ombre.Aucune, graine = 19)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
    ReglageInterrupteur(
        "Autres heures certains jours", section.alternativesActives, section.explicationAlternatives,
        actions.onBasculerAlternatives, graine = 23,
        bas = if (section.alternativesActives) 12.dp else 24.dp,
    )
    if (section.alternativesActives) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            section.jours.forEach { CaseJour(it, { actions.onJour(it.jour) }, Modifier.weight(1f)) }
        }
        CarteHeures(section.alternatives, alternative = true, actions, graine = 29)
    }
}

/** Une carte de quatre lignes, une par moment : le nom du moment et son heure manuscrite, qui ouvre le sélecteur. */
@Composable
private fun CarteHeures(lignes: List<HeureMoment>, alternative: Boolean, actions: ActionsHeures, graine: Int) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .encre(Couleurs.Blanc, Coins.Carte, Ombre.Moyenne, graine = graine)
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        lignes.forEach { ligne ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = "Changer l'heure") {
                        choisirHeure(context, ligne.valeur) { actions.onHeure(ligne.moment, alternative, it) }
                    }
                    .semantics(mergeDescendants = true) { contentDescription = "${ligne.libelle} : ${ligne.heure}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Texte(ligne.libelle, Typo.item, Modifier.weight(1f))
                Texte(ligne.heure, Typo.handLg)
            }
        }
    }
}

/** Un jour à cocher : citron quand il est coché. */
@Composable
private fun CaseJour(jour: OptionJour, onClick: () -> Unit, modifier: Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val appuye by interactions.collectIsPressedAsState()
    Box(
        modifier
            .heightIn(min = 48.dp)
            .encre(if (jour.coche) Couleurs.Citron else Couleurs.Blanc, Coins.Carte, Ombre.Petite, graine = jour.jour.ordinal + 31, enfoncement = { if (appuye) 1f else 0f })
            .toggleable(jour.coche, interactions, indication = null, role = Role.Checkbox, onValueChange = { onClick() })
            .semantics { contentDescription = jour.nom },
        contentAlignment = Alignment.Center,
    ) {
        Texte(jour.court, Typo.small.copy(fontWeight = FontWeight(700)))
    }
}
