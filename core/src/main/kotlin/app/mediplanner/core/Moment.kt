package app.mediplanner.core

import kotlinx.datetime.LocalTime

/** Créneau global de la journée, auquel l'utilisateur associe une heure murale (ADR 0010). */
enum class Moment(val libelle: String) {
    MATIN("Matin"),
    MIDI("Midi"),
    SOIR("Soir"),
    COUCHER("Coucher"),
}

/** L'heure de chaque moment. Pas encore réglable (PRD, REG-1) : [PAR_DEFAUT] en attendant. */
data class HeuresDesMoments(private val heures: Map<Moment, LocalTime>) {
    fun heure(moment: Moment): LocalTime = heures.getValue(moment)

    companion object {
        val PAR_DEFAUT = HeuresDesMoments(
            mapOf(
                Moment.MATIN to LocalTime(8, 0),
                Moment.MIDI to LocalTime(12, 30),
                Moment.SOIR to LocalTime(19, 30),
                Moment.COUCHER to LocalTime(22, 30),
            ),
        )
    }
}
