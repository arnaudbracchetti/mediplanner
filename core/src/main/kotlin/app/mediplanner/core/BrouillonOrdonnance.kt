package app.mediplanner.core

import kotlinx.datetime.LocalDate

/**
 * Saisie d'une ordonnance tenue en mémoire tant qu'elle n'est pas validée.
 * L'abandonner ne produit aucun effet : rien n'est écrit avant [Ordonnances.creer].
 */
data class BrouillonOrdonnance(
    val date: LocalDate,
    val prescripteur: String = "",
    val finDeValidite: LocalDate? = null,
    val lignes: List<BrouillonLigne> = emptyList(),
) {
    fun avecDate(date: LocalDate) = copy(date = date)
    fun avecPrescripteur(prescripteur: String) = copy(prescripteur = prescripteur)
    fun avecFinDeValidite(fin: LocalDate?) = copy(finDeValidite = fin)

    fun ajouterLigne(ligne: BrouillonLigne): BrouillonOrdonnance {
        check(ligne.peutAjouter) { "Ligne sans dose" }
        return copy(lignes = lignes + ligne)
    }

    /** Une ordonnance à renouveler a un prescripteur, une fin de validité après sa date, et n'est jamais vide. */
    val peutValider: Boolean
        get() = prescripteur.isNotBlank() &&
            finDeValidite != null && finDeValidite >= date &&
            lignes.isNotEmpty()

    companion object {
        fun nouvelle(aujourdhui: LocalDate) = BrouillonOrdonnance(date = aujourdhui)
    }
}
