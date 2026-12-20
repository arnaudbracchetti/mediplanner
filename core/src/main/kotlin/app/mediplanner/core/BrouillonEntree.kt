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
 * [candidates] : les prescriptions possibles quand il y en a plusieurs, gardées après le choix pour en changer ; vide sinon.
 * [entamee] : la rangée ×1 d'une boîte entrée déjà entamée, avec ses [unitesRestantes] ; null tant que le champ est vide.
 * [codes] : le code lu de chaque boîte de la rangée, une entrée par boîte dans l'ordre du scan ; null pour une boîte sans code
 * (ajoutée sans scan, ou reprise d'avant leur lecture). Le numéro de série, le lot et la péremption de chaque boîte en viennent.
 * [remise] : la rangée ×1 d'une boîte vidée qu'on remet en stock (« Remettre en stock » au scan) ; elle reste sur sa
 * prescription d'avant, ses unités par boîte sont ses unités initiales, et seules ses unités restantes sont à saisir.
 * [aCompleter] : le CIP13 du produit est valide mais absent de la base médicaments ; la rangée « Produit inconnu » attend
 * son nom, en plus de ses unités par boîte.
 */
data class Rangee(
    val produit: Produit,
    val affectation: Affectation,
    val nombre: Int,
    val unitesParBoite: Int?,
    val candidates: List<LigneId> = emptyList(),
    val entamee: Boolean = false,
    val unitesRestantes: Int? = null,
    val codes: List<CodeBoite?> = List(nombre) { null },
    val remise: BoiteId? = null,
    val aCompleter: Boolean = false,
) {
    init {
        require(codes.size == nombre) { "Un code, ou null, par boîte de la rangée" }
    }

    /** Les [n] dernières boîtes de la rangée, avec leurs codes. */
    internal fun dernieres(n: Int): Rangee = copy(nombre = n, codes = codes.takeLast(n))

    /** La rangée sans ses [n] dernières boîtes ni leurs codes. */
    internal fun sansLesDernieres(n: Int): Rangee = copy(nombre = nombre - n, codes = codes.dropLast(n))

    val ligne: LigneId? get() = affectation.ligne

    /** Le nom d'un produit inconnu est vide : il bloque « Entrer en stock ». */
    val nomARemplir: Boolean get() = aCompleter && produit.nom.isBlank()

    /** Le champ des unités par boîte est vide ou nul : il bloque « Entrer en stock » (PRO-7). */
    val unitesARemplir: Boolean get() = (unitesParBoite ?: 0) <= 0

    /** Rattachée à la main avec un ratio vide ou nul : la phrase du ratio bloque « Entrer en stock ». */
    val ratioARemplir: Boolean get() = (affectation as? Affectation.Manuelle)?.let { it.ratio == null || it.ratio <= Quantite.ZERO } == true

    /** Les unités restantes d'une boîte entamée sont vides, nulles ou plus que ses unités par boîte : elles bloquent « Entrer en stock ». */
    val restantesARemplir: Boolean
        get() = entamee && (unitesRestantes ?: 0).let { it <= 0 || (unitesParBoite != null && it > unitesParBoite) }

    /** « Répartir » est offert : plusieurs boîtes fermées d'un produit que plusieurs prescriptions peuvent recevoir. */
    val peutRepartir: Boolean get() = !entamee && nombre >= 2 && candidates.size >= 2

    /** « Une boîte est entamée » est offert sur une rangée de boîtes fermées. */
    val peutEntamer: Boolean get() = !entamee

    /**
     * Son nom quand le produit est inconnu, ses unités par boîte et son ratio sont confirmés, et sa prescription est choisie :
     * elle ne bloque pas « Entrer en stock ».
     */
    val complete: Boolean get() = !nomARemplir && !unitesARemplir && !ratioARemplir && !restantesARemplir && ligne != null
}

/**
 * Le récapitulatif d'une entrée de boîtes en cours, une rangée par produit. Valeur pure, rien n'est en stock
 * avant [Stock.entrer].
 */
data class BrouillonEntree(val rangees: List<Rangee> = emptyList()) {

    /** Une boîte de plus de ce [produit] avec une équivalence mémorisée avec cette [ligne]. */
    fun ajouter(produit: Produit, ligne: LigneId): BrouillonEntree = ajouter(produit, Affectation.Memorisee(ligne))

    /**
     * Une boîte de plus de ce [produit] : « ×N » augmente sur sa première rangée de boîtes fermées, ou une rangée s'ajoute en
     * bas avec cette [affectation]. Son [code], quand elle a été scannée, la suit jusqu'à « Entrer en stock ». [aCompleter] :
     * un produit que la base ne connaît pas, dont la nouvelle rangée attend le nom.
     */
    fun ajouter(produit: Produit, affectation: Affectation, code: CodeBoite? = null, aCompleter: Boolean = false): BrouillonEntree {
        val i = rangees.indexOfFirst { it.produit.id == produit.id && !it.entamee }
        val candidates = (affectation as? Affectation.AChoisir)?.candidates.orEmpty()
        if (i < 0) {
            // Un produit inconnu déjà nommé sur une autre rangée garde ce nom : c'est le même produit.
            val deja = rangees.firstOrNull { it.produit.id == produit.id }?.produit ?: produit
            return copy(rangees = rangees + Rangee(deja, affectation, 1, produit.unitesParBoite, candidates, codes = listOf(code), aCompleter = aCompleter))
        }
        return remplacer(i) { r -> r.copy(nombre = r.nombre + 1, codes = r.codes + code) }
    }

    /** Les unités par boîte de la rangée [index], confirmées ou corrigées ; null quand le champ est vide. */
    fun avecUnitesParBoite(index: Int, unites: Int?): BrouillonEntree = remplacer(index) { r ->
        require(r.remise == null) { "Une boîte remise garde ses unités initiales" }
        r.copy(unitesParBoite = unites)
    }

    /**
     * Le nom tapé pour le produit inconnu de la rangée [index], tel quel. Il vaut pour toutes les rangées de ce produit :
     * c'est un seul produit, créé à « Entrer en stock » avec ce nom.
     */
    fun avecNom(index: Int, nom: String): BrouillonEntree {
        val r = rangees[index]
        require(r.aCompleter) { "Seul un produit inconnu de la base se nomme" }
        val produit = r.produit.copy(nom = nom)
        return copy(rangees = rangees.map { if (it.produit.id == produit.id) it.copy(produit = produit) else it })
    }

    /**
     * « Remettre en stock » dans le bandeau d'une [boite] vidée qu'on vient de rescanner : elle entre dans le récapitulatif,
     * sur sa propre rangée entamée, sur sa prescription d'avant, et attend ses unités restantes. C'est la même boîte qui
     * reviendra à « Entrer en stock », jamais une nouvelle.
     */
    fun remettre(boite: Boite, produit: Produit): BrouillonEntree {
        require(boite.statut == StatutBoite.VIDE) { "Seule une boîte vide se remet en stock" }
        require(rangees.none { it.remise == boite.id }) { "Cette boîte est déjà remise" }
        val rangee = Rangee(
            produit = produit,
            affectation = Affectation.Memorisee(boite.ligne),
            nombre = 1,
            unitesParBoite = (boite.unitesInitiales.milliemes / 1000).toInt(),
            entamee = true,
            codes = listOf(produit.cip13?.let { CodeBoite(it, boite.serie, boite.lot, boite.peremption) }),
            remise = boite.id,
        )
        return copy(rangees = rangees + rangee)
    }

    /**
     * Le choix, ou le changement, d'une des prescriptions possibles de la rangée [index] : celle qui a déjà une équivalence
     * avec le produit dans le [stock] la garde, sinon c'est un générique de ratio 1.
     */
    fun choisir(index: Int, ligne: LigneId, stock: Stock): BrouillonEntree = remplacer(index) { r ->
        require(r.remise == null) { "Une boîte remise reste sur sa prescription" }
        require(ligne in r.candidates) { "Prescription hors du choix proposé" }
        r.copy(affectation = if (stock.estEquivalent(r.produit.id, ligne)) Affectation.Memorisee(ligne) else Affectation.Generique(ligne))
    }

    /**
     * « Rattacher à une prescription », ou en changer : la rangée [index] passe sur la [ligne] choisie. Une ligne qui a déjà
     * une équivalence avec le produit dans le [stock] la garde ; une ligne que le groupe reconnaît est un générique de ratio 1 ;
     * sinon le ratio est posé, prérempli par [ratioPrerempli]. Une ligne hors des prescriptions possibles retire le sélecteur.
     */
    fun rattacher(index: Int, ligne: LigneOrdonnance, stock: Stock, base: BaseMedicaments): BrouillonEntree = remplacer(index) { r ->
        require(r.remise == null) { "Une boîte remise reste sur sa prescription" }
        r.copy(affectation = stock.affectationPour(r.produit, ligne, base), candidates = r.candidates.takeIf { ligne.id in it }.orEmpty())
    }

    /**
     * Le ratio tapé dans la phrase de la rangée [index], rattachée à la main ; null quand le champ est vide. Il vaut pour
     * toutes les rangées du produit rattachées à la main à la même prescription : elles partagent une seule équivalence.
     */
    fun avecRatio(index: Int, ratio: Quantite?): BrouillonEntree {
        val r = rangees[index]
        val manuelle = checkNotNull(r.affectation as? Affectation.Manuelle) { "Seule une rangée rattachée à la main a un ratio" }
        val nouvelle = manuelle.copy(ratio = ratio)
        return copy(rangees = rangees.map { if (it.produit.id == r.produit.id && (it.affectation as? Affectation.Manuelle)?.ligne == manuelle.ligne) it.copy(affectation = nouvelle) else it })
    }

    /** « Retirer une boîte » : la dernière scannée quitte la rangée [index], et la rangée avec sa dernière boîte. */
    fun retirerDerniereBoite(index: Int): BrouillonEntree =
        if (rangees[index].nombre <= 1) retirerRangee(index) else remplacer(index) { it.sansLesDernieres(1) }

    /**
     * « Répartir » : [nombre] des boîtes de la rangée [index] passent dans une rangée juste en dessous, avec les mêmes unités
     * par boîte, sur une prescription à choisir parmi les mêmes, sans présélection.
     */
    fun repartir(index: Int, nombre: Int): BrouillonEntree {
        val r = rangees[index]
        require(r.peutRepartir) { "Cette rangée ne se répartit pas" }
        require(nombre in 1 until r.nombre) { "Il faut laisser au moins une boîte de chaque côté" }
        val part = r.dernieres(nombre).copy(affectation = Affectation.AChoisir(r.candidates))
        val reste = r.sansLesDernieres(nombre)
        return copy(rangees = rangees.take(index) + reste + part + rangees.drop(index + 1))
    }

    /**
     * « Une boîte est entamée » : une boîte de la rangée [index] sort dans sa propre rangée ×1, juste en dessous, qui attend
     * ses unités restantes ; une rangée d'une seule boîte devient elle-même entamée.
     */
    fun entamer(index: Int): BrouillonEntree {
        val r = rangees[index]
        require(r.peutEntamer) { "Cette rangée est déjà entamée" }
        val boite = r.dernieres(1).copy(entamee = true, unitesRestantes = null)
        if (r.nombre == 1) return remplacer(index) { boite }
        return copy(rangees = rangees.take(index) + r.sansLesDernieres(1) + boite + rangees.drop(index + 1))
    }

    /** Les unités restantes tapées dans la rangée entamée [index] ; null quand le champ est vide. */
    fun avecUnitesRestantes(index: Int, unites: Int?): BrouillonEntree = remplacer(index) { r ->
        check(r.entamee) { "Seule une boîte entamée a des unités restantes" }
        r.copy(unitesRestantes = unites)
    }

    /** « Retirer la rangée » : la rangée [index] et ses boîtes quittent le récapitulatif. */
    fun retirerRangee(index: Int): BrouillonEntree = copy(rangees = rangees.filterIndexed { i, _ -> i != index })

    /**
     * Le brouillon repris après une interruption, face aux [ordonnances] d'aujourd'hui : une prescription sortie du traitement
     * entre-temps quitte le choix proposé. Une rangée qui était dessus, ou qui attendait un choix, se choisit parmi celles qui
     * restent, même une seule ; sans prescription qui reste, elle est à rattacher. Une boîte remise dont la prescription est
     * sortie du traitement quitte le récapitulatif : elle ne revient que sur sa prescription d'avant.
     */
    fun aJour(ordonnances: Ordonnances): BrouillonEntree {
        val traitement = ordonnances.traitement.map { it.id }.toSet()
        return copy(
            rangees = rangees.filter { it.remise == null || it.ligne in traitement }.map { r ->
                val restantes = r.candidates.filter { it in traitement }
                val a = r.affectation
                val aRechoisir = when (a) {
                    is Affectation.Aucune -> false
                    is Affectation.AChoisir -> a.candidates.any { it !in traitement }
                    else -> a.ligne !in traitement
                }
                when {
                    !aRechoisir -> r.copy(candidates = restantes.takeIf { it.size >= 2 }.orEmpty())
                    restantes.isNotEmpty() -> r.copy(affectation = Affectation.AChoisir(restantes), candidates = restantes)
                    else -> r.copy(affectation = Affectation.Aucune(prescriptionProbable = true), candidates = emptyList())
                }
            },
        )
    }

    private fun remplacer(index: Int, nouvelle: (Rangee) -> Rangee) =
        copy(rangees = rangees.mapIndexed { i, r -> if (i == index) nouvelle(r) else r })

    val nombreDeBoites: Int get() = rangees.sumOf { it.nombre }

    /**
     * Le texte d'un code lu pendant la rafale. Le produit vient du stock quand il y est déjà, sinon de la [base] (ADR 0005).
     * Une boîte déjà scannée (même CIP13, même numéro de série) est ignorée ; une boîte non vide du stock avec le même CIP13 et
     * le même numéro de série est refusée ; une boîte vide du stock avec eux est signalée, sans entrer dans le récapitulatif :
     * c'est elle qui peut revenir, par [remettre], jamais une nouvelle boîte avec le même numéro de série.
     * Sans numéro de série, pas de contrôle. Une boîte d'un produit déjà dans le récapitulatif rejoint sa rangée. Sinon, dans l'ordre : la ligne du traitement qui a
     * une équivalence avec lui ; à défaut, la proposition par groupe générique. Un CIP13 valide que ni le stock ni la base ne
     * connaissent entre comme « Produit inconnu », à compléter (nom, unités) et à rattacher à une prescription.
     */
    fun boiteLue(texte: String, stock: Stock, ordonnances: Ordonnances, base: BaseMedicaments): LectureBoite {
        val code = codeBoite(texte) ?: return LectureBoite.NonReconnue
        val cip13 = code.cip13
        if (dejaScannee(code)) return LectureBoite.DejaScannee
        val memeBoite = code.serie?.let { serie -> stock.boites.filter { stock.produit(it.produit)?.cip13 == cip13 && it.serie == serie } }.orEmpty()
        memeBoite.firstOrNull { it.statut != StatutBoite.VIDE }?.let { return LectureBoite.DejaEnStock(it) }
        val reconnu = base.reconnaitre(cip13)
        val connu = stock.produitDuCip13(cip13) ?: reconnu?.produit
        // un CIP13 valide que la base ne connaît pas entre quand même, comme produit inconnu à compléter (PRO-3)
        val produit = connu ?: Produit(cip13, "", "", null)
        memeBoite.maxByOrNull { it.videeLe ?: it.entreeLe }?.let { videe ->
            val peutRevenir = stock.estEquivalent(produit.id, videe.ligne) && ordonnances.traitement.any { it.id == videe.ligne }
            return LectureBoite.Videe(videe, produit, peutRevenir)
        }
        return placer(produit, reconnu, code, aCompleter = connu == null, stock, ordonnances, base)
    }

    /**
     * « Saisir à la main », par la base : le conditionnement choisi, désigné par son [cip13], entre comme une boîte scannée
     * sans code, donc sans contrôle du double scan, sur la même prescription qu'au scan.
     */
    fun saisie(cip13: String, stock: Stock, ordonnances: Ordonnances, base: BaseMedicaments): LectureBoite.Ajoutee {
        val reconnu = base.reconnaitre(cip13)
        val produit = checkNotNull(stock.produitDuCip13(cip13) ?: reconnu?.produit) { "Conditionnement inconnu : $cip13" }
        return placer(produit, reconnu, code = null, aCompleter = false, stock, ordonnances, base)
    }

    /**
     * « Saisir à la main », hors base : un produit que la base ne connaît pas et qu'on ne peut pas scanner, avec son [nom] et
     * ses [unites] par boîte. Il reçoit un identifiant interne, sauf s'il est déjà connu sous le même nom (sans casse, accents
     * ni espaces en trop), dans le stock ou dans le récapitulatif : c'est alors le même produit, avec ses prescriptions.
     */
    fun horsBase(
        nom: String,
        unites: Int?,
        stock: Stock,
        ordonnances: Ordonnances,
        base: BaseMedicaments,
        identifiants: Identifiants,
    ): LectureBoite.Ajoutee {
        require(nom.isNotBlank()) { "Un produit hors base a un nom" }
        fun meme(p: Produit) = p.cip13 == null && normaliser(p.nom) == normaliser(nom)
        val produit = stock.produits.firstOrNull(::meme)
            ?: rangees.map { it.produit }.firstOrNull(::meme)
            ?: Produit(identifiants.produit(), null, nom.trim(), "", unites)
        return placer(produit, reconnu = null, code = null, aCompleter = false, stock, ordonnances, base)
    }

    /**
     * La place d'une boîte de ce [produit] dans le récapitulatif : sa rangée s'il y en a déjà une ; sinon, dans l'ordre, la
     * ligne du traitement qui a une équivalence avec lui ; à défaut, la proposition par groupe générique ; sinon « Rattacher à
     * une prescription ».
     */
    private fun placer(
        produit: Produit,
        reconnu: ProduitReconnu?,
        code: CodeBoite?,
        aCompleter: Boolean,
        stock: Stock,
        ordonnances: Ordonnances,
        base: BaseMedicaments,
    ): LectureBoite.Ajoutee {
        val possibles = stock.lignesPossibles(produit.id, ordonnances)
        val parGroupe = reconnu?.let { ordonnances.parGroupe(it) }.orEmpty()
        return when {
            possibles.size == 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.Memorisee(possibles.single().id), code), produit)
            possibles.size > 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.AChoisir(possibles.map { it.id }), code), produit)
            parGroupe.size == 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.Generique(parGroupe.single().id), code), produit)
            parGroupe.size > 1 -> LectureBoite.Ajoutee(ajouter(produit, Affectation.AChoisir(parGroupe.map { it.id }), code), produit)
            else -> {
                val probable = ordonnances.prescriptionsARattacher(produit, base).any { it.probable }
                LectureBoite.Ajoutee(ajouter(produit, Affectation.Aucune(prescriptionProbable = probable), code, aCompleter), produit)
            }
        }
    }

    /** Une boîte de même CIP13 et même numéro de série est déjà dans le récapitulatif ; jamais sans numéro de série. */
    private fun dejaScannee(code: CodeBoite): Boolean =
        code.serie != null && rangees.any { r -> r.codes.any { it?.memeBoite(code) == true } }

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

/** La même boîte physique : même CIP13 et même numéro de série, jamais sans numéro de série. */
fun CodeBoite.memeBoite(autre: CodeBoite): Boolean = serie != null && cip13 == autre.cip13 && serie == autre.serie

/** Ce que donne un code lu pendant la rafale. */
sealed interface LectureBoite {
    /** Le [produit] lu a pris sa place dans le [brouillon], sur la rangée de ce produit. */
    data class Ajoutee(val brouillon: BrouillonEntree, val produit: Produit) : LectureBoite {
        /** La rangée de ce produit dans le récapitulatif ; null dans un brouillon qui ne la contient pas. */
        val rangee: Rangee? get() = brouillon.rangees.firstOrNull { it.produit.id == produit.id }
    }

    /**
     * Une [boite] vide du stock, de ce [produit], a le même CIP13 et le même numéro de série : la boîte lue n'entre pas dans le
     * récapitulatif. [peutRevenir] : sa prescription est encore dans le traitement, avec une équivalence avec son produit ;
     * « Remettre en stock » est alors proposé.
     */
    data class Videe(val boite: Boite, val produit: Produit, val peutRevenir: Boolean) : LectureBoite

    /** Une [boite] non vide du stock a le même CIP13 et le même numéro de série : la boîte lue est refusée. */
    data class DejaEnStock(val boite: Boite) : LectureBoite

    /** La même boîte, même CIP13 et même numéro de série, est déjà dans le récapitulatif : elle est ignorée. */
    data object DejaScannee : LectureBoite

    /** Pas un médicament français : le code est ignoré. */
    data object NonReconnue : LectureBoite
}
