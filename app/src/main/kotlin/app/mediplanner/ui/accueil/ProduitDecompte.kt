package app.mediplanner.ui.accueil

import app.mediplanner.core.Aspect
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Mouvement
import app.mediplanner.core.PriseId
import app.mediplanner.core.Quantite
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.stock.AspectsConnus
import app.mediplanner.ui.stock.uniteProduit

/**
 * Le produit à sortir de la boîte pour une prescription : son [nom], son [unite], son [ratio] pour cette prescription, et son
 * [aspect], null tant qu'il n'est pas connu.
 */
data class ProduitDecompte(val nom: String, val unite: UniteLigne, val ratio: Quantite, val aspect: Aspect?)

/**
 * Le produit que la [prise] décompte pour cette [ligne] : celui de la première boîte qu'elle a décomptée d'après les
 * [mouvements], si elle est notée et que ce produit est toujours équivalent (sans ratio, sa dose serait fausse) ; sinon celui de la boîte qui serait décomptée (§8.5). Null sans boîte en stock. [prise] null : une prise « si besoin » pas encore notée.
 */
internal fun produitDecompte(prise: PriseId?, ligne: LigneOrdonnance, stock: Stock, mouvements: List<Mouvement>, aspects: AspectsConnus): ProduitDecompte? {
    val decomptee = prise?.let { stock.boiteDecomptee(it, ligne.id, mouvements) }?.takeIf { stock.estEquivalent(it.produit, ligne.id) }
    val boite = decomptee ?: stock.boiteSource(ligne.id) ?: return null
    val produit = stock.produit(boite.produit) ?: return null
    return ProduitDecompte(produit.nom, uniteProduit(stock, produit.id, ligne), stock.ratio(produit.id, ligne.id), aspects.de(produit))
}
