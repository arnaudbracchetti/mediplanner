package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.SituationSiBesoin
import app.mediplanner.ui.heure
import kotlinx.datetime.LocalDateTime

/**
 * Une prescription « si besoin » sur l'accueil : la maintenir la note à la dose prescrite, celle de sa [tuile] ; la toucher
 * ouvre la feuille « Si besoin » sur elle. Son [nom] est sans dosage. [attente] : le délai qui court encore, null dans tous les
 * autres cas (délai passé, pas de délai saisi, jamais prise) : une heure sous le nom veut dire « attends », et rien d'autre.
 * [description] : pour les lecteurs d'écran.
 */
data class PetitePastille(val tuile: TuileEtat, val nom: String, val attente: Attente?, val description: String)

/**
 * « pas avant 17h40 » : l'[heure] où le délai finit, sans le jour, qui ne tient pas sous le nom, et la [part] du délai qui
 * reste, de 1 à 0.
 */
data class Attente(val heure: String, val part: Float)

/** Une petite pastille par prescription « si besoin » du traitement, dans l'ordre de la feuille « Si besoin ». */
internal fun petitesPastilles(
    prises: Prises,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): List<PetitePastille> {
    val lignes = ordonnances.siBesoin
    val noms = nomsCourts(lignes)
    val doses = BrouillonSiBesoin()
    return lignes.map { l ->
        val s = prises.situation(l, ordonnances)
        val tuile = tuile(l.id, l, doses.dose(l), cochee = true, produits(null, l))
        val attente = attente(s, maintenant)
        PetitePastille(
            tuile = tuile,
            nom = noms.getValue(l.id),
            attente = attente,
            description = listOfNotNull(tuile.nom, tuile.quantite, attente?.let { delaiEnMots(s, maintenant) }).joinToString(", "),
        )
    }
}

private fun attente(s: SituationSiBesoin, maintenant: LocalDateTime): Attente? {
    val fin = s.fin?.takeIf { s.delaiEnCours(maintenant) } ?: return null
    return Attente(heure(fin.time), (s.minutesRestantes(maintenant) / (s.delai!!.heures * 60f)).coerceAtMost(1f))
}
