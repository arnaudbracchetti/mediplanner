package app.mediplanner.rappels

import app.mediplanner.core.SituationStock
import app.mediplanner.ui.jours
import app.mediplanner.ui.quantiteUnite

/**
 * Ce que dit la notification de stock bas : un [titre] et un [texte], assez courts pour se lire en entier sans la déplier.
 * Jamais le nom des médicaments, ni le mot « ligne » à l'écran.
 */
data class TexteRappelStockBas(val titre: String, val texte: String)

/** Le nombre de [prescriptions] en stock bas, et ce qu'il reste de la seule ou de la plus urgente. */
fun texteRappelStockBas(prescriptions: List<SituationStock>): TexteRappelStockBas {
    val n = prescriptions.size
    return TexteRappelStockBas("Stock bas : $n prescription${if (n > 1) "s" else ""}", prescriptions.singleOrNull()?.let(::reste) ?: urgence(prescriptions))
}

private fun reste(s: SituationStock): String {
    val couverture = s.couverture
    return when {
        s.sansBoite -> "Aucune boîte"
        couverture == null -> "Il reste ${quantiteUnite(s.stock, s.ligne.unite)}"
        else -> "Il reste ${jours(couverture)}"
    }
}

/** Une prescription sans boîte d'abord, sinon la plus petite couverture. Les unités des « si besoin » ne se comparent pas. */
private fun urgence(prescriptions: List<SituationStock>): String {
    val couverture = prescriptions.mapNotNull { it.couverture }.minOrNull()
    return when {
        prescriptions.any { it.sansBoite } -> "La plus urgente : aucune boîte"
        couverture != null -> "La plus urgente : ${jours(couverture)}"
        else -> "Touche pour voir lesquelles"
    }
}
