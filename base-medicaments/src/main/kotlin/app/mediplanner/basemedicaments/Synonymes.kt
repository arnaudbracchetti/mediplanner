package app.mediplanner.basemedicaments

import app.mediplanner.core.estUnMotDeSel
import app.mediplanner.core.normaliser
import app.mediplanner.core.separerSel

/** Un nom d'une substance du jeu ANSM : [canonique] pour son nom de référence, sinon un synonyme. */
internal class NomLu(val codeSubstance: String, val nom: String, val canonique: Boolean)

/** Un synonyme gardé : [nom] écrit comme un libellé (voir [nomAffiche]), [recherche] ses mots qui font un nom, normalisés. */
internal data class Synonyme(val nom: String, val recherche: String)

/**
 * Les synonymes de chaque spécialité (par CIS) : les synonymes ANSM de ses substances qui sont de vrais autres noms
 * (« aspirine » pour l'acide acétylsalicylique), triés. Un synonyme ne se cherche que par les mots qui font un nom : ni
 * liaison (de, sel), ni sel ou contre-ion (sodique, sodium, calcium), ni hydratation. Il n'est pas gardé quand ces mots
 * ne font que réécrire les noms de ses composants ou leurs noms de référence (chacun commence un de leurs mots) :
 * « acide acétylsalicylique » face à « acétylsalicylique (acide) », « lévothyroxine sodique hydraté », « ramipril sodium
 * hydrate ». Ni quand ils sont plus de quatre : c'est un nom chimique, que personne ne tape.
 */
internal fun synonymes(composants: List<ComposantLu>, noms: List<NomLu>): Map<String, List<Synonyme>> {
    val parSubstance = noms.groupBy { it.codeSubstance }
    return composants.filter { it.codeSubstance != null }.groupBy { it.cis }.mapValues { (_, liste) ->
        val codes = liste.mapNotNull { it.codeSubstance }.toSet()
        val officiels = (liste.mapNotNull { it.substance } + codes.flatMap { c -> parSubstance[c].orEmpty().filter { it.canonique }.map { it.nom } })
            .flatMap { normaliser(it).split(' ') }.toSet()
        codes.flatMap { c -> parSubstance[c].orEmpty().filter { !it.canonique } }
            .map { nomAffiche(it.nom) }
            .map { Synonyme(it, motsDuNom(it).joinToString(" ")) }
            .filter { s ->
                val mots = s.recherche.split(' ').filter { it.isNotEmpty() }
                mots.size in 1..4 && mots.any { mot -> officiels.none { it.startsWith(mot) } }
            }
            .distinctBy { it.nom }
            .sortedBy { it.nom }
    }.filterValues { it.isNotEmpty() }
}

/**
 * Le synonyme écrit comme un libellé : sans sel (« vitamine B6 (chlorhydrate de) » devient « vitamine B6 »), sans ce qui
 * reste entre parenthèses (« (HOMEOPATHIE) »), sans contre-ion en fin (« HOE 498 sodium »), les mots en capitales en minuscules.
 */
internal fun nomAffiche(synonyme: String): String {
    val mots = ENTRE_PARENTHESES.replace(separerSel(synonyme.trim()).nom, " ").split(' ').filter { it.isNotEmpty() }.toMutableList()
    while (mots.size > 1 && normaliser(mots.last()).let { it in CONTRE_IONS || estUnMotDeSel(it) }) mots.removeAt(mots.lastIndex)
    return mots.joinToString(" ") { mot -> if (mot.count { it.isLetter() } > 1 && mot == mot.uppercase()) mot.lowercase() else mot }
}

private val ENTRE_PARENTHESES = Regex("""\(+[^()]*\)+""")

private val CONTRE_IONS = setOf("sodium", "potassium", "calcium", "magnesium")

private fun motsDuNom(nom: String) = normaliser(nom).split(' ').filter { it.isNotEmpty() && it !in SANS_NOM && !estUnMotDeSel(it) }

/** Mots qui ne font pas un nom de substance : liaisons, qualificatifs, contre-ions. */
private val SANS_NOM = setOf(
    "de", "d", "du", "des", "l", "la", "le", "sel", "salt", "base", "pur", "officinal",
) + CONTRE_IONS
