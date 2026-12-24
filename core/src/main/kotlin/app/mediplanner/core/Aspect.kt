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
    /** Une tête et un corps à colorer : la gélule seulement. */
    val deuxCouleurs: Boolean get() = this == DeForme(Forme.GELULE)

    /** La forme se choisit ; un pictogramme est fixe. */
    val formeReglable: Boolean get() = this is DeForme

    data class DeForme(val forme: Forme) : Silhouette
    data class DePictogramme(val pictogramme: Pictogramme) : Silhouette
}

/**
 * Aspect d'un produit (GLOSSARY.md) : sa [silhouette] et sa [couleur], plus une [couleurSecondaire] pour la gélule seulement
 * (tête et corps).
 */
data class Aspect(val silhouette: Silhouette, val couleur: Teinte, val couleurSecondaire: Teinte? = null) {
    init {
        require(couleurSecondaire == null || silhouette.deuxCouleurs) { "Deuxième couleur pour la gélule seulement" }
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
 * La spécialité (CIS) des produits que la base médicaments connaît, lue dans la base ; un produit absent de [cis] est hors base.
 */
data class SpecialitesDesProduits(val cis: Map<ProduitId, String> = emptyMap()) {
    fun de(produit: Produit): String? = cis[produit.id]

    /** La base médicaments ne connaît pas le produit : sa correction ne vaut que pour lui. */
    fun horsBase(produit: Produit): Boolean = de(produit) == null

    /** Ce que désigne une correction du produit : sa spécialité, ou lui seul hors base. */
    fun cle(produit: Produit): CleAspect = de(produit)?.let { CleAspect.DeSpecialite(it) } ?: CleAspect.DeProduit(produit.id)
}

/** Les corrections d'aspect de l'utilisateur, par spécialité ou par produit hors base. */
data class Aspects(val corrections: Map<CleAspect, Aspect> = emptyMap()) {

    /**
     * L'aspect du produit, null tant qu'il n'est pas connu : celui de sa spécialité, sinon celui du produit lui-même. Un produit
     * corrigé hors base garde ainsi son aspect quand la base médicaments finit par le connaître.
     */
    fun de(produit: Produit, specialites: SpecialitesDesProduits): Aspect? =
        specialites.de(produit)?.let { corrections[CleAspect.DeSpecialite(it)] } ?: corrections[CleAspect.DeProduit(produit.id)]

    /** « Choisir son aspect » enregistré : l'aspect vaut pour toute la spécialité du produit, ou pour lui seul hors base. */
    fun corriger(produit: Produit, aspect: Aspect, specialites: SpecialitesDesProduits): ResultatAspect {
        val correction = CorrectionAspect(specialites.cle(produit), aspect)
        return ResultatAspect(copy(corrections = corrections + (correction.cle to aspect)), correction)
    }

    /** Les produits des boîtes en stock de la [ligne] dont l'aspect n'est pas connu, une fois chacun, dans l'ordre des boîtes. */
    fun sansAspect(stock: Stock, ligne: LigneId, specialites: SpecialitesDesProduits): List<Produit> =
        stock.boitesEnStock(ligne).map { it.produit }.distinct().mapNotNull(stock::produit).filter { de(it, specialites) == null }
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

/** Ce qui reste d'une forme coupée, en quarts. */
enum class Morceau { QUART, DEMI, TROIS_QUARTS }

/**
 * Ce que la dose dessine : [entiers] formes, puis un [morceau]. [fois] : le nombre écrit à côté d'une seule forme (« ×4 »),
 * quand la dose ne se dessine pas.
 */
data class DessinDose(val entiers: Int, val morceau: Morceau? = null, val fois: Quantite? = null)

/** Au-delà, une seule forme et « ×N ». */
private val MAX_DESSINE = Quantite.unites(3)

/**
 * Le dessin d'une [dose] de cette [silhouette] : autant de formes jusqu'à 3, la dernière coupée au quart près ; au-delà, ou
 * pour une dose qui ne se compte pas en quarts, une seule forme et le nombre. Un pictogramme désigne le contenant, pas
 * l'unité : il reste entier et seul.
 */
fun dessinDose(dose: Quantite, silhouette: Silhouette): DessinDose {
    if (silhouette is Silhouette.DePictogramme) return DessinDose(1)
    val reste = dose.milliemes % 1000
    val morceau = when (reste) {
        0L -> null
        250L -> Morceau.QUART
        500L -> Morceau.DEMI
        750L -> Morceau.TROIS_QUARTS
        else -> return DessinDose(1, fois = dose)
    }
    if (dose.estZero || dose > MAX_DESSINE) return DessinDose(1, fois = dose)
    return DessinDose((dose.milliemes / 1000).toInt(), morceau)
}

/**
 * « Choisir son aspect » en cours : la [silhouette] et les teintes touchées. [formes] : les quatre formes, aucune pour un
 * pictogramme fixe ; [deuxiemeCouleur] : la gélule seulement. [aspect] : ce qui s'enregistre, null tant qu'aucune teinte n'est
 * choisie.
 */
data class ChoixAspect(val silhouette: Silhouette, val couleur: Teinte? = null, val couleurSecondaire: Teinte? = null) {

    val formes: List<Forme> get() = if (silhouette.formeReglable) Forme.entries else emptyList()

    val deuxiemeCouleur: Boolean get() = silhouette.deuxCouleurs

    val aspect: Aspect? get() = couleur?.let { Aspect(silhouette, it, couleurSecondaire.takeIf { deuxiemeCouleur }) }

    /** Une forme touchée ; sans effet sur un pictogramme fixe. */
    fun choisirForme(forme: Forme): ChoixAspect =
        if (silhouette.formeReglable) copy(silhouette = Silhouette.DeForme(forme)) else this

    fun choisirCouleur(teinte: Teinte): ChoixAspect = copy(couleur = teinte)

    fun choisirCouleurSecondaire(teinte: Teinte): ChoixAspect = copy(couleurSecondaire = teinte)

    companion object {
        /** Pour un produit de cette [unite] : son aspect [connu], sinon la silhouette de l'unité, sans couleur. */
        fun pour(unite: UniteLigne, connu: Aspect?): ChoixAspect =
            connu?.let { ChoixAspect(it.silhouette, it.couleur, it.couleurSecondaire) } ?: ChoixAspect(silhouetteDe(unite))
    }
}
