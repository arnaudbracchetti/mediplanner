package app.mediplanner.basemedicaments

import app.mediplanner.core.UniteLigne
import app.mediplanner.core.normaliser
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
)

/**
 * Une dénomination commune calculée (ADR 0018) : [cle], la composition normalisée qui l'identifie d'une base à l'autre ;
 * [libelle], en substances et dosages sans sel ni forme ; [recherche], les noms de ses substances normalisés ;
 * [cis], ses spécialités membres.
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
 * Une spécialité sans unité de ligne, à plusieurs éléments, ou dont un dosage ne s'interprète pas n'entre dans aucune.
 * Une composition qui a un groupe générique, celle d'une des [specialitesGroupees], n'a pas de dénomination commune :
 * une importation parallèle hors groupe reste sans elle.
 * [references] : la `reference_dosage` de chaque élément (CIS, numéro d'élément), pour un dosage écrit sans « pour ».
 */
internal fun denominationsCommunes(
    specialites: List<Pair<String, String>>,
    specialitesGroupees: List<Pair<String, String>>,
    composants: List<ComposantLu>,
    references: Map<Pair<String, String>, String?>,
): List<DenominationCommune> {
    val parCis = composants.groupBy { it.cis }
    fun compositions(liste: List<Pair<String, String>>) = liste.mapNotNull { (cis, denomination) ->
        val unite = uniteDepuisForme(denomination.substringAfterLast(", ", "")) ?: return@mapNotNull null
        val substances = substances(parCis[cis].orEmpty(), references) ?: return@mapNotNull null
        Composition(cis, unite, substances)
    }
    val avecGroupe = compositions(specialitesGroupees).mapTo(mutableSetOf()) { it.cle }
    return compositions(specialites).filter { it.cle !in avecGroupe }.groupBy { it.cle }
        .map { (cle, membres) ->
            // Le libellé suit l'ordre des composants de la spécialité de plus petit CIS : un choix fixe, sans effet sur la clé.
            val modele = membres.minBy { it.cis }.substances.sortedBy { it.ordre }
            DenominationCommune(
                cle = cle,
                libelle = modele.joinToString(" + ") { "${it.nom} ${affichage(it.dosage)}" }.replaceFirstChar { it.uppercase() },
                unite = membres.first().unite,
                recherche = normaliser(modele.joinToString(" ") { it.nom }),
                cis = membres.map { it.cis }.sorted(),
            )
        }
        .sortedBy { it.cle }
}

private class Composition(val cis: String, val unite: UniteLigne, val substances: List<SubstanceDosee>) {
    val cle: String = substances.map { "${it.nomCle} ${it.dosage.valeur.texte()} ${it.dosage.unite}" }.sorted()
        .joinToString(" + ") + " / " + unite.name.lowercase()
}

/**
 * Une substance de la composition : [nomCle] pour la clé (voir [nomCle]), [nom] sans sel, pour l'affichage.
 */
private class SubstanceDosee(val nomCle: String, val nom: String, val dosage: Dosage, val ordre: Int)

/** Un dosage unitaire ramené à une forme unique : une masse en mg, ou des UI. */
private data class Dosage(val valeur: BigDecimal, val unite: String)

/**
 * Les substances dosées d'une spécialité, null si on ne peut pas les interpréter sûrement. Les composants d'un même
 * [ComposantLu.ordre] décrivent une substance : sa substance active, et sa fraction active s'il y en a une, dont le
 * dosage est alors retenu (deux sels d'une même molécule au même dosage actif se réunissent).
 */
private fun substances(composants: List<ComposantLu>, references: Map<Pair<String, String>, String?>): List<SubstanceDosee>? {
    if (composants.isEmpty() || composants.map { it.element }.distinct().size != 1) return null
    return composants.groupBy { it.ordre }.map { (ordre, liees) ->
        val active = liees.filter { it.nature == Tables.NATURE_SUBSTANCE_ACTIVE }.singleOrNull() ?: return null
        val fractions = liees.filter { it.nature == Tables.NATURE_FRACTION_ACTIVE }
        if (fractions.size > 1) return null
        val retenu = fractions.singleOrNull() ?: active
        val nom = retenu.substance ?: return null
        val dosage = dosageUnitaire(retenu.dosage, references[retenu.cis to retenu.element]) ?: return null
        SubstanceDosee(nomCle(nom), nomSansSel(nom), dosage, ordre?.toIntOrNull() ?: return null)
    }
}

/**
 * Le nom d'une substance dans la clé : tel qu'écrit dans la base, normalisé, ses mots triés. « acide acétylsalicylique »
 * et « acétylsalicylique (acide) » se réunissent ; deux sels ou deux hydratations restent distincts.
 */
private fun nomCle(nom: String): String = normaliser(nom).split(' ').sorted().joinToString(" ")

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

private const val SELS = "chlorhydrate|dichlorhydrate|bromhydrate|sulfate|hydrogénosulfate|phosphate|maléate|fumarate|" +
    "tartrate|mésilate|bésilate|citrate|succinate|tosilate"

private val SEL_ENTRE_PARENTHESES = Regex("""^([^()]+?) \((?:$SELS) (?:de|d')\).*$""")
private val SEL_EN_TETE = Regex("""^(?:$SELS) (?:de |d')(.+)$""")
private val ACIDE_ENTRE_PARENTHESES = Regex("""^([^()]+?) \(acide\)$""")

/** Mots qui disent la forme du sel ou son hydratation, retirés en fin de nom. */
private val QUALIFICATIFS = setOf(
    "anhydre", "hydraté", "hémihydraté", "monohydraté", "dihydraté", "trihydraté", "sesquihydraté",
    "sodique", "potassique", "calcique", "magnésique", "base",
)

/**
 * Le nom d'une substance sans son sel ni son hydratation, pour le libellé : « codéine (phosphate de) hémihydraté »,
 * « phosphate de codéine » et « lévothyroxine sodique » deviennent « codéine » et « lévothyroxine ».
 * Les esters (propionate de fluticasone) sont gardés : ce sont d'autres médicaments.
 */
internal fun nomSansSel(nom: String): String {
    var n = nom.trim()
    ACIDE_ENTRE_PARENTHESES.matchEntire(n)?.let { n = "acide ${it.groupValues[1]}" }
    SEL_ENTRE_PARENTHESES.matchEntire(n)?.let { n = it.groupValues[1] }
    SEL_EN_TETE.matchEntire(n)?.let { n = it.groupValues[1] }
    val mots = n.split(' ').toMutableList()
    while (mots.size > 1 && mots.last() in QUALIFICATIFS) mots.removeAt(mots.lastIndex)
    return mots.joinToString(" ")
}
