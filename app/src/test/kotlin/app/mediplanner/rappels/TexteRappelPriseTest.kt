package app.mediplanner.rappels

import app.mediplanner.core.EtapeEscalade
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.PrescriptionDePrise
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Quantite
import app.mediplanner.core.RappelDePrise
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Au-delà, une notification repliée risque d'être coupée. Android ne garantit aucune largeur : à confirmer sur le téléphone. */
internal const val TITRE_MAX = 30
internal const val TEXTE_MAX = 40

internal fun assertTient(titre: String, texte: String) {
    assertTrue(titre.length <= TITRE_MAX, "Titre trop long (${titre.length}) : $titre")
    assertTrue(texte.length <= TEXTE_MAX, "Texte trop long (${texte.length}) : $texte")
}

private fun prise(moment: Moment, heure: LocalTime, medicaments: Int) = Prise(
    PriseId(moment.name), LocalDate(2026, 12, 22), moment, heure,
    List(medicaments) { PrescriptionDePrise(LigneId("l$it"), Quantite.unites(1)) },
)

/** Ce que disent les notifications d'une prise. */
class TexteRappelPriseTest {
    private val midi = prise(Moment.MIDI, LocalTime(12, 30), 2)

    private fun texte(etape: EtapeEscalade, prise: Prise = midi) = texteRappelPrise(RappelDePrise(prise, etape, sonore = true))

    @Test
    fun `à l'heure, le moment et l'heure, puis le nombre de médicaments`() {
        assertEquals(TexteRappelPrise("Prise du midi, 12h30", "2 médicaments à prendre"), texte(EtapeEscalade.A_L_HEURE))
        assertEquals("1 médicament à prendre", texte(EtapeEscalade.A_L_HEURE, prise(Moment.MIDI, LocalTime(12, 30), 1)).texte)
    }

    @Test
    fun `à la relance, la prise est en retard et l'heure prévue passe dans le texte`() {
        assertEquals(TexteRappelPrise("Prise du midi en retard", "Prévue à 12h30 · 2 médicaments"), texte(EtapeEscalade.RELANCE))
    }

    @Test
    fun `manquée, elle invite à noter ce qu'on a pris`() {
        assertEquals(TexteRappelPrise("Prise du midi manquée", "Touche pour noter ce que tu as pris"), texte(EtapeEscalade.MANQUEE))
    }

    @Test
    fun `l'alarme d'une seule prise dit la même chose que sa relance`() {
        assertEquals(texte(EtapeEscalade.RELANCE), texteAlarme(listOf(midi)))
    }

    @Test
    fun `l'alarme de plusieurs prises les compte et nomme leurs moments`() {
        val soir = prise(Moment.SOIR, LocalTime(13, 0), 1)
        val coucher = prise(Moment.COUCHER, LocalTime(13, 30), 1)
        assertEquals(TexteRappelPrise("2 prises en retard", "Midi et soir"), texteAlarme(listOf(midi, soir)))
        assertEquals(TexteRappelPrise("3 prises en retard", "Midi, soir et coucher"), texteAlarme(listOf(midi, soir, coucher)))
    }

    @Test
    fun `aucun texte n'est assez long pour être coupé`() {
        val prises = Moment.entries.map { prise(it, LocalTime(22, 30), 12) }
        val rappels = listOf(EtapeEscalade.A_L_HEURE, EtapeEscalade.RELANCE, EtapeEscalade.MANQUEE).flatMap { e -> prises.map { texte(e, it) } }
        val alarmes = (1..prises.size).map { texteAlarme(prises.take(it)) }
        (rappels + alarmes + TEXTE_ALARME_ESSAI).forEach { assertTient(it.titre, it.texte) }
    }
}
