package app.mediplanner.basemedicaments

import app.mediplanner.core.estUnMotDeSel
import app.mediplanner.core.normaliser

/** Un nom d'une substance du jeu ANSM : [canonique] pour son nom de référence, sinon un synonyme. */
internal class NomLu(val codeSubstance: String, val nom: String, val canonique: Boolean)

/**
 * Les synonymes de chaque spécialité (par CIS) : les synonymes ANSM de ses substances qui sont de vrais autres noms
 * (« aspirine » pour l'acide acétylsalicylique), triés. Un synonyme qui ne fait que réécrire les noms de ses composants ou
 * leurs noms de référence n'est pas gardé : « acide acétylsalicylique » face à « acétylsalicylique (acide) », « chlorhydrate
 * de lopéramide » face à « lopéramide (chlorhydrate de) ». Il l'est s'il a au moins un mot qui ne commence aucun de leurs
 * mots, sans compter les mots de liaison (de, sel), de sel ni d'hydratation (« lévothyroxine sodique hydraté » n'apporte rien).
 */
internal fun synonymes(composants: List<ComposantLu>, noms: List<NomLu>): Map<String, List<String>> {
    val parSubstance = noms.groupBy { it.codeSubstance }
    return composants.filter { it.codeSubstance != null }.groupBy { it.cis }.mapValues { (_, liste) ->
        val codes = liste.mapNotNull { it.codeSubstance }.toSet()
        val officiels = (liste.mapNotNull { it.substance } + codes.flatMap { c -> parSubstance[c].orEmpty().filter { it.canonique }.map { it.nom } })
            .flatMap { mots(it) }.toSet()
        codes.flatMap { c -> parSubstance[c].orEmpty().filter { !it.canonique }.map { it.nom } }
            .filter { synonyme -> motsSignificatifs(synonyme).any { mot -> officiels.none { it.startsWith(mot) } } }
            .distinct()
            .sorted()
    }.filterValues { it.isNotEmpty() }
}

private fun mots(nom: String) = normaliser(nom).split(' ').filter { it.isNotEmpty() }

private fun motsSignificatifs(nom: String) = mots(nom).filter { it !in MOTS_DE_LIAISON && !estUnMotDeSel(it) }

private val MOTS_DE_LIAISON = setOf("de", "d", "du", "des", "l", "la", "le", "sel")
