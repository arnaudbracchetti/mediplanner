package app.mediplanner.ui.accueil

import app.mediplanner.core.Apparence
import app.mediplanner.core.Forme
import app.mediplanner.core.Journee
import app.mediplanner.core.LignePrise
import app.mediplanner.core.Moment
import app.mediplanner.core.Prise
import app.mediplanner.core.Quantite
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * Données de démonstration de la maquette (samedi 12 décembre), en attendant la base utilisateur.
 * À remplacer par la lecture des prises matérialisées (ADR 0011).
 */
object Demo {
    const val ATORVASTATINE = "atorvastatine"
    const val METFORMINE = "metformine"
    const val RAMIPRIL = "ramipril"
    const val BISOPROLOL = "bisoprolol"
    const val KARDEGIC = "kardegic"

    private val midi = listOf(
        LignePrise(ATORVASTATINE, "Atorvastatine", "20 mg", Quantite.unites(1), Apparence(Forme.OVALE, 0xFFFFA6C9)),
        LignePrise(METFORMINE, "Metformine", "500 mg", Quantite.unites(1), Apparence(Forme.OVALE, 0xFFFFFFFF)),
        LignePrise(RAMIPRIL, "Ramipril", "5 mg", Quantite.unites(1), Apparence(Forme.GELULE, 0xFFFFC93C, 0xFFFF8A3D)),
        LignePrise(BISOPROLOL, "Bisoprolol", "2,5 mg", Quantite.DEMI, Apparence(Forme.DEMI, 0xFFFF8A3D)),
        LignePrise(KARDEGIC, "Kardégic", "75 mg", Quantite.unites(1), Apparence(Forme.SACHET, 0xFF7FE0C2)),
    )

    fun journee(date: LocalDate = LocalDate(2026, 12, 12)): Journee = Journee(
        date = date,
        prises = listOf(
            Prise(Moment.MATIN, LocalTime(8, 0), midi.filter { it.id != BISOPROLOL }),
            Prise(Moment.MIDI, LocalTime(12, 30), midi),
            Prise(Moment.SOIR, LocalTime(19, 30), midi.filter { it.id == METFORMINE || it.id == BISOPROLOL }),
            Prise(Moment.COUCHER, LocalTime(22, 30), midi.filter { it.id == ATORVASTATINE }),
        ),
    ).valider(Moment.MATIN, emptySet(), LocalDateTime(date, LocalTime(8, 4)))

    /** Nombre de lignes sous le seuil de couverture : fixe tant que le stock n'est pas calculé. */
    const val LIGNES_EN_STOCK_BAS = 1
}
