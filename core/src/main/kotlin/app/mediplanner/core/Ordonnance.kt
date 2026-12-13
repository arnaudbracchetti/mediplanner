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

/** Lien mémorisé entre un produit, désigné par son CIP13, et une ligne d'ordonnance, avec son ratio. */
data class Equivalence(val cip13: String, val ligne: LigneId, val ratio: Quantite)

/** Ce que la persistance et la planification doivent exécuter après une commande. */
sealed interface Effet {
    data class OrdonnanceCreee(val ordonnance: Ordonnance) : Effet

    /** Produit copié depuis la base médicaments ; sans effet si un produit de même CIP13 existe déjà. */
    data class ProduitCree(val produit: Produit) : Effet
    data class EquivalenceCreee(val equivalence: Equivalence) : Effet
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

    /**
     * Valide un brouillon de première saisie : l'ordonnance démarre tout de suite.
     * Chaque boîte scannée pendant la saisie donne son produit et une équivalence de ratio 1 avec sa ligne.
     */
    fun creer(brouillon: BrouillonOrdonnance, identifiants: Identifiants): Resultat {
        check(brouillon.peutValider) { "Brouillon d'ordonnance incomplet" }
        val id = identifiants.ordonnance()
        val lignes = brouillon.lignes.map { it to it.ligne(identifiants.ligne()) }
        val scannees = lignes.mapNotNull { (b, ligne) -> b.produitScanne?.let { it to ligne.id } }
        val ordonnance = Ordonnance(
            id = id,
            date = brouillon.date,
            prescripteur = brouillon.prescripteur.trim(),
            nature = Nature.ARenouveler(brouillon.finDeValidite!!),
            statut = StatutOrdonnance.ACTIVE,
            lignes = lignes.map { it.second },
        )
        val effets = listOf(Effet.OrdonnanceCreee(ordonnance)) +
            scannees.map { it.first }.distinct().map { Effet.ProduitCree(it) } +
            scannees.map { (produit, ligne) -> Effet.EquivalenceCreee(Equivalence(produit.cip13, ligne, Quantite.unites(1))) } +
            Effet.PrisesARecalculer
        return Resultat(Ordonnances(liste + ordonnance), effets)
    }
}
