package app.mediplanner.ui.stock

import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.ChoixAspect
import app.mediplanner.core.Forme
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Stock
import app.mediplanner.core.Teinte
import app.mediplanner.core.UniteLigne

/**
 * Les corrections d'aspect lues dans la base utilisateur, et la spécialité (CIS) des produits du stock, lue dans la base
 * médicaments ; un produit absent de [cis] n'est pas connu de la base, sa correction ne vaut que pour lui.
 */
data class AspectsConnus(val aspects: Aspects = Aspects(), val cis: Map<ProduitId, String> = emptyMap()) {
    val cisDe: (Produit) -> String? get() = { cis[it.id] }

    fun de(produit: Produit): Aspect? = aspects.de(produit, cisDe)
}

/**
 * Le dessin d'un produit dans le détail d'une prescription : son [aspect], ou sa [silhouette] en pointillé tant qu'il n'est
 * pas connu. Le toucher ouvre « Choisir son aspect » ; [action] le dit au lecteur d'écran.
 */
data class DessinProduit(val produit: ProduitId, val silhouette: Silhouette, val aspect: Aspect?, val action: String)

/** La silhouette en pointillé de la vignette : celle du premier produit en stock de la prescription sans aspect, null sinon. */
internal fun silhouetteSansAspect(stock: Stock, ligne: LigneOrdonnance, aspects: AspectsConnus): Silhouette? =
    aspects.aspects.sansAspect(stock, ligne.id, aspects.cisDe).firstOrNull()?.let { silhouetteDe(uniteProduit(stock, it.id, ligne)) }

internal fun dessinProduit(stock: Stock, produit: ProduitId, ligne: LigneOrdonnance, aspects: AspectsConnus): DessinProduit? {
    val p = stock.produit(produit) ?: return null
    val aspect = aspects.de(p)
    return DessinProduit(
        produit,
        aspect?.silhouette ?: silhouetteDe(uniteProduit(stock, produit, ligne)),
        aspect,
        if (aspect == null) "Choisir son aspect" else "Changer son aspect",
    )
}

private fun silhouetteDe(unite: UniteLigne) = app.mediplanner.core.silhouetteDe(unite)

/** « Choisir son aspect » : l'[apercu] en grand, les [formes] (aucune pour un pictogramme fixe), puis les teintes. */
data class ChoisirAspectEtat(
    val titre: String,
    val produit: String,
    val portee: String,
    val apercu: Apercu,
    val formes: List<ChoixForme>,
    val couleurs: Palette,
    val deuxiemeCouleur: Palette?,
    val peutEnregistrer: Boolean,
)

/** Le dessin en grand : la [silhouette] en pointillé tant qu'aucune teinte n'est choisie. */
data class Apercu(val silhouette: Silhouette, val aspect: Aspect?)

data class ChoixForme(val forme: Forme, val libelle: String, val choisie: Boolean)

/** Les douze teintes sous un [titre], la teinte choisie marquée. */
data class Palette(val titre: String, val teintes: List<ChoixTeinte>)

data class ChoixTeinte(val teinte: Teinte, val libelle: String, val choisie: Boolean)

private val LIBELLES_FORME = mapOf(Forme.OVALE to "ovale", Forme.ROND to "rond", Forme.GELULE to "gélule", Forme.SACHET to "sachet")

/**
 * « Choisir son aspect » du [produit] d'[unite], tel que [choix] l'a laissé. [horsBase] : la base médicaments ne connaît pas le
 * produit, la correction ne vaut que pour lui ; sinon pour toute sa spécialité.
 */
fun choisirAspect(produit: Produit, unite: UniteLigne, choix: ChoixAspect, horsBase: Boolean): ChoisirAspectEtat {
    fun palette(titre: String, choisie: Teinte?) = Palette(titre, Teinte.entries.map { ChoixTeinte(it, it.libelle, it == choisie) })
    return ChoisirAspectEtat(
        titre = "Choisir son aspect",
        produit = produit.nom,
        portee = if (horsBase) "Vaut pour ce produit seulement." else "Vaut pour toutes les boîtes de ce médicament, quel que soit le conditionnement.",
        apercu = Apercu(choix.silhouette, choix.aspect),
        formes = choix.formes.map { ChoixForme(it, LIBELLES_FORME.getValue(it), choix.silhouette == Silhouette.DeForme(it)) },
        couleurs = palette(if (choix.deuxiemeCouleur) "Couleur de la tête" else "Couleur", choix.couleur),
        deuxiemeCouleur = if (choix.deuxiemeCouleur) palette("Couleur du corps", choix.couleurSecondaire) else null,
        peutEnregistrer = choix.aspect != null,
    )
}
