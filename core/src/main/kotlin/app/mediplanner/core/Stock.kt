package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

@JvmInline
value class BoiteId(val valeur: String)

@JvmInline
value class MouvementId(val valeur: String)

/** Fermée, entamée (ouverte à la main ou au premier décompte), vide (à 0 : elle quitte le stock, reste au journal). */
enum class StatutBoite { FERMEE, ENTAMEE, VIDE }

/**
 * Une boîte physique d'un produit, désigné par son [cip13], affectée à une seule [ligne] d'ordonnance (ADR 0017).
 * Unités en unités de produit (ADR 0009). [serie], [lot] et [peremption] viennent du Data Matrix quand il les donne.
 */
data class Boite(
    val id: BoiteId,
    val cip13: String,
    val ligne: LigneId,
    val unitesInitiales: Quantite,
    val unitesRestantes: Quantite,
    val statut: StatutBoite,
    val entreeLe: LocalDate,
    val videeLe: LocalDate? = null,
    val serie: String? = null,
    val lot: String? = null,
    val peremption: LocalDate? = null,
)

/** Types de mouvement. Les autres (ouverture, prise, ajustement, réaffectation) viendront avec leurs gestes. */
enum class TypeMouvement { ENTREE_DE_BOITE }

/** Une variation de stock d'une [boite], en unités de produit, pour la [ligne] à laquelle elle est affectée (ADR 0001). */
data class Mouvement(
    val id: MouvementId,
    val boite: BoiteId,
    val ligne: LigneId,
    val le: LocalDateTime,
    val type: TypeMouvement,
    val variation: Quantite,
)

/** Nouvel état du stock et effets à exécuter. */
data class ResultatStock(val stock: Stock, val effets: List<Effet>)

/**
 * Le stock de l'utilisateur : produits, équivalences et boîtes, vides comprises. Valeur immuable sur le modèle d'[Ordonnances] :
 * chaque commande rend un [ResultatStock]. Les commandes qui dépendent du traitement reçoivent les [Ordonnances] en paramètre.
 */
data class Stock(val produits: List<Produit>, val equivalences: List<Equivalence>, val boites: List<Boite>) {

    fun produit(cip13: String): Produit? = produits.firstOrNull { it.cip13 == cip13 }

    /** Une équivalence est déjà mémorisée entre ce produit et cette [ligne]. */
    fun estEquivalent(cip13: String, ligne: LigneId?): Boolean = equivalences.any { it.cip13 == cip13 && it.ligne == ligne }

    /** Les lignes du traitement (non retirées, d'ordonnances actives) qui ont une équivalence avec ce produit. */
    fun lignesPossibles(cip13: String, ordonnances: Ordonnances): List<LigneOrdonnance> {
        val equivalentes = equivalences.filter { it.cip13 == cip13 }.map { it.ligne }.toSet()
        return ordonnances.traitement.filter { it.id in equivalentes }
    }

    /** Les boîtes non vides affectées à la [ligne] : celles qui comptent dans son stock. */
    fun boitesEnStock(ligne: LigneId): List<Boite> = boites.filter { it.ligne == ligne && it.statut != StatutBoite.VIDE }

    /**
     * `stock_ligne` (§8.2) : la somme des unités restantes des boîtes non vides affectées à la [ligne], fois le ratio de
     * l'équivalence de leur produit, en unités de ligne. Les contenants, qui n'existent pas encore, comptent pour 0.
     */
    fun stockLigne(ligne: LigneId): Quantite = boitesEnStock(ligne)
        .fold(Quantite.ZERO) { somme, b -> somme + b.unitesRestantes.fois(ratio(b.cip13, ligne)) }

    /**
     * Couverture (§8.3) : jours entiers de traitement que le stock de la [ligne] permet encore, `stock_ligne / conso_jour`.
     * 0 sans boîte ; null pour une ligne « si besoin », qui n'a pas de consommation journalière.
     */
    fun couverture(ligne: LigneOrdonnance): Int? {
        val semaine = ligne.consoParSemaine
        if (semaine.estZero) return null
        return (stockLigne(ligne.id).milliemes * 7 / semaine.milliemes).toInt()
    }

    /** Une boîte non vide a toujours une équivalence avec sa ligne ; à défaut, ses unités comptent telles quelles. */
    internal fun ratio(cip13: String, ligne: LigneId): Quantite =
        equivalences.firstOrNull { it.cip13 == cip13 && it.ligne == ligne }?.ratio ?: Quantite.unites(1)

    /**
     * « Entrer en stock » à la fin du récapitulatif : [Rangee.nombre] boîtes fermées par rangée, avec ses unités par boîte,
     * entrées [maintenant], et un mouvement « entrée de boîte » par boîte. Une rangée proposée par le groupe ou rattachée à la
     * main mémorise d'abord son produit, s'il est nouveau, et son équivalence (PRO-5). Rien n'entre avant cet appel.
     */
    fun entrer(brouillon: BrouillonEntree, ordonnances: Ordonnances, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        check(brouillon.peutValider) { "Récapitulatif d'entrée incomplet" }
        val traitement = ordonnances.traitement.map { it.id }.toSet()
        check(brouillon.rangees.all { r ->
            val ligne = r.ligne
            ligne in traitement && (r.affectation !is Affectation.Memorisee || estEquivalent(r.produit.cip13, ligne))
        }) { "Une rangée n'est plus sur une ligne possible" }
        val nouveauxProduits = brouillon.rangees.map { it.produit }.filter { p -> produit(p.cip13) == null }.distinctBy { it.cip13 }
        val nouvellesEquivalences = brouillon.rangees
            .mapNotNull { r -> r.affectation.ratioACreer?.let { Equivalence(r.produit.cip13, checkNotNull(r.ligne), it) } }
            .filter { !estEquivalent(it.cip13, it.ligne) }
            .distinctBy { it.cip13 to it.ligne }
        val effets = mutableListOf<Effet>()
        effets += nouveauxProduits.map { Effet.ProduitCree(it) }
        effets += nouvellesEquivalences.map { Effet.EquivalenceCreee(it) }
        val entrees = brouillon.rangees.flatMap { r ->
            val unites = Quantite.unites(checkNotNull(r.unitesParBoite))
            val ligne = checkNotNull(r.ligne)
            List(r.nombre) {
                val boite = Boite(identifiants.boite(), r.produit.cip13, ligne, unites, unites, StatutBoite.FERMEE, maintenant.date)
                effets += Effet.BoiteEntree(boite)
                effets += Effet.MouvementAjoute(Mouvement(identifiants.mouvement(), boite.id, ligne, maintenant, TypeMouvement.ENTREE_DE_BOITE, unites))
                boite
            }
        }
        return ResultatStock(
            Stock(produits + nouveauxProduits, equivalences + nouvellesEquivalences, boites + entrees),
            effets,
        )
    }
}
