package app.mediplanner.basemedicaments

import kotlin.math.abs
import kotlin.math.roundToLong

/** Un récipient d'une présentation, tel que le décrit la table `recipient` du jeu ANSM. */
internal class Recipient(val nombre: Int?, val quantite: Double?, val unite: String?)

/** Unités par boîte d'une présentation à un seul [recipient], ou null si on ne peut pas les calculer sûrement. */
internal fun unitesParBoite(recipient: Recipient): Int? {
    val nombre = recipient.nombre
    return when (recipient.unite) {
        in UNITES_COMPTABLES -> recipient.quantite?.let(::entier)?.let { (nombre ?: 1) * it }
        // Un seul récipient en ml ou en mg (un flacon de sirop) ne se compte pas en unités de boîte.
        in UNITES_MASSE_VOLUME -> nombre?.takeIf { it >= 2 }
        else -> null
    }
}

/** [quantite] en entier, une fois retirée l'imprécision des flottants du jeu ; null si elle n'est pas entière. */
private fun entier(quantite: Double): Int? {
    val arrondi = quantite.roundToLong()
    return arrondi.toInt().takeIf { abs(quantite - arrondi) < 0.001 }
}

/*
 * Les deux listes couvrent les valeurs de `recipient.unite_contenance` du jeu ANSM 2026-12-14, écrites telles quelles.
 * `unite_contenance` est du texte libre : une valeur absente des deux listes donne null sans faire échouer la construction.
 */

/** Unités comptables : la boîte compte ses récipients multipliés par leur contenu. */
internal val UNITES_COMPTABLES = setOf(
    "comprimé(s)", "gélule(s)", "capsule(s)", "pastille(s)", "sachet(s)", "suppositoire(s)", "dispositif(s)",
    "dose(s)", "lyophilisat(s)", "gomme(s)", "ovule(s)", "film", "emplâtre(s)", "récipient(s) unidose(s)",
    "implant(s)", "anneau(x)", "compresse(s)", "cartouche(s)", "pansement(s)", "tampon(s)", "unité(s)",
    "tablette(s)", "bâton(s)", "insert(s)", "éponge(s)", "cône(s)", "cataplasme(s)", "sinapisme(s)",
    "globule(s)", "granule(s)", "pilule(s)", "bille(s)", "matrice(s)", "patch", "cachet(s)", "applicateur(s)",
    "bandelette(s)", "boulette(s)", "pâte(s)", "creuset(s)", "PULVERISATION", "INHALATION",
)

/** Unités de masse ou de volume : la boîte compte ses récipients, pas leur contenu. */
internal val UNITES_MASSE_VOLUME = setOf(
    "mg", "g", "kg", "microgrammes", "ml", "l", "UI", "UP", "MBq", "GBq", "MBq/ml", "GBq/ml", "cm", "cm2",
)
