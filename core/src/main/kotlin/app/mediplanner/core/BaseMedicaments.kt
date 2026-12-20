package app.mediplanner.core

/**
 * Accès en lecture à la base médicaments (ADR 0003, 0005). Les recherches portent sur le début d'un mot,
 * sans casse ni accents (voir [normaliser]). L'ordre des résultats est décidé par [rechercher].
 * L'autocomplétion et les membres d'un groupe ne comptent que les spécialités commercialisées ; les lectures
 * par CIS, par code groupe et par CIP13 rendent aussi les spécialités arrêtées, pour le scan et les rattachements.
 */
interface BaseMedicaments {
    /** Groupes dont au moins un membre contient une substance qui correspond au texte. */
    fun groupesParSubstance(texte: String): List<GroupeGenerique>

    /** Spécialités dont le nom (la dénomination sans la forme) correspond au texte. */
    fun specialitesParNom(texte: String): List<Specialite>

    /** Spécialités qui ne sont dans aucun groupe et contiennent une substance qui correspond au texte. */
    fun specialitesHorsGroupeParSubstance(texte: String): List<Specialite>

    fun specialite(cis: String): Specialite?
    fun groupe(code: String): GroupeGenerique?

    /** La présentation identifiée par ce CIP13, null si la base ne la connaît pas. */
    fun presentation(cip13: String): Presentation?

    /** Les présentations (conditionnements) de la spécialité, dans l'ordre de leur libellé. */
    fun presentations(cis: String): List<Presentation>

    /** Le groupe générique de la spécialité, null si elle n'est dans aucun groupe. */
    fun groupeDeLaSpecialite(cis: String): GroupeGenerique?

    /** Les spécialités commercialisées du groupe, en marquant le princeps (la spécialité de référence). */
    fun membres(codeGroupe: String): List<MembreGroupe>

    /** Les substances de la composition de la spécialité, telles qu'écrites dans la base. */
    fun substances(cis: String): List<String>
}

/**
 * Une présentation de la base : un conditionnement d'une spécialité, identifié par son CIP13.
 * [conditionnement] : son libellé (« plaquette(s) PVC aluminium de 30 comprimé(s) »).
 * [unites] : unités par boîte, null quand la base ne permet pas de les calculer.
 */
data class Presentation(val cip13: String, val cis: String, val conditionnement: String, val unites: Int?)

data class MembreGroupe(val specialite: Specialite, val princeps: Boolean)

/** Une entrée de la base à laquelle une ligne peut être rattachée. */
sealed interface EntreeMedicament {
    val rattachement: Rattachement

    /** Nom et dosage, sans la forme : le libellé prérempli de la ligne. */
    val libelleCourt: String

    /** Forme pharmaceutique telle qu'écrite dans la base, ex. « comprimé sécable ». */
    val forme: String

    /** Unité de ligne déduite de la forme, null si la base ne permet pas de la déduire. */
    val unite: UniteLigne? get() = uniteDepuisForme(forme)
}

/** Spécialité, identifiée par son CIS. [denomination] au format ANSM : « KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose ». */
data class Specialite(val cis: String, val denomination: String) : EntreeMedicament {
    override val rattachement get() = Rattachement.Specialite(cis)
    override val libelleCourt get() = casPhrase(nomDeLaDenomination(denomination))
    override val forme get() = formeDeLaDenomination(denomination)
}

/**
 * Groupe générique. [libelle] au format ANSM : « RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable »,
 * soit la dénomination commune avec son dosage, la spécialité de référence et la forme.
 * Le libellé du groupe fait foi pour le dosage, pas la composition (décalage substance et fraction active, ex. Kardégic).
 */
data class GroupeGenerique(val code: String, val libelle: String) : EntreeMedicament {
    override val rattachement get() = Rattachement.GroupeGenerique(code)
    override val libelleCourt get() = casPhrase(nomDeLaDenomination(libelle).substringBefore(" - "))
    override val forme get() = formeDeLaDenomination(libelle)

    /** Nom de la spécialité de référence, sans dosage : « Triatec ». */
    val princeps: String
        get() = nomDeLaDenomination(libelle).substringAfter(" - ", "").split(' ')
            .takeWhile { mot -> mot.firstOrNull()?.isDigit() != true }
            .joinToString(" ")
            .let(::casPhrase)
}

/** Nombre de résultats proposés d'un coup : l'autocomplétion s'y arrête, « Saisir à la main » propose la suite. */
const val MAX_RESULTATS = 20

/**
 * Résultats de l'autocomplétion. Le premier mot interroge la base, les suivants (souvent le dosage) affinent :
 * chacun doit commencer un mot du libellé court. Groupes d'abord quand le premier mot correspond à une substance,
 * spécialités d'abord quand il correspond seulement à un nom commercial. Pour une substance sans groupe,
 * les spécialités qui la contiennent. Moins de 2 lettres : aucun résultat.
 */
fun BaseMedicaments.rechercher(texte: String): List<EntreeMedicament> = trouver(texte).take(MAX_RESULTATS)

/** Toutes les entrées qui correspondent au texte, dans l'ordre de [rechercher]. */
private fun BaseMedicaments.trouver(texte: String): List<EntreeMedicament> {
    val mots = normaliser(texte).split(' ').filter { it.isNotEmpty() }
    val premier = mots.firstOrNull()?.takeIf { it.length >= 2 } ?: return emptyList()
    val parSubstance = groupesParSubstance(premier).sortedBy { it.libelleCourt } +
        specialitesHorsGroupeParSubstance(premier).sortedBy { it.libelleCourt }
    val parNom = specialitesParNom(premier).sortedBy { it.libelleCourt }
    return (parSubstance + parNom).distinct()
        .filter { entree -> " ${normaliser(entree.libelleCourt)}".let { libelle -> mots.drop(1).all { " $it" in libelle } } }
}

/** Une page de « Saisir à la main » : les [specialites] proposées, et s'il en reste [encore] d'autres à montrer. */
data class PageSpecialites(val specialites: List<Specialite>, val encore: Boolean)

/**
 * « Saisir à la main » : les [nombre] premières spécialités dont on peut choisir un conditionnement. Même recherche que
 * [rechercher], mais un groupe générique trouvé par sa substance propose ses spécialités commercialisées, princeps
 * d'abord : on cherche la boîte qu'on a en main, jamais un groupe. Rien n'est coupé sans le dire : [PageSpecialites.encore]
 * annonce les suivantes. Un groupe n'est ouvert que si la page en a besoin.
 */
fun BaseMedicaments.rechercherSpecialites(texte: String, nombre: Int = MAX_RESULTATS): PageSpecialites {
    val trouvees = trouver(texte).asSequence().flatMap { entree ->
        when (entree) {
            is Specialite -> listOf(entree)
            is GroupeGenerique -> membres(entree.code).sortedWith(compareBy({ !it.princeps }, { it.specialite.libelleCourt })).map { it.specialite }
        }
    }.distinct().take(nombre + 1).toList()
    return PageSpecialites(trouvees.take(nombre), trouvees.size > nombre)
}

/** L'entrée rattachée, relue dans la base du moment ; null pour une ligne libre ou une entrée disparue (ADR 0012). */
fun BaseMedicaments.lire(rattachement: Rattachement?): EntreeMedicament? = when (rattachement) {
    is Rattachement.Specialite -> specialite(rattachement.code)
    is Rattachement.GroupeGenerique -> groupe(rattachement.code)
    null -> null
}

/**
 * Clé de recherche : minuscules sans accents, tout ce qui n'est ni lettre ni chiffre devient une espace,
 * sauf la virgule (ou le point) d'un nombre décimal : « 2,5 mg » reste « 2,5 mg ».
 * La base SQLite stocke ses colonnes de recherche sous cette forme.
 */
fun normaliser(texte: String): String {
    val c = texte.lowercase().map { SANS_ACCENT[it] ?: it }
    return c.indices.joinToString("") { i ->
        val decimale = (c[i] == ',' || c[i] == '.') && c.getOrNull(i - 1)?.isDigit() == true && c.getOrNull(i + 1)?.isDigit() == true
        when {
            c[i].isLetterOrDigit() -> c[i].toString()
            decimale -> ","
            else -> " "
        }
    }.split(' ')
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}

private val SANS_ACCENT: Map<Char, Char> = buildMap {
    "àâä".forEach { put(it, 'a') }
    "éèêë".forEach { put(it, 'e') }
    "îï".forEach { put(it, 'i') }
    "ôö".forEach { put(it, 'o') }
    "ùûü".forEach { put(it, 'u') }
    put('ç', 'c')
    put('ÿ', 'y')
}

/** Ce qui précède la dernière virgule suivie d'une espace : « KARDEGIC 75 mg ». */
fun nomDeLaDenomination(denomination: String): String = denomination.substringBeforeLast(", ").trim()

private fun formeDeLaDenomination(denomination: String): String = denomination.substringAfterLast(", ", "").trim()

/** « RAMIPRIL BIOGARAN 5 mg » devient « Ramipril biogaran 5 mg » : seuls les mots en capitales passent en minuscules. */
private fun casPhrase(texte: String): String =
    texte.split(' ')
        .joinToString(" ") { mot -> if (mot.count { it.isLetter() } > 1 && mot == mot.uppercase()) mot.lowercase() else mot }
        .replaceFirstChar { it.uppercase() }

/** Unité de ligne déduite d'une forme pharmaceutique, null si aucune ne s'impose. */
fun uniteDepuisForme(forme: String): UniteLigne? {
    val mots = normaliser(forme).split(' ')
    fun contient(vararg debuts: String) = mots.any { mot -> debuts.any { mot.startsWith(it) } }
    return when {
        contient("sachet") -> UniteLigne.SACHET
        contient("gelule") -> UniteLigne.GELULE
        contient("comprime", "lyophilisat") -> UniteLigne.COMPRIME
        contient("collyre", "gouttes") -> UniteLigne.GOUTTE
        contient("pulverisation") -> UniteLigne.PULVERISATION
        contient("buvable", "sirop") -> UniteLigne.ML
        contient("creme", "pommade") || "gel" in mots -> UniteLigne.APPLICATION
        else -> null
    }
}

/**
 * Deux rattachements désignent le même médicament (GLOSSARY.md, Doublon) s'ils sont égaux, ou s'ils tombent dans le même
 * groupe générique : une spécialité et son groupe, ou deux spécialités du même groupe. Une marque et son générique comptent ensemble.
 */
fun BaseMedicaments.memeMedicament(a: Rattachement, b: Rattachement): Boolean {
    if (a == b) return true
    val groupe = codeGroupe(a) ?: return false
    return groupe == codeGroupe(b)
}

/** Le groupe générique dans lequel tombe le rattachement, null s'il n'est dans aucun groupe. */
private fun BaseMedicaments.codeGroupe(r: Rattachement): String? = when (r) {
    is Rattachement.GroupeGenerique -> r.code
    is Rattachement.Specialite -> groupeDeLaSpecialite(r.code)?.code
}
