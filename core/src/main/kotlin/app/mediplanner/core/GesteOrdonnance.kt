package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/** Les gestes sur une ordonnance qui se défont pendant 24 h (ADR 0019). */
enum class TypeGeste {
    /** « Archiver » sur la fiche d'une ordonnance active. */
    ARCHIVAGE,

    /** Archivage d'une ordonnance ponctuelle au lendemain de son dernier jour : il se défait en la prolongeant. */
    FIN_DE_DUREE,

    /** « Commencer » une ordonnance en attente, ou un renouvellement qui commence dès maintenant. */
    DEMARRAGE,
}

/** Une boîte que le geste a fait passer de la ligne [de] à la ligne [vers]. */
data class Deplacement(val boite: BoiteId, val de: LigneId, val vers: LigneId)

/**
 * Le dernier geste annulable sur l'[ordonnance], fait [le] : ce qu'il faut pour le défaire par compensation (ADR 0019).
 * [remplacee] : l'ordonnance qu'un démarrage a archivée. [deplacements] : les boîtes qu'il a déplacées, dans l'ordre.
 * [prisesNotees] : une prise a été notée sur une ligne de l'ordonnance démarrée, le démarrage ne se défait plus.
 */
data class GesteOrdonnance(
    val type: TypeGeste,
    val ordonnance: OrdonnanceId,
    val le: LocalDateTime,
    val remplacee: OrdonnanceId? = null,
    val deplacements: List<Deplacement> = emptyList(),
    val prisesNotees: Boolean = false,
) {
    /** Le même moment, le lendemain : au-delà, le geste est figé. */
    val annulableJusqua: LocalDateTime get() = LocalDateTime(le.date.plus(DatePeriod(days = 1)), le.time)

    /** « Annuler » (ou « Prolonger » pour une fin de durée) est encore possible [maintenant]. */
    fun annulable(maintenant: LocalDateTime): Boolean = !prisesNotees && maintenant < annulableJusqua

    companion object {
        /**
         * Le geste de [type] sur l'[ordonnance], fait [le], d'après les ordonnances [avant] et [apres] et les [effetsStock]
         * enregistrés avec lui : l'ordonnance qu'il a fait passer d'active à archivée, s'il en démarre une, et les réaffectations.
         */
        fun de(type: TypeGeste, ordonnance: OrdonnanceId, avant: Ordonnances, apres: Ordonnances, effetsStock: List<Effet>, le: LocalDateTime) =
            GesteOrdonnance(
                type = type,
                ordonnance = ordonnance,
                le = le,
                remplacee = if (type != TypeGeste.DEMARRAGE) null else avant.liste.firstOrNull { o ->
                    o.id != ordonnance && o.statut == StatutOrdonnance.ACTIVE && apres.ordonnance(o.id)?.statut == StatutOrdonnance.ARCHIVEE
                }?.id,
                deplacements = effetsStock.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
                    .filter { it.type == TypeMouvement.REAFFECTATION }
                    .map { Deplacement(it.boite, it.ligne, checkNotNull(it.vers)) },
            )
    }
}

/**
 * Ramène sur sa ligne d'origine chaque boîte que le [geste] a déplacée, de la dernière à la première, par une réaffectation
 * datée de [maintenant] (ADR 0019). [ordonnances] : celles d'après l'annulation, où la ligne d'origine est revenue dans
 * le traitement. Une boîte vidée, passée depuis sur une autre ligne, ou dont le produit n'a plus d'équivalence avec la ligne
 * d'origine, reste où elle est.
 */
fun Stock.annulerDeplacements(geste: GesteOrdonnance, ordonnances: Ordonnances, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
    var stock = this
    val effets = mutableListOf<Effet>()
    geste.deplacements.asReversed().forEach { d ->
        val boite = stock.boites.firstOrNull { it.id == d.boite } ?: return@forEach
        val revient = boite.statut != StatutBoite.VIDE && boite.ligne == d.vers &&
            stock.estEquivalent(boite.produit, d.de) && ordonnances.traitement.any { it.id == d.de }
        if (!revient) return@forEach
        val r = stock.reaffecter(d.boite, Affectation.Memorisee(d.de), ordonnances, maintenant, identifiants)
        stock = r.stock
        effets += r.effets
    }
    return ResultatStock(stock, effets)
}
