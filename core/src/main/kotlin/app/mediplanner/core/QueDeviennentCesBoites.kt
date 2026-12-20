package app.mediplanner.core

import kotlinx.datetime.LocalDateTime

/** Le sort choisi pour une boîte d'une prescription qui quitte le traitement. */
sealed interface Devenir {
    /** Plusieurs prescriptions compatibles, aucune présélectionnée : la feuille ne se valide pas tant qu'on n'a pas choisi. */
    data object AChoisir : Devenir

    /** Elle reste sur son ancienne prescription, hors traitement : à rapporter en pharmacie. */
    data object HorsTraitement : Devenir

    /** « Compter pour [X] (Dr Y) » : une réaffectation vers cette [ligne]. */
    data class CompterPour(val ligne: LigneId) : Devenir
}

/**
 * Une boîte non vide d'une prescription qui quitte le traitement : les lignes [compatibles] avec son produit (du traitement
 * d'après le geste, avec une équivalence avec ce produit) et le [devenir] choisi pour elle.
 */
data class BoiteDevenir(val boite: Boite, val compatibles: List<LigneOrdonnance>, val devenir: Devenir)

/** Une rangée de « Que deviennent ces boîtes ? » : la [ligne] qui quitte le traitement et ses [boites] à décider, une par une. */
data class RangeeDevenir(val ligne: LigneOrdonnance, val boites: List<BoiteDevenir>)

/**
 * Les [boites] de la ligne [de] qui passent sans question sur la ligne [vers] au démarrage d'une ordonnance : sa ligne
 * [reprise] (ADR 0017), ou la seule ligne compatible de la nouvelle ordonnance avec leur produit, que la confirmation mentionne.
 */
data class Transfert(val de: LigneOrdonnance, val vers: LigneOrdonnance, val boites: List<Boite>, val reprise: Boolean)

/**
 * Ce que deviennent les boîtes d'un geste sur les ordonnances (archivage, retrait, démarrage) : les [automatiques], qui passent
 * sans question, et les [rangees] à demander dans la feuille. Sans rangée, le geste s'applique sans feuille.
 */
data class DevenirBoites(val rangees: List<RangeeDevenir>, val automatiques: List<Transfert> = emptyList()) {
    /** La feuille s'ouvre : au moins une boîte non vide est concernée. */
    val aDemander: Boolean get() = rangees.isNotEmpty()

    /** Le bouton est permis : aucune boîte n'attend un choix. */
    val peutValider: Boolean get() = rangees.none { r -> r.boites.any { it.devenir == Devenir.AChoisir } }

    /** Le patient choisit le [devenir] de la [boite] : « Compter pour » une de ses compatibles, ou « Hors traitement ». */
    fun choisir(boite: BoiteId, devenir: Devenir): DevenirBoites = copy(
        rangees = rangees.map { r ->
            r.copy(
                boites = r.boites.map { b ->
                    if (b.boite.id != boite) return@map b
                    check(devenir != Devenir.AChoisir) { "Choix vide" }
                    check(devenir !is Devenir.CompterPour || b.compatibles.any { it.id == devenir.ligne }) { "Prescription non compatible" }
                    b.copy(devenir = devenir)
                },
            )
        },
    )
}

/**
 * « Que deviennent ces boîtes ? » pour le [geste] appliqué aux ordonnances [avant]. Pour chaque ligne du traitement qui en sort
 * avec des boîtes non vides : toutes passent à sa ligne reprise, si le geste en démarre une. Sinon, boîte par boîte : elle
 * passe à la seule ligne compatible avec son produit dans l'ordonnance qui démarre, ou rejoint la rangée de sa ligne dans la
 * feuille. Une ligne est compatible avec un produit si elle est dans le traitement d'après le geste et a une équivalence avec
 * lui, équivalences créées ou recopiées par le geste comprises. Une seule ligne compatible est présélectionnée ; plusieurs,
 * aucune ; sans ligne compatible, la boîte passe hors traitement.
 */
fun Stock.queDeviennentCesBoites(avant: Ordonnances, geste: Resultat): DevenirBoites {
    val stock = avecEquivalencesDe(geste.effets)
    val apres = geste.ordonnances.traitement
    val restantes = apres.map { it.id }.toSet()
    val dejaActives = avant.liste.filter { it.statut == StatutOrdonnance.ACTIVE }.map { it.id }.toSet()
    val nouvelles = geste.ordonnances.liste.filter { it.statut == StatutOrdonnance.ACTIVE && it.id !in dejaActives }
        .flatMap { o -> o.lignes.filter { !it.estRetiree } }
    val rangees = mutableListOf<RangeeDevenir>()
    val automatiques = mutableListOf<Transfert>()
    avant.traitement.filter { it.id !in restantes }.forEach { l ->
        val boites = boitesEnStock(l.id).takeIf { it.isNotEmpty() } ?: return@forEach
        val reprise = nouvelles.firstOrNull { it.reprend == l.id }
        if (reprise != null) {
            automatiques += Transfert(l, reprise, boites, reprise = true)
            return@forEach
        }
        val aDecider = mutableListOf<BoiteDevenir>()
        val versLaNouvelle = mutableMapOf<LigneOrdonnance, List<Boite>>()
        boites.forEach { b ->
            val compatibles = apres.filter { stock.estEquivalent(b.produit, it.id) }
            val dansLaNouvelle = compatibles.filter { c -> nouvelles.any { it.id == c.id } }
            if (dansLaNouvelle.size == 1) versLaNouvelle.merge(dansLaNouvelle.single(), listOf(b)) { x, y -> x + y }
            else aDecider += BoiteDevenir(b, compatibles, devenirParDefaut(compatibles))
        }
        automatiques += versLaNouvelle.map { (vers, transferees) -> Transfert(l, vers, transferees, reprise = false) }
        if (aDecider.isNotEmpty()) rangees += RangeeDevenir(l, aDecider)
    }
    return DevenirBoites(rangees, automatiques)
}

/**
 * Ce stock avec les produits et les équivalences qu'un geste sur les ordonnances crée ou recopie sur ses lignes reprises :
 * la persistance les écrit avec le geste, avant les réaffectations.
 */
internal fun Stock.avecEquivalencesDe(effets: List<Effet>): Stock = effets.fold(this) { s, e ->
    when (e) {
        is Effet.ProduitCree -> if (s.produit(e.produit.id) == null) s.copy(produits = s.produits + e.produit) else s
        is Effet.EquivalenceCreee ->
            if (s.estEquivalent(e.equivalence.produit, e.equivalence.ligne)) s else s.copy(equivalences = s.equivalences + e.equivalence)
        is Effet.EquivalencesRecopiees -> s.copy(
            equivalences = s.equivalences + s.equivalences.filter { it.ligne == e.de && !s.estEquivalent(it.produit, e.vers) }.map { it.copy(ligne = e.vers) },
        )
        else -> s
    }
}

private fun devenirParDefaut(compatibles: List<LigneOrdonnance>): Devenir = when (compatibles.size) {
    0 -> Devenir.HorsTraitement
    1 -> Devenir.CompterPour(compatibles.single().id)
    else -> Devenir.AChoisir
}

/**
 * Le stock après le [geste] et la feuille [devenir] : les équivalences que le geste crée ou recopie, puis une réaffectation
 * par boîte transférée sans question ou comptée pour une autre ligne, datée de [maintenant]. Les [ResultatStock.effets] ne
 * portent que le stock : ils s'exécutent après ceux du geste, dans la même transaction.
 */
fun Stock.apresGeste(geste: Resultat, devenir: DevenirBoites, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
    check(devenir.peutValider) { "Une boîte attend son choix" }
    var stock = avecEquivalencesDe(geste.effets)
    val effets = mutableListOf<Effet>()
    val transferts = devenir.automatiques.flatMap { t -> t.boites.map { it.id to t.vers.id } } +
        devenir.rangees.flatMap { r -> r.boites.mapNotNull { b -> (b.devenir as? Devenir.CompterPour)?.let { b.boite.id to it.ligne } } }
    transferts.forEach { (boite, vers) ->
        val reaffectee = stock.reaffecter(boite, Affectation.Memorisee(vers), geste.ordonnances, maintenant, identifiants)
        stock = reaffectee.stock
        effets += reaffectee.effets
    }
    return ResultatStock(stock, effets)
}
