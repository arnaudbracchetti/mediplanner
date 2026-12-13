package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

@JvmInline
value class OrdonnanceId(val valeur: String)

sealed interface Nature {
    /** Traitement au long cours, [validite] écrite par le médecin (« valable 3 mois »). */
    data class ARenouveler(val validite: Duree) : Nature

    /** Utilisée une seule fois. [duree] de traitement facultative ; avec elle, l'ordonnance s'archive à la fin. */
    data class Ponctuelle(val duree: Duree?) : Nature
}

enum class StatutOrdonnance { EN_ATTENTE, ACTIVE, ARCHIVEE }

/** Prescription d'un médecin : date, prescripteur, nature, statut et lignes. [archiveeLe] : date d'archivage. */
data class Ordonnance(
    val id: OrdonnanceId,
    val date: LocalDate,
    val prescripteur: String,
    val nature: Nature,
    val statut: StatutOrdonnance,
    val lignes: List<LigneOrdonnance>,
    val archiveeLe: LocalDate? = null,
) {
    /** Dernier jour de validité d'une ordonnance à renouveler, la date de l'ordonnance comptant comme premier jour. */
    val finDeValidite: LocalDate?
        get() = (nature as? Nature.ARenouveler)?.validite?.dernierJour(date)

    /** Dernier jour de traitement d'une ordonnance ponctuelle avec une durée. */
    val finDeTraitement: LocalDate?
        get() = (nature as? Nature.Ponctuelle)?.duree?.dernierJour(date)
}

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

    /** L'ordonnance passe au statut archivée, à la date [archiveeLe] ; ses lignes sortent du traitement. */
    data class OrdonnanceArchivee(val ordonnance: OrdonnanceId, val archiveeLe: LocalDate) : Effet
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
     * Chaque produit scanné pendant la saisie est créé, avec une équivalence de ratio 1 avec sa ligne.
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
            nature = brouillon.nature(),
            statut = StatutOrdonnance.ACTIVE,
            lignes = lignes.map { it.second },
        )
        val effets = listOf(Effet.OrdonnanceCreee(ordonnance)) +
            scannees.map { it.first }.distinct().map { Effet.ProduitCree(it) } +
            scannees.map { (produit, ligne) -> Effet.EquivalenceCreee(Equivalence(produit.cip13, ligne, Quantite.unites(1))) } +
            Effet.PrisesARecalculer
        return Resultat(Ordonnances(liste + ordonnance), effets)
    }

    /** « Archiver » sur la fiche d'une ordonnance active, après confirmation. Pas de réactivation. */
    fun archiver(id: OrdonnanceId, aujourdhui: LocalDate): Resultat {
        val o = checkNotNull(ordonnance(id)) { "Ordonnance inconnue : ${id.valeur}" }
        check(o.statut == StatutOrdonnance.ACTIVE) { "Seule une ordonnance active s'archive" }
        return Resultat(
            Ordonnances(liste.map { if (it.id == id) it.archivee(aujourdhui) else it }),
            listOf(Effet.OrdonnanceArchivee(id, aujourdhui), Effet.PrisesARecalculer),
        )
    }

    /**
     * Archive chaque ordonnance ponctuelle active dont la durée est écoulée, au lendemain de son dernier jour,
     * même vérifiée plus tard. À appeler aux mêmes occasions que la régénération des prises (ADR 0011).
     * Sans rien à archiver, rend le même état et aucun effet.
     */
    fun archiverEnFinDeDuree(aujourdhui: LocalDate): Resultat {
        val lendemains = liste.mapNotNull { o ->
            val fin = o.finDeTraitement ?: return@mapNotNull null
            val lendemain = fin.plus(DatePeriod(days = 1))
            if (o.statut == StatutOrdonnance.ACTIVE && aujourdhui >= lendemain) o.id to lendemain else null
        }.toMap()
        if (lendemains.isEmpty()) return Resultat(this, emptyList())
        return Resultat(
            Ordonnances(liste.map { o -> lendemains[o.id]?.let { o.archivee(it) } ?: o }),
            lendemains.map { (id, le) -> Effet.OrdonnanceArchivee(id, le) } + Effet.PrisesARecalculer,
        )
    }
}

private fun Ordonnance.archivee(le: LocalDate) = copy(statut = StatutOrdonnance.ARCHIVEE, archiveeLe = le)
