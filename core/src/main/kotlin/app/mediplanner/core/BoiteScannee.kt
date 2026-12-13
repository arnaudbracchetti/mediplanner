package app.mediplanner.core

/**
 * Médicament réellement délivré (GLOSSARY.md, Produit), tel que copié depuis la base médicaments
 * au moment du scan (ADR 0005) : il ne dépend plus de la base ensuite.
 */
data class Produit(val cip13: String, val nom: String, val conditionnement: String, val unitesParBoite: Int?)

/**
 * Une boîte scannée, lue dans la base médicaments. [substituables] : la spécialité de la boîte,
 * puis le princeps, puis les autres membres de son groupe générique ; la seule spécialité de la boîte
 * quand elle n'a pas de groupe. [princeps] : la spécialité de référence du groupe, si la base la connaît.
 */
data class BoiteScannee(
    val presentation: Presentation,
    val specialite: Specialite,
    val groupe: GroupeGenerique?,
    val substituables: List<Specialite>,
    val princeps: Specialite?,
) {
    val produit: Produit
        get() = Produit(presentation.cip13, specialite.libelleCourt, presentation.conditionnement, presentation.unites)

    /** Les substituables dont le libellé contient un mot commençant par chaque mot de [filtre], sans casse ni accents. */
    fun substituables(filtre: String): List<Specialite> {
        val mots = normaliser(filtre).split(' ').filter { it.isNotEmpty() }
        return substituables.filter { s -> " ${normaliser(s.libelleCourt)}".let { libelle -> mots.all { " $it" in libelle } } }
    }
}

/** La boîte de ce CIP13 ; null si le CIP13 est absent de la base, ou si sa spécialité a disparu. */
fun BaseMedicaments.lireBoite(cip13: String): BoiteScannee? {
    val presentation = presentation(cip13) ?: return null
    val specialite = specialite(presentation.cis) ?: return null
    val groupe = groupeDeLaSpecialite(specialite.cis)
    val membres = groupe?.let { membres(it.code) }.orEmpty()
    val princeps = membres.firstOrNull { it.princeps }?.specialite
    val autres = membres.map { it.specialite }.filter { it != specialite && it != princeps }.sortedBy { it.libelleCourt }
    val substituables = (listOf(specialite) + listOfNotNull(princeps) + autres).distinct()
    return BoiteScannee(presentation, specialite, groupe, substituables, princeps)
}
