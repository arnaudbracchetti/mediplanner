package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Seuil de couverture, un seul pour tout le traitement (7 jours par défaut), réglable dans les réglages. */
@JvmInline
value class SeuilCouverture(val jours: Int) {
    init {
        require(jours in BORNES) { "Seuil de couverture hors bornes : $jours" }
    }

    companion object {
        /** Au-delà de 30 jours, le seuil sortirait de la jauge de l'onglet Stock. */
        val BORNES = 1..30

        val PAR_DEFAUT = SeuilCouverture(7)
    }
}

/**
 * Le stock d'une ligne du traitement, jugé un jour donné : son [stock] en unités de ligne et [enStockBas].
 * Ligne planifiée : sa [couverture] et [seuilJours], le seuil de couverture plafonné aux jours de traitement restants d'une
 * ponctuelle avec durée. Ligne « si besoin » : [couverture] et [seuilJours] null, [seuilMinimum] en unités de ligne
 * (null sans seuil, ou pour un seuil en boîtes sans boîte jamais reçue).
 * [unitesParBoite] : les unités initiales de la dernière boîte reçue, fois son ratio, en unités de ligne ; null sans boîte reçue.
 * [sansBoite] : aucune boîte non vide.
 */
data class SituationStock(
    val ligne: LigneOrdonnance,
    val ordonnance: Ordonnance,
    val stock: Quantite,
    val couverture: Int?,
    val seuilJours: Int?,
    val seuilMinimum: Quantite?,
    val unitesParBoite: Quantite?,
    val sansBoite: Boolean,
    val enStockBas: Boolean,
)

/**
 * La situation de chaque ligne du traitement [aujourdhui], chacune jugée à part, dans l'ordre des ordonnances.
 * Stock bas (§8) : couverture sous le seuil (plafonné pour une ponctuelle avec durée) ; pour un « si besoin », stock sous
 * son seuil minimum, jamais sans seuil. Une ligne sans boîte a une couverture nulle.
 */
fun Stock.situations(ordonnances: Ordonnances, aujourdhui: LocalDate, seuil: SeuilCouverture): List<SituationStock> {
    val ordonnanceDe = ordonnances.liste.flatMap { o -> o.lignes.map { it.id to o } }.toMap()
    return ordonnances.traitement.map { situation(it, ordonnanceDe.getValue(it.id), aujourdhui, seuil) }
}

private fun Stock.situation(l: LigneOrdonnance, o: Ordonnance, aujourdhui: LocalDate, seuil: SeuilCouverture): SituationStock {
    val stock = stockLigne(l.id)
    val couverture = couverture(l)
    val parBoite = unitesParBoite(l.id)
    val sansBoite = boitesEnStock(l.id).isEmpty()
    if (couverture == null) {
        val minimum = l.seuilMinimum
        val enUnites = when (minimum?.unite) {
            null -> null
            UniteSeuil.UNITES -> Quantite.unites(minimum.valeur)
            UniteSeuil.BOITES -> parBoite?.times(minimum.valeur)
        }
        // un seuil en boîtes sans boîte jamais reçue : le stock est nul, la ligne est en stock bas
        val bas = minimum != null && (enUnites == null || stock < enUnites)
        return SituationStock(l, o, stock, null, null, enUnites, parBoite, sansBoite, bas)
    }
    val seuilJours = o.joursRestants(aujourdhui)?.let { minOf(seuil.jours, it) } ?: seuil.jours
    return SituationStock(l, o, stock, couverture, seuilJours, null, parBoite, sansBoite, couverture < seuilJours)
}

/** La dernière boîte reçue pour la ligne, vides comprises : la plus récemment entrée, la dernière lue à date égale. */
internal fun Stock.derniereBoite(ligne: LigneId): Boite? = boites.filter { it.ligne == ligne }
    .lastOrNull { b -> boites.none { it.ligne == ligne && it.entreeLe > b.entreeLe } }

/** Les unités initiales de la dernière boîte reçue pour la ligne, fois son ratio, en unités de ligne. */
private fun Stock.unitesParBoite(ligne: LigneId): Quantite? =
    derniereBoite(ligne)?.let { it.unitesInitiales.fois(ratio(it.produit, ligne)) }

/** Jours de traitement restants d'une ponctuelle avec durée, aujourd'hui compris : 3 le 19 pour une fin le 21. Null sans durée. */
internal fun Ordonnance.joursRestants(aujourdhui: LocalDate): Int? = finDeTraitement?.let { aujourdhui.daysUntil(it) + 1 }
