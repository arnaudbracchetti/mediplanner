package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.ui.heure
import app.mediplanner.ui.jourEtMois
import app.mediplanner.ui.jours
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/**
 * La liste « Si besoin » : une tuile par prescription « si besoin » du traitement, et la pastille qui note celles qu'on a
 * cochées.
 */
data class SiBesoinEtat(val tuiles: List<TuileDose>, val pastille: EtatPastille, val libellePastille: String)

/**
 * Une prescription « si besoin » avec le compteur de sa dose. [derniere] : « Dernière : aujourd'hui 14h10, il y a 2 h 15 »,
 * null si elle n'a jamais été prise. [peutMoins], [peutPlus] : un pas de moins ou de plus est possible.
 */
data class TuileDose(val tuile: TuileEtat, val derniere: String?, val peutMoins: Boolean, val peutPlus: Boolean)

/** L'état de la liste « Si besoin » pour ce [brouillon]. [produits] : comme pour [accueilEtat]. */
fun siBesoinEtat(
    brouillon: BrouillonSiBesoin,
    prises: Prises,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): SiBesoinEtat {
    val rien = brouillon.choisies(ordonnances).isEmpty()
    return SiBesoinEtat(
        tuiles = ordonnances.siBesoin.map { l ->
            val derniere = prises.derniereDeclaree(l.id, ordonnances)?.let { "Dernière : ${ilYA(it.heureReelle, maintenant)}" }
            tuileDose(l.id, l, brouillon.dose(l), l.id in brouillon.cochees, produits(null, l), derniere)
        },
        pastille = if (rien) EtatPastille.INACTIVE else EtatPastille.A_NOTER,
        libellePastille = if (rien) "Coche ce que tu prends" else "Maintiens",
    )
}

internal fun tuileDose(id: LigneId, ligne: LigneOrdonnance?, dose: Quantite, cochee: Boolean, produit: ProduitDecompte?, derniere: String? = null) = TuileDose(
    tuile = tuile(id, ligne, dose, cochee, produit),
    derniere = derniere,
    peutMoins = ligne?.unite?.peutMoins(dose) == true,
    peutPlus = ligne?.unite?.peutPlus(dose) == true,
)

/** « aujourd'hui 14h10, il y a 2 h 15 », « hier 22h00, il y a 10 h », « 3 déc. 18h05, il y a 19 jours ». */
private fun ilYA(quand: LocalDateTime, maintenant: LocalDateTime): String {
    val jour = jourDeLaDerniere(quand.date, maintenant.date)
    val nbJours = quand.date.daysUntil(maintenant.date)
    // heures locales sans fuseau (ADR 0010), à la minute comme on les lit : les secondes ne comptent pas
    val minutes = nbJours * 24 * 60 + (maintenant.hour * 60 + maintenant.minute) - (quand.hour * 60 + quand.minute)
    val ecoule = when {
        minutes < 1 -> "à l'instant"
        nbJours < 2 -> "il y a ${duree(minutes, espace = true)}"
        else -> "il y a ${jours(nbJours)}"
    }
    return "$jour ${heure(quand.time)}, $ecoule"
}

private fun jourDeLaDerniere(jour: LocalDate, aujourdhui: LocalDate) = when (jour) {
    aujourdhui -> "aujourd'hui"
    aujourdhui.minus(DatePeriod(days = 1)) -> "hier"
    else -> jourEtMois(jour)
}
