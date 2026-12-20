package app.mediplanner.core

/**
 * Ce qui désigne un produit dans le stock, ses équivalences et ses boîtes : son CIP13 quand il en a un, sinon un identifiant
 * interne donné par [Identifiants.produit] (produit hors base, saisi à la main).
 */
@JvmInline
value class ProduitId(val valeur: String)

/**
 * Médicament réellement délivré (GLOSSARY.md, Produit), tel que copié depuis la base médicaments
 * au moment du scan (ADR 0005) : il ne dépend plus de la base ensuite. Un produit que la base ne connaît pas garde le
 * nom et les unités saisis par le patient ; un produit hors base n'a pas de [cip13].
 */
data class Produit(val id: ProduitId, val cip13: String?, val nom: String, val conditionnement: String, val unitesParBoite: Int?) {
    /** Un produit qui a un CIP13 est désigné par lui. */
    constructor(cip13: String, nom: String, conditionnement: String, unitesParBoite: Int?) :
        this(ProduitId(cip13), cip13, nom, conditionnement, unitesParBoite)
}

/**
 * Un produit reconnu dans la base médicaments par son CIP13, au scan. [substituables] : la spécialité du produit,
 * puis le princeps, puis les autres membres de son groupe générique ; la seule spécialité du produit
 * quand elle n'a pas de groupe. [princeps] : les spécialités de référence du groupe (parfois plusieurs, ex. Eupantol et Inipomp).
 * [denomination] : sa dénomination commune, pour une composition sans groupe générique ; [specialitesDeLaDenomination] :
 * les spécialités commercialisées de celle-ci, marques et génériques de laboratoire, triées par libellé court ;
 * [synonymes] : par CIS, les synonymes des substances de ces spécialités, qui distinguent aussi un générique de laboratoire.
 * Les substituables servent à reconnaître une ligne à l'entrée d'une boîte ; la saisie d'une ligne propose [choix].
 */
data class ProduitReconnu(
    val presentation: Presentation,
    val specialite: Specialite,
    val groupe: GroupeGenerique?,
    val substituables: List<Specialite>,
    val princeps: List<Specialite>,
    val denomination: DenominationCommune? = null,
    val specialitesDeLaDenomination: List<Specialite> = emptyList(),
    val synonymes: Map<String, List<String>> = emptyMap(),
) {
    val produit: Produit
        get() = Produit(presentation.cip13, specialite.libelleCourt, presentation.conditionnement, presentation.unites)

    /** Les marques de la dénomination commune (Doliprane, Aspro), sans les génériques de laboratoire (Paracetamol Arrow, Aspirine Upsa). */
    val marques: List<Specialite>
        get() = denomination?.let { d ->
            specialitesDeLaDenomination.filterNot { d.estGeneriqueDeLaboratoire(it, synonymes[it.cis].orEmpty()) }
        }.orEmpty()

    /** Les substituables dont le libellé contient un mot commençant par chaque mot de [filtre], sans casse ni accents. */
    fun substituables(filtre: String): List<Specialite> = substituables.filter { correspond(it, filtre) }

    /**
     * Pour la saisie d'une ligne après un scan : ce qu'on peut choisir comme nom écrit sur l'ordonnance, filtré comme
     * [substituables]. D'abord le nom sans laboratoire (le groupe générique ou la dénomination commune), puis les princeps
     * du groupe ou les marques de la dénomination commune. Les génériques de laboratoire, y compris la spécialité scannée,
     * sont masqués tant que le nom sans laboratoire correspond au filtre : ils n'apparaissent qu'en tapant le nom du
     * laboratoire. Sans groupe ni dénomination commune, la seule spécialité du produit.
     */
    fun choix(filtre: String): List<EntreeMedicament> {
        val sansLaboratoire: EntreeMedicament = groupe ?: denomination ?: return substituables(filtre)
        val references = if (groupe != null) princeps else marques
        val tous = if (groupe != null) substituables else listOf(specialite) + specialitesDeLaDenomination
        val generiques = tous.distinct().filter { it !in references }.takeUnless { correspond(sansLaboratoire, filtre) }.orEmpty()
        return (listOf(sansLaboratoire) + references + generiques).filter { correspond(it, filtre) }
    }

    /**
     * Le choix présélectionné : le nom sans laboratoire (groupe ou dénomination commune) pour une boîte de générique,
     * la spécialité scannée pour une marque ou sans groupe ni dénomination commune.
     */
    val preselection: EntreeMedicament
        get() = groupe?.takeIf { specialite !in princeps } ?: denomination?.takeIf { specialite !in marques } ?: specialite

    private fun correspond(entree: EntreeMedicament, filtre: String): Boolean {
        val mots = normaliser(filtre).split(' ').filter { it.isNotEmpty() }
        return " ${normaliser(entree.libelleCourt)}".let { libelle -> mots.all { " $it" in libelle } }
    }
}

/** Le produit de ce CIP13 ; null si le CIP13 est absent de la base, ou si sa spécialité a disparu. */
fun BaseMedicaments.reconnaitre(cip13: String): ProduitReconnu? {
    val presentation = presentation(cip13) ?: return null
    val specialite = specialite(presentation.cis) ?: return null
    val groupe = groupeDeLaSpecialite(specialite.cis)
    val membres = groupe?.let { membres(it.code) }.orEmpty()
    val princeps = membres.filter { it.princeps }.map { it.specialite }.sortedBy { it.libelleCourt }
    val autres = membres.map { it.specialite }.filter { it != specialite && it !in princeps }.sortedBy { it.libelleCourt }
    val substituables = (listOf(specialite) + princeps + autres).distinct()
    val denomination = if (groupe == null) denominationCommuneDeLaSpecialite(specialite.cis) else null
    val specialitesDeLaDenomination = denomination?.let { specialitesDeLaDenominationCommune(it.cle) }.orEmpty().sortedBy { it.libelleCourt }
    val synonymes = specialitesDeLaDenomination.associate { it.cis to synonymes(it.cis) }
    return ProduitReconnu(presentation, specialite, groupe, substituables, princeps, denomination, specialitesDeLaDenomination, synonymes)
}
