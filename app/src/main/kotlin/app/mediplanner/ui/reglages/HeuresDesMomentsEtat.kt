package app.mediplanner.ui.reglages

import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import app.mediplanner.ui.heure
import app.mediplanner.ui.ordonnances.OptionJour
import app.mediplanner.ui.ordonnances.optionsJours
import kotlinx.datetime.LocalTime

/** Un moment et son [heure] (« 8h00 ») ; [valeur] ouvre le sélecteur d'heure sur l'heure actuelle. */
data class HeureMoment(val moment: Moment, val libelle: String, val heure: String, val valeur: LocalTime)

/**
 * La section « Heures des moments » : les heures [habituelles], l'interrupteur « Autres heures certains jours » et ce qu'il
 * fait ; activé, les [jours] à cocher et les heures [alternatives] (listes vides sinon). [message] : pourquoi la dernière
 * heure choisie a été refusée, null sinon.
 */
data class SectionHeures(
    val habituelles: List<HeureMoment>,
    val alternativesActives: Boolean,
    val explicationAlternatives: String,
    val jours: List<OptionJour>,
    val alternatives: List<HeureMoment>,
    val message: String?,
)

/** La dernière heure choisie pour le [moment], refusée parce qu'elle cassait l'ordre des moments ; [alternative] : dans le jeu alternatif. */
data class RefusHeure(val moment: Moment, val alternative: Boolean)

/** La section « Heures des moments » depuis les [heures] réglées, et le [refus] de la dernière heure choisie s'il y en a un. */
fun sectionHeures(heures: HeuresReglees, refus: RefusHeure? = null): SectionHeures {
    val alternatives = heures.alternatives
    return SectionHeures(
        habituelles = heuresDuJeu(heures.habituelles),
        alternativesActives = alternatives != null,
        explicationAlternatives = if (alternatives != null) {
            "Les jours cochés, les rappels suivent ces heures-là."
        } else {
            "Par exemple pour se lever plus tard le week-end."
        },
        jours = if (alternatives == null) emptyList() else optionsJours(alternatives.jours),
        alternatives = alternatives?.let { heuresDuJeu(it.heures) } ?: emptyList(),
        message = refus?.let { r ->
            val jeu = if (r.alternative) alternatives?.heures ?: return@let null else heures.habituelles
            message(r.moment, jeu)
        },
    )
}

/** Les quatre moments du jeu, chacun avec son heure. */
private fun heuresDuJeu(heures: HeuresDesMoments) = Moment.entries.map { HeureMoment(it, it.libelle, heure(heures.heure(it)), heures.heure(it)) }

/** « Le midi se règle entre 8h01 et 19h29, pour rester entre le matin et le soir. » */
private fun message(moment: Moment, heures: HeuresDesMoments): String {
    val plage = heures.plage(moment)
    val avant = moment.precedent
    val apres = moment.suivant
    val raison = when {
        avant == null -> "avant ${nom(apres!!)}"
        apres == null -> "après ${nom(avant)}, le même jour"
        else -> "entre ${nom(avant)} et ${nom(apres)}"
    }
    return "${nom(moment).replaceFirstChar(Char::uppercaseChar)} se règle entre ${heure(plage.start)} et ${heure(plage.endInclusive)}, pour rester $raison."
}

private fun nom(moment: Moment) = "le " + moment.libelle.lowercase()
