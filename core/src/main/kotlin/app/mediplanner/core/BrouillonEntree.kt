package app.mediplanner.core

/**
 * Une rangée du récapitulatif d'entrée : [nombre] boîtes d'un [produit] pour une [ligne], avec ses unités par boîte,
 * préremplies depuis le produit et à confirmer (PRO-7) ; null quand la base ne les donne pas ou que le champ est vidé.
 */
data class Rangee(val produit: Produit, val ligne: LigneId, val nombre: Int, val unitesParBoite: Int?) {
    /** Ses unités par boîte sont confirmées : elle ne bloque pas « Entrer en stock ». */
    val complete: Boolean get() = (unitesParBoite ?: 0) > 0
}

/**
 * Le récapitulatif d'une entrée de boîtes en cours, une rangée par couple (produit, ligne). Valeur pure, rien n'est en stock
 * avant [Stock.entrer].
 */
data class BrouillonEntree(val rangees: List<Rangee> = emptyList()) {

    /** Une boîte de plus de ce [produit] pour cette [ligne] : « ×N » augmente, ou une rangée s'ajoute en bas. */
    fun ajouter(produit: Produit, ligne: LigneId): BrouillonEntree {
        val i = rangees.indexOfFirst { it.produit.cip13 == produit.cip13 && it.ligne == ligne }
        if (i < 0) return copy(rangees = rangees + Rangee(produit, ligne, 1, produit.unitesParBoite))
        return copy(rangees = rangees.mapIndexed { j, r -> if (j == i) r.copy(nombre = r.nombre + 1) else r })
    }

    /** Les unités par boîte de la rangée [index], confirmées ou corrigées ; null quand le champ est vide. */
    fun avecUnitesParBoite(index: Int, unites: Int?): BrouillonEntree =
        copy(rangees = rangees.mapIndexed { i, r -> if (i == index) r.copy(unitesParBoite = unites) else r })

    val nombreDeBoites: Int get() = rangees.sumOf { it.nombre }

    /**
     * Le texte d'un code lu pendant la rafale. Un produit qui a une équivalence avec une seule ligne possible s'ajoute
     * au récapitulatif sur cette ligne ; sinon le récapitulatif ne change pas. Le produit vient du stock, où il a été
     * copié au scan pendant la saisie de l'ordonnance (ADR 0005).
     */
    fun boiteLue(texte: String, stock: Stock, ordonnances: Ordonnances): LectureBoite {
        val cip13 = cip13DuCode(texte) ?: return LectureBoite.NonReconnue
        val produit = stock.produit(cip13)
        val possibles = stock.lignesPossibles(cip13, ordonnances)
        return when {
            produit == null || possibles.isEmpty() -> LectureBoite.SansPrescription(produit)
            possibles.size > 1 -> LectureBoite.PlusieursPrescriptions(produit)
            else -> LectureBoite.Ajoutee(ajouter(produit, possibles.single().id), produit)
        }
    }

    /** « Entrer en stock » est permis avec au moins une boîte et des unités par boîte sur chaque rangée. */
    val peutValider: Boolean
        get() = rangees.isNotEmpty() && rangees.all { it.complete }
}

/** Ce que donne un code lu pendant la rafale. */
sealed interface LectureBoite {
    /** Le [produit] lu a pris sa place dans le [brouillon]. */
    data class Ajoutee(val brouillon: BrouillonEntree, val produit: Produit) : LectureBoite

    /** Pas un médicament français : le code est ignoré. */
    data object NonReconnue : LectureBoite

    /** Aucune ligne possible pour ce produit ; [produit] null s'il n'a jamais été vu. */
    data class SansPrescription(val produit: Produit?) : LectureBoite

    /** Plusieurs lignes possibles : le choix viendra dans le récapitulatif, la boîte n'est pas affectée au hasard. */
    data class PlusieursPrescriptions(val produit: Produit) : LectureBoite
}
