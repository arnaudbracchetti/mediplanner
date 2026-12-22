package app.mediplanner.core

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * Une ligne d'ordonnance à prendre lors d'une prise, avec sa dose en unités de ligne. [aspect] : celui du produit de la boîte
 * qui sera décomptée, null tant qu'il n'est pas connu ; la [silhouette] de l'[unite] se dessine alors en pointillé.
 */
data class LignePrise(
    val id: String,
    val nom: String,
    val dosage: String,
    val dose: Quantite,
    val aspect: Aspect? = null,
    val unite: UniteLigne = UniteLigne.COMPRIME,
) {
    val silhouette: Silhouette get() = aspect?.silhouette ?: silhouetteDe(unite)
}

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
