package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Délai d'alerte avant la fin de validité, un seul pour toutes les ordonnances. Pas encore réglable (PRD, REG-1). */
@JvmInline
value class DelaiAlerteValidite(val jours: Int) {
    init {
        require(jours >= 0) { "Un délai d'alerte n'est jamais négatif" }
    }

    companion object {
        val PAR_DEFAUT = DelaiAlerteValidite(30)
    }
}

/**
 * Alerte d'une ordonnance à renouveler active, pour savoir quel médecin revoir ; elle disparaît dès qu'une ordonnance en attente la remplace.
 * [expiree] après son dernier jour de validité : l'ordonnance reste active, le patient continue son traitement.
 */
data class AlerteFinDeValidite(
    val ordonnance: OrdonnanceId,
    val prescripteur: String,
    val finDeValidite: LocalDate,
    val expiree: Boolean,
)

/** L'alerte de cette ordonnance [aujourdhui], à partir de sa fin de validité moins [delai] ; null sinon. */
private fun Ordonnance.alerteFinDeValidite(aujourdhui: LocalDate, delai: DelaiAlerteValidite): AlerteFinDeValidite? {
    val fin = finDeValidite ?: return null
    if (statut != StatutOrdonnance.ACTIVE) return null
    if (aujourdhui < fin.minus(DatePeriod(days = delai.jours))) return null
    return AlerteFinDeValidite(id, prescripteur, fin, expiree = aujourdhui > fin)
}

/**
 * L'alerte de l'ordonnance [id] [aujourdhui] ; null hors du délai, pour une ordonnance qui n'est pas à renouveler active,
 * ou dès qu'une ordonnance en attente la remplace : le renouvellement est déjà fait.
 */
fun Ordonnances.alerteFinDeValidite(id: OrdonnanceId, aujourdhui: LocalDate, delai: DelaiAlerteValidite): AlerteFinDeValidite? =
    if (remplacanteEnAttente(id) != null) null else ordonnance(id)?.alerteFinDeValidite(aujourdhui, delai)

/** Une alerte par ordonnance à renouveler active dans son délai ou expirée, la plus proche de sa fin d'abord. */
fun Ordonnances.alertesFinDeValidite(aujourdhui: LocalDate, delai: DelaiAlerteValidite): List<AlerteFinDeValidite> =
    liste.mapNotNull { alerteFinDeValidite(it.id, aujourdhui, delai) }.sortedBy { it.finDeValidite }
