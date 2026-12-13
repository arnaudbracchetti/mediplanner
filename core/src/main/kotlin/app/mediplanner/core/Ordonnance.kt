package app.mediplanner.core

import kotlinx.datetime.LocalDate

@JvmInline
value class OrdonnanceId(val valeur: String)

/** Seule la nature « à renouveler » se saisit pour l'instant ; « ponctuelle » viendra s'ajouter ici. */
sealed interface Nature {
    data class ARenouveler(val finDeValidite: LocalDate) : Nature
}

enum class StatutOrdonnance { EN_ATTENTE, ACTIVE, ARCHIVEE }

/** Prescription d'un médecin : date, prescripteur, nature, statut et lignes. */
data class Ordonnance(
    val id: OrdonnanceId,
    val date: LocalDate,
    val prescripteur: String,
    val nature: Nature,
    val statut: StatutOrdonnance,
    val lignes: List<LigneOrdonnance>,
)

/** Fabrique les identifiants des ordonnances et des lignes créées. Passée en paramètre, comme l'horloge. */
interface Identifiants {
    fun ordonnance(): OrdonnanceId
    fun ligne(): LigneId
}

/** Ce que la persistance et la planification doivent exécuter après une commande. */
sealed interface Effet {
    data class OrdonnanceCreee(val ordonnance: Ordonnance) : Effet
    data object PrisesARecalculer : Effet
}

/** Nouvel état des ordonnances et effets à exécuter. */
data class Resultat(val ordonnances: Ordonnances, val effets: List<Effet>)

/**
 * Toutes les ordonnances de l'utilisateur. Valeur immuable : chaque commande rend un [Resultat].
 */
data class Ordonnances(val liste: List<Ordonnance>) {

    /** Ensemble des lignes non retirées des ordonnances actives (ADR 0013). */
    val traitement: List<LigneOrdonnance>
        get() = liste.filter { it.statut == StatutOrdonnance.ACTIVE }.flatMap { o -> o.lignes.filter { !it.estRetiree } }

    fun ordonnance(id: OrdonnanceId): Ordonnance? = liste.firstOrNull { it.id == id }

    /** Valide un brouillon de première saisie : l'ordonnance démarre tout de suite. */
    fun creer(brouillon: BrouillonOrdonnance, identifiants: Identifiants): Resultat {
        check(brouillon.peutValider) { "Brouillon d'ordonnance incomplet" }
        val ordonnance = Ordonnance(
            id = identifiants.ordonnance(),
            date = brouillon.date,
            prescripteur = brouillon.prescripteur.trim(),
            nature = Nature.ARenouveler(brouillon.finDeValidite!!),
            statut = StatutOrdonnance.ACTIVE,
            lignes = brouillon.lignes.map { it.ligne(identifiants.ligne()) },
        )
        return Resultat(Ordonnances(liste + ordonnance), listOf(Effet.OrdonnanceCreee(ordonnance), Effet.PrisesARecalculer))
    }
}
