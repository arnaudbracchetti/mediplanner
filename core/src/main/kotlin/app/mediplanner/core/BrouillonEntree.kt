package app.mediplanner.core

import kotlinx.datetime.LocalDate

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
 * Ce que voit une entrée de boîtes : les ordonnances [avant] le démarrage des ordonnances commencées, le [geste] qui les
 * démarre (sans effet quand il n'y en a pas), et le [stock] avec les équivalences que ce geste recopie.
 */
data class MondeEntree(val avant: Ordonnances, val geste: Resultat, val stock: Stock) {
    /** Les ordonnances telles que l'entrée les voit, ordonnances commencées démarrées. */
    val ordonnances: Ordonnances get() = geste.ordonnances
}

/** La réponse au bandeau « Ces boîtes sont pour l'ordonnance du Dr X, en attente. La commencer ? ». */
enum class Reponse { COMMENCER, PAS_MAINTENANT }

/** Une [ordonnance] en attente que les boîtes de l'entrée concernent, et la [reponse] au bandeau ; null tant qu'il est affiché. */
data class Proposition(val ordonnance: OrdonnanceId, val reponse: Reponse? = null)

/**
 * Le récapitulatif d'une entrée de boîtes en cours, une rangée par produit, et les ordonnances en attente que ses boîtes ont
 * fait proposer ([propositions]), une fois chacune. Valeur pure, rien n'est en stock avant [Stock.entrer], et aucune ordonnance ne démarre avant.
 */
data class BrouillonEntree(val rangees: List<Rangee> = emptyList(), val propositions: List<Proposition> = emptyList()) {

    /** Les ordonnances en attente dont le bandeau attend une réponse, dans l'ordre où leurs boîtes ont été lues. */
    val aProposer: List<OrdonnanceId> get() = repondues(null)

    /** Les ordonnances en attente à commencer à « Entrer en stock ». */
    val commencees: List<OrdonnanceId> get() = repondues(Reponse.COMMENCER)

    private fun repondues(reponse: Reponse?) = propositions.filter { it.reponse == reponse }.map { it.ordonnance }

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
     * Le brouillon repris après une interruption, ou relu, face aux [ordonnances] et au [stock] d'aujourd'hui. Une ordonnance
     * proposée qui n'est plus en attente (commencée ou supprimée ailleurs) quitte les propositions. Une prescription sortie
     * du traitement de l'entrée entre-temps quitte le choix proposé. Une rangée qui était dessus, ou qui attendait un choix, se
     * choisit parmi celles qui restent, même une seule ; sans prescription qui reste, elle est à rattacher. Une boîte remise
     * dont la prescription est sortie du traitement quitte le récapitulatif : elle ne revient que sur sa prescription d'avant.
     */
    fun aJour(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate): BrouillonEntree {
        val enAttente = propositions.filter { ordonnances.ordonnance(it.ordonnance)?.statut == StatutOrdonnance.EN_ATTENTE }
        val gardees = copy(propositions = enAttente)
        return gardees.rechoisir(gardees.monde(ordonnances, stock, aujourdhui).ordonnances.traitement.map { it.id }.toSet())
    }

    /** Les rangées rechoisies face à ce [traitement] : voir [aJour]. */
    private fun rechoisir(traitement: Set<LigneId>): BrouillonEntree = copy(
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

    /**
     * Le traitement et le stock que voit l'entrée, face aux [ordonnances] et au [stock] enregistrés : les ordonnances
     * commencées démarrées [aujourdhui], celles qu'elles remplacent archivées, et les équivalences recopiées sur les lignes
     * reprises. C'est aussi le geste à enregistrer avec les boîtes, à « Entrer en stock ». Rien n'est écrit.
     */
    fun monde(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate): MondeEntree {
        val aDemarrer = commencees.filter { ordonnances.ordonnance(it)?.statut == StatutOrdonnance.EN_ATTENTE }
        val geste = aDemarrer.fold(Resultat(ordonnances, emptyList())) { r, id ->
            val demarre = r.ordonnances.demarrer(id, aujourdhui)
            Resultat(demarre.ordonnances, r.effets + demarre.effets)
        }
        return MondeEntree(ordonnances, geste, stock.avecEquivalencesDe(geste.effets))
    }

    /**
     * « Commencer » dans le bandeau de l'ordonnance en attente [id] : ses prescriptions deviennent possibles. Une rangée sur une
     * prescription qu'elle reprend passe à la reprise, telle quelle (ratio d'un rattachement à la main compris). Les autres
     * boîtes qui la concernaient vont aux prescriptions des ordonnances commencées : la seule qui convient, ou un choix parmi
     * elles ; un rattachement à la main garde le choix du patient. Une rangée sur une prescription que le démarrage fait sortir
     * du traitement se rechoisit, comme dans [aJour]. L'ordonnance ne démarre qu'à « Entrer en stock » ; abandonner l'entrée
     * ne démarre rien.
     */
    fun commencer(id: OrdonnanceId, stock: Stock, ordonnances: Ordonnances, base: BaseMedicaments, aujourdhui: LocalDate): BrouillonEntree {
        val o = checkNotNull(ordonnances.ordonnance(id)?.takeIf { it.statut == StatutOrdonnance.EN_ATTENTE }) { "Seule une ordonnance en attente se commence" }
        check(id in aProposer) { "Cette ordonnance n'est pas proposée" }
        val repondu = repondre(id, Reponse.COMMENCER)
        val monde = repondu.monde(ordonnances, stock, aujourdhui)
        // une ponctuelle ne reprend rien : son lien est cassé au démarrage (voir Ordonnances.demarrer)
        val reprises = if (o.nature is Nature.ARenouveler) o.lignes.filter { !it.estRetiree }.mapNotNull { l -> l.reprend?.let { it to l.id } }.toMap() else emptyMap()
        val commencees = repondu.commencees.toSet()
        val siennes = monde.ordonnances.liste.filter { it.id in commencees }.flatMap { c -> c.lignes.filter { !it.estRetiree } }.map { it.id }.toSet()
        val placees = repondu.rangees.map { r ->
            val a = r.affectation
            val reprise = a.ligne?.let { reprises[it] }
            when {
                r.remise != null -> r
                reprise != null -> r.copy(affectation = a.vers(reprise), candidates = r.candidates.map { reprises[it] ?: it })
                a is Affectation.Manuelle -> r
                else -> r.placeeSur(siennes, o, stock, ordonnances, monde, base)
            }
        }
        return repondu.copy(rangees = placees).rechoisir(monde.ordonnances.traitement.map { it.id }.toSet())
    }

    /**
     * La rangée, si ses boîtes concernent l'ordonnance [o] qui vient d'être commencée, rangée sur les prescriptions [siennes]
     * des ordonnances commencées qui conviennent à son produit dans le [monde] ; telle quelle sinon.
     */
    private fun Rangee.placeeSur(siennes: Set<LigneId>, o: Ordonnance, stock: Stock, ordonnances: Ordonnances, monde: MondeEntree, base: BaseMedicaments): Rangee {
        val reconnu = produit.cip13?.let { base.reconnaitre(it) }
        if (o !in ordonnances.enAttentePour(produit.id, reconnu, stock)) return this
        val possibles = monde.stock.lignesPossibles(produit.id, monde.ordonnances).map { it.id }
        val parGroupe = reconnu?.let { monde.ordonnances.parGroupe(it) }.orEmpty().map { it.id }
        val cibles = possibles.filter { it in siennes }.ifEmpty { parGroupe.filter { it in siennes } }
        val affectation = when (cibles.size) {
            0 -> return this
            1 -> if (monde.stock.estEquivalent(produit.id, cibles.single())) Affectation.Memorisee(cibles.single()) else Affectation.Generique(cibles.single())
            else -> Affectation.AChoisir(cibles)
        }
        return copy(affectation = affectation, candidates = (possibles + parGroupe).distinct().takeIf { it.size >= 2 }.orEmpty())
    }

    /** « Pas maintenant » dans le bandeau de l'ordonnance en attente [id] : il disparaît, et les boîtes restent où elles sont. */
    fun pasMaintenant(id: OrdonnanceId): BrouillonEntree {
        check(id in aProposer) { "Cette ordonnance n'est pas proposée" }
        return repondre(id, Reponse.PAS_MAINTENANT)
    }

    private fun repondre(id: OrdonnanceId, reponse: Reponse) =
        copy(propositions = propositions.map { if (it.ordonnance == id) it.copy(reponse = reponse) else it })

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
        val ajoute = when {
            possibles.size == 1 -> ajouter(produit, Affectation.Memorisee(possibles.single().id), code)
            possibles.size > 1 -> ajouter(produit, Affectation.AChoisir(possibles.map { it.id }), code)
            parGroupe.size == 1 -> ajouter(produit, Affectation.Generique(parGroupe.single().id), code)
            parGroupe.size > 1 -> ajouter(produit, Affectation.AChoisir(parGroupe.map { it.id }), code)
            else -> {
                val probable = ordonnances.prescriptionsARattacher(produit, base).any { it.probable }
                ajouter(produit, Affectation.Aucune(prescriptionProbable = probable), code, aCompleter)
            }
        }
        val nouvelles = ordonnances.enAttentePour(produit.id, reconnu, stock).map { it.id }.filter { id -> ajoute.propositions.none { it.ordonnance == id } }
        return LectureBoite.Ajoutee(ajoute.copy(propositions = ajoute.propositions + nouvelles.map(::Proposition)), produit)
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

/**
 * Les ordonnances en attente qu'une boîte de ce [produit] concerne : une de leurs lignes non retirées a déjà une équivalence
 * avec lui, reprend (à renouveler) une ligne qui en a une, ou est rattachée à son groupe générique ou à l'une de ses spécialités substituables.
 */
internal fun Ordonnances.enAttentePour(produit: ProduitId, reconnu: ProduitReconnu?, stock: Stock): List<Ordonnance> = liste.filter { o ->
    o.statut == StatutOrdonnance.EN_ATTENTE && o.lignes.any { l ->
        !l.estRetiree && (
            stock.estEquivalent(produit, l.id) ||
                // une ponctuelle ne reprend rien au démarrage
                (o.nature is Nature.ARenouveler && l.reprend != null && stock.estEquivalent(produit, l.reprend)) ||
                reconnu?.reconnait(l) == true
            )
    }
}

/** La même affectation, sur la [ligne] qui reprend la sienne. */
private fun Affectation.vers(ligne: LigneId): Affectation = when (this) {
    is Affectation.Memorisee -> Affectation.Memorisee(ligne)
    is Affectation.Generique -> Affectation.Generique(ligne)
    is Affectation.Manuelle -> copy(ligne = ligne)
    is Affectation.Aucune, is Affectation.AChoisir -> this
}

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
