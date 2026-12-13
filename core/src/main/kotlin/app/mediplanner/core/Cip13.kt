package app.mediplanner.core

/**
 * Le CIP13 d'un produit, lu sur sa boîte dans le texte rendu par le scanner ; null si ce n'est pas un médicament français.
 * Data Matrix GS1 (« (01)03400930000014(17)... » en clair, ou brut avec ses séparateurs) :
 * le GTIN de l'identifiant 01 est le CIP13 précédé d'un 0. Les anciennes boîtes portent le CIP13 en EAN-13.
 * La clé de contrôle est vérifiée.
 */
fun cip13DuCode(texte: String): String? {
    val code = texte.trim().removePrefix("]d2").removePrefix("]C1").trimStart(SEPARATEUR_GS1)
    val gtin = when {
        "(01)" in code -> code.substringAfter("(01)").take(14)
        code.length == 13 -> "0$code"
        else -> gtinBrut(code) ?: return null
    }
    if (gtin.length != 14 || !gtin.all { it.isDigit() } || !gtin.startsWith(PREFIXE_CIP)) return null
    return gtin.drop(1).takeIf(::cleValide)
}

private const val SEPARATEUR_GS1 = '\u001D'

/** Longueur des données GS1 de longueur fixe ; les autres vont jusqu'au séparateur ou à la fin. */
private val LONGUEURS_FIXES = mapOf("00" to 18, "01" to 14, "02" to 14, "11" to 6, "12" to 6, "13" to 6, "15" to 6, "16" to 6, "17" to 6, "20" to 2)

/** Le GTIN de l'identifiant 01 dans un Data Matrix brut, où qu'il soit parmi les autres données. */
private fun gtinBrut(code: String): String? {
    var i = 0
    while (i < code.length) {
        if (code[i] == SEPARATEUR_GS1) { i++; continue }
        val ai = code.substring(i, minOf(i + 2, code.length))
        val longueur = LONGUEURS_FIXES[ai]
        when {
            ai == "01" -> return code.substring(i + 2).take(14)
            longueur != null -> i += 2 + longueur
            else -> i = code.indexOf(SEPARATEUR_GS1, i).let { if (it < 0) code.length else it }
        }
    }
    return null
}

/** Les CIP13 commencent par 3400 ; en GTIN-14, précédés d'un 0. */
private const val PREFIXE_CIP = "03400"

/** Clé EAN-13 : poids 1 et 3 en alternance depuis la gauche. */
private fun cleValide(ean13: String): Boolean {
    val somme = ean13.take(12).mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
    return (10 - somme % 10) % 10 == ean13.last() - '0'
}
