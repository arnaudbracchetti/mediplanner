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
 * Les substituables servent à reconnaître une ligne à l'entrée d'une boîte ; la saisie d'une ligne propose [choix].
 */
data class ProduitReconnu(
    val presentation: Presentation,
    val specialite: Specialite,
    val groupe: GroupeGenerique?,
    val substituables: List<Specialite>,
    val princeps: List<Specialite>,
) {
    val produit: Produit
        get() = Produit(presentation.cip13, specialite.libelleCourt, presentation.conditionnement, presentation.unites)

    /** Les substituables dont le libellé contient un mot commençant par chaque mot de [filtre], sans casse ni accents. */
    fun substituables(filtre: String): List<Specialite> = substituables.filter { correspond(it, filtre) }

    /**
     * Pour la saisie d'une ligne après un scan : ce qu'on peut choisir comme nom écrit sur l'ordonnance, filtré comme
     * [substituables]. D'abord le groupe générique (le nom sans laboratoire), puis les princeps. Les génériques de
     * laboratoire, y compris la spécialité scannée, sont masqués tant que le groupe correspond au filtre : ils
     * n'apparaissent qu'en tapant le nom du laboratoire. Sans groupe, la seule spécialité du produit.
     */
    fun choix(filtre: String): List<EntreeMedicament> {
        if (groupe == null) return substituables(filtre)
        val sansLaboratoire = listOf(groupe) + princeps
        val generiques = substituables.filter { it !in princeps }.takeUnless { correspond(groupe, filtre) }.orEmpty()
        return (sansLaboratoire + generiques).filter { correspond(it, filtre) }
    }

    /** Le choix présélectionné : le groupe générique pour une boîte de générique, la spécialité scannée pour une marque ou sans groupe. */
    val preselection: EntreeMedicament
        get() = groupe?.takeIf { specialite !in princeps } ?: specialite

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
    return ProduitReconnu(presentation, specialite, groupe, substituables, princeps)
}
