package app.mediplanner.ui.pharmacie

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.LigneId
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.ui.boites
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.dateNumerique
import app.mediplanner.ui.jourEtMois
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.stock.uniteProduit
import kotlinx.datetime.LocalDate

/**
 * L'écran « À rapporter en pharmacie », déjà mis en mots : les boîtes hors traitement groupées par ordonnance d'origine.
 * [toutCocher] : « Tout cocher », ou « Tout décocher » quand tout l'est ; [peutSortir] : une boîte au moins est cochée, pour
 * « Rapportées en pharmacie » ([rapporter], encre) et « Garder hors suivi » ([garder]). [vide] : quand il n'y a plus rien.
 */
data class ARapporterEtat(
    val titre: String,
    val sousTitre: String,
    val groupes: List<GroupeARapporter>,
    val toutCocher: String,
    val peutSortir: Boolean,
    val vide: String?,
    val rapporter: String = "Rapportées en pharmacie",
    val garder: String = "Garder hors suivi",
)

/** Une ordonnance d'origine : « Dr Martin · ordonnance du 01/10 », sa [mention] (« archivée le 18 déc. », « prescription retirée le … »). */
data class GroupeARapporter(val titre: String, val mention: String, val boites: List<BoiteARapporter>)

/**
 * Une boîte à rapporter : son produit, son [statut] (« fermée », « entamée, il en reste 12 sachets »), sa [peremption] quand
 * elle est connue, la case [cochee], et [remettre] quand une prescription du traitement a une équivalence avec son produit.
 */
data class BoiteARapporter(
    val id: BoiteId,
    val produit: String,
    val statut: String,
    val peremption: String?,
    val cochee: Boolean,
    val remettre: RemiseTraitement?,
)

/** « Aussi prescrite par le Dr Roux : la remettre dans le traitement » : jamais appliqué d'office, la boîte passe sur la [ligne] au toucher. */
data class RemiseTraitement(val ligne: LigneId, val texte: String)

/** Les cases cochées qui désignent encore une boîte hors traitement : une boîte rapportée ou remise ailleurs ne l'est plus. */
fun cocheesValides(ordonnances: Ordonnances, stock: Stock, cochees: Set<BoiteId>): Set<BoiteId> =
    stock.horsTraitement(ordonnances).map { it.id }.filter { it in cochees }.toSet()

/**
 * L'écran « À rapporter en pharmacie » : une rangée par boîte hors traitement, groupée par ordonnance d'origine, dans l'ordre
 * des ordonnances ; dans un groupe, par produit puis par date d'entrée. Rien n'est coché d'office.
 */
fun aRapporter(ordonnances: Ordonnances, stock: Stock, cochees: Set<BoiteId>): ARapporterEtat {
    val boites = stock.horsTraitement(ordonnances)
    val valides = cocheesValides(ordonnances, stock, cochees)
    val groupes = ordonnances.liste.flatMap { o ->
        val lignes = o.lignes.associateBy { it.id }
        boites.filter { it.ligne in lignes }
            .groupBy { mention(o, lignes.getValue(it.ligne).retireeLe) }
            .map { (mention, deLaMention) ->
                GroupeARapporter(
                    "${o.prescripteur} · ordonnance du ${dateNumerique(o.date)}",
                    mention,
                    deLaMention.sortedWith(compareBy({ stock.produit(it.produit)?.nom.orEmpty() }, { it.entreeLe }))
                        .map { rangee(it, o, ordonnances, stock, it.id in valides) },
                )
            }
    }
    return ARapporterEtat(
        titre = "À rapporter en pharmacie",
        sousTitre = if (boites.isEmpty()) "aucune boîte hors traitement" else boites(boites.size) + " hors traitement",
        groupes = groupes,
        toutCocher = if (boites.isNotEmpty() && valides.size == boites.size) "Tout décocher" else "Tout cocher",
        peutSortir = valides.isNotEmpty(),
        vide = "Plus rien à rapporter.".takeIf { boites.isEmpty() },
    )
}

/** « À rapporter en pharmacie (3) », en bas de l'onglet Pharmacie ; null quand aucune boîte n'est hors traitement. */
fun boutonARapporter(ordonnances: Ordonnances, stock: Stock): String? =
    stock.horsTraitement(ordonnances).size.takeIf { it > 0 }?.let { "À rapporter en pharmacie ($it)" }

/** Le bandeau qui suit « Rapportées en pharmacie » ou « Garder hors suivi », avec « Annuler ». */
fun bandeauSortie(raison: RaisonAjustement, nombre: Int): String = when (raison) {
    RaisonAjustement.RAPPORTEE -> boites(nombre, "rapportée") + " en pharmacie"
    RaisonAjustement.SORTIE_DU_SUIVI -> boites(nombre, "gardée") + " hors suivi"
    else -> error("Raison réservée aux boîtes du traitement")
}

private fun mention(o: Ordonnance, retireeLe: LocalDate?): String = when {
    o.statut == StatutOrdonnance.ARCHIVEE -> o.archiveeLe?.let { "archivée le ${jourEtMois(it)}" } ?: "archivée"
    retireeLe != null -> "prescription retirée le ${jourEtMois(retireeLe)}"
    else -> "hors traitement"
}

private fun rangee(b: Boite, origine: Ordonnance, ordonnances: Ordonnances, stock: Stock, cochee: Boolean): BoiteARapporter {
    val ligne = origine.lignes.single { it.id == b.ligne }
    val unite = uniteProduit(stock, b.produit, ligne)
    // la première prescription du traitement qui compte déjà ce produit
    val ailleurs = stock.lignesPossibles(b.produit, ordonnances).firstOrNull()
    val medecin = ailleurs?.let { l -> ordonnances.liste.first { o -> o.lignes.any { it.id == l.id } }.prescripteur }
    return BoiteARapporter(
        id = b.id,
        produit = stock.produit(b.produit)?.nom ?: b.produit.valeur,
        statut = if (b.statut == StatutBoite.FERMEE) "fermée" else "entamée, il en reste ${quantiteUnite(b.unitesRestantes, unite)}",
        peremption = b.peremption?.let { "périme le ${dateAvecAnnee(it)}" },
        cochee = cochee,
        remettre = ailleurs?.let { RemiseTraitement(it.id, "Aussi prescrite par ${parLe(checkNotNull(medecin))} : la remettre dans le traitement") },
    )
}

/** « le Dr Roux », mais « Mme Duval » tel quel. */
private fun parLe(prescripteur: String) = if (prescripteur.startsWith("Dr", ignoreCase = true)) "le $prescripteur" else prescripteur
