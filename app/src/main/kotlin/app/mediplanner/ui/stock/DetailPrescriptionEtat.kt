package app.mediplanner.ui.stock

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Mouvement
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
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
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * Le détail d'une prescription, tout sur un écran, déjà mis en mots : en tête son [stock] en unités de la prescription, sa
 * [couverture] et ses [mentions] ; puis, sous [sectionBoites], ses boîtes non vides rangées par produit ([aucuneBoite] quand il
 * n'y en a pas) ; puis
 * ses derniers [mouvements] ([journalVide] quand il n'y en a pas), et [lienJournal], le lien qui déplie ou replie la suite.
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
)

/** Le titre de la zone des boîtes, et leur nombre à côté, pour qu'on sache que les cartes blanches sont des boîtes. */
data class SectionBoites(val titre: String, val nombre: String)

/** Les boîtes d'un même produit, sous son vrai nom. */
data class GroupeProduit(val nom: String, val boites: List<CarteBoite>)

/**
 * La carte d'une boîte : son [statut] (fermée, entamée), sa [quantite] restante sur initiale en unités du produit, et le
 * [detail] (date d'entrée, péremption quand elle est connue).
 */
data class CarteBoite(val id: BoiteId, val statut: String, val quantite: String, val detail: String)

/** Les mouvements d'un même jour, le plus récent d'abord. */
data class JourMouvements(val jour: String, val mouvements: List<LigneJournal>)

/** Une rangée du journal : son [type], le produit, et la [variation] en unités de la boîte. */
data class LigneJournal(val type: String, val texte: String, val variation: String)

/** Les derniers mouvements montrés avant « Tout le journal ». */
private const val DERNIERS_MOUVEMENTS = 4

/**
 * Le détail de la prescription [ligne] [aujourdhui], avec son [journal] dans l'ordre où il a été écrit. [journalDeplie] :
 * tous les mouvements, sinon les 4 derniers. Null quand la prescription n'est plus dans le traitement.
 */
fun detailPrescription(
    ligne: LigneId,
    ordonnances: Ordonnances,
    stock: Stock,
    journal: List<Mouvement>,
    aujourdhui: LocalDate,
    seuil: SeuilCouverture,
    journalDeplie: Boolean,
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
        GroupeProduit(stock.nomProduit(cip13), bs.map { carteBoite(it, uniteProduit(stock, it.cip13, l)) })
    }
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
    )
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
        },
        texte = produit,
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

