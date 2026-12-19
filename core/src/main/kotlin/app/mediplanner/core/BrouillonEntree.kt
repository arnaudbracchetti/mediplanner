package app.mediplanner.core

/** Comment une rangée du récapitulatif tient à sa prescription. */
sealed interface Affectation {
    /** La prescription choisie ; null tant que la rangée est « à choisir » ou sans prescription. */
    val ligne: LigneId?

    /** Le ratio de l'équivalence à mémoriser à « Entrer en stock » ; null quand il n'y a rien à mémoriser. */
    val ratioACreer: Quantite? get() = null

    /** Le produit a déjà une équivalence avec cette [ligne]. */
    data class Memorisee(override val ligne: LigneId) : Affectation

    /**
     * Proposée d'office : la [ligne] est rattachée au groupe générique du produit ou à l'une de ses spécialités substituables.
     * Ratio 1, sans question ; l'équivalence est mémorisée à « Entrer en stock » (PRO-5).
     */
    data class Generique(override val ligne: LigneId) : Affectation {
        override val ratioACreer get() = Quantite.unites(1)
    }

    /**
     * Rattachée à la main, avec le [ratio] de la phrase « 1 comprimé de <produit> = [ratio] comprimé(s) de <prescription> »,
     * prérempli puis modifiable ; null quand le champ est vide. L'équivalence est mémorisée à « Entrer en stock ».
     */
    data class Manuelle(override val ligne: LigneId, val ratio: Quantite?) : Affectation {
        override val ratioACreer get() = ratio
    }

    /**
     * Aucune prescription du traitement ne convient : la rangée bloque « Entrer en stock » jusqu'à « Rattacher à une prescription »
     * ou « Retirer ». [prescriptionProbable] : une prescription du traitement est probable pour ce produit (même substance, ou
     * libellé qui partage un mot) ; sinon le médicament n'est sur aucune ordonnance et il faut d'abord la saisir.
     */
    data class Aucune(val prescriptionProbable: Boolean) : Affectation {
        override val ligne: LigneId? get() = null
    }

    /**
     * Plusieurs prescriptions conviennent, par leur équivalence ou par le groupe : la rangée attend un choix parmi
     * [candidates], sans présélection, et bloque « Entrer en stock ».
     */
    data class AChoisir(val candidates: List<LigneId>) : Affectation {
        override val ligne: LigneId? get() = null
    }
}

/**
 * Une rangée du récapitulatif d'entrée : [nombre] boîtes d'un [produit], son [affectation] à une prescription, et ses unités
 * par boîte, préremplies depuis le produit et à confirmer (PRO-7) ; null quand la base ne les donne pas ou que le champ est vidé.
 */
data class Rangee(val produit: Produit, val affectation: Affectation, val nombre: Int, val unitesParBoite: Int?) {
    val ligne: LigneId? get() = affectation.ligne

    /** Le champ des unités par boîte est vide ou nul : il bloque « Entrer en stock » (PRO-7). */
    val unitesARemplir: Boolean get() = (unitesParBoite ?: 0) <= 0

    /** Rattachée à la main avec un ratio vide ou nul : la phrase du ratio bloque « Entrer en stock ». */
    val ratioARemplir: Boolean get() = (affectation as? Affectation.Manuelle)?.let { it.ratio == null || it.ratio <= Quantite.ZERO } == true

    /** Ses unités par boîte et son ratio sont confirmés, et sa prescription est choisie : elle ne bloque pas « Entrer en stock ». */
    val complete: Boolean get() = !unitesARemplir && !ratioARemplir && ligne != null
}

/**
 * Le récapitulatif d'une entrée de boîtes en cours, une rangée par produit. Valeur pure, rien n'est en stock
 * avant [Stock.entrer].
 */
data class BrouillonEntree(val rangees: List<Rangee> = emptyList()) {

    /** Une boîte de plus de ce [produit] avec une équivalence mémorisée avec cette [ligne]. */
    fun ajouter(produit: Produit, ligne: LigneId): BrouillonEntree = ajouter(produit, Affectation.Memorisee(ligne))

    /** Une boîte de plus de ce [produit] : « ×N » augmente sur sa rangée, ou une rangée s'ajoute en bas avec cette [affectation]. */
    fun ajouter(produit: Produit, affectation: Affectation): BrouillonEntree {
        val i = rangees.indexOfFirst { it.produit.cip13 == produit.cip13 }
        if (i < 0) return copy(rangees = rangees + Rangee(produit, affectation, 1, produit.unitesParBoite))
        return copy(rangees = rangees.mapIndexed { j, r -> if (j == i) r.copy(nombre = r.nombre + 1) else r })
    }

    /** Les unités par boîte de la rangée [index], confirmées ou corrigées ; null quand le champ est vide. */
    fun avecUnitesParBoite(index: Int, unites: Int?): BrouillonEntree =
        copy(rangees = rangees.mapIndexed { i, r -> if (i == index) r.copy(unitesParBoite = unites) else r })

    /**
     * Le choix d'une des prescriptions de la rangée [index] « à choisir » : celle qui a déjà une équivalence avec le produit
     * dans le [stock] la garde, sinon c'est un générique de ratio 1.
     */
    fun choisir(index: Int, ligne: LigneId, stock: Stock): BrouillonEntree = remplacer(index) { r ->
        val candidates = (r.affectation as? Affectation.AChoisir)?.candidates.orEmpty()
        require(ligne in candidates) { "Prescription hors du choix proposé" }
        r.copy(affectation = if (stock.estEquivalent(r.produit.cip13, ligne)) Affectation.Memorisee(ligne) else Affectation.Generique(ligne))
    }

    /**
     * « Rattacher à une prescription », ou en changer : la rangée [index] passe sur la [ligne] choisie. Une ligne qui a déjà
     * une équivalence avec le produit dans le [stock] la garde ; une ligne que le groupe reconnaît est un générique de ratio 1 ;
     * sinon le ratio est posé, prérempli par [ratioPrerempli].
     */
    fun rattacher(index: Int, ligne: LigneOrdonnance, stock: Stock, base: BaseMedicaments): BrouillonEntree = remplacer(index) { r ->
        val memorisee = stock.estEquivalent(r.produit.cip13, ligne.id)
        val parGroupe = base.reconnaitre(r.produit.cip13)?.reconnait(ligne) == true
        r.copy(
            affectation = when {
                memorisee -> Affectation.Memorisee(ligne.id)
                parGroupe -> Affectation.Generique(ligne.id)
                else -> Affectation.Manuelle(ligne.id, ratioPrerempli(r.produit.nom, ligne.libelle))
            },
        )
    }

    /** Le ratio tapé dans la phrase de la rangée [index], rattachée à la main ; null quand le champ est vide. */
    fun avecRatio(index: Int, ratio: Quantite?): BrouillonEntree = remplacer(index) { r ->
        val manuelle = checkNotNull(r.affectation as? Affectation.Manuelle) { "Seule une rangée rattachée à la main a un ratio" }
        r.copy(affectation = manuelle.copy(ratio = ratio))
    }

    /** « Retirer » : la rangée [index] et ses boîtes quittent le récapitulatif. */
    fun retirerRangee(index: Int): BrouillonEntree = copy(rangees = rangees.filterIndexed { i, _ -> i != index })

    private fun remplacer(index: Int, nouvelle: (Rangee) -> Rangee) =
        copy(rangees = rangees.mapIndexed { i, r -> if (i == index) nouvelle(r) else r })

    val nombreDeBoites: Int get() = rangees.sumOf { it.nombre }

    /**
     * Le texte d'un code lu pendant la rafale. Le produit vient du stock quand il y est déjà, sinon de la [base] (ADR 0005).
     * Une boîte d'un produit déjà dans le récapitulatif rejoint sa rangée. Sinon, dans l'ordre : la ligne du traitement qui a
     * une équivalence avec lui ; à défaut, la proposition par groupe générique.
     */
    fun boiteLue(texte: String, stock: Stock, ordonnances: Ordonnances, base: BaseMedicaments): LectureBoite {
        val cip13 = cip13DuCode(texte) ?: return LectureBoite.NonReconnue
        val reconnu = base.reconnaitre(cip13)
        val produit = stock.produit(cip13) ?: reconnu?.produit ?: return LectureBoite.Inconnue
        val possibles = stock.lignesPossibles(cip13, ordonnances)
        val parGroupe = reconnu?.let { ordonnances.parGroupe(it) }.orEmpty()
        return when {
            possibles.size == 1 -> LectureBoite.Ajoutee(ajouter(produit, possibles.single().id), produit)
            possibles.size > 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.AChoisir(possibles.map { it.id })), produit)
            parGroupe.size == 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.Generique(parGroupe.single().id)), produit)
            parGroupe.size > 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.AChoisir(parGroupe.map { it.id })), produit)
            else -> {
                val probable = ordonnances.prescriptionsARattacher(produit, base).any { it.probable }
                LectureBoite.Ajoutee(ajouter(produit, Affectation.Aucune(prescriptionProbable = probable)), produit)
            }
        }
    }

    /** « Entrer en stock » est permis avec au moins une boîte, et chaque rangée complète. */
    val peutValider: Boolean
        get() = rangees.isNotEmpty() && rangees.all { it.complete }
}

/**
 * Les lignes du traitement que le groupe générique reconnaît pour ce produit : rattachées à son groupe ou à l'une de ses
 * spécialités substituables, comme [Ordonnances.aCommencerAuScan]. Un autre conditionnement de la spécialité est compris.
 */
fun Ordonnances.parGroupe(reconnu: ProduitReconnu): List<LigneOrdonnance> = traitement.filter { reconnu.reconnait(it) }

/** La [ligne] est rattachée au groupe générique du produit, ou à l'une de ses spécialités substituables. */
internal fun ProduitReconnu.reconnait(ligne: LigneOrdonnance): Boolean =
    ligne.rattachement != null && (ligne.rattachement == groupe?.rattachement || substituables.any { it.rattachement == ligne.rattachement })

/** Ce que donne un code lu pendant la rafale. */
sealed interface LectureBoite {
    /** Le [produit] lu a pris sa place dans le [brouillon], sur la rangée de ce produit. */
    data class Ajoutee(val brouillon: BrouillonEntree, val produit: Produit) : LectureBoite {
        /** La rangée de ce produit dans le récapitulatif ; null dans un brouillon qui ne la contient pas. */
        val rangee: Rangee? get() = brouillon.rangees.firstOrNull { it.produit.cip13 == produit.cip13 }
    }

    /** Pas un médicament français : le code est ignoré. */
    data object NonReconnue : LectureBoite

    /** Un médicament français que ni le stock ni la base ne connaissent : il ne peut pas encore entrer (ticket du produit inconnu). */
    data object Inconnue : LectureBoite
}
