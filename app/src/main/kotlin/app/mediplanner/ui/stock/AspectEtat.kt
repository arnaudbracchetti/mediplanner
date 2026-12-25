package app.mediplanner.ui.stock

import android.database.SQLException
import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.ChoixAspect
import app.mediplanner.core.Forme
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Silhouette
import app.mediplanner.core.SpecialitesDesProduits
import app.mediplanner.core.Stock
import app.mediplanner.core.Teinte
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.silhouetteDe
import app.mediplanner.donnees.DepotAspects

/** Les corrections d'aspect lues dans la base utilisateur, et la spécialité des produits du stock lue dans la base médicaments. */
data class AspectsConnus(val aspects: Aspects = Aspects(), val specialites: SpecialitesDesProduits = SpecialitesDesProduits()) {
    fun de(produit: Produit): Aspect? = aspects.de(produit, specialites)

    companion object {
        /**
         * Les aspects des produits du [stock] : les corrections lues dans le [depot] et, par la base médicaments [base], la
         * spécialité de chaque produit. Si elle est absente ou illisible, seules les corrections par produit comptent.
         */
        fun lire(depot: DepotAspects, stock: Stock, base: BaseMedicaments?): AspectsConnus = AspectsConnus(
            depot.lireAspects(),
            try {
                SpecialitesDesProduits(stock.produits.mapNotNull { p -> p.cip13?.let { base?.presentation(it) }?.let { p.id to it.cis } }.toMap())
            } catch (e: SQLException) {
                SpecialitesDesProduits()
            },
        )
    }
}

/**
 * Le dessin d'un produit dans le détail d'une prescription : son [aspect], ou sa [silhouette] en pointillé tant qu'il n'est
 * pas connu. Le toucher ouvre « Choisir son aspect » ; [action] le dit au lecteur d'écran.
 */
data class DessinProduit(val produit: ProduitId, val silhouette: Silhouette, val aspect: Aspect?, val action: String)

/**
 * Le dessin d'une prescription sur la vignette du stock : la [silhouette], en pointillé quand l'[aspect] manque.
 */
data class DessinPrescription(val silhouette: Silhouette, val aspect: Aspect?)

/**
 * Le dessin de la vignette : la silhouette en pointillé du premier produit en stock sans aspect, pour signaler ce qui reste à
 * régler ; sinon celui de la boîte qui sera décomptée ([dessinBoiteDecomptee]).
 */
internal fun dessinCarte(stock: Stock, ligne: LigneOrdonnance, aspects: AspectsConnus): DessinPrescription? {
    aspects.aspects.sansAspect(stock, ligne.id, aspects.specialites).firstOrNull()
        ?.let { return DessinPrescription(silhouetteDe(uniteProduit(stock, it.id, ligne)), null) }
    return dessinBoiteDecomptee(stock, ligne, aspects)
}

/**
 * Le dessin du produit de la boîte qui serait décomptée (§8.5) : son aspect, ou la silhouette de son unité en pointillé tant
 * qu'il n'est pas connu ; null sans boîte en stock.
 */
private fun dessinBoiteDecomptee(stock: Stock, ligne: LigneOrdonnance, aspects: AspectsConnus): DessinPrescription? {
    val produit = stock.boiteSource(ligne.id)?.let { stock.produit(it.produit) } ?: return null
    return aspects.de(produit)?.let { DessinPrescription(it.silhouette, it) }
        ?: DessinPrescription(silhouetteDe(uniteProduit(stock, produit.id, ligne)), null)
}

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
