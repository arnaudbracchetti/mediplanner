package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

enum class UniteDuree { JOURS, MOIS }

/**
 * Durée écrite sur l'ordonnance (« valable 3 mois », « pendant 7 jours »), comptée à partir de sa date :
 * la date de l'ordonnance est le premier jour.
 */
data class Duree(val nombre: Int, val unite: UniteDuree) {
    init {
        require(nombre >= 1) { "Une durée compte au moins une unité" }
    }

    /** 7 jours depuis le 13 décembre : le 19 ; 3 mois : le 12 mars. */
    fun dernierJour(depuis: LocalDate): LocalDate {
        val periode = when (unite) {
            UniteDuree.JOURS -> DatePeriod(days = nombre)
            UniteDuree.MOIS -> DatePeriod(months = nombre)
        }
        return depuis.plus(periode).minus(DatePeriod(days = 1))
    }
}
