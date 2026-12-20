package app.mediplanner.basemedicaments

import app.mediplanner.core.UniteLigne
import app.mediplanner.core.normaliser
import app.mediplanner.core.separerSel
import app.mediplanner.core.uniteDepuisForme
import java.math.BigDecimal

/** Un composant d'une spécialité, tel que le jeu ANSM le décrit. */
internal class ComposantLu(
    val cis: String,
    val element: String,
    val substance: String?,
    val nature: String,
    val dosage: String?,
    val ordre: String?,
    val codeSubstance: String? = null,
)

/**
 * Une dénomination commune calculée (ADR 0018) : [cle], la forme normalisée de son libellé et de son unité, qui
 * l'identifie d'une base à l'autre ; [libelle], en substances et dosages sans forme, le sel affiché seulement s'il la
 * distingue d'une autre ; [recherche], les noms de ses substances sans sel, normalisés ; [cis], ses spécialités membres.
 */
internal class DenominationCommune(
    val cle: String,
    val libelle: String,
    val unite: UniteLigne,
    val recherche: String,
    val cis: List<String>,
)

/**
 * Réunit sous une dénomination commune les [specialites] (CIS et dénomination) de même composition et de même unité
 * de ligne. Seules comptent celles que l'appelant a déjà retenues : commercialisées et hors de tout groupe générique.
 * Une composition, c'est pour chaque substance la quantité d'une même entité : le dosage que la boîte écrit est celui du
 * sel (sulfate de morphine 10 mg) ou de la base (morphine 10 mg), et ce ne sont pas les mêmes quantités de molécule.
 * Dosée en sel, la substance garde donc son sel dans la clé (`morphine sulfate 10 mg / gelule`) ; dosée en base, non
 * (`morphine 10 mg / gelule`). Le libellé n'affiche le sel que s'il distingue, quand sans lui une autre dénomination
 * commune aurait le même libellé et la même unité (« Morphine (sulfate) 10 mg » à côté de « Morphine 10 mg ») ; sinon il
 * s'écrit comme sur l'ordonnance (« Lévothyroxine 88 µg »). Seules l'hydratation et la façon d'écrire le sel
 * (« sulfate de morphine », « morphine (sulfate de) ») ne comptent pas : deux compositions de même clé forment une seule
 * dénomination commune.
 * Une spécialité sans unité de ligne, à plusieurs éléments (une boîte qui associe deux sortes de comprimés), ou dont un
 * dosage ne s'interprète pas n'entre dans aucune.
 * Une composition qui a un groupe générique, celle d'une des [specialitesGroupees] (même sel ou même base, même dosage),
 * n'a pas de dénomination commune : une importation parallèle hors groupe reste sans elle.
 * [references] : la `reference_dosage` de chaque élément (CIS, numéro d'élément), pour un dosage écrit sans « pour ».
 */
internal fun denominationsCommunes(
    specialites: List<Pair<String, String>>,
    specialitesGroupees: List<Pair<String, String>>,
    composants: List<ComposantLu>,
    references: Map<Pair<String, String>, String?>,
): DenominationsCalculees {
    val parCis = composants.groupBy { it.cis }
    val illisibles = mutableListOf<String>()
    var lues = 0
    fun compositions(liste: List<Pair<String, String>>, compter: Boolean) = liste.mapNotNull { (cis, denomination) ->
        val unite = uniteDepuisForme(denomination.substringAfterLast(", ", "")) ?: return@mapNotNull null
        val lecture = substances(parCis[cis].orEmpty(), references, dosagesEcrits(denomination))
        if (compter && lecture != Lecture.Ecartee) {
            lues++
            if (lecture == Lecture.DosageIllisible) illisibles += cis
        }
        (lecture as? Lecture.Lue)?.let { Composition(cis, unite, it.substances) }
    }
    val avecGroupe = compositions(specialitesGroupees, compter = false).mapTo(mutableSetOf()) { it.cle }
    val membres = compositions(specialites, compter = true).filter { it.cle !in avecGroupe }.groupBy { it.cle }
    // Le libellé suit l'ordre des composants de la spécialité de plus petit CIS : un choix fixe, sans effet sur la clé.
    val modeles = membres.mapValues { (_, m) -> m.minBy { it.cis }.substances.sortedBy { it.ordre } }
    fun libelle(cle: String, avecSel: Boolean) = modeles.getValue(cle)
        .joinToString(" + ") { "${if (avecSel) it.nomAffiche else it.nom} ${affichage(it.dosage)}" }
        .replaceFirstChar { it.uppercase() }
    fun unite(cle: String) = membres.getValue(cle).first().unite
    // Le sel ne s'affiche que s'il distingue : sans lui, une autre dénomination commune aurait le même libellé et la même unité.
    val ambigues = membres.keys.groupBy { libelle(it, avecSel = false) to unite(it) }.values.filter { it.size > 1 }.flatten().toSet()
    val denominations = membres.keys.sorted().map { cle ->
        DenominationCommune(
            cle = cle,
            libelle = libelle(cle, avecSel = cle in ambigues),
            unite = unite(cle),
            recherche = normaliser(modeles.getValue(cle).joinToString(" ") { it.nom }),
            cis = membres.getValue(cle).map { it.cis }.sorted(),
        )
    }
    return DenominationsCalculees(denominations, lues, illisibles.sorted())
}

/**
 * Ce que rend [denominationsCommunes] : les [denominations], et de quoi surveiller le format des dosages. [lues] : les
 * spécialités hors groupe qui ont une unité de ligne et un seul élément, dont on a lu les dosages ; [dosagesIllisibles] :
 * celles d'entre elles écartées parce qu'un dosage ne s'interprète pas (leurs CIS).
 */
internal class DenominationsCalculees(
    val denominations: List<DenominationCommune>,
    val lues: Int,
    val dosagesIllisibles: List<String>,
)

/** La lecture des substances d'une spécialité. */
private sealed interface Lecture {
    class Lue(val substances: List<SubstanceDosee>) : Lecture

    /** Un dosage, celui du composant retenu, ne s'interprète pas (absent, unité inconnue, pour 100 ml). */
    data object DosageIllisible : Lecture

    /** Une composition qu'on ne sait pas lire sûrement : plusieurs éléments, plusieurs fractions actives, sans nom. */
    data object Ecartee : Lecture
}

/**
 * La clé : les noms, sel compris pour une substance dosée en sel (comme le libellé quand il l'affiche), normalisés et
 * leurs mots triés, les dosages ramenés en mg ou en UI, les substances triées, puis l'unité. Deux compositions de même
 * clé forment une seule dénomination commune ; deux de même libellé affiché ont la même clé.
 */
private class Composition(val cis: String, val unite: UniteLigne, val substances: List<SubstanceDosee>) {
    val cle: String = substances.map { "${nomCle(it.nomAffiche)} ${it.dosage.valeur.texte()} ${it.dosage.unite}" }.sorted()
        .joinToString(" + ") + " / " + unite.name.lowercase()
}

/**
 * Une substance de la composition : [nom] sans sel ni hydratation, son [dosage] tel que la boîte l'écrit, et [sel] quand
 * ce dosage est celui d'un sel. [nomAffiche] garde alors le sel (« morphine (sulfate) ») : 10 mg de sulfate de morphine
 * ne sont pas 10 mg de morphine. La clé le garde toujours, le libellé seulement s'il distingue.
 */
private class SubstanceDosee(val nom: String, val sel: String?, val dosage: Dosage, val ordre: Int) {
    val nomAffiche: String get() = if (sel == null) nom else "$nom ($sel)"
}

/** Un dosage unitaire ramené à une forme unique : une masse en mg, ou des UI. */
private class Dosage(valeur: BigDecimal, val unite: String) {
    val valeur: BigDecimal = valeur.stripTrailingZeros()
    override fun equals(other: Any?) = other is Dosage && other.unite == unite && other.valeur.compareTo(valeur) == 0
    override fun hashCode() = 31 * valeur.hashCode() + unite.hashCode()
}

/**
 * Les substances dosées d'une spécialité, ou pourquoi on ne peut pas les interpréter sûrement. Les composants d'un même
 * [ComposantLu.ordre] décrivent une substance : sa substance active, et sa fraction active s'il y en a une.
 * Le composant retenu, son nom, son sel s'il en a un, et son dosage, est celui dont la boîte et l'ordonnance écrivent le dosage, lu
 * dans les [dosagesEcrits] de la dénomination : la substance active (Lévothyrox 88 µg, lévothyroxine sodique), ou la
 * fraction active (Kardégic 75 mg, acide acétylsalicylique, et non DL-lysine (acétylsalicylate de) 135 mg). Si elle
 * écrit les deux, ou aucun, la fraction active s'il y en a une : elle porte le nom de la molécule.
 */
private fun substances(
    composants: List<ComposantLu>,
    references: Map<Pair<String, String>, String?>,
    dosagesEcrits: Set<Dosage>,
): Lecture {
    if (composants.isEmpty() || composants.map { it.element }.distinct().size != 1) return Lecture.Ecartee
    return Lecture.Lue(composants.groupBy { it.ordre }.map { (ordre, liees) ->
        val active = liees.filter { it.nature == Tables.NATURE_SUBSTANCE_ACTIVE }.singleOrNull() ?: return Lecture.Ecartee
        val fractions = liees.filter { it.nature == Tables.NATURE_FRACTION_ACTIVE }
        if (fractions.size > 1) return Lecture.Ecartee
        val fraction = fractions.singleOrNull()
        fun dosageDe(c: ComposantLu?) = c?.let { dosageUnitaire(it.dosage, references[it.cis to it.element]) }
        val dosageActive = dosageDe(active)
        val dosageFraction = dosageDe(fraction)
        val retenu = when {
            dosageFraction != null && dosageFraction in dosagesEcrits -> fraction
            dosageActive != null && dosageActive in dosagesEcrits -> active
            dosageFraction != null -> fraction
            else -> active
        }
        val nom = retenu?.substance ?: return Lecture.Ecartee
        val dosage = (if (retenu === active) dosageActive else dosageFraction) ?: return Lecture.DosageIllisible
        val separe = separerSel(nom)
        SubstanceDosee(separe.nom, separe.sel, dosage, ordre?.toIntOrNull() ?: return Lecture.Ecartee)
    })
}

/**
 * Le nom d'une substance dans la clé : normalisé, ses mots triés. « acide acétylsalicylique » et
 * « acétylsalicylique (acide) » se réunissent.
 */
private fun nomCle(nom: String): String = normaliser(nom).split(' ').sorted().joinToString(" ")

/** Un dosage écrit dans une dénomination : « 88 microgrammes », « 500 mg/30 mg », « 1 g », « 400 UI ». */
private val DOSAGE_ECRIT = Regex("""(?<![\d,.\p{L}])(\d+(?:[ \u00A0]\d{3})*(?:,\d+)?)\s*(mg|g|microgrammes?|µg|μg|UI)(?!\p{L})""")

/** Les dosages qu'écrit la dénomination d'une spécialité, ramenés en mg ou en UI. */
private fun dosagesEcrits(denomination: String): Set<Dosage> =
    DOSAGE_ECRIT.findAll(denomination).mapNotNull { m -> dosage(m.groupValues[1], m.groupValues[2]) }.toSet()

private val DOSAGE = Regex("""^(\d+(?:[ \u00A0]\d{3})*(?:[,.]\d+)?)\s*(\S+)(?:\s+(pour\s.+))?$""")

/** Ce à quoi se rapporte un dosage unitaire : une unité de prise (« pour un comprimé », « pour une gélule »). */
private val REFERENCE_UNITAIRE = Regex("""^pour une? \S""")

/** Facteur vers l'unité de la clé : les masses en mg. */
private val UNITES_DOSAGE = mapOf(
    "mg" to Dosage(BigDecimal.ONE, "mg"),
    "g" to Dosage(BigDecimal(1000), "mg"),
    "microgrammes" to Dosage(BigDecimal("0.001"), "mg"),
    "microgramme" to Dosage(BigDecimal("0.001"), "mg"),
    "µg" to Dosage(BigDecimal("0.001"), "mg"),
    "μg" to Dosage(BigDecimal("0.001"), "mg"),
    "UI" to Dosage(BigDecimal.ONE, "UI"),
)

/**
 * Le dosage d'une unité de prise, null s'il ne s'interprète pas : absent, d'une unité inconnue, ou rapporté à une
 * quantité totale (« pour 100 ml »). Sans « pour », il se rapporte à la [reference] de son élément.
 */
private fun dosageUnitaire(texte: String?, reference: String?): Dosage? {
    val trouve = DOSAGE.matchEntire(texte?.trim() ?: return null) ?: return null
    val (nombre, unite, pour) = trouve.destructured
    if (!REFERENCE_UNITAIRE.containsMatchIn(pour.ifEmpty { reference.orEmpty() }.trim())) return null
    return dosage(nombre, unite)
}

/** Un nombre écrit à la française et son unité, ramenés en mg ou en UI ; null pour une unité inconnue. */
private fun dosage(nombre: String, unite: String): Dosage? {
    val facteur = UNITES_DOSAGE[unite] ?: return null
    val valeur = BigDecimal(nombre.replace(Regex("[ \u00A0]"), "").replace(',', '.'))
    return Dosage(valeur.multiply(facteur.valeur), facteur.unite)
}

private fun BigDecimal.texte(): String = stripTrailingZeros().toPlainString().replace('.', ',')

/** « 1 g », « 500 mg », « 88 µg », « 400 UI » : comme un médecin l'écrit. */
private fun affichage(dosage: Dosage): String = when {
    dosage.unite != "mg" -> "${dosage.valeur.texte()} ${dosage.unite}"
    dosage.valeur >= BigDecimal(1000) -> "${dosage.valeur.divide(BigDecimal(1000)).texte()} g"
    dosage.valeur < BigDecimal.ONE -> "${dosage.valeur.multiply(BigDecimal(1000)).texte()} µg"
    else -> "${dosage.valeur.texte()} mg"
}
