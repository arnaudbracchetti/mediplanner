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
 * Une boîte physique d'un [produit], affectée à une seule [ligne] d'ordonnance (ADR 0017).
 * Unités en unités de produit (ADR 0009). [serie], [lot] et [peremption] viennent du Data Matrix quand il les donne.
 * [videePar] : jetée, rapportée en pharmacie ou sortie du suivi, quand c'est ce qui l'a vidée : elle n'est plus là, une
 * prise annulée ne la remet pas en stock ([Stock.rendre]), et le rescan le dit (« rapportée en pharmacie le … ») ; null sinon.
 */
data class Boite(
    val id: BoiteId,
    val produit: ProduitId,
    val ligne: LigneId,
    val unitesInitiales: Quantite,
    val unitesRestantes: Quantite,
    val statut: StatutBoite,
    val entreeLe: LocalDate,
    val videeLe: LocalDate? = null,
    val serie: String? = null,
    val lot: String? = null,
    val peremption: LocalDate? = null,
    val videePar: RaisonAjustement? = null,
)

/**
 * Types de mouvement. Une réaffectation fait passer une boîte d'une ligne à une autre sans changer ses unités ; à l'écran,
 * elle s'appelle « rattachement ». Une ouverture fait passer une boîte fermée en entamée, sans changer ses unités ; une prise
 * décompte une dose, une prise annulée la rend. Le remplissage viendra avec les contenants.
 */
enum class TypeMouvement { ENTREE_DE_BOITE, AJUSTEMENT, REAFFECTATION, OUVERTURE, PRISE, PRISE_ANNULEE }

/**
 * Raisons d'un ajustement. Rapportée en pharmacie et sortie du suivi mettent la boîte à 0 et sont réservées aux boîtes hors
 * traitement ([horsTraitementSeulement]), par [Stock.sortirHorsTraitement] ; les autres s'offrent sous « Ajuster ».
 */
enum class RaisonAjustement(val saisie: SaisieAjustement, val horsTraitementSeulement: Boolean = false) {
    INVENTAIRE(SaisieAjustement.COMPTE_REEL),
    PERTE(SaisieAjustement.EN_MOINS),
    CASSE(SaisieAjustement.EN_MOINS),
    JETE(SaisieAjustement.AUCUNE),
    AUTRE(SaisieAjustement.COMPTE_REEL),
    RAPPORTEE(SaisieAjustement.AUCUNE, horsTraitementSeulement = true),
    SORTIE_DU_SUIVI(SaisieAjustement.AUCUNE, horsTraitementSeulement = true),
}

/** Ce qu'une raison demande : le compte réel (seul à pouvoir faire monter une boîte), la quantité en moins, ou rien (toute la boîte). */
enum class SaisieAjustement { COMPTE_REEL, EN_MOINS, AUCUNE }

/**
 * Une variation de stock d'une [boite], en unités de produit, pour la [ligne] à laquelle elle est affectée (ADR 0001).
 * Un ajustement porte sa [raison], et une [note] facultative. Une réaffectation part de [ligne] et arrive sur [vers],
 * avec une variation nulle. Une prise, l'ouverture d'office qu'elle a causée et une prise annulée portent la [prise] notée.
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
    val prise: PriseId? = null,
)

/**
 * Une [dose] en unités de ligne, en unités du produit de ce [ratio], pour l'afficher. Un ratio arrondi au millième (ADR 0009)
 * donnerait « 3,003 » ou « 1,499 » : quand cet arrondi suffit à l'expliquer, c'est le quart le plus proche qui est dit.
 */
fun doseEnUnitesDeProduit(dose: Quantite, ratio: Quantite): Quantite {
    val brute = dose.divisePar(ratio)
    val quart = Quantite.milliemes((brute.milliemes + 125) / 250 * 250)
    // dose ÷ quart tombe à moins d'un millième du ratio
    val ecart = kotlin.math.abs(dose.milliemes * 1000 - quart.milliemes * ratio.milliemes)
    return if (ecart < quart.milliemes) quart else brute
}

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

    fun produit(id: ProduitId): Produit? = produits.firstOrNull { it.id == id }

    /** Le produit qui porte ce CIP13 : copié de la base au scan, ou complété par le patient quand la base ne le connaissait pas. */
    fun produitDuCip13(cip13: String): Produit? = produits.firstOrNull { it.cip13 == cip13 }

    /** Une équivalence est déjà mémorisée entre ce [produit] et cette [ligne]. */
    fun estEquivalent(produit: ProduitId, ligne: LigneId?): Boolean = equivalences.any { it.produit == produit && it.ligne == ligne }

    /**
     * Comment ce [produit] tiendrait à la [ligne] choisie à la main : une équivalence déjà mémorisée la garde ; une ligne que le
     * groupe générique reconnaît est un générique de ratio 1, sans question ; sinon le ratio est demandé, prérempli par
     * [ratioPrerempli].
     */
    fun affectationPour(produit: Produit, ligne: LigneOrdonnance, base: BaseMedicaments): Affectation = when {
        estEquivalent(produit.id, ligne.id) -> Affectation.Memorisee(ligne.id)
        produit.cip13?.let { base.reconnaitre(it) }?.reconnait(ligne) == true -> Affectation.Generique(ligne.id)
        else -> Affectation.Manuelle(ligne.id, ratioPrerempli(produit.nom, ligne.libelle))
    }

    /** Les lignes du traitement (non retirées, d'ordonnances actives) qui ont une équivalence avec ce produit. */
    fun lignesPossibles(produit: ProduitId, ordonnances: Ordonnances): List<LigneOrdonnance> {
        val equivalentes = equivalences.filter { it.produit == produit }.map { it.ligne }.toSet()
        return ordonnances.traitement.filter { it.id in equivalentes }
    }

    /**
     * Les boîtes hors traitement : non vides, sur une ligne qui ne fait plus partie du traitement (ordonnance archivée ou ligne
     * retirée). Ce n'est pas un statut, c'est calculé ; elles ne comptent dans le stock d'aucune ligne du traitement.
     */
    fun horsTraitement(ordonnances: Ordonnances): List<Boite> {
        val traitement = ordonnances.traitement.map { it.id }.toSet()
        return boites.filter { it.statut != StatutBoite.VIDE && it.ligne !in traitement }
    }

    /** Les boîtes non vides affectées à la [ligne] : celles qui comptent dans son stock. */
    fun boitesEnStock(ligne: LigneId): List<Boite> = boites.filter { it.ligne == ligne && it.statut != StatutBoite.VIDE }

    /**
     * `stock_ligne` (§8.2) : la somme des unités restantes des boîtes non vides affectées à la [ligne], fois le ratio de
     * l'équivalence de leur produit, en unités de ligne. Les contenants, qui n'existent pas encore, comptent pour 0.
     */
    fun stockLigne(ligne: LigneId): Quantite = boitesEnStock(ligne)
        .fold(Quantite.ZERO) { somme, b -> somme + b.unitesRestantes.fois(ratio(b.produit, ligne)) }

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
    fun ratio(produit: ProduitId, ligne: LigneId): Quantite =
        equivalences.firstOrNull { it.produit == produit && it.ligne == ligne }?.ratio ?: Quantite.unites(1)

    /**
     * « Enregistrer » est permis : inventaire et autre prennent un compte réel entre 0 et les unités initiales, non nul pour une
     * boîte vide ; perte et casse, une quantité en moins positive ; perte, casse et jeté, une boîte qui n'est pas vide.
     * Une boîte vide ne revient pas en stock sur une ligne qui n'a plus d'équivalence avec son produit (« Ce n'est pas ce
     * médicament ») : elle serait comptée sans conversion possible. Rapportée et sortie du suivi ne passent que par
     * [sortirHorsTraitement].
     */
    fun peutAjuster(boite: BoiteId, raison: RaisonAjustement, quantite: Quantite?): Boolean {
        if (raison.horsTraitementSeulement) return false
        val b = boites.firstOrNull { it.id == boite } ?: return false
        val vide = b.statut == StatutBoite.VIDE
        return when (raison.saisie) {
            SaisieAjustement.COMPTE_REEL ->
                quantite != null && quantite >= Quantite.ZERO && quantite <= b.unitesInitiales &&
                    !(vide && (quantite.estZero || !estEquivalent(b.produit, b.ligne)))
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
        return ajustement(boite, raison, quantite, note, maintenant, identifiants).annulable(this)
    }

    /**
     * « Rapportées en pharmacie » ou « Garder hors suivi » sur les [boites] cochées, toutes hors traitement : chacune passe à 0,
     * donc en vide, par un ajustement de cette [raison] daté de [maintenant]. Le tout s'annule d'un geste.
     */
    fun sortirHorsTraitement(
        boites: List<BoiteId>,
        raison: RaisonAjustement,
        ordonnances: Ordonnances,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatStock {
        check(raison.horsTraitementSeulement) { "Seules « rapportée » et « sortie du suivi » sortent une boîte hors traitement" }
        check(boites.isNotEmpty()) { "Aucune boîte cochée" }
        val horsTraitement = horsTraitement(ordonnances).map { it.id }.toSet()
        check(boites.all { it in horsTraitement }) { "Une boîte n'est plus hors traitement" }
        var stock = this
        val effets = mutableListOf<Effet>()
        boites.distinct().forEach { b ->
            val r = stock.ajustement(b, raison, null, null, maintenant, identifiants)
            stock = r.stock
            effets += r.effets
        }
        return ResultatStock(stock, effets).annulable(this)
    }

    private fun ajustement(
        boite: BoiteId,
        raison: RaisonAjustement,
        quantite: Quantite?,
        note: String?,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatStock {
        val avant = boites.single { it.id == boite }
        val restantes = when (raison.saisie) {
            SaisieAjustement.COMPTE_REEL -> checkNotNull(quantite)
            // le stock ne devient jamais négatif : ce qui manque n'est pas enregistré
            SaisieAjustement.EN_MOINS -> maxOf(Quantite.ZERO, avant.unitesRestantes - checkNotNull(quantite))
            SaisieAjustement.AUCUNE -> Quantite.ZERO
        }
        val apres = when {
            restantes.estZero -> avant.copy(unitesRestantes = restantes, statut = StatutBoite.VIDE, videeLe = maintenant.date, videePar = raison.takeIf { it.saisie == SaisieAjustement.AUCUNE })
            avant.statut == StatutBoite.VIDE || restantes < avant.unitesRestantes ->
                avant.copy(unitesRestantes = restantes, statut = StatutBoite.ENTAMEE, videeLe = null, videePar = null)
            else -> avant.copy(unitesRestantes = restantes)
        }
        val mouvement = Mouvement(identifiants.mouvement(), boite, avant.ligne, maintenant, TypeMouvement.AJUSTEMENT, restantes - avant.unitesRestantes, raison, note)
        return ResultatStock(
            remplacer(apres),
            listOf(Effet.BoiteModifiee(apres), Effet.MouvementAjoute(mouvement)),
        )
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
        effets += annulation.equivalencesCreees.map { Effet.EquivalenceSupprimee(it.produit, it.ligne) }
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
        val equivalence = if (estEquivalent(avant.produit, vers)) null else {
            val ratio = checkNotNull(affectation.ratioACreer) { "Il faut un ratio pour cette prescription" }
            check(ratio > Quantite.ZERO) { "Ratio nul" }
            Equivalence(avant.produit, vers, ratio)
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
    fun modifierRatio(produit: ProduitId, ligne: LigneId, ratio: Quantite): ResultatStock {
        check(ratio > Quantite.ZERO) { "Ratio nul" }
        check(estEquivalent(produit, ligne)) { "Équivalence inconnue" }
        val modifiee = Equivalence(produit, ligne, ratio)
        return ResultatStock(
            copy(equivalences = equivalences.map { if (it.produit == produit && it.ligne == ligne) modifiee else it }),
            listOf(Effet.EquivalenceModifiee(modifiee)),
        ).annulable(this)
    }

    /** Les boîtes non vides de ce produit sur la [ligne] : elles doivent changer de prescription ou sortir du stock avant [supprimerEquivalence]. */
    fun boitesARegler(produit: ProduitId, ligne: LigneId): List<Boite> = boitesEnStock(ligne).filter { it.produit == produit }

    /** Les unités restantes de ce produit déjà affectées à la [ligne], en unités de produit : pour choisir à l'entrée en connaissance de cause. */
    fun unitesDuProduit(produit: ProduitId, ligne: LigneId): Quantite =
        boitesARegler(produit, ligne).fold(Quantite.ZERO) { somme, b -> somme + b.unitesRestantes }

    /**
     * « Ce n'est pas ce médicament » : l'équivalence entre ce produit et la [ligne] disparaît. Refusé tant qu'il reste des
     * [boitesARegler] : une boîte non vide n'est jamais sur une ligne sans équivalence avec son produit. Les boîtes vides et le
     * journal gardent leur ancienne affectation.
     */
    fun supprimerEquivalence(produit: ProduitId, ligne: LigneId): ResultatStock {
        check(estEquivalent(produit, ligne)) { "Équivalence inconnue" }
        check(boitesARegler(produit, ligne).isEmpty()) { "Il reste des boîtes de ce produit sur cette prescription" }
        return ResultatStock(
            copy(equivalences = equivalences.filterNot { it.produit == produit && it.ligne == ligne }),
            listOf(Effet.EquivalenceSupprimee(produit, ligne)),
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
        val produit = b.produit
        val ligne = b.ligne
        check(b.statut != StatutBoite.VIDE) { "Cette boîte n'est pas à régler" }
        val reglee = when (reglement) {
            is ReglementBoite.ChangerDePrescription -> reaffecter(boite, reglement.affectation, ordonnances, maintenant, identifiants)
            ReglementBoite.SortirDuStock -> ajuster(boite, RaisonAjustement.AUTRE, Quantite.ZERO, NOTE_PAS_CE_MEDICAMENT, maintenant, identifiants)
        }
        if (reglee.stock.boitesARegler(produit, ligne).isNotEmpty()) return reglee
        val suppression = reglee.stock.supprimerEquivalence(produit, ligne)
        return ResultatStock(suppression.stock, reglee.effets + suppression.effets).annulable(this)
    }

    /**
     * Une prise : la [dose], en unités de ligne, se décompte en unités de produit (dose ÷ ratio) dans les boîtes de la [ligne],
     * dans l'ordre de [boiteSource]. Une boîte fermée s'ouvre d'office, avec un mouvement « ouverture » ; une boîte qui ne
     * suffit pas passe en vide et le reste se prend dans la suivante, avec un mouvement « prise » par boîte touchée.
     * Sans boîte en stock, ou quand toutes se vident, le reste n'est pas décompté : le stock ne devient jamais négatif et
     * rien ne le note. Les mouvements portent la [prise] qui les a causés.
     */
    fun prendre(ligne: LigneId, dose: Quantite, maintenant: LocalDateTime, identifiants: Identifiants, prise: PriseId? = null): ResultatStock {
        var stock = this
        val effets = mutableListOf<Effet>()
        var resteEnUnitesDeLigne = dose
        while (resteEnUnitesDeLigne > Quantite.ZERO) {
            val avant = stock.boiteSource(ligne) ?: break
            val ratio = ratio(avant.produit, ligne)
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
                Effet.MouvementAjoute(Mouvement(identifiants.mouvement(), avant.id, ligne, maintenant, type, variation, prise = prise))
            effets += Effet.BoiteModifiee(apres)
            if (avant.statut == StatutBoite.FERMEE) effets += mouvement(TypeMouvement.OUVERTURE, Quantite.ZERO)
            effets += mouvement(TypeMouvement.PRISE, restantes - avant.unitesRestantes)
            stock = stock.remplacer(apres)
        }
        return ResultatStock(stock, effets)
    }

    /**
     * Rend les unités de la [prise] aux boîtes d'où elles venaient, d'après ses [mouvements] dans l'ordre du journal : pour
     * chaque boîte, ce que la prise lui a pris depuis la dernière fois qu'on le lui a rendu. Une boîte vide redevient
     * entamée. Une boîte ne dépasse jamais ses unités initiales : le surplus est perdu, sans message. Une boîte
     * jetée, rapportée en pharmacie ou sortie du suivi ne revient pas en stock ; une boîte vide dont le produit n'a plus
     * d'équivalence avec sa ligne non plus, elle y serait comptée sans conversion possible.
     * Un mouvement « prise annulée » par boîte, même nul : il marque ce qui a été rendu.
     */
    fun rendre(prise: PriseId, mouvements: List<Mouvement>, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        var stock = this
        val effets = mutableListOf<Effet>()
        mouvements.filter { it.prise == prise }.groupBy { it.boite }.forEach { (id, journal) ->
            val pris = journal.takeLastWhile { it.type != TypeMouvement.PRISE_ANNULEE }.filter { it.type == TypeMouvement.PRISE }
            if (pris.isEmpty()) return@forEach
            val avant = stock.boites.single { it.id == id }
            val partie = avant.statut == StatutBoite.VIDE && (avant.videePar != null || !estEquivalent(avant.produit, avant.ligne))
            val restantes = if (partie) {
                avant.unitesRestantes
            } else {
                minOf(avant.unitesInitiales, pris.fold(avant.unitesRestantes) { somme, m -> somme - m.variation })
            }
            if (restantes != avant.unitesRestantes) {
                val apres = avant.copy(unitesRestantes = restantes, statut = StatutBoite.ENTAMEE, videeLe = null)
                stock = stock.remplacer(apres)
                effets += Effet.BoiteModifiee(apres)
            }
            effets += Effet.MouvementAjoute(
                Mouvement(identifiants.mouvement(), id, avant.ligne, maintenant, TypeMouvement.PRISE_ANNULEE, restantes - avant.unitesRestantes, prise = prise),
            )
        }
        return ResultatStock(stock, effets)
    }

    /** Ce qu'un ratio arrondi au millième peut fausser sur ce [besoin] : un millième du besoin, plus l'arrondi de la division. */
    private fun imprecision(besoin: Quantite) = Quantite.milliemes(besoin.milliemes / 1000 + 1)

    /** La boîte où se fait la prise (§8.5) : l'entamée qui contient le moins d'unités ; sinon la fermée entrée en premier. */
    fun boiteSource(ligne: LigneId): Boite? {
        val enStock = boitesEnStock(ligne)
        return enStock.filter { it.statut == StatutBoite.ENTAMEE }.minByOrNull { it.unitesRestantes }
            ?: enStock.filter { it.statut == StatutBoite.FERMEE }.minByOrNull { it.entreeLe }
    }

    /**
     * La première boîte que la [prise] notée a décomptée pour la [ligne], d'après ses [mouvements] dans l'ordre du journal ;
     * null si elle n'a rien décompté, ou si tout a été rendu depuis ([rendre]).
     */
    fun boiteDecomptee(prise: PriseId, ligne: LigneId, mouvements: List<Mouvement>): Boite? = mouvements
        .filter { it.prise == prise }
        .takeLastWhile { it.type != TypeMouvement.PRISE_ANNULEE }
        .firstOrNull { it.type == TypeMouvement.PRISE && it.ligne == ligne }
        ?.let { m -> boites.firstOrNull { it.id == m.boite } }

    /** La même équivalence, quel que soit son ratio : même produit, même ligne. */
    private fun Equivalence.meme(autre: Equivalence) = produit == autre.produit && ligne == autre.ligne

    private fun remplacer(boite: Boite) = copy(boites = boites.map { if (it.id == boite.id) boite else it })

    /**
     * « Entrer en stock » avec les ordonnances que l'entrée a commencées ([BrouillonEntree.commencer]) : le geste du [monde]
     * qui les démarre, puis ce que deviennent les boîtes des prescriptions qui quittent le traitement ([devenir], répondu dans la
     * feuille s'il le fallait, voir [apresGeste]), puis les boîtes entrées, comme ci-dessous. Tous les effets, ordonnances
     * comprises, s'écrivent dans une seule transaction.
     */
    fun entrer(brouillon: BrouillonEntree, monde: MondeEntree, devenir: DevenirBoites, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        val apres = apresGeste(monde.geste, devenir, maintenant, identifiants)
        val entree = apres.stock.entrer(brouillon, monde.ordonnances, maintenant, identifiants)
        return ResultatStock(entree.stock, monde.geste.effets + apres.effets + entree.effets)
    }

    /**
     * « Entrer en stock » à la fin du récapitulatif : [Rangee.nombre] boîtes fermées par rangée, avec ses unités par boîte,
     * entrées [maintenant], et un mouvement « entrée de boîte » par boîte. La boîte d'une rangée entamée entre entamée, avec
     * ses unités restantes, que son mouvement ajoute au stock. Une rangée proposée par le groupe ou rattachée à la
     * main mémorise d'abord son produit, s'il est nouveau, et son équivalence (PRO-5) ; un produit inconnu de la base ou hors base
     * est créé avec le nom et les unités par boîte saisis (PRO-3). Une rangée remise fait revenir sa
     * boîte vide, entamée avec ses unités restantes, par un ajustement « inventaire ». Rien n'entre avant cet appel.
     */
    fun entrer(brouillon: BrouillonEntree, ordonnances: Ordonnances, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        check(brouillon.peutValider) { "Récapitulatif d'entrée incomplet" }
        val traitement = ordonnances.traitement.map { it.id }.toSet()
        check(brouillon.rangees.all { r ->
            val ligne = r.ligne
            ligne in traitement && (r.affectation !is Affectation.Memorisee || estEquivalent(r.produit.id, ligne))
        }) { "Une rangée n'est plus sur une ligne possible" }
        // un produit que la base ne décrit pas (inconnu, ou hors base) est créé avec les unités par boîte confirmées
        val nouveauxProduits = brouillon.rangees.filter { produit(it.produit.id) == null }.distinctBy { it.produit.id }.map { r ->
            if (r.aCompleter || r.produit.cip13 == null) r.produit.copy(unitesParBoite = r.unitesParBoite) else r.produit
        }
        val nouvellesEquivalences = brouillon.rangees
            .mapNotNull { r -> r.affectation.ratioACreer?.let { Equivalence(r.produit.id, checkNotNull(r.ligne), it) } }
            .filter { !estEquivalent(it.produit, it.ligne) }
            .distinctBy { it.produit to it.ligne }
        val effets = mutableListOf<Effet>()
        effets += nouveauxProduits.map { Effet.ProduitCree(it) }
        effets += nouvellesEquivalences.map { Effet.EquivalenceCreee(it) }
        // une boîte remise revient elle-même, par un inventaire, avec ses unités restantes : jamais une seconde boîte de même série
        val remises = brouillon.rangees.filter { it.remise != null }.map { r ->
            val avant = boites.single { it.id == r.remise }
            check(avant.statut == StatutBoite.VIDE && avant.ligne == r.ligne) { "Cette boîte ne se remet plus en stock" }
            val restantes = Quantite.unites(checkNotNull(r.unitesRestantes))
            val apres = avant.copy(unitesRestantes = restantes, statut = StatutBoite.ENTAMEE, videeLe = null, videePar = null)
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
                    identifiants.boite(), r.produit.id, ligne, unites, restantes, statut, maintenant.date,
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
