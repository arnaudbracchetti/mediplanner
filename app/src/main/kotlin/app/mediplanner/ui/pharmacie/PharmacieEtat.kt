package app.mediplanner.ui.pharmacie

import app.mediplanner.core.ADemander
import app.mediplanner.core.BesoinPharmacie
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.Stock
import app.mediplanner.core.listePharmacie
import app.mediplanner.ui.boites
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.dateNumerique
import app.mediplanner.ui.quantiteUnite
import kotlinx.datetime.LocalDate

/**
 * L'onglet Pharmacie, déjà mis en mots : la ligne de [contexte] (date, [horizon]), l'[entete] (« À demander : 2 boîtes, 3 médicaments »), puis les ordonnances qui ont
 * quelque chose à demander ([aDemander]), celles qui n'ont [rienADemander], et les [expirees] en fin de liste.
 * [vide] : le message qui remplace la liste quand il n'y a aucune prescription. [aRapporter] : le bouton principal
 * « À rapporter en pharmacie (N) », en bas, quand des boîtes sont hors traitement ; sans alerte ni notification.
 */
data class OngletPharmacieEtat(
    val contexte: String,
    val horizon: String,
    val entete: String,
    val aDemander: List<GroupePharmacie>,
    val rienADemander: List<GroupePharmacie>,
    val expirees: List<GroupePharmacie>,
    val vide: String?,
    val aRapporter: String? = null,
    val titreRien: String = "Rien à demander",
)

/**
 * Une ordonnance de la liste : son [titre] (« Dr Martin · ordonnance du 14/12 »), ses [mentions] (« ordonnance expirée »,
 * « renouvelée : prends la nouvelle (du 18/12) »), une rangée par prescription à demander, et la ligne [pasBesoin] des autres.
 */
data class GroupePharmacie(
    val titre: String,
    val mentions: List<MentionOrdonnance>,
    val rangees: List<RangeePharmacie>,
    val pasBesoin: String?,
) {
    val rien: Boolean get() = rangees.isEmpty()
}

/** Une mention sous le titre d'une ordonnance, en rose quand elle dit que l'ordonnance est [expiree]. */
data class MentionOrdonnance(val texte: String, val expiree: Boolean)

/**
 * Une prescription à demander : son libellé, l'[etiquette] encre (« 1 boîte », « environ 30 sachets »), le [detail] des
 * boîtes (« boîtes de 30 · dernière reçue : <produit> ») et la tache orange quand elle est en [stockBas].
 */
data class RangeePharmacie(val libelle: String, val etiquette: String, val detail: String, val stockBas: Boolean)

/**
 * L'onglet Pharmacie [aujourdhui] : la liste pharmacie groupée par ordonnance, dans l'ordre des ordonnances, recalculée à
 * chaque lecture du stock. Jamais le mot « ligne » à l'écran : le libellé et le médecin.
 */
fun ongletPharmacie(
    ordonnances: Ordonnances,
    stock: Stock,
    aujourdhui: LocalDate,
    seuil: SeuilCouverture,
    horizon: HorizonPharmacie,
): OngletPharmacieEtat {
    val besoins = stock.listePharmacie(ordonnances, aujourdhui, seuil, horizon)
    val parOrdonnance = besoins.groupBy { it.situation.ordonnance.id }
    val (expirees, actives) = ordonnances.liste.filter { it.id in parOrdonnance }.partition { expiree(it, aujourdhui) }
    val (rien, aDemander) = actives.map { groupe(it, parOrdonnance.getValue(it.id), ordonnances, expiree = false) }.partition { it.rien }
    val demandes = besoins.map { it.aDemander }.filter { it != ADemander.Rien }
    val nombreBoites = demandes.filterIsInstance<ADemander.Boites>().sumOf { it.nombre }
    return OngletPharmacieEtat(
        contexte = dateCourte(aujourdhui),
        horizon = "pour les ${horizon.jours} prochains jours",
        entete = entete(nombreBoites, demandes.size),
        aDemander = aDemander,
        rienADemander = rien,
        expirees = expirees.map { groupe(it, parOrdonnance.getValue(it.id), ordonnances, expiree = true) },
        vide = "Aucune ordonnance en cours : ajoute d'abord tes ordonnances.".takeIf { besoins.isEmpty() },
        aRapporter = boutonARapporter(ordonnances, stock),
    )
}

private fun entete(boites: Int, medicaments: Int): String = when {
    medicaments == 0 -> "Rien à demander"
    boites == 0 -> "À demander : ${medicaments(medicaments)}"
    else -> "À demander : ${boites(boites)}, ${medicaments(medicaments)}"
}

private fun medicaments(n: Int) = "$n médicament" + if (n > 1) "s" else ""

/** Une ordonnance à renouveler dont le dernier jour de validité est passé. */
private fun expiree(o: Ordonnance, aujourdhui: LocalDate) = o.finDeValidite?.let { aujourdhui > it } == true

private fun groupe(o: Ordonnance, besoins: List<BesoinPharmacie>, ordonnances: Ordonnances, expiree: Boolean): GroupePharmacie {
    val (rien, aDemander) = besoins.partition { it.aDemander == ADemander.Rien }
    val renouvelee = ordonnances.remplacanteEnAttente(o.id)
    return GroupePharmacie(
        titre = "${o.prescripteur} · ordonnance du ${dateNumerique(o.date)}",
        mentions = listOfNotNull(
            MentionOrdonnance("ordonnance expirée", expiree = true).takeIf { expiree },
            renouvelee?.let { MentionOrdonnance("renouvelée : prends la nouvelle (du ${dateNumerique(it.date)})", expiree = false) },
        ),
        rangees = aDemander.map(::rangee),
        pasBesoin = rien.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "pas besoin : ") { it.situation.ligne.libelle },
    )
}

private fun rangee(b: BesoinPharmacie): RangeePharmacie {
    val s = b.situation
    val etiquette = when (val a = b.aDemander) {
        is ADemander.Boites -> boites(a.nombre)
        is ADemander.Environ -> "environ " + quantiteUnite(Quantite.unites(a.unites), s.ligne.unite)
        ADemander.Rien -> error("Rien à demander")
    }
    val unites = b.unitesDeLaDerniere
    val produit = b.derniereRecue
    val detail = if (unites == null || produit == null) "aucune boîte reçue" else "boîtes de ${unites.affichage()} · dernière reçue : ${produit.nom}"
    return RangeePharmacie(s.ligne.libelle, etiquette, detail, s.enStockBas)
}
