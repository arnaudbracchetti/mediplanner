package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

@JvmInline
value class LigneId(val valeur: String)

/**
 * Ce que vaut « 1 » dans la posologie d'une ligne (ticket #11) : [pas] des boutons + et −,
 * [finesse] des valeurs du choix fin (quarts pour le comprimé seulement) et [maximum] de la dose d'un moment.
 */
enum class UniteLigne(val libelle: String, val pas: Quantite, val finesse: Quantite, val maximum: Quantite) {
    COMPRIME("comprimé", Quantite.DEMI, Quantite.QUART, Quantite.unites(4)),
    GELULE("gélule", Quantite.unites(1), Quantite.unites(1), Quantite.unites(6)),
    SACHET("sachet", Quantite.DEMI, Quantite.DEMI, Quantite.unites(4)),
    ML("ml", Quantite.DEMI, Quantite.DEMI, Quantite.unites(20)),
    GOUTTE("goutte", Quantite.unites(1), Quantite.unites(1), Quantite.unites(40)),
    PULVERISATION("pulvérisation", Quantite.unites(1), Quantite.unites(1), Quantite.unites(6)),
    DOSE("dose", Quantite.unites(1), Quantite.unites(1), Quantite.unites(6)),
    APPLICATION("application", Quantite.unites(1), Quantite.unites(1), Quantite.unites(4)),
    AUTRE("autre", Quantite.unites(1), Quantite.unites(1), Quantite.unites(10)),
    ;

    /** La valeur du choix fin juste en dessous de [q] (ou égale), sans dépasser le maximum. */
    fun arrondir(q: Quantite): Quantite =
        minOf(maximum, Quantite.milliemes(q.milliemes / finesse.milliemes * finesse.milliemes))

    /** Un pas de plus reste sous le maximum. */
    fun peutPlus(q: Quantite): Boolean = q + pas <= maximum

    /** Un pas de moins laisse encore une dose. */
    fun peutMoins(q: Quantite): Boolean = q > pas

    /** [q] un pas plus haut, ou [q] si le maximum serait dépassé. */
    fun plusUnPas(q: Quantite): Quantite = if (peutPlus(q)) q + pas else q

    /** [q] un pas plus bas, ou [q] s'il ne resterait rien : la dose d'une prise n'est jamais nulle. */
    fun moinsUnPas(q: Quantite): Quantite = if (peutMoins(q)) q - pas else q

    /** Les valeurs du choix fin, de 0 au maximum. */
    val valeurs: List<Quantite>
        get() = generateSequence(Quantite.ZERO) { it + finesse }.takeWhile { it <= maximum }.toList()
}

/**
 * Lien facultatif vers la base médicaments (ADR 0012) : seul l'identifiant est gardé.
 * Une ligne sans rattachement est une ligne libre.
 */
sealed interface Rattachement {
    val code: String

    data class Specialite(override val code: String) : Rattachement
    data class GroupeGenerique(override val code: String) : Rattachement

    /** Rattachement à une dénomination commune, identifiée par sa clé de composition (ADR 0018). */
    data class DenominationCommune(override val code: String) : Rattachement
}

/**
 * Délai à laisser entre deux prises d'une ligne « si besoin », tel qu'écrit sur l'ordonnance, en heures entières.
 * Il informe seulement : aucune prise n'est bloquée.
 */
@JvmInline
value class DelaiEntrePrises(val heures: Int) {
    init {
        require(heures in 1..MAXIMUM) { "Un délai entre deux prises va de 1 h à $MAXIMUM h" }
    }

    companion object {
        const val MAXIMUM = 24
    }
}

/** L'heure où le délai est passé après cette [prise], à la minute : les secondes de la prise ne comptent pas. */
fun DelaiEntrePrises.finApres(prise: LocalDateTime): LocalDateTime = aLaMinute(minutes(prise) + heures * 60)

/** Jours où une ligne se prend (v1). Type fermé : les rythmes v2 (tous les X jours, paliers) viendront s'y ajouter. */
sealed interface Rythme {
    data object TousLesJours : Rythme

    /** Certains jours de la semaine, au moins un. */
    data class CertainsJours(val jours: Set<DayOfWeek>) : Rythme {
        init {
            require(jours.isNotEmpty()) { "Certains jours sans jour" }
        }
    }

    /**
     * À la demande, sans moment ni heure : [parPrise] est la dose de chaque prise, en unités de ligne ;
     * [delai] à laisser entre deux prises, null si l'ordonnance n'en donne pas.
     */
    data class SiBesoin(val parPrise: Quantite, val delai: DelaiEntrePrises? = null) : Rythme {
        init {
            require(!parPrise.estZero) { "Si besoin sans dose" }
        }
    }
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

/** Ce que compte le seuil minimum d'une ligne « si besoin » : des unités de ligne, ou des boîtes. */
enum class UniteSeuil { UNITES, BOITES }

/** Seuil minimum facultatif d'une ligne « si besoin » : sous lui, elle est en stock bas. [valeur] au moins 1. */
data class SeuilMinimum(val valeur: Int, val unite: UniteSeuil) {
    init {
        require(valeur >= 1) { "Un seuil minimum compte au moins 1" }
    }
}

/**
 * Un médicament tel qu'écrit sur l'ordonnance, avec sa posologie et son rythme.
 * [reprend] : pour une ligne reprise, la ligne de l'ordonnance remplacée qu'elle reprend (ADR 0014).
 * [seuilMinimum] : seulement pour une ligne « si besoin ».
 */
data class LigneOrdonnance(
    val id: LigneId,
    val libelle: String,
    val unite: UniteLigne,
    val posologie: Posologie,
    val rythme: Rythme = Rythme.TousLesJours,
    val rattachement: Rattachement? = null,
    val retireeLe: LocalDate? = null,
    val reprend: LigneId? = null,
    val seuilMinimum: SeuilMinimum? = null,
) {
    init {
        require(rythme !is Rythme.SiBesoin || posologie.estVide) { "Ligne si besoin avec des moments" }
        require(seuilMinimum == null || rythme is Rythme.SiBesoin) { "Seuil minimum hors si besoin" }
    }

    val estLibre: Boolean get() = rattachement == null
    val estRetiree: Boolean get() = retireeLe != null

    /**
     * Consommation d'une semaine, en unités de ligne : la somme des doses par moment, fois le nombre de jours de prise par semaine.
     * `conso_jour` du PRD (§8.1) en est le septième ; le garder entier sur la semaine évite tout arrondi. 0 pour un « si besoin ».
     */
    val consoParSemaine: Quantite
        get() {
            val jours = when (rythme) {
                Rythme.TousLesJours -> 7
                is Rythme.CertainsJours -> rythme.jours.size
                is Rythme.SiBesoin -> 0
            }
            return Moment.entries.fold(Quantite.ZERO) { somme, m -> somme + posologie.dose(m) } * jours
        }
}

/** Deux libellés désignent le même médicament : casse et espaces ignorés. */
internal fun memeLibelle(a: String, b: String) = espacesReduits(a) == espacesReduits(b)

private fun espacesReduits(libelle: String) = libelle.trim().lowercase().split(Regex("\\s+")).joinToString(" ")
