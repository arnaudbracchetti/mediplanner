package app.mediplanner.ui.stock

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Effet
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Mouvement
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.ResultatStock
import app.mediplanner.core.SaisieAjustement
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.Stock
import app.mediplanner.core.TypeMouvement
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.situations
import app.mediplanner.core.uniteDepuisForme
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.jours
import app.mediplanner.ui.ordonnances.posologieTexte
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.seuilTexte
import app.mediplanner.ui.uniteAuPluriel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * Le détail d'une prescription, tout sur un écran, déjà mis en mots : en tête son [stock] en unités de la prescription, sa
 * [couverture] et ses [mentions] ; puis, sous [sectionBoites], ses boîtes non vides rangées par produit ([aucuneBoite] quand il
 * n'y en a pas) ; puis
 * ses derniers [mouvements] ([journalVide] quand il n'y en a pas), et [lienJournal], le lien qui déplie ou replie la suite ;
 * enfin [vides], ses boîtes vides repliées, null quand il n'y en a pas.
 */
data class DetailPrescriptionEtat(
    val ligne: LigneId,
    val titre: String,
    val sousTitre: String,
    val stock: String,
    val couverture: String,
    val mentions: List<MentionStock>,
    val sectionBoites: SectionBoites,
    val produits: List<GroupeProduit>,
    val aucuneBoite: String?,
    val mouvements: List<JourMouvements>,
    val journalVide: String?,
    val lienJournal: String?,
    val vides: BoitesVides? = null,
)

/** « Boîtes vides (N) », replié tant que [boites] est vide. */
data class BoitesVides(val titre: String, val nombre: String, val boites: List<LigneBoiteVide>)

/** Une boîte vide : son produit, quand elle s'est vidée, le geste [action] et, ouvert, le panneau de [remise] en stock. */
data class LigneBoiteVide(val id: BoiteId, val nom: String, val detail: String, val action: String, val remise: PanneauAjustement? = null)

/** Le titre de la zone des boîtes, et leur nombre à côté, pour qu'on sache que les cartes blanches sont des boîtes. */
data class SectionBoites(val titre: String, val nombre: String)

/** Les boîtes d'un même produit, sous son vrai nom. */
data class GroupeProduit(val nom: String, val boites: List<CarteBoite>)

/**
 * La carte d'une boîte : son [statut] (fermée, entamée), sa [quantite] restante sur initiale en unités du produit, et le
 * [detail] (date d'entrée, péremption quand elle est connue). [ajustement] : le panneau « Ajuster » déplié dans la carte.
 */
data class CarteBoite(val id: BoiteId, val statut: String, val quantite: String, val detail: String, val ajustement: PanneauAjustement? = null)

/**
 * « Ajuster » ouvert sur la [boite], tel que tapé : la [raison] choisie, la [quantite] et la [note] (pour « autre »).
 * [remise] : « Remettre en stock » d'une boîte vide, un inventaire sans choix de raison.
 */
data class AjustementOuvert(
    val boite: BoiteId,
    val raison: RaisonAjustement? = null,
    val quantite: String = "",
    val note: String = "",
    val remise: Boolean = false,
) {
    /** La raison touchée : inventaire et autre préremplissent le compte réel avec la valeur de l'appli, perte et casse rien. */
    fun avecRaison(r: RaisonAjustement, b: Boite) = copy(
        raison = r,
        quantite = if (r.saisie == SaisieAjustement.COMPTE_REEL) decimal(b.unitesRestantes) else "",
    )

    /** La quantité tapée, null quand elle est vide ou illisible. */
    val quantiteLue: Quantite? get() = ratioLu(ratioTape(quantite))

    /** La note de « autre », null quand elle est vide ou que la raison n'est pas « autre ». */
    val noteLue: String? get() = note.trim().takeIf { it.isNotEmpty() && raison == RaisonAjustement.AUTRE }

    companion object {
        fun remise(boite: BoiteId) = AjustementOuvert(boite, RaisonAjustement.INVENTAIRE, remise = true)
    }
}

/**
 * Le panneau « Ajuster » d'une boîte : les [raisons] d'abord, puis la [question] et la [quantite] en [unite] (inventaire, autre,
 * perte, casse), ou la [phrase] de « jeté » ; la [note] de « autre », null pour les autres raisons ; « Enregistrer » si
 * [peutEnregistrer], et seulement une fois la raison choisie.
 */
data class PanneauAjustement(
    val raisons: List<ChoixRaison>,
    val question: String?,
    val quantite: String,
    val unite: String,
    val phrase: String?,
    val note: String?,
    val peutEnregistrer: Boolean,
    val raisonChoisie: Boolean,
)

data class ChoixRaison(val raison: RaisonAjustement, val libelle: String, val choisie: Boolean)

/** Les mouvements d'un même jour, le plus récent d'abord. */
data class JourMouvements(val jour: String, val mouvements: List<LigneJournal>)

/** Une rangée du journal : son [type], le produit, et la [variation] en unités de la boîte. */
data class LigneJournal(val type: String, val texte: String, val variation: String)

/** Les derniers mouvements montrés avant « Tout le journal ». */
private const val DERNIERS_MOUVEMENTS = 4

/**
 * Le détail de la prescription [ligne] [aujourdhui], avec son [journal] dans l'ordre où il a été écrit. [journalDeplie] :
 * tous les mouvements, sinon les 4 derniers. [ajustement] : « Ajuster » ouvert sur une boîte ; [videsDepliees] : les boîtes
 * vides montrées. Null quand la prescription n'est plus dans le traitement.
 */
fun detailPrescription(
    ligne: LigneId,
    ordonnances: Ordonnances,
    stock: Stock,
    journal: List<Mouvement>,
    aujourdhui: LocalDate,
    seuil: SeuilCouverture,
    journalDeplie: Boolean,
    ajustement: AjustementOuvert? = null,
    videsDepliees: Boolean = false,
): DetailPrescriptionEtat? {
    val s = stock.situations(ordonnances, aujourdhui, seuil).firstOrNull { it.ligne.id == ligne } ?: return null
    val l = s.ligne
    val couverture = when {
        s.couverture == null -> listOfNotNull("si besoin", l.seuilMinimum?.let { "seuil " + seuilTexte(it, l.unite) }).joinToString(" · ")
        s.sansBoite -> MentionStock.AUCUNE_BOITE.libelle
        else -> jours(s.couverture!!) + " de traitement"
    }
    val boites = stock.boitesEnStock(ligne).sortedBy { it.entreeLe }
    val produits = boites.groupBy { it.cip13 }.map { (cip13, bs) ->
        GroupeProduit(stock.nomProduit(cip13), bs.map { b ->
            val unite = uniteProduit(stock, b.cip13, l)
            carteBoite(b, unite).copy(ajustement = ajustement?.takeIf { it.boite == b.id && !it.remise }?.let { panneau(it, b, unite, stock) })
        })
    }
    val vides = stock.boites.filter { it.ligne == ligne && it.statut == StatutBoite.VIDE }.sortedByDescending { it.videeLe ?: it.entreeLe }
    val recents = journal.asReversed().filter { it.ligne == ligne }
    val montres = if (journalDeplie) recents else recents.take(DERNIERS_MOUVEMENTS)
    return DetailPrescriptionEtat(
        ligne = ligne,
        titre = l.libelle,
        sousTitre = "${s.ordonnance.prescripteur} · ${posologieTexte(l)}",
        stock = quantiteUnite(s.stock, l.unite),
        couverture = couverture,
        mentions = mentions(s, ordonnances, aujourdhui),
        sectionBoites = SectionBoites("Boîtes en stock", "${boites.size}"),
        produits = produits,
        aucuneBoite = "Aucune boîte. Scanne une boîte de ce médicament pour l'ajouter.".takeIf { produits.isEmpty() },
        mouvements = montres.groupBy { jour(it.le.date, aujourdhui) }.map { (jour, ms) ->
            JourMouvements(jour, ms.map { ligneJournal(it, stock) })
        },
        journalVide = "Rien encore : aucune boîte n'est entrée pour ce médicament.".takeIf { recents.isEmpty() },
        lienJournal = when {
            recents.size <= DERNIERS_MOUVEMENTS -> null
            journalDeplie -> "Moins"
            else -> "Tout le journal"
        },
        vides = vides.takeIf { it.isNotEmpty() }?.let { vs ->
            BoitesVides("Boîtes vides", "${vs.size}", if (!videsDepliees) emptyList() else vs.map { b ->
                LigneBoiteVide(
                    id = b.id,
                    nom = stock.nomProduit(b.cip13),
                    detail = b.videeLe?.let { "vidée le ${jourCourt(it)}" } ?: "entrée le ${jourCourt(b.entreeLe)}",
                    action = "Remettre en stock",
                    remise = ajustement?.takeIf { it.boite == b.id && it.remise }?.let { panneau(it, b, uniteProduit(stock, b.cip13, l), stock) },
                )
            })
        },
    )
}

private val LIBELLES_RAISON = mapOf(
    RaisonAjustement.INVENTAIRE to "inventaire",
    RaisonAjustement.PERTE to "perte",
    RaisonAjustement.CASSE to "casse",
    RaisonAjustement.JETE to "jeté",
    RaisonAjustement.AUTRE to "autre",
)

private fun panneau(a: AjustementOuvert, b: Boite, unite: UniteLigne, stock: Stock): PanneauAjustement {
    val r = a.raison
    return PanneauAjustement(
        raisons = if (a.remise) emptyList() else LIBELLES_RAISON.map { (raison, libelle) -> ChoixRaison(raison, libelle, raison == r) },
        question = when (r?.saisie) {
            SaisieAjustement.COMPTE_REEL -> "Il en reste"
            SaisieAjustement.EN_MOINS -> "Combien en moins ?"
            SaisieAjustement.AUCUNE, null -> null
        },
        quantite = a.quantite,
        unite = uniteAuPluriel(unite),
        phrase = "Toute la boîte sort du stock (${quantiteUnite(b.unitesRestantes, unite)}).".takeIf { r?.saisie == SaisieAjustement.AUCUNE },
        note = a.note.takeIf { r == RaisonAjustement.AUTRE },
        peutEnregistrer = r != null && stock.peutAjuster(b.id, r, a.quantiteLue),
        raisonChoisie = r != null,
    )
}

/** Le bandeau qui suit un ajustement, avec « Annuler » : « Ramipril Biogaran 5 mg : perte, -2 comprimés ». */
fun bandeauAjustement(resultat: ResultatStock, avant: Stock, ordonnances: Ordonnances): String {
    val mouvement = resultat.effets.filterIsInstance<Effet.MouvementAjoute>().single().mouvement
    if (mouvement.variation.estZero) return "Inventaire noté, rien ne change"
    val boite = avant.boites.single { it.id == mouvement.boite }
    val unite = ordonnances.traitement.firstOrNull { it.id == boite.ligne }?.let { uniteProduit(avant, boite.cip13, it) }
        ?: UniteLigne.COMPRIME
    val hausse = mouvement.variation > Quantite.ZERO
    val ecart = quantiteUnite(if (hausse) mouvement.variation else Quantite.ZERO - mouvement.variation, unite)
    val signe = if (hausse) "+" else "-"
    return "${avant.nomProduit(boite.cip13)} : ${LIBELLES_RAISON.getValue(checkNotNull(mouvement.raison))}, $signe$ecart"
}

/** L'unité d'un produit, lue dans son conditionnement ; à défaut, celle de la prescription. */
internal fun uniteProduit(stock: Stock, cip13: String, ligne: LigneOrdonnance): UniteLigne =
    stock.produit(cip13)?.conditionnement?.let(::uniteDepuisForme) ?: ligne.unite

/** Le vrai nom du produit ; son CIP13 s'il n'est pas mémorisé. */
private fun Stock.nomProduit(cip13: String): String = produit(cip13)?.nom ?: cip13

private fun carteBoite(b: Boite, unite: UniteLigne) = CarteBoite(
    id = b.id,
    statut = if (b.statut == StatutBoite.FERMEE) "fermée" else "entamée",
    quantite = "${b.unitesRestantes.affichage()} / ${quantiteUnite(b.unitesInitiales, unite)}",
    detail = listOfNotNull("entrée le ${jourCourt(b.entreeLe)}", b.peremption?.let { "périme le ${dateAvecAnnee(it)}" }).joinToString(" · "),
)

private fun ligneJournal(m: Mouvement, stock: Stock): LigneJournal {
    val produit = stock.boites.firstOrNull { it.id == m.boite }?.let { stock.nomProduit(it.cip13) }.orEmpty()
    return LigneJournal(
        type = when (m.type) {
            TypeMouvement.ENTREE_DE_BOITE -> "entrée"
            TypeMouvement.AJUSTEMENT -> "ajustement"
        },
        texte = listOfNotNull(produit, m.raison?.let { r -> listOfNotNull(LIBELLES_RAISON.getValue(r), m.note).joinToString(", ") })
            .joinToString(" · "),
        variation = variation(m.variation),
    )
}

/** « +30 », « -1½ ». */
private fun variation(q: Quantite): String = if (q > Quantite.ZERO) "+" + q.affichage() else q.affichage()

/** « Aujourd'hui », « Hier », sinon « Sam. 12 déc. ». */
private fun jour(d: LocalDate, aujourdhui: LocalDate): String = when (d) {
    aujourdhui -> "Aujourd'hui"
    aujourdhui.minus(DatePeriod(days = 1)) -> "Hier"
    else -> dateCourte(d)
}

/** « 2 déc. » : la date courte sans le jour de la semaine. */
private fun jourCourt(d: LocalDate): String = dateCourte(d).substringAfter(' ')

