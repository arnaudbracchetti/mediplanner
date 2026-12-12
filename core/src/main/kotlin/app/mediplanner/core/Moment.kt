package app.mediplanner.core

/** Créneau global de la journée, auquel l'utilisateur associe une heure murale (ADR 0010). */
enum class Moment(val libelle: String) {
    MATIN("Matin"),
    MIDI("Midi"),
    SOIR("Soir"),
    COUCHER("Coucher"),
}
