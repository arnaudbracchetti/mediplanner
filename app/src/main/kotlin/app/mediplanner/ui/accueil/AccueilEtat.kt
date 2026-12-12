package app.mediplanner.ui.accueil

import app.mediplanner.core.Apparence
import app.mediplanner.core.EtatFrise
import app.mediplanner.core.Forme
import app.mediplanner.core.Journee
import app.mediplanner.core.Moment
import app.mediplanner.core.Prise
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Tout ce que l'écran Aujourd'hui affiche, déjà mis en mots. */
data class AccueilEtat(
    val date: String,
    val resume: String,
    val moment: String,
    val heure: String,
    val etiquette: Etiquette,
    val tuiles: List<TuileEtat>,
    val descriptionTuiles: String,
    val pastille: EtatPastille,
    val humeur: Humeur,
    val libellePastille: String,
    val descriptionPastille: String,
    val frise: List<MomentFrise>,
)

sealed interface Etiquette {
    data object Aucune : Etiquette
    data class Retard(val texte: String) : Etiquette
    data class Pris(val texte: String) : Etiquette
}

data class TuileEtat(
    val id: String,
    val nom: String,
    val dosage: String,
    val quantite: String,
    val apparence: Apparence,
    val cochee: Boolean,
)

enum class EtatPastille {
    A_NOTER, PARTIELLE, NOTEE, NOTEE_EN_PARTIE;

    val notee: Boolean get() = this == NOTEE || this == NOTEE_EN_PARTIE

    /** L'anneau est orange dès qu'il manque une ligne, avant comme après la validation. */
    val enPartie: Boolean get() = this == PARTIELLE || this == NOTEE_EN_PARTIE
}
enum class Humeur { ATTENTE, INQUIETE, CONTENTE }

data class MomentFrise(val nom: String, val heure: String, val etat: EtatFrise)

/**
 * Construit l'état de l'écran Aujourd'hui.
 * [decochees] : par moment, les lignes décochées avant de noter la prise. Rangées par moment
 * pour qu'une ligne décochée au midi ne le reste pas quand l'écran passe au soir.
 */
fun accueilEtat(journee: Journee, decochees: Map<Moment, Set<String>>, maintenant: LocalDateTime): AccueilEtat? {
    val prise = journee.priseCourante(maintenant) ?: return null
    val validation = prise.validation
    val nonPrises = validation?.lignesNonPrises ?: decochees[prise.moment].orEmpty()
    val momentMinuscule = prise.moment.libelle.lowercase()
    val retard = journee.retardMinutes(prise, maintenant)
    val nbPris = prise.lignes.count { it.id !in nonPrises }
    return AccueilEtat(
        date = dateCourte(journee.date),
        resume = resume(journee.restantesAFaire(), journee.prises.size),
        moment = prise.moment.libelle,
        heure = heure(prise.heurePrevue),
        etiquette = when {
            validation != null -> Etiquette.Pris("pris à ${heure(validation.heure.time)}")
            retard > 0 -> Etiquette.Retard("+${retardTexte(retard)}")
            else -> Etiquette.Aucune
        },
        tuiles = prise.lignes.map {
            TuileEtat(it.id, it.nom, it.dosage, quantite(it.dose, it.apparence.forme), it.apparence, it.id !in nonPrises)
        },
        descriptionTuiles = "Médicaments du $momentMinuscule",
        pastille = when {
            validation?.enPartie == true -> EtatPastille.NOTEE_EN_PARTIE
            validation != null -> EtatPastille.NOTEE
            nonPrises.isNotEmpty() -> EtatPastille.PARTIELLE
            else -> EtatPastille.A_NOTER
        },
        humeur = when {
            validation != null -> Humeur.CONTENTE
            retard > 0 -> Humeur.INQUIETE
            else -> Humeur.ATTENTE
        },
        libellePastille = when {
            validation != null -> "Noté !"
            nonPrises.isNotEmpty() -> "Maintiens ($nbPris/${prise.lignes.size})"
            else -> "Maintiens"
        },
        descriptionPastille = "Maintenir pour noter la prise du $momentMinuscule",
        frise = journee.prises.map {
            MomentFrise(it.moment.libelle, heure(it.validation?.heure?.time ?: it.heurePrevue), journee.etatFrise(it, maintenant))
        },
    )
}

/** Texte de la snackbar après avoir noté une prise. */
fun messageConfirmation(prise: Prise): String {
    val validation = requireNotNull(prise.validation) { "La prise n'est pas notée" }
    val manquants = prise.lignes.filter { it.id in validation.lignesNonPrises }
    return if (manquants.isEmpty()) {
        "Prise du ${prise.moment.libelle.lowercase()} notée à ${heure(validation.heure.time)}"
    } else {
        "${prise.moment.libelle} noté, sans ${manquants.joinToString(", ") { it.nom }}"
    }
}

private val JOURS = listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim.")
private val MOIS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

internal fun dateCourte(d: LocalDate) = "${JOURS[d.dayOfWeek.ordinal]} ${d.day} ${MOIS[d.month.ordinal]}"

internal fun heure(t: LocalTime) = "${t.hour}h" + t.minute.toString().padStart(2, '0')

private fun retardTexte(minutes: Int) =
    if (minutes < 60) "$minutes min" else "${minutes / 60}h" + (minutes % 60).toString().padStart(2, '0')

private fun resume(restantes: Int, total: Int) = when (restantes) {
    0 -> "Plus rien à faire aujourd'hui"
    1 -> "1 prise sur $total à faire"
    else -> "$restantes prises sur $total à faire"
}

private fun quantite(dose: app.mediplanner.core.Quantite, forme: Forme): String {
    val texte = dose.affichage()
    if (forme != Forme.SACHET) return "×$texte"
    val pluriel = dose > app.mediplanner.core.Quantite.unites(1)
    return "$texte sachet" + if (pluriel) "s" else ""
}
