package app.mediplanner.core

import kotlinx.datetime.LocalDate

@JvmInline
value class LigneId(val valeur: String)

/**
 * Ce que vaut « 1 » dans la posologie d'une ligne, avec le pas des boutons + et −.
 */
enum class UniteLigne(val libelle: String, val pas: Quantite) {
    COMPRIME("comprimé", Quantite.DEMI),
    GELULE("gélule", Quantite.unites(1)),
    SACHET("sachet", Quantite.DEMI),
    ML("ml", Quantite.DEMI),
    GOUTTE("goutte", Quantite.unites(1)),
    PULVERISATION("pulvérisation", Quantite.unites(1)),
    DOSE("dose", Quantite.unites(1)),
    APPLICATION("application", Quantite.unites(1)),
    AUTRE("autre", Quantite.unites(1)),
}

/**
 * Lien facultatif vers la base médicaments (ADR 0012) : seul l'identifiant est gardé.
 * Une ligne sans rattachement est une ligne libre.
 */
sealed interface Rattachement {
    val code: String

    data class Specialite(override val code: String) : Rattachement
    data class GroupeGenerique(override val code: String) : Rattachement
}

/** Jours où une ligne se prend. Seul « tous les jours » se saisit pour l'instant. */
sealed interface Rythme {
    data object TousLesJours : Rythme
}

/** Dose prise à chaque moment, en unités de ligne. Un moment absent vaut 0. */
data class Posologie(private val doses: Map<Moment, Quantite>) {
    fun dose(moment: Moment): Quantite = doses[moment] ?: Quantite.ZERO

    /** Les moments où la dose n'est pas nulle, dans l'ordre de la journée. */
    val moments: List<Moment> get() = Moment.entries.filter { !dose(it).estZero }

    val estVide: Boolean get() = moments.isEmpty()

    companion object {
        fun de(vararg doses: Pair<Moment, Quantite>) = Posologie(doses.toMap())
    }
}

/** Un médicament tel qu'écrit sur l'ordonnance, avec sa posologie et son rythme. */
data class LigneOrdonnance(
    val id: LigneId,
    val libelle: String,
    val unite: UniteLigne,
    val posologie: Posologie,
    val rythme: Rythme = Rythme.TousLesJours,
    val rattachement: Rattachement? = null,
    val retireeLe: LocalDate? = null,
) {
    val estLibre: Boolean get() = rattachement == null
    val estRetiree: Boolean get() = retireeLe != null
}
