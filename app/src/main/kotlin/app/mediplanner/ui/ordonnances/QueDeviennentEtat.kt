package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BoiteDevenir
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Devenir
import app.mediplanner.core.DevenirBoites
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.Stock
import app.mediplanner.ui.boites
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.stock.uniteProduit

/**
 * La feuille « Que deviennent ces boîtes ? », déjà mise en mots : la [mention] des boîtes passées sans question sur la
 * nouvelle ordonnance, une rangée par prescription qui perd ses boîtes, l'[avertissement] quand aucune n'a de prescription
 * compatible, et le [bouton] du geste, permis si [peutValider]. « Annuler » annule le geste lui-même.
 */
data class FeuilleDevenirEtat(
    val titre: String,
    val mention: String?,
    val rangees: List<RangeeDevenirEtat>,
    val avertissement: String?,
    val bouton: String,
    val peutValider: Boolean,
)

/** Une prescription qui perd ses boîtes : son [libelle], le [detail] (« 2 boîtes · 42 comprimés »), puis ses [boites], une par une. */
data class RangeeDevenirEtat(
    val ligne: LigneId,
    val libelle: String,
    val detail: String,
    val boites: List<BoiteDevenirEtat>,
)

/**
 * Une boîte de la prescription : son [texte] (« Ramipril Arrow 5 mg · entamée · 12 comprimés ») et ses [options] ; sans
 * prescription compatible avec son produit, pas d'option mais [sansCompatible], sauf quand l'avertissement de la feuille le
 * dit déjà pour toutes.
 */
data class BoiteDevenirEtat(
    val boite: BoiteId,
    val texte: String,
    val options: List<OptionDevenir>,
    val sansCompatible: String?,
)

/** « Compter pour Ramipril 5 mg (Dr Roux) » ou « Hors traitement », citron si [choisie]. */
data class OptionDevenir(val texte: String, val devenir: Devenir, val choisie: Boolean)

/** La feuille pour [devenir], dont le [bouton] dit le geste ; [ordonnances] : les ordonnances telles que le geste les laisse. */
fun feuilleDevenir(devenir: DevenirBoites, stock: Stock, ordonnances: Ordonnances, bouton: String): FeuilleDevenirEtat {
    val aucuneCompatible = devenir.rangees.all { r -> r.boites.all { it.compatibles.isEmpty() } }
    return FeuilleDevenirEtat(
        titre = "Que deviennent ces boîtes ?",
        mention = mentionTransferts(devenir),
        rangees = devenir.rangees.map { r ->
            val unites = r.boites.fold(Quantite.ZERO) { s, b -> s + b.boite.unitesRestantes.fois(stock.ratio(b.boite.produit, r.ligne.id)) }
            RangeeDevenirEtat(
                ligne = r.ligne.id,
                libelle = r.ligne.libelle,
                detail = "${boites(r.boites.size)} · ${quantiteUnite(unites, r.ligne.unite)}",
                boites = r.boites.map { b -> boiteDevenir(b, r.ligne, stock, ordonnances, aucuneCompatible) },
            )
        },
        avertissement = "Ces boîtes passent hors traitement, à rapporter en pharmacie.".takeIf { aucuneCompatible },
        bouton = bouton,
        peutValider = devenir.peutValider,
    )
}

private fun boiteDevenir(b: BoiteDevenir, ligne: LigneOrdonnance, stock: Stock, ordonnances: Ordonnances, aucuneCompatible: Boolean): BoiteDevenirEtat {
    val boite = b.boite
    val statut = if (boite.statut == StatutBoite.FERMEE) "fermée" else "entamée"
    val unites = quantiteUnite(boite.unitesRestantes, uniteProduit(stock, boite.produit, ligne))
    return BoiteDevenirEtat(
        boite = boite.id,
        texte = "${stock.produit(boite.produit)?.nom ?: boite.produit.valeur} · $statut · $unites",
        options = if (b.compatibles.isEmpty()) emptyList() else {
            b.compatibles.map { c ->
                OptionDevenir("Compter pour ${nomPrescription(c, ordonnances)}", Devenir.CompterPour(c.id), b.devenir == Devenir.CompterPour(c.id))
            } + OptionDevenir("Hors traitement", Devenir.HorsTraitement, b.devenir == Devenir.HorsTraitement)
        },
        sansCompatible = "Passe hors traitement, à rapporter en pharmacie".takeIf { b.compatibles.isEmpty() && !aucuneCompatible },
    )
}

/**
 * Les boîtes des prescriptions non reprises passées sans question sur la nouvelle ordonnance : « Les 2 boîtes de Kardégic 75 mg
 * comptent maintenant pour Kardégic 160 mg. » Null s'il n'y en a pas ; les prescriptions reprises gardent leurs boîtes sans le dire.
 */
fun mentionTransferts(devenir: DevenirBoites): String? = devenir.automatiques.filter { !it.reprise }.takeIf { it.isNotEmpty() }
    ?.joinToString(" ") { t ->
        if (t.boites.size == 1) "La boîte de ${t.de.libelle} compte maintenant pour ${t.vers.libelle}."
        else "Les ${t.boites.size} boîtes de ${t.de.libelle} comptent maintenant pour ${t.vers.libelle}."
    }

/** « Ramipril 5 mg (Dr Roux) » : le médecin lève le doute entre deux prescriptions du même médicament. */
private fun nomPrescription(ligne: LigneOrdonnance, ordonnances: Ordonnances): String =
    ordonnances.liste.firstOrNull { o -> o.lignes.any { it.id == ligne.id } }?.let { "${ligne.libelle} (${it.prescripteur})" } ?: ligne.libelle
