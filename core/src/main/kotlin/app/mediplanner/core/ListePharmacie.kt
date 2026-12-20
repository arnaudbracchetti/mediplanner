package app.mediplanner.core

import kotlinx.datetime.LocalDate

/** Horizon de la liste pharmacie : les jours de traitement à couvrir (30 par défaut), réglable dans les réglages par pas de 5 jours. */
@JvmInline
value class HorizonPharmacie(val jours: Int) {
    init {
        require(jours in BORNES) { "Horizon de la liste pharmacie hors bornes : $jours" }
    }

    companion object {
        val BORNES = 10..90

        /** Le pas des boutons − et + des réglages : de 30 à 90 jours en 12 touchers. */
        const val PAS = 5

        val PAR_DEFAUT = HorizonPharmacie(30)
    }
}

/** Ce qu'une prescription demande au pharmacien. */
sealed interface ADemander {
    /** Pas besoin. */
    data object Rien : ADemander

    /** Un nombre de boîtes comme la dernière reçue. */
    data class Boites(val nombre: Int) : ADemander

    /** Sans boîte jamais reçue, environ ce nombre d'unités de la prescription. */
    data class Environ(val unites: Int) : ADemander
}

/**
 * Ce que la prescription de la [situation] demande au pharmacien. Sa dernière boîte reçue : son produit, [derniereRecue], et ce
 * qu'elle contenait, [unitesDeLaDerniere], en unités de son produit, sans le ratio ; null sans boîte reçue.
 */
data class BesoinPharmacie(
    val situation: SituationStock,
    val aDemander: ADemander,
    val derniereRecue: Produit?,
    val unitesDeLaDerniere: Quantite?,
)

/** La liste pharmacie (§8.4) : pour chaque ligne du traitement, jugée à part, ce qu'elle demande au pharmacien [aujourdhui]. */
fun Stock.listePharmacie(
    ordonnances: Ordonnances,
    aujourdhui: LocalDate,
    seuil: SeuilCouverture,
    horizon: HorizonPharmacie,
): List<BesoinPharmacie> = situations(ordonnances, aujourdhui, seuil).map { s ->
    val aDemander = if (s.couverture == null) siBesoin(s) else planifiee(s, aujourdhui, horizon)
    val derniere = derniereBoite(s.ligne.id)
    BesoinPharmacie(s, aDemander, derniere?.let { produit(it.produit) }, derniere?.unitesInitiales)
}

/** `besoin = conso_jour × H − stock_ligne`, en boîtes comme la dernière reçue ; sans boîte reçue, environ en unités. */
private fun planifiee(s: SituationStock, aujourdhui: LocalDate, horizon: HorizonPharmacie): ADemander {
    // plafonné aux jours de traitement restants d'une ponctuelle avec durée, jamais par la fin de validité
    val jours = s.ordonnance.joursRestants(aujourdhui)?.let { minOf(horizon.jours, maxOf(0, it)) } ?: horizon.jours
    // conso_jour × H arrondi au millième supérieur : un reste de division ne fait jamais demander une boîte de moins
    val besoin = arrondiSupLong(s.ligne.consoParSemaine.milliemes * jours, 7) - s.stock.milliemes
    return enBoites(besoin, s.unitesParBoite)
}

/**
 * Un « si besoin » sous son seuil minimum : de quoi revenir au seuil, au moins une boîte ; jamais sans seuil. Un seuil en
 * boîtes sans boîte jamais reçue se demande tel quel.
 */
private fun siBesoin(s: SituationStock): ADemander {
    if (!s.enStockBas) return ADemander.Rien
    val minimum = s.seuilMinimum ?: return ADemander.Boites(checkNotNull(s.ligne.seuilMinimum).valeur)
    return when (val a = enBoites((minimum - s.stock).milliemes, s.unitesParBoite)) {
        is ADemander.Boites -> ADemander.Boites(maxOf(1, a.nombre))
        else -> a
    }
}

private fun enBoites(besoin: Long, parBoite: Quantite?): ADemander = when {
    besoin <= 0 -> ADemander.Rien
    parBoite == null || parBoite.estZero -> ADemander.Environ(arrondiSup(besoin, 1000))
    else -> ADemander.Boites(arrondiSup(besoin, parBoite.milliemes))
}

private fun arrondiSupLong(a: Long, b: Long): Long = (a + b - 1) / b

private fun arrondiSup(a: Long, b: Long): Int = arrondiSupLong(a, b).toInt()
