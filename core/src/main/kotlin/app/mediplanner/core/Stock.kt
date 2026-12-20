package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

@JvmInline
value class BoiteId(val valeur: String)

@JvmInline
value class MouvementId(val valeur: String)

/** Fermée, entamée (ouverte à la main ou au premier décompte), vide (à 0 : elle quitte le stock, reste au journal). */
enum class StatutBoite { FERMEE, ENTAMEE, VIDE }

/**
 * Une boîte physique d'un produit, désigné par son [cip13], affectée à une seule [ligne] d'ordonnance (ADR 0017).
 * Unités en unités de produit (ADR 0009). [serie], [lot] et [peremption] viennent du Data Matrix quand il les donne.
 */
data class Boite(
    val id: BoiteId,
    val cip13: String,
    val ligne: LigneId,
    val unitesInitiales: Quantite,
    val unitesRestantes: Quantite,
    val statut: StatutBoite,
    val entreeLe: LocalDate,
    val videeLe: LocalDate? = null,
    val serie: String? = null,
    val lot: String? = null,
    val peremption: LocalDate? = null,
)

/**
 * Types de mouvement. Une réaffectation fait passer une boîte d'une ligne à une autre sans changer ses unités ; à l'écran,
 * elle s'appelle « rattachement ». Une ouverture fait passer une boîte fermée en entamée, sans changer ses unités ; une prise
 * décompte une dose. Le remplissage viendra avec les contenants.
 */
enum class TypeMouvement { ENTREE_DE_BOITE, AJUSTEMENT, REAFFECTATION, OUVERTURE, PRISE }

/**
 * Raisons d'un ajustement offertes sur une boîte du traitement. Rapportée en pharmacie et sortie du suivi, réservées aux
 * boîtes hors traitement, viendront avec elles.
 */
enum class RaisonAjustement(val saisie: SaisieAjustement) {
    INVENTAIRE(SaisieAjustement.COMPTE_REEL),
    PERTE(SaisieAjustement.EN_MOINS),
    CASSE(SaisieAjustement.EN_MOINS),
    JETE(SaisieAjustement.AUCUNE),
    AUTRE(SaisieAjustement.COMPTE_REEL),
}

/** Ce qu'une raison demande : le compte réel (seul à pouvoir faire monter une boîte), la quantité en moins, ou rien (toute la boîte). */
enum class SaisieAjustement { COMPTE_REEL, EN_MOINS, AUCUNE }

/**
 * Une variation de stock d'une [boite], en unités de produit, pour la [ligne] à laquelle elle est affectée (ADR 0001).
 * Un ajustement porte sa [raison], et une [note] facultative. Une réaffectation part de [ligne] et arrive sur [vers],
 * avec une variation nulle.
 */
data class Mouvement(
    val id: MouvementId,
    val boite: BoiteId,
    val ligne: LigneId,
    val le: LocalDateTime,
    val type: TypeMouvement,
    val variation: Quantite,
    val raison: RaisonAjustement? = null,
    val note: String? = null,
    val vers: LigneId? = null,
)

/** Ce que devient une boîte d'un produit qui n'est « pas ce médicament » pour sa ligne. */
sealed interface ReglementBoite {
    /** Elle passe sur la ligne de l'[affectation], comme par « Pour quelle prescription est cette boîte ? ». */
    data class ChangerDePrescription(val affectation: Affectation) : ReglementBoite

    /** Elle sort entière par un ajustement « autre ». */
    data object SortirDuStock : ReglementBoite
}

/** La note de l'ajustement « autre » qui sort une boîte d'un produit qui n'est « pas ce médicament ». */
const val NOTE_PAS_CE_MEDICAMENT = "pas ce médicament"

/** Nouvel état du stock et effets à exécuter ; après un geste du détail, son [annulation], pour le bandeau « Annuler ». */
data class ResultatStock(val stock: Stock, val effets: List<Effet>, val annulation: Annulation? = null)

/**
 * De quoi défaire un geste : les [mouvements] qu'il a ajoutés, à effacer ; les [boites] qu'il a changées, telles qu'elles
 * étaient ; les équivalences qu'il a supprimées ou dont il a changé le ratio, telles qu'elles étaient ([equivalencesAvant]) ;
 * celles qu'il a créées, à supprimer ([equivalencesCreees]).
 */
data class Annulation(
    val mouvements: List<MouvementId>,
    val boites: List<Boite>,
    val equivalencesAvant: List<Equivalence>,
    val equivalencesCreees: List<Equivalence>,
)

/**
 * Le stock de l'utilisateur : produits, équivalences et boîtes, vides comprises. Valeur immuable sur le modèle d'[Ordonnances] :
 * chaque commande rend un [ResultatStock]. Les commandes qui dépendent du traitement reçoivent les [Ordonnances] en paramètre.
 */
data class Stock(val produits: List<Produit>, val equivalences: List<Equivalence>, val boites: List<Boite>) {

    fun produit(cip13: String): Produit? = produits.firstOrNull { it.cip13 == cip13 }

    /** Une équivalence est déjà mémorisée entre ce produit et cette [ligne]. */
    fun estEquivalent(cip13: String, ligne: LigneId?): Boolean = equivalences.any { it.cip13 == cip13 && it.ligne == ligne }

    /**
     * Comment ce [produit] tiendrait à la [ligne] choisie à la main : une équivalence déjà mémorisée la garde ; une ligne que le
     * groupe générique reconnaît est un générique de ratio 1, sans question ; sinon le ratio est demandé, prérempli par
     * [ratioPrerempli].
     */
    fun affectationPour(produit: Produit, ligne: LigneOrdonnance, base: BaseMedicaments): Affectation = when {
        estEquivalent(produit.cip13, ligne.id) -> Affectation.Memorisee(ligne.id)
        base.reconnaitre(produit.cip13)?.reconnait(ligne) == true -> Affectation.Generique(ligne.id)
        else -> Affectation.Manuelle(ligne.id, ratioPrerempli(produit.nom, ligne.libelle))
    }

    /** Les lignes du traitement (non retirées, d'ordonnances actives) qui ont une équivalence avec ce produit. */
    fun lignesPossibles(cip13: String, ordonnances: Ordonnances): List<LigneOrdonnance> {
        val equivalentes = equivalences.filter { it.cip13 == cip13 }.map { it.ligne }.toSet()
        return ordonnances.traitement.filter { it.id in equivalentes }
    }

    /** Les boîtes non vides affectées à la [ligne] : celles qui comptent dans son stock. */
    fun boitesEnStock(ligne: LigneId): List<Boite> = boites.filter { it.ligne == ligne && it.statut != StatutBoite.VIDE }

    /**
     * `stock_ligne` (§8.2) : la somme des unités restantes des boîtes non vides affectées à la [ligne], fois le ratio de
     * l'équivalence de leur produit, en unités de ligne. Les contenants, qui n'existent pas encore, comptent pour 0.
     */
    fun stockLigne(ligne: LigneId): Quantite = boitesEnStock(ligne)
        .fold(Quantite.ZERO) { somme, b -> somme + b.unitesRestantes.fois(ratio(b.cip13, ligne)) }

    /**
     * Couverture (§8.3) : jours entiers de traitement que le stock de la [ligne] permet encore, `stock_ligne / conso_jour`.
     * 0 sans boîte ; null pour une ligne « si besoin », qui n'a pas de consommation journalière.
     */
    fun couverture(ligne: LigneOrdonnance): Int? {
        val semaine = ligne.consoParSemaine
        if (semaine.estZero) return null
        return (stockLigne(ligne.id).milliemes * 7 / semaine.milliemes).toInt()
    }

    /** Une boîte non vide a toujours une équivalence avec sa ligne ; à défaut, ses unités comptent telles quelles. */
    fun ratio(cip13: String, ligne: LigneId): Quantite =
        equivalences.firstOrNull { it.cip13 == cip13 && it.ligne == ligne }?.ratio ?: Quantite.unites(1)

    /**
     * « Enregistrer » est permis : inventaire et autre prennent un compte réel entre 0 et les unités initiales, non nul pour une
     * boîte vide ; perte et casse, une quantité en moins positive ; perte, casse et jeté, une boîte qui n'est pas vide.
     * Une boîte vide ne revient pas en stock sur une ligne qui n'a plus d'équivalence avec son produit (« Ce n'est pas ce
     * médicament ») : elle serait comptée sans conversion possible.
     */
    fun peutAjuster(boite: BoiteId, raison: RaisonAjustement, quantite: Quantite?): Boolean {
        val b = boites.firstOrNull { it.id == boite } ?: return false
        val vide = b.statut == StatutBoite.VIDE
        return when (raison.saisie) {
            SaisieAjustement.COMPTE_REEL ->
                quantite != null && quantite >= Quantite.ZERO && quantite <= b.unitesInitiales &&
                    !(vide && (quantite.estZero || !estEquivalent(b.cip13, b.ligne)))
            SaisieAjustement.EN_MOINS -> !vide && quantite != null && quantite > Quantite.ZERO
            SaisieAjustement.AUCUNE -> !vide
        }
    }

    /**
     * « Enregistrer » sous « Ajuster », sur une boîte (STK-3) : inventaire et autre prennent le compte réel en [quantite],
     * perte et casse la quantité en moins ; jeté sort toute la boîte. Une boîte à 0 passe en vide ;
     * une boîte fermée qui baisse, ou vide qui remonte (« Remettre en stock »), passe en entamée, sans mouvement « ouverture ».
     * L'écart est enregistré dans un mouvement « ajustement » daté de [maintenant].
     */
    fun ajuster(
        boite: BoiteId,
        raison: RaisonAjustement,
        quantite: Quantite?,
        note: String?,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatStock {
        check(peutAjuster(boite, raison, quantite)) { "Ajustement hors bornes" }
        val avant = boites.single { it.id == boite }
        val restantes = when (raison.saisie) {
            SaisieAjustement.COMPTE_REEL -> checkNotNull(quantite)
            // le stock ne devient jamais négatif : ce qui manque n'est pas enregistré
            SaisieAjustement.EN_MOINS -> maxOf(Quantite.ZERO, avant.unitesRestantes - checkNotNull(quantite))
            SaisieAjustement.AUCUNE -> Quantite.ZERO
        }
        val apres = when {
            restantes.estZero -> avant.copy(unitesRestantes = restantes, statut = StatutBoite.VIDE, videeLe = maintenant.date)
            avant.statut == StatutBoite.VIDE || restantes < avant.unitesRestantes ->
                avant.copy(unitesRestantes = restantes, statut = StatutBoite.ENTAMEE, videeLe = null)
            else -> avant.copy(unitesRestantes = restantes)
        }
        val mouvement = Mouvement(identifiants.mouvement(), boite, avant.ligne, maintenant, TypeMouvement.AJUSTEMENT, restantes - avant.unitesRestantes, raison, note)
        return ResultatStock(
            remplacer(apres),
            listOf(Effet.BoiteModifiee(apres), Effet.MouvementAjoute(mouvement)),
        ).annulable(this)
    }

    /**
     * « Annuler » dans le bandeau qui suit un geste : seule exception au journal jamais réécrit (ADR 0001), ses mouvements sont
     * effacés, les équivalences qu'il a créées disparaissent, celles qu'il a supprimées ou changées reviennent telles qu'elles
     * étaient, et ses boîtes reprennent leur ligne, leurs unités et leur statut d'avant, dans la même transaction.
     */
    fun annuler(annulation: Annulation): ResultatStock {
        annulation.boites.forEach { a -> check(boites.any { it.id == a.id }) { "Boîte inconnue : ${a.id.valeur}" } }
        val effets = mutableListOf<Effet>()
        var eqs = equivalences.filterNot { e -> annulation.equivalencesCreees.any { it.meme(e) } }
        effets += annulation.equivalencesCreees.map { Effet.EquivalenceSupprimee(it.cip13, it.ligne) }
        annulation.equivalencesAvant.forEach { avant ->
            if (eqs.any { it.meme(avant) }) {
                eqs = eqs.map { if (it.meme(avant)) avant else it }
                effets += Effet.EquivalenceModifiee(avant)
            } else {
                eqs = eqs + avant
                effets += Effet.EquivalenceCreee(avant)
            }
        }
        effets += annulation.boites.map { Effet.BoiteModifiee(it) }
        effets += annulation.mouvements.map { Effet.MouvementEfface(it) }
        val remises = annulation.boites.associateBy { it.id }
        return ResultatStock(copy(equivalences = eqs, boites = boites.map { remises[it.id] ?: it }), effets)
    }

    /**
     * Ce résultat, avec de quoi revenir au stock [avant] : la différence entre les deux pour les boîtes déjà là et les
     * équivalences, et les mouvements ajoutés.
     */
    private fun ResultatStock.annulable(avant: Stock): ResultatStock {
        val apres = stock
        return copy(
            annulation = Annulation(
                mouvements = effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement.id },
                boites = avant.boites.filter { b -> apres.boites.firstOrNull { it.id == b.id } != b },
                equivalencesAvant = avant.equivalences.filter { it !in apres.equivalences },
                equivalencesCreees = apres.equivalences.filter { e -> avant.equivalences.none { it.meme(e) } },
            ),
        )
    }

    /**
     * « Pour quelle prescription est cette boîte ? » : la [boite] non vide passe sur la ligne de l'[affectation], qui doit être
     * dans le traitement, sans changer ses unités. Une équivalence qui manque est créée avec le ratio de l'affectation
     * (1 pour un générique, celui de la phrase pour un rattachement à la main). Un mouvement « réaffectation » daté de
     * [maintenant] garde la ligne d'origine et la ligne d'arrivée.
     */
    fun reaffecter(
        boite: BoiteId,
        affectation: Affectation,
        ordonnances: Ordonnances,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatStock {
        val avant = boites.single { it.id == boite }
        val vers = checkNotNull(affectation.ligne) { "Aucune prescription choisie" }
        check(avant.statut != StatutBoite.VIDE) { "Une boîte vide ne change pas de prescription" }
        check(vers != avant.ligne) { "La boîte est déjà sur cette prescription" }
        check(ordonnances.traitement.any { it.id == vers }) { "Prescription hors du traitement" }
        val equivalence = if (estEquivalent(avant.cip13, vers)) null else {
            val ratio = checkNotNull(affectation.ratioACreer) { "Il faut un ratio pour cette prescription" }
            check(ratio > Quantite.ZERO) { "Ratio nul" }
            Equivalence(avant.cip13, vers, ratio)
        }
        val apres = avant.copy(ligne = vers)
        val mouvement = Mouvement(identifiants.mouvement(), boite, avant.ligne, maintenant, TypeMouvement.REAFFECTATION, Quantite.ZERO, vers = vers)
        return ResultatStock(
            copy(equivalences = equivalences + listOfNotNull(equivalence), boites = boites.map { if (it.id == boite) apres else it }),
            listOfNotNull(equivalence?.let { Effet.EquivalenceCreee(it) }) + Effet.BoiteModifiee(apres) + Effet.MouvementAjoute(mouvement),
        ).annulable(this)
    }

    /**
     * « Modifier le ratio » d'un produit équivalent à la [ligne] : il vaut pour toutes les boîtes de ce produit sur la ligne,
     * et le stock se recalcule tout de suite, sans mouvement.
     */
    fun modifierRatio(cip13: String, ligne: LigneId, ratio: Quantite): ResultatStock {
        check(ratio > Quantite.ZERO) { "Ratio nul" }
        check(estEquivalent(cip13, ligne)) { "Équivalence inconnue" }
        val modifiee = Equivalence(cip13, ligne, ratio)
        return ResultatStock(
            copy(equivalences = equivalences.map { if (it.cip13 == cip13 && it.ligne == ligne) modifiee else it }),
            listOf(Effet.EquivalenceModifiee(modifiee)),
        ).annulable(this)
    }

    /** Les boîtes non vides de ce produit sur la [ligne] : elles doivent changer de prescription ou sortir du stock avant [supprimerEquivalence]. */
    fun boitesARegler(cip13: String, ligne: LigneId): List<Boite> = boitesEnStock(ligne).filter { it.cip13 == cip13 }

    /** Les unités restantes de ce produit déjà affectées à la [ligne], en unités de produit : pour choisir à l'entrée en connaissance de cause. */
    fun unitesDuProduit(cip13: String, ligne: LigneId): Quantite =
        boitesARegler(cip13, ligne).fold(Quantite.ZERO) { somme, b -> somme + b.unitesRestantes }

    /**
     * « Ce n'est pas ce médicament » : l'équivalence entre ce produit et la [ligne] disparaît. Refusé tant qu'il reste des
     * [boitesARegler] : une boîte non vide n'est jamais sur une ligne sans équivalence avec son produit. Les boîtes vides et le
     * journal gardent leur ancienne affectation.
     */
    fun supprimerEquivalence(cip13: String, ligne: LigneId): ResultatStock {
        check(estEquivalent(cip13, ligne)) { "Équivalence inconnue" }
        check(boitesARegler(cip13, ligne).isEmpty()) { "Il reste des boîtes de ce produit sur cette prescription" }
        return ResultatStock(
            copy(equivalences = equivalences.filterNot { it.cip13 == cip13 && it.ligne == ligne }),
            listOf(Effet.EquivalenceSupprimee(cip13, ligne)),
        ).annulable(this)
    }

    /**
     * « Ce n'est pas ce médicament », boîte par boîte : une boîte non vide change de prescription ou sort du stock, pour
     * l'équivalence entre son produit et sa ligne. Quand c'était la dernière, l'équivalence disparaît dans le même résultat, donc dans la
     * même transaction ; « Annuler » la rétablit alors avec la boîte.
     */
    fun reglerPasCeMedicament(
        boite: BoiteId,
        reglement: ReglementBoite,
        ordonnances: Ordonnances,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatStock {
        val b = boites.single { it.id == boite }
        val cip13 = b.cip13
        val ligne = b.ligne
        check(b.statut != StatutBoite.VIDE) { "Cette boîte n'est pas à régler" }
        val reglee = when (reglement) {
            is ReglementBoite.ChangerDePrescription -> reaffecter(boite, reglement.affectation, ordonnances, maintenant, identifiants)
            ReglementBoite.SortirDuStock -> ajuster(boite, RaisonAjustement.AUTRE, Quantite.ZERO, NOTE_PAS_CE_MEDICAMENT, maintenant, identifiants)
        }
        if (reglee.stock.boitesARegler(cip13, ligne).isNotEmpty()) return reglee
        val suppression = reglee.stock.supprimerEquivalence(cip13, ligne)
        return ResultatStock(suppression.stock, reglee.effets + suppression.effets).annulable(this)
    }

    /**
     * Une prise : la [dose], en unités de ligne, se décompte en unités de produit (dose ÷ ratio) dans les boîtes de la [ligne],
     * dans l'ordre de [boiteSource]. Une boîte fermée s'ouvre d'office, avec un mouvement « ouverture » ; une boîte qui ne
     * suffit pas passe en vide et le reste se prend dans la suivante, avec un mouvement « prise » par boîte touchée.
     */
    fun prendre(ligne: LigneId, dose: Quantite, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        var stock = this
        val effets = mutableListOf<Effet>()
        var resteEnUnitesDeLigne = dose
        while (resteEnUnitesDeLigne > Quantite.ZERO) {
            val avant = stock.boiteSource(ligne) ?: break
            val ratio = ratio(avant.cip13, ligne)
            val besoinEnUnitesDeProduit = resteEnUnitesDeLigne.divisePar(ratio)
            if (besoinEnUnitesDeProduit.estZero) break
            val manque = besoinEnUnitesDeProduit - avant.unitesRestantes
            // un manque dans l'imprécision d'un ratio arrondi au millième (ADR 0009) ne va pas entamer une autre boîte
            resteEnUnitesDeLigne = if (manque > imprecision(besoinEnUnitesDeProduit)) manque.fois(ratio) else Quantite.ZERO
            val restantes = maxOf(Quantite.ZERO, -manque)
            val apres = if (restantes.estZero) {
                avant.copy(unitesRestantes = restantes, statut = StatutBoite.VIDE, videeLe = maintenant.date)
            } else {
                avant.copy(unitesRestantes = restantes, statut = StatutBoite.ENTAMEE)
            }
            fun mouvement(type: TypeMouvement, variation: Quantite) =
                Effet.MouvementAjoute(Mouvement(identifiants.mouvement(), avant.id, ligne, maintenant, type, variation))
            effets += Effet.BoiteModifiee(apres)
            if (avant.statut == StatutBoite.FERMEE) effets += mouvement(TypeMouvement.OUVERTURE, Quantite.ZERO)
            effets += mouvement(TypeMouvement.PRISE, restantes - avant.unitesRestantes)
            stock = stock.remplacer(apres)
        }
        return ResultatStock(stock, effets)
    }

    /** Ce qu'un ratio arrondi au millième peut fausser sur ce [besoin] : un millième du besoin, plus l'arrondi de la division. */
    private fun imprecision(besoin: Quantite) = Quantite.milliemes(besoin.milliemes / 1000 + 1)

    /** La boîte où se fait la prise (§8.5) : l'entamée qui contient le moins d'unités ; sinon la fermée entrée en premier. */
    private fun boiteSource(ligne: LigneId): Boite? {
        val enStock = boitesEnStock(ligne)
        return enStock.filter { it.statut == StatutBoite.ENTAMEE }.minByOrNull { it.unitesRestantes }
            ?: enStock.filter { it.statut == StatutBoite.FERMEE }.minByOrNull { it.entreeLe }
    }

    /** La même équivalence, quel que soit son ratio : même produit, même ligne. */
    private fun Equivalence.meme(autre: Equivalence) = cip13 == autre.cip13 && ligne == autre.ligne

    private fun remplacer(boite: Boite) = copy(boites = boites.map { if (it.id == boite.id) boite else it })

    /**
     * « Entrer en stock » à la fin du récapitulatif : [Rangee.nombre] boîtes fermées par rangée, avec ses unités par boîte,
     * entrées [maintenant], et un mouvement « entrée de boîte » par boîte. La boîte d'une rangée entamée entre entamée, avec
     * ses unités restantes, que son mouvement ajoute au stock. Une rangée proposée par le groupe ou rattachée à la
     * main mémorise d'abord son produit, s'il est nouveau, et son équivalence (PRO-5). Une rangée remise fait revenir sa
     * boîte vide, entamée avec ses unités restantes, par un ajustement « inventaire ». Rien n'entre avant cet appel.
     */
    fun entrer(brouillon: BrouillonEntree, ordonnances: Ordonnances, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        check(brouillon.peutValider) { "Récapitulatif d'entrée incomplet" }
        val traitement = ordonnances.traitement.map { it.id }.toSet()
        check(brouillon.rangees.all { r ->
            val ligne = r.ligne
            ligne in traitement && (r.affectation !is Affectation.Memorisee || estEquivalent(r.produit.cip13, ligne))
        }) { "Une rangée n'est plus sur une ligne possible" }
        val nouveauxProduits = brouillon.rangees.map { it.produit }.filter { p -> produit(p.cip13) == null }.distinctBy { it.cip13 }
        val nouvellesEquivalences = brouillon.rangees
            .mapNotNull { r -> r.affectation.ratioACreer?.let { Equivalence(r.produit.cip13, checkNotNull(r.ligne), it) } }
            .filter { !estEquivalent(it.cip13, it.ligne) }
            .distinctBy { it.cip13 to it.ligne }
        val effets = mutableListOf<Effet>()
        effets += nouveauxProduits.map { Effet.ProduitCree(it) }
        effets += nouvellesEquivalences.map { Effet.EquivalenceCreee(it) }
        // une boîte remise revient elle-même, par un inventaire, avec ses unités restantes : jamais une seconde boîte de même série
        val remises = brouillon.rangees.filter { it.remise != null }.map { r ->
            val avant = boites.single { it.id == r.remise }
            check(avant.statut == StatutBoite.VIDE && avant.ligne == r.ligne) { "Cette boîte ne se remet plus en stock" }
            val restantes = Quantite.unites(checkNotNull(r.unitesRestantes))
            val apres = avant.copy(unitesRestantes = restantes, statut = StatutBoite.ENTAMEE, videeLe = null)
            effets += Effet.BoiteModifiee(apres)
            effets += Effet.MouvementAjoute(
                Mouvement(identifiants.mouvement(), avant.id, avant.ligne, maintenant, TypeMouvement.AJUSTEMENT, restantes - avant.unitesRestantes, RaisonAjustement.INVENTAIRE),
            )
            apres
        }.associateBy { it.id }
        val entrees = brouillon.rangees.filter { it.remise == null }.flatMap { r ->
            val unites = Quantite.unites(checkNotNull(r.unitesParBoite))
            val restantes = if (r.entamee) Quantite.unites(checkNotNull(r.unitesRestantes)) else unites
            val statut = if (r.entamee) StatutBoite.ENTAMEE else StatutBoite.FERMEE
            val ligne = checkNotNull(r.ligne)
            r.codes.map { code ->
                val boite = Boite(
                    identifiants.boite(), r.produit.cip13, ligne, unites, restantes, statut, maintenant.date,
                    serie = code?.serie, lot = code?.lot, peremption = code?.peremption,
                )
                effets += Effet.BoiteEntree(boite)
                effets += Effet.MouvementAjoute(Mouvement(identifiants.mouvement(), boite.id, ligne, maintenant, TypeMouvement.ENTREE_DE_BOITE, restantes))
                boite
            }
        }
        return ResultatStock(
            Stock(produits + nouveauxProduits, equivalences + nouvellesEquivalences, boites.map { remises[it.id] ?: it } + entrees),
            effets,
        )
    }
}
