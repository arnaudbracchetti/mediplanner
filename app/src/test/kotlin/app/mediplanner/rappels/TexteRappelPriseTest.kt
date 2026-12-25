package app.mediplanner.rappels

import app.mediplanner.core.EtapeEscalade
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Posologie
import app.mediplanner.core.PrescriptionDePrise
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Quantite
import app.mediplanner.core.RappelDePrise
import app.mediplanner.core.Rythme
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.accueil.ProduitDecompte
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

private fun ligne(libelle: String, unite: UniteLigne = UniteLigne.COMPRIME) =
    LigneOrdonnance(LigneId(libelle), libelle, unite, Posologie.de(Moment.MIDI to Quantite.unites(1)), Rythme.TousLesJours)

/** Ce que disent les notifications d'une prise (spec #93, Textes des notifications). */
class TexteRappelPriseTest {
    private val ramipril = ligne("Ramipril 5 mg")
    private val omeprazole = ligne("Oméprazole 20 mg", UniteLigne.GELULE)
    private val midi = Prise(
        PriseId("midi"), LocalDate(2026, 12, 22), Moment.MIDI, LocalTime(12, 30),
        listOf(PrescriptionDePrise(ramipril.id, Quantite.unites(1)), PrescriptionDePrise(omeprazole.id, Quantite.unites(2))),
    )
    private val sansBoite: (LigneOrdonnance) -> ProduitDecompte? = { null }

    private fun texte(etape: EtapeEscalade, produit: (LigneOrdonnance) -> ProduitDecompte? = sansBoite) =
        texteRappelPrise(RappelDePrise(midi, etape, sonore = true), listOf(ramipril, omeprazole), produit)

    @Test
    fun `à l'heure, le moment et l'heure, puis une ligne par médicament`() {
        assertEquals(
            TexteRappelPrise("Prise du midi, 12h30", listOf("1 comprimé · Ramipril 5 mg", "2 gélules · Oméprazole 20 mg")),
            texte(EtapeEscalade.A_L_HEURE),
        )
    }

    @Test
    fun `à la relance, la prise est en retard et l'heure prévue passe dans le texte`() {
        assertEquals(
            TexteRappelPrise("Prise du midi en retard", listOf("Prévue à 12h30", "1 comprimé · Ramipril 5 mg", "2 gélules · Oméprazole 20 mg")),
            texte(EtapeEscalade.RELANCE),
        )
    }

    @Test
    fun `manquée, elle invite à noter ce qu'on a pris`() {
        assertEquals(
            TexteRappelPrise("Prise du midi manquée", listOf("Prévue à 12h30. Touche pour noter ce que tu as pris.")),
            texte(EtapeEscalade.MANQUEE),
        )
    }

    @Test
    fun `une boîte d'un autre dosage dit ce qu'il faut en sortir`() {
        val dix = ProduitDecompte("Ramipril 10 mg", UniteLigne.COMPRIME, Quantite.unites(2), aspect = null)

        assertEquals("½ comprimé de Ramipril 10 mg", texte(EtapeEscalade.A_L_HEURE) { l -> dix.takeIf { l == ramipril } }.lignes.first())
    }

    @Test
    fun `après « Reporter », quand le rappel revient`() {
        assertEquals("Midi 12h30 : reporté, le rappel revient à 12h45", texteReport(midi.copy(reporteeJusqua = LocalDateTime(2026, 12, 22, 12, 45))))
    }

    @Test
    fun `reportée jusqu'au passage en manquée, elle ne promet pas de rappel`() {
        assertEquals(
            "Midi 12h30 : reporté, plus de rappel, prise manquée à 14h30",
            texteReport(midi.copy(reporteeJusqua = LocalDateTime(2026, 12, 22, 14, 30))),
        )
    }

    @Test
    fun `reportée à l'étape alarme, c'est l'alarme qui revient`() {
        assertEquals("Midi 12h30 : reporté, l'alarme revient à 13h15", texteReport(midi.copy(reporteeJusqua = LocalDateTime(2026, 12, 22, 13, 15))))
    }

    @Test
    fun `l'alarme d'une seule prise dit la même chose que sa relance`() {
        assertEquals(
            TexteRappelPrise("Prise du midi en retard", listOf("Prévue à 12h30", "1 comprimé · Ramipril 5 mg", "2 gélules · Oméprazole 20 mg")),
            texteAlarme(listOf(midi), listOf(ramipril, omeprazole)) { _, _ -> null },
        )
    }

    @Test
    fun `l'alarme de plusieurs prises les compte, avec une ligne par prise`() {
        val soir = midi.copy(id = PriseId("soir"), moment = Moment.SOIR, heurePrevue = LocalTime(13, 0), prescriptions = midi.prescriptions.take(1))
        assertEquals(
            TexteRappelPrise(
                "2 prises en retard",
                listOf("Midi 12h30 : 1 comprimé · Ramipril 5 mg, 2 gélules · Oméprazole 20 mg", "Soir 13h00 : 1 comprimé · Ramipril 5 mg"),
            ),
            texteAlarme(listOf(midi, soir), listOf(ramipril, omeprazole)) { _, _ -> null },
        )
    }
}
