package app.mediplanner.core

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Forme dessinée d'un produit, pour qu'il ressemble au vrai comprimé. */
enum class Forme { OVALE, ROND, GELULE, DEMI, SACHET }

/** Aspect d'un produit à l'écran : forme et couleurs (ARGB), réglées par produit. */
data class Apparence(
    val forme: Forme = Forme.OVALE,
    val couleur: Long = 0xFFFFFFFF,
    val couleurSecondaire: Long = 0xFFFFFFFF,
)

/** Une ligne d'ordonnance à prendre lors d'une prise, avec sa dose en unités de ligne. */
data class LignePrise(
    val id: String,
    val nom: String,
    val dosage: String,
    val dose: Quantite,
    val apparence: Apparence = Apparence(),
)

/**
 * Validation d'une prise : l'heure réelle (locale, ADR 0010) et les lignes décochées.
 * Une validation avec des lignes non prises est une prise "en partie".
 */
data class Validation(val heure: LocalDateTime, val lignesNonPrises: Set<String>) {
    val enPartie: Boolean get() = lignesNonPrises.isNotEmpty()
}

/** Occurrence d'un moment un jour donné, avec les lignes à prendre. */
data class Prise(
    val moment: Moment,
    val heurePrevue: LocalTime,
    val lignes: List<LignePrise>,
    val validation: Validation? = null,
    val manquee: Boolean = false,
) {
    val estNotee: Boolean get() = validation != null
    val resteAFaire: Boolean get() = validation == null && !manquee
}
