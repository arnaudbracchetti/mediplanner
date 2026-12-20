package app.mediplanner.core

/**
 * Le nom d'une substance séparé de son sel : [nom] sans sel ni hydratation (« morphine »), [sel] tel qu'écrit
 * (« sulfate », « sodique »), null pour une substance qui n'en a pas. L'hydratation et « base » ne sont pas un sel.
 */
data class NomDeSubstance(val nom: String, val sel: String?) {
    /** Le nom avec son sel entre parenthèses : « morphine (sulfate) », ou le nom seul. */
    val avecSel: String get() = if (sel == null) nom else "$nom ($sel)"
}

/**
 * Sépare le nom d'une substance de son sel, qu'il soit écrit comme dans la composition ANSM (« sulfate de morphine »,
 * « morphine (sulfate de) », « lévothyroxine sodique ») ou en capitales comme dans les libellés de groupe
 * (« AMLODIPINE (BESILATE D') », « ATORVASTATINE CALCIQUE TRIHYDRATEE »). Seul le nom de la substance est attendu, sans
 * dosage. « acétylsalicylique (acide) » devient « acide acétylsalicylique ». Seuls les sels connus se séparent : un ester
 * (propionate de fluticasone) ou un autre composé (bromure de céthexonium) est un autre médicament, et s'il est écrit
 * entre parenthèses il passe en tête (« fluticasone (propionate de) » devient « propionate de fluticasone »). Seule fonction de retrait des sels : le libellé court
 * des groupes ne garde que [NomDeSubstance.nom], la clé d'une dénomination commune dosée en sel garde le sel, son libellé s'il la distingue.
 */
fun separerSel(substance: String): NomDeSubstance {
    var n = substance.trim()
    val sels = mutableListOf<String>()
    ACIDE_ENTRE_PARENTHESES.matchEntire(n)?.let { n = "${it.groupValues[2]} ${it.groupValues[1]}" }
    ENTRE_PARENTHESES.matchEntire(n)?.let {
        val (nom, tete, liaison, reste) = it.destructured
        if (estUnSelEnTete(tete)) {
            sels += tete
            n = (nom + reste).trim()
        } else {
            // « céthexonium (bromure de) » s'écrit comme « bromure de céthexonium » : un même nom, une même clé.
            val lie = if (liaison.length == 2 && liaison[1].lowercaseChar() == 'e') "$liaison " else "${liaison[0]}'"
            n = "$tete $lie$nom$reste".trim()
        }
    }
    SEL_EN_TETE.matchEntire(n)?.takeIf { estUnSelEnTete(it.groupValues[1]) }?.let {
        sels += it.groupValues[1]
        n = it.groupValues[2]
    }
    val mots = n.split(' ').filter { it.isNotEmpty() }.toMutableList()
    val adjectifs = mutableListOf<String>()
    while (mots.size > 1) {
        val mot = mots.last()
        val m = motNormalise(mot)
        when {
            m in ADJECTIFS_DE_SEL -> adjectifs.add(0, PARENTHESES.matchEntire(mot)?.groupValues?.get(1) ?: mot)
            m == "base" || estUneHydratation(m) -> Unit
            else -> break
        }
        mots.removeAt(mots.lastIndex)
    }
    return NomDeSubstance(mots.joinToString(" "), (sels + adjectifs).joinToString(" ").ifEmpty { null })
}

private val ACIDE_ENTRE_PARENTHESES = Regex("""^([^()]+?) \((acide)\)$""", RegexOption.IGNORE_CASE)

/**
 * « morphine (sulfate de) », « AMLODIPINE (BESILATE D') », suivi éventuellement de l'hydratation : un sel s'il est connu,
 * sinon une autre façon d'écrire le nom (« céthexonium (bromure de) »).
 */
private val ENTRE_PARENTHESES = Regex("""^([^()]+?) \(([^()]+?) (de|d['’\u001A])\s*\)(.*)$""", RegexOption.IGNORE_CASE)

private val SEL_EN_TETE = Regex("""^(\S+) (?:de |d['’])(.+)$""", RegexOption.IGNORE_CASE)

private val PARENTHESES = Regex("""^\((.+)\)$""")

/** Sels écrits en tête (« chlorhydrate de »), normalisés, éventuellement précédés de di, mono ou hémi. */
private val SELS_EN_TETE = setOf(
    "chlorhydrate", "bromhydrate", "sulfate", "hydrogenosulfate", "phosphate", "maleate", "fumarate", "hemifumarate",
    "tartrate", "hydrogenotartrate", "mesilate", "mesylate", "besilate", "citrate", "succinate", "tosilate", "embonate",
)

private fun estUnSelEnTete(mot: String): Boolean {
    val m = normaliser(mot)
    return m in SELS_EN_TETE || listOf("di", "mono", "hemi").any { m.startsWith(it) && m.removePrefix(it) in SELS_EN_TETE }
}

/** Sels écrits en adjectif après le nom, normalisés. */
private val ADJECTIFS_DE_SEL = setOf(
    "sodique", "monosodique", "disodique", "potassique", "dipotassique", "calcique", "magnesique", "zincique",
    "olamine", "erbumine", "tert-butylamine", "arginine",
)

/** Un mot qui dit un sel en adjectif (« SODIQUE ») ou une hydratation (« TRIHYDRATEE », « anhydre »). */
fun estUnMotDeSel(mot: String): Boolean = motNormalise(mot).let { it in ADJECTIFS_DE_SEL || estUneHydratation(it) }

private fun motNormalise(mot: String) = normaliser(mot).replace(' ', '-')

private fun estUneHydratation(m: String) = m == "anhydre" || HYDRATE.matches(m)

private val HYDRATE = Regex("""(?:mono|di|tri|tetra|penta|hexa|sesqui|hemi|hemipenta)?hydratee?s?""")
