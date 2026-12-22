package app.mediplanner.core

/** Les quatre formes qu'on dessine pour un comprimé, une gélule ou un sachet. La dose découpe le dessin, pas la forme. */
enum class Forme { OVALE, ROND, GELULE, SACHET }

/** Les pictogrammes fixes des unités qui ne se comptent pas en comprimés : seule leur couleur se règle. */
enum class Pictogramme { FLACON, GOUTTE, SPRAY, TUBE }

/** La palette fixe de l'aspect : douze teintes nommées, pas de couleur libre. */
enum class Teinte(val libelle: String) {
    BLANC("blanc"),
    JAUNE("jaune"),
    ROSE("rose"),
    ROUGE("rouge"),
    ORANGE("orange"),
    BLEU("bleu"),
    VERT("vert"),
    BRUN("brun"),
    GRIS("gris"),
    VIOLET("violet"),
    BEIGE("beige"),
    TRANSPARENT("transparent"),
}

/** Ce qui se dessine, sans couleur : une forme réglable, ou le pictogramme fixe de l'unité. */
sealed interface Silhouette {
    data class DeForme(val forme: Forme) : Silhouette
    data class DePictogramme(val pictogramme: Pictogramme) : Silhouette
}

/**
 * Aspect d'un produit (GLOSSARY.md) : sa [silhouette] et sa [couleur], plus une [couleurSecondaire] pour la gélule seulement
 * (tête et corps).
 */
data class Aspect(val silhouette: Silhouette, val couleur: Teinte, val couleurSecondaire: Teinte? = null) {
    init {
        require(couleurSecondaire == null || silhouette == Silhouette.DeForme(Forme.GELULE)) { "Deuxième couleur pour la gélule seulement" }
    }
}

/** Ce que désigne une correction : la spécialité (CIS) d'un produit de la base, ou le produit seul quand la base ne le connaît pas. */
sealed interface CleAspect {
    data class DeSpecialite(val cis: String) : CleAspect
    data class DeProduit(val produit: ProduitId) : CleAspect
}

/** Une correction à enregistrer dans la base utilisateur. */
data class CorrectionAspect(val cle: CleAspect, val aspect: Aspect)

/** Les aspects après une correction, et la correction à enregistrer. */
data class ResultatAspect(val aspects: Aspects, val correction: CorrectionAspect)

/**
 * Les corrections d'aspect de l'utilisateur. [cisDe] donne la spécialité d'un produit d'après la base médicaments, null pour un
 * produit qu'elle ne connaît pas : sa correction ne vaut alors que pour lui.
 */
data class Aspects(val corrections: Map<CleAspect, Aspect> = emptyMap()) {

    fun cle(produit: Produit, cisDe: (Produit) -> String?): CleAspect =
        cisDe(produit)?.let { CleAspect.DeSpecialite(it) } ?: CleAspect.DeProduit(produit.id)

    /** L'aspect du produit, null tant qu'il n'est pas connu. */
    fun de(produit: Produit, cisDe: (Produit) -> String?): Aspect? = corrections[cle(produit, cisDe)]

    /** « Choisir son aspect » enregistré : l'aspect vaut pour toute la spécialité du produit, ou pour lui seul hors base. */
    fun corriger(produit: Produit, aspect: Aspect, cisDe: (Produit) -> String?): ResultatAspect {
        val correction = CorrectionAspect(cle(produit, cisDe), aspect)
        return ResultatAspect(copy(corrections = corrections + (correction.cle to aspect)), correction)
    }

    /** Les produits des boîtes en stock de la [ligne] dont l'aspect n'est pas connu, une fois chacun, dans l'ordre des boîtes. */
    fun sansAspect(stock: Stock, ligne: LigneId, cisDe: (Produit) -> String?): List<Produit> =
        stock.boitesEnStock(ligne).map { it.produit }.distinct().mapNotNull(stock::produit).filter { de(it, cisDe) == null }
}

/**
 * La silhouette d'une unité : la forme proposée tant que l'aspect n'est pas connu (ovale pour un comprimé, rond pour une
 * unité « autre »), ou le pictogramme fixe d'une unité qui ne se compte pas en comprimés. La dose d'un inhalateur se dessine
 * en spray.
 */
fun silhouetteDe(unite: UniteLigne): Silhouette = when (unite) {
    UniteLigne.COMPRIME -> Silhouette.DeForme(Forme.OVALE)
    UniteLigne.GELULE -> Silhouette.DeForme(Forme.GELULE)
    UniteLigne.SACHET -> Silhouette.DeForme(Forme.SACHET)
    UniteLigne.AUTRE -> Silhouette.DeForme(Forme.ROND)
    UniteLigne.ML -> Silhouette.DePictogramme(Pictogramme.FLACON)
    UniteLigne.GOUTTE -> Silhouette.DePictogramme(Pictogramme.GOUTTE)
    UniteLigne.PULVERISATION, UniteLigne.DOSE -> Silhouette.DePictogramme(Pictogramme.SPRAY)
    UniteLigne.APPLICATION -> Silhouette.DePictogramme(Pictogramme.TUBE)
}

/**
 * « Choisir son aspect » en cours : la [silhouette] et les teintes touchées. [formes] : les quatre formes, aucune pour un
 * pictogramme fixe ; [deuxiemeCouleur] : la gélule seulement. [aspect] : ce qui s'enregistre, null tant qu'aucune teinte n'est
 * choisie.
 */
data class ChoixAspect(val silhouette: Silhouette, val couleur: Teinte? = null, val couleurSecondaire: Teinte? = null) {

    val formes: List<Forme> get() = if (silhouette is Silhouette.DeForme) Forme.entries else emptyList()

    val deuxiemeCouleur: Boolean get() = silhouette == Silhouette.DeForme(Forme.GELULE)

    val aspect: Aspect? get() = couleur?.let { Aspect(silhouette, it, couleurSecondaire.takeIf { deuxiemeCouleur }) }

    /** Une forme touchée ; sans effet sur un pictogramme fixe. */
    fun choisirForme(forme: Forme): ChoixAspect =
        if (silhouette is Silhouette.DeForme) copy(silhouette = Silhouette.DeForme(forme)) else this

    fun choisirCouleur(teinte: Teinte): ChoixAspect = copy(couleur = teinte)

    fun choisirCouleurSecondaire(teinte: Teinte): ChoixAspect = copy(couleurSecondaire = teinte)

    companion object {
        /** Pour un produit de cette [unite] : son aspect [connu], sinon la silhouette de l'unité, sans couleur. */
        fun pour(unite: UniteLigne, connu: Aspect?): ChoixAspect =
            connu?.let { ChoixAspect(it.silhouette, it.couleur, it.couleurSecondaire) } ?: ChoixAspect(silhouetteDe(unite))
    }
}
