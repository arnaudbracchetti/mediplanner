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

    /** Dénominations communes dont une substance correspond au texte (ADR 0018). */
    fun denominationsCommunesParSubstance(texte: String): List<DenominationCommune>

    /** La dénomination commune de cette clé, null si elle n'est plus dans la base. */
    fun denominationCommune(cle: String): DenominationCommune?

    /** Les spécialités commercialisées de la dénomination commune, marques comprises. */
    fun specialitesDeLaDenominationCommune(cle: String): List<Specialite>

    /** La dénomination commune de la spécialité, null si elle n'est dans aucune. */
    fun denominationCommuneDeLaSpecialite(cis: String): DenominationCommune?

    /** Les vrais autres noms des substances de la spécialité, selon l'ANSM (« aspirine »), par ordre alphabétique. */
    fun synonymes(cis: String): List<String>

    /**
     * Groupes dont un membre commercialisé contient une substance dont un synonyme correspond au texte, chacun avec ce
     * [GroupeGenerique.synonyme] (le premier par ordre alphabétique s'il y en a plusieurs).
     */
    fun groupesParSynonyme(texte: String): List<GroupeGenerique>

    /** Dénominations communes dont une spécialité contient une substance dont un synonyme correspond au texte, comme [groupesParSynonyme]. */
    fun denominationsCommunesParSynonyme(texte: String): List<DenominationCommune>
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

    /** Le synonyme d'une de ses substances par lequel la recherche l'a trouvée (« aspirine »), null si c'est par son nom. */
    val synonyme: String? get() = null
}

/** Spécialité, identifiée par son CIS. [denomination] au format ANSM : « KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose ». */
data class Specialite(val cis: String, val denomination: String) : EntreeMedicament {
    override val rattachement get() = Rattachement.Specialite(cis)
    override val libelleCourt get() = casPhrase(nomDeLaDenomination(denomination))
    override val forme get() = formeDeLaDenomination(denomination)
}

/**
 * Groupe générique. [libelle] au format ANSM : « RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable »,
 * soit les substances avec leur dosage, la spécialité de référence et la forme.
 * Le libellé du groupe fait foi pour le dosage, pas la composition (décalage substance et fraction active, ex. Kardégic).
 * Son libellé court est celui qu'écrit un médecin : substances et dosages, sans sel ni « équivalant à » (voir [sansSel]).
 */
data class GroupeGenerique(val code: String, val libelle: String, override val synonyme: String? = null) : EntreeMedicament {
    override val rattachement get() = Rattachement.GroupeGenerique(code)
    override val libelleCourt get() = casPhrase(sansSel(nomDeLaDenomination(libelle).substringBefore(" - ")))
    override val forme get() = formeDeLaDenomination(libelle)

    /** Nom de la spécialité de référence, sans dosage : « Triatec ». */
    val princeps: String
        get() = nomDeLaDenomination(libelle).substringAfter(" - ", "").split(' ')
            .takeWhile { mot -> mot.firstOrNull()?.isDigit() != true }
            .joinToString(" ")
            .let(::casPhrase)
}

/**
 * Dénomination commune (GLOSSARY.md, ADR 0018) : substances, dosages et unité de ligne d'une composition sans groupe
 * générique, sans marque ni laboratoire. [cle] : la composition normalisée, opaque pour l'appli et stable d'une base à
 * l'autre. [libelle] : substances et dosages comme sur la boîte, « Paracétamol 1 g » ou « Ibuprofène 400 mg + caféine
 * 100 mg » ; le sel n'y figure que pour distinguer deux dénominations communes, « Morphine (sulfate) 10 mg ».
 * Elle s'affiche comme un groupe générique ; sa forme est le nom de son unité.
 */
data class DenominationCommune(
    val cle: String,
    val libelle: String,
    override val unite: UniteLigne,
    override val synonyme: String? = null,
) : EntreeMedicament {
    override val rattachement get() = Rattachement.DenominationCommune(cle)
    override val libelleCourt get() = libelle
    override val forme get() = unite.libelle

    /**
     * Les noms de ses substances, normalisés, sans sel ni dosage : « codeine », « paracetamol » ; « morphine » pour
     * « Morphine (sulfate) 10 mg ». Un morceau du libellé sans nom est ignoré.
     */
    val substances: List<String>
        get() = libelle.split(" + ").map { c ->
            normaliser(c.replace(ENTRE_PARENTHESES, " ")).split(' ')
                .takeWhile { mot -> mot.firstOrNull()?.isDigit() != true }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        }.filter { it.isNotEmpty() }
}

private val ENTRE_PARENTHESES = Regex("""\([^()]*\)""")

/** Nombre de résultats proposés d'un coup : l'autocomplétion s'y arrête, « Saisir à la main » propose la suite. */
const val MAX_RESULTATS = 20

/**
 * Résultats de l'autocomplétion, pour la saisie d'une ligne : ce que le médecin a écrit, jamais le générique d'un laboratoire.
 * Le premier mot interroge la base, les suivants (souvent le dosage) affinent : chacun doit commencer un mot du libellé court.
 * Groupes puis dénominations communes d'abord quand le premier mot correspond à une substance, par son nom ou par un de ses
 * synonymes ANSM (« aspirine » : l'entrée garde son nom officiel et dit le [EntreeMedicament.synonyme]), suivis des princeps des
 * groupes ; spécialités d'abord quand il correspond seulement à un nom commercial. Pour une substance sans groupe, les
 * spécialités qui la contiennent. Sont retirés les génériques (membres autres que le princeps) d'un groupe proposé, et les
 * spécialités d'une dénomination commune proposée dont le nom commence par le nom ou un synonyme d'une de ses substances
 * (« Paracetamol Arrow 1 g », « Aspirine Upsa 500 mg ») : les marques (Doliprane) restent. Quand on tape le nom du laboratoire, le groupe ou la dénomination commune
 * ne correspond plus et le générique revient. Moins de 2 lettres : aucun résultat.
 */
fun BaseMedicaments.rechercher(texte: String): List<EntreeMedicament> {
    val trouvees = trouver(texte)
    // au-delà de MAX_RESULTATS groupes, la liste n'est faite que de groupes : inutile d'en lire les membres
    val membres = trouvees.filterIsInstance<GroupeGenerique>().take(MAX_RESULTATS).flatMap { membres(it.code) }
    val generiques = membres.filter { !it.princeps }.map { it.specialite.cis }.toSet() +
        trouvees.filterIsInstance<DenominationCommune>().take(MAX_RESULTATS).flatMap(::generiquesDeLaboratoire)
    val princeps = membres.filter { it.princeps }.map { it.specialite }.sortedBy { it.libelleCourt }
    val (enTete, specialites) = trouvees.partition { it !is Specialite }
    return (enTete + princeps + specialites).distinct()
        .filterNot { it is Specialite && it.cis in generiques }
        .take(MAX_RESULTATS)
}

/** Les CIS des génériques de laboratoire de la dénomination commune (voir [estGeneriqueDeLaboratoire]). */
private fun BaseMedicaments.generiquesDeLaboratoire(d: DenominationCommune): List<String> =
    specialitesDeLaDenominationCommune(d.cle).filter { d.estGeneriqueDeLaboratoire(it, synonymes(it.cis)) }.map { it.cis }

/**
 * Une spécialité de cette dénomination commune est un générique de laboratoire quand son nom commence par le nom d'une de
 * ses substances (« Paracetamol Arrow 1 g ») ou par un de leurs [synonymes] (« Aspirine Upsa 500 mg », l'aspirine étant
 * l'acide acétylsalicylique) ; sinon c'est une marque (Doliprane, Aspro). Même règle dans la recherche et après un scan.
 */
internal fun DenominationCommune.estGeneriqueDeLaboratoire(s: Specialite, synonymes: List<String>): Boolean =
    (substances + synonymes.map(::normaliser)).any { nomCommencePar(s, it) }

/** Le nom de la spécialité commence par ces mots [debut], déjà normalisés. */
private fun nomCommencePar(s: Specialite, debut: String): Boolean =
    debut.isNotEmpty() && (normaliser(nomDeLaDenomination(s.denomination)) + " ").startsWith("$debut ")

/** Toutes les entrées qui correspondent au texte, dans l'ordre de [rechercher]. */
private fun BaseMedicaments.trouver(texte: String): List<EntreeMedicament> {
    val mots = normaliser(texte).split(' ').filter { it.isNotEmpty() }
    val premier = mots.firstOrNull()?.takeIf { it.length >= 2 } ?: return emptyList()
    val groupes = groupesParSubstance(premier)
    val denominations = denominationsCommunesParSubstance(premier)
    // trouvée par son nom, une entrée ne se montre pas aussi par un synonyme
    val parSubstance = (groupes + groupesParSynonyme(premier).filter { g -> groupes.none { it.code == g.code } }).sortedBy { it.libelleCourt } +
        (denominations + denominationsCommunesParSynonyme(premier).filter { d -> denominations.none { it.cle == d.cle } })
            .sortedBy { it.libelleCourt } +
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
 * d'abord, et une dénomination commune ses spécialités, de chaque laboratoire : on cherche la boîte qu'on a en main,
 * jamais un groupe. Rien n'est coupé sans le dire : [PageSpecialites.encore]
 * annonce les suivantes. Un groupe n'est ouvert que si la page en a besoin.
 */
fun BaseMedicaments.rechercherSpecialites(texte: String, nombre: Int = MAX_RESULTATS): PageSpecialites {
    val trouvees = trouver(texte).asSequence().flatMap { entree ->
        when (entree) {
            is Specialite -> listOf(entree)
            is GroupeGenerique -> membres(entree.code).sortedWith(compareBy({ !it.princeps }, { it.specialite.libelleCourt })).map { it.specialite }
            is DenominationCommune -> specialitesDeLaDenominationCommune(entree.cle).sortedBy { it.libelleCourt }
        }
    }.distinct().take(nombre + 1).toList()
    return PageSpecialites(trouvees.take(nombre), trouvees.size > nombre)
}

/** L'entrée rattachée, relue dans la base du moment ; null pour une ligne libre ou une entrée disparue (ADR 0012). */
fun BaseMedicaments.lire(rattachement: Rattachement?): EntreeMedicament? = when (rattachement) {
    is Rattachement.Specialite -> specialite(rattachement.code)
    is Rattachement.GroupeGenerique -> groupe(rattachement.code)
    is Rattachement.DenominationCommune -> denominationCommune(rattachement.code)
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

/**
 * Les substances et dosages d'un nom de groupe ANSM, sans sel : « ATORVASTATINE CALCIQUE TRIHYDRATEE équivalant à 10 mg
 * ATORVASTATINE » devient « ATORVASTATINE 10 mg ». Pour chaque « équivalant à », on garde ce qui suit et on retire le sel qui
 * précède, jusqu'à la substance précédente qui a son dosage. Le nom de chaque substance, ce qui précède son dosage, perd son
 * sel par [separerSel], la même fonction que pour les dénominations communes ; les mots de sel ou d'hydratation qui
 * traînent ailleurs ([estUnMotDeSel]) tombent aussi. Propre aux libellés de groupe : tout ce qu'ils écrivent en capitales
 * entre parenthèses est un qualificatif du nom (« (CHLORHYDRATE DE) », « (SALMINE SYNTHETIQUE) ») et disparaît.
 */
internal fun sansSel(nom: String): String {
    var n = PARENTHESE_EN_CAPITALES.replace(nom.trim().trimEnd(',').trim(), "")
    while (true) {
        val equivalant = EQUIVALANT.find(n) ?: break
        val avant = n.substring(0, equivalant.range.first).split(" + ").dropLastWhile { c -> c.none(Char::isDigit) }
        n = (avant + n.substring(equivalant.range.last + 1)).joinToString(" + ")
    }
    return n.split(" + ").joinToString(" + ") { composant ->
        val c = composant.trim()
        val dosageEnTete = DOSAGE_EN_TETE.matchEntire(c)
        val mots = (if (dosageEnTete != null) "${dosageEnTete.groupValues[2]} ${dosageEnTete.groupValues[1]}" else c)
            .split(' ').filter { it.isNotEmpty() }
        val nomSeul = mots.takeWhile { mot -> !mot.first().isDigit() }
        (separerSel(nomSeul.joinToString(" ")).nom.split(' ') + mots.drop(nomSeul.size))
            .filter { it.isNotEmpty() }
            .filterIndexed { i, mot -> i == 0 || !estUnMotDeSel(mot) }
            .joinToString(" ")
    }
}

private val EQUIVALANT = Regex("""\s*(?<![\p{L}])[ÉéEe]quival[ae]n?t?(?:\s+à)?\s+""")
private val PARENTHESE_EN_CAPITALES = Regex("""\s*\((?=[^)]*\p{Lu})[^()\p{Ll}\d]*\)""")
private val DOSAGE_EN_TETE = Regex("""^(\d[\d,.]*\s*\S+)\s+(\p{Lu}[\p{Lu} \-]*)$""")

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
 * Deux rattachements désignent le même médicament (GLOSSARY.md, Doublon) s'ils sont égaux, s'ils tombent dans le même
 * groupe générique (une spécialité et son groupe, ou deux spécialités du même groupe), ou dans la même dénomination
 * commune (une spécialité et sa dénomination commune, ou deux spécialités de la même). Une marque et son générique comptent ensemble.
 */
fun BaseMedicaments.memeMedicament(a: Rattachement, b: Rattachement): Boolean {
    if (a == b) return true
    if (memeValeur(codeGroupe(a)) { codeGroupe(b) }) return true
    return memeValeur(cleDenomination(a)) { cleDenomination(b) }
}

/** La seconde valeur n'est lue que si la première existe : chaque lecture peut interroger la base. */
private inline fun memeValeur(premiere: String?, seconde: () -> String?): Boolean = premiere != null && premiere == seconde()

/** Le groupe générique dans lequel tombe le rattachement, null s'il n'est dans aucun groupe. */
private fun BaseMedicaments.codeGroupe(r: Rattachement): String? = when (r) {
    is Rattachement.GroupeGenerique -> r.code
    is Rattachement.Specialite -> groupeDeLaSpecialite(r.code)?.code
    is Rattachement.DenominationCommune -> null
}

/** La dénomination commune dans laquelle tombe le rattachement, null s'il n'est dans aucune. */
private fun BaseMedicaments.cleDenomination(r: Rattachement): String? = when (r) {
    is Rattachement.DenominationCommune -> r.code
    is Rattachement.Specialite -> denominationCommuneDeLaSpecialite(r.code)?.cle
    is Rattachement.GroupeGenerique -> null
}
