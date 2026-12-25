package app.mediplanner.core

import kotlinx.datetime.LocalDateTime

/**
 * Où en est une prescription « si besoin » : ses [prises] dans l'ordre des heures, dont au moins la dernière, et son [delai]
 * à laisser entre deux, null si l'ordonnance n'en donne pas. Il informe seulement : aucune prise n'est bloquée.
 */
data class SituationSiBesoin(val delai: DelaiEntrePrises?, val prises: List<PriseDeclaree>) {
    /** Null si elle n'a jamais été prise. */
    val derniere: PriseDeclaree? get() = prises.lastOrNull()

    /** L'heure où le délai de la dernière prise est passé, même si elle est déjà derrière ; null sans délai ou sans prise. */
    val fin: LocalDateTime? get() = derniere?.let { delai?.finApres(it.heureReelle) }

    /** Les minutes avant la fin du délai, 0 s'il est passé ou s'il n'y en a pas. */
    fun minutesRestantes(maintenant: LocalDateTime): Int = fin?.let { minutesEntre(maintenant, it).coerceAtLeast(0) } ?: 0

    /** Une prise maintenant serait trop tôt. À l'heure pile, le délai est passé. */
    fun delaiEnCours(maintenant: LocalDateTime): Boolean = minutesRestantes(maintenant) > 0
}

/** Les minutes de [debut] à [fin], comme on les lit à l'heure locale (ADR 0010) : les secondes ne comptent pas. Négatif si [fin] est avant. */
fun minutesEntre(debut: LocalDateTime, fin: LocalDateTime): Int = (minutes(fin) - minutes(debut)).toInt()
