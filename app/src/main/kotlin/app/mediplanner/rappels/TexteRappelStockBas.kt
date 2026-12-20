package app.mediplanner.rappels

import app.mediplanner.core.SituationStock
import app.mediplanner.ui.jours
import app.mediplanner.ui.quantiteUnite

/** Ce que dit la notification de stock bas : un [titre] et un détail par prescription. Jamais le mot « ligne » à l'écran. */
data class TexteRappelStockBas(val titre: String, val details: List<String>)

/** Le texte de la notification qui liste les [prescriptions] en stock bas, avec leur couverture (en unités pour un « si besoin »). */
fun texteRappelStockBas(prescriptions: List<SituationStock>): TexteRappelStockBas {
    val n = prescriptions.size
    val s = if (n > 1) "s" else ""
    return TexteRappelStockBas("$n prescription$s bientôt épuisée$s", prescriptions.map { "${it.ligne.libelle} : ${reste(it)}" })
}

private fun reste(s: SituationStock): String {
    val couverture = s.couverture
    return when {
        s.sansBoite -> "aucune boîte"
        couverture == null -> quantiteUnite(s.stock, s.ligne.unite)
        else -> jours(couverture)
    }
}
