package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

/**
 * Ce que porte le code d'une boîte : le [cip13] de son produit et, quand c'est un Data Matrix qui les donne, son numéro de
 * [serie] (identifiant 21), son [lot] (10) et sa date de [peremption] (17). Une donnée absente reste null.
 */
data class CodeBoite(
    val cip13: String,
    val serie: String? = null,
    val lot: String? = null,
    val peremption: LocalDate? = null,
)

/** Le CIP13 d'un produit, lu sur sa boîte ; null si ce n'est pas un médicament français. Voir [codeBoite]. */
fun cip13DuCode(texte: String): String? = codeBoite(texte)?.cip13

/**
 * Le code d'une boîte, lu dans le texte rendu par le scanner ; null si ce n'est pas un médicament français.
 * Data Matrix GS1 (« (01)03400930000014(17)280131(10)LOT42(21)ABC123 » en clair, ou brut avec ses séparateurs) :
 * le GTIN de l'identifiant 01 est le CIP13 précédé d'un 0. Les anciennes boîtes portent le CIP13 seul en EAN-13.
 * La clé de contrôle est vérifiée.
 */
fun codeBoite(texte: String): CodeBoite? {
    val code = texte.trim().removePrefix("]d2").removePrefix("]C1").trimStart(SEPARATEUR_GS1)
    val donnees = when {
        // en clair, le code commence par un identifiant entre parenthèses ; en brut, une parenthèse peut être dans une donnée
        code.startsWith("(") -> donneesEnClair(code)
        code.length == 13 -> mapOf(AI_GTIN to "0$code")
        else -> donneesBrutes(code)
    }
    val gtin = donnees[AI_GTIN]?.take(14) ?: return null
    if (gtin.length != 14 || !gtin.all { it.isDigit() } || !gtin.startsWith(PREFIXE_CIP)) return null
    val cip13 = gtin.drop(1).takeIf(::cleValide) ?: return null
    return CodeBoite(
        cip13 = cip13,
        serie = donnees[AI_SERIE]?.takeIf { it.isNotEmpty() },
        lot = donnees[AI_LOT]?.takeIf { it.isNotEmpty() },
        peremption = donnees[AI_PEREMPTION]?.let(::peremption),
    )
}

private const val SEPARATEUR_GS1 = '\u001D'
private const val AI_GTIN = "01"
private const val AI_PEREMPTION = "17"
private const val AI_LOT = "10"
private const val AI_SERIE = "21"

/**
 * Longueur, après les deux premiers chiffres de l'identifiant, des données GS1 de longueur fixe prédéfinie, qui ne sont pas
 * suivies d'un séparateur (les identifiants 31 à 36 ont deux chiffres de plus, 41 un de plus) ; les autres vont jusqu'au
 * séparateur ou à la fin.
 */
private val LONGUEURS_FIXES = mapOf("00" to 18, "01" to 14, "02" to 14, "03" to 14, "04" to 16, "20" to 2, "41" to 14) +
    (11..19).associate { "$it" to 6 } + (31..36).associate { "$it" to 8 }

/** Identifiants de longueur variable lus dans un code brut ; les autres sont sautés jusqu'au séparateur. */
private val VARIABLES_LUES = setOf(AI_LOT, AI_SERIE)

/** Les données d'un Data Matrix en clair, identifiant entre parenthèses suivi de sa valeur. */
private fun donneesEnClair(code: String): Map<String, String> =
    Regex("""\((\d{2,4})\)([^(]*)""").findAll(code)
        .associate { it.groupValues[1] to it.groupValues[2].trim(SEPARATEUR_GS1, ' ') }

/** Les données d'un Data Matrix brut, dans n'importe quel ordre, séparées par le séparateur GS1 après une donnée variable. */
private fun donneesBrutes(code: String): Map<String, String> {
    val donnees = mutableMapOf<String, String>()
    var i = 0
    while (i < code.length) {
        if (code[i] == SEPARATEUR_GS1) { i++; continue }
        val ai = code.substring(i, minOf(i + 2, code.length))
        val longueur = LONGUEURS_FIXES[ai]
        val fin = if (longueur != null) minOf(i + 2 + longueur, code.length) else code.indexOf(SEPARATEUR_GS1, i).let { if (it < 0) code.length else it }
        if (longueur != null || ai in VARIABLES_LUES) donnees.putIfAbsent(ai, code.substring(minOf(i + 2, fin), fin))
        i = fin
    }
    return donnees
}

/** AAMMJJ ; un jour 00 désigne le dernier jour du mois. Null si la date est illisible. */
private fun peremption(valeur: String): LocalDate? {
    if (valeur.length != 6 || !valeur.all { it.isDigit() }) return null
    val annee = 2000 + valeur.substring(0, 2).toInt()
    val mois = valeur.substring(2, 4).toInt()
    val jour = valeur.substring(4, 6).toInt()
    if (mois !in 1..12) return null
    val dernierJour = YearMonth(annee, mois).lastDay
    if (jour == 0) return dernierJour
    return if (jour <= dernierJour.day) LocalDate(annee, mois, jour) else null
}

/** Les CIP13 commencent par 3400 ; en GTIN-14, précédés d'un 0. */
private const val PREFIXE_CIP = "03400"

/** Clé EAN-13 : poids 1 et 3 en alternance depuis la gauche. */
private fun cleValide(ean13: String): Boolean {
    val somme = ean13.take(12).mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
    return (10 - somme % 10) % 10 == ean13.last() - '0'
}
