package app.mediplanner.core

/**
 * Quantité en virgule fixe au millième (ADR 0009) : 1 comprimé = 1000, un demi = 500.
 * Jamais de Double : les arrondis fausseraient les comparaisons à zéro.
 */
@JvmInline
value class Quantite private constructor(val milliemes: Long) : Comparable<Quantite> {

    operator fun plus(autre: Quantite) = Quantite(milliemes + autre.milliemes)
    operator fun minus(autre: Quantite) = Quantite(milliemes - autre.milliemes)
    operator fun unaryMinus() = Quantite(-milliemes)
    operator fun times(n: Int) = Quantite(milliemes * n)

    /** Produit par un ratio ou une autre quantité, arrondi au millième inférieur (ADR 0009). */
    fun fois(autre: Quantite) = Quantite(milliemes * autre.milliemes / 1000)

    /** Quotient par un ratio non nul, arrondi au millième inférieur (ADR 0009). */
    fun divisePar(autre: Quantite): Quantite {
        require(!autre.estZero) { "Division par zéro" }
        return Quantite(milliemes * 1000 / autre.milliemes)
    }

    override fun compareTo(other: Quantite) = milliemes.compareTo(other.milliemes)

    val estZero: Boolean get() = milliemes == 0L

    /** "1", "½", "1½", "¼", "2¾", "0,333" : arrondi seulement ici, à l'affichage. */
    fun affichage(): String {
        val signe = if (milliemes < 0) "-" else ""
        val absolu = kotlin.math.abs(milliemes)
        val entier = absolu / 1000
        val reste = absolu % 1000
        val corps = when {
            reste == 0L -> "$entier"
            reste in FRACTIONS -> (if (entier == 0L) "" else "$entier") + FRACTIONS.getValue(reste)
            else -> "$entier," + reste.toString().padStart(3, '0').trimEnd('0')
        }
        return signe + corps
    }

    companion object {
        val ZERO = Quantite(0)
        val QUART = Quantite(250)
        val DEMI = Quantite(500)

        /** Fractions écrites comme sur une ordonnance (ticket #11) ; les autres restent en décimal. */
        private val FRACTIONS = mapOf(250L to "¼", 500L to "½", 750L to "¾")

        fun unites(n: Long) = Quantite(n * 1000)
        fun unites(n: Int) = unites(n.toLong())
        fun milliemes(n: Long) = Quantite(n)

        /** Lit "1", "0,5", "2.25" (au plus trois décimales). */
        fun parse(texte: String): Quantite {
            val brut = texte.trim().replace(',', '.')
            val negatif = brut.startsWith("-")
            val parties = brut.removePrefix("-").split('.')
            require(parties.size <= 2) { "Quantité illisible : $texte" }
            val entier = parties[0]
            val decimales = parties.getOrElse(1) { "" }
            require(entier.isNotEmpty() && entier.all(Char::isDigit) && decimales.all(Char::isDigit) && decimales.length <= 3) {
                "Quantité illisible : $texte"
            }
            val valeur = entier.toLong() * 1000 + decimales.padEnd(3, '0').toLong()
            return Quantite(if (negatif) -valeur else valeur)
        }
    }
}
