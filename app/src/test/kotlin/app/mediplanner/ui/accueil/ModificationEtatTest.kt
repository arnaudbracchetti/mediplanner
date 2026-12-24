package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonPrise
import app.mediplanner.core.Moment
import app.mediplanner.core.Prises
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModificationEtatTest {
    private val midi = ExemplePrises.prise(Moment.MIDI)
    private val a14h = ExemplePrises.a(14)

    private fun feuille(prises: Prises, a: LocalDateTime, moment: Moment = Moment.MIDI, jour: LocalDate = ExemplePrises.MARDI): ModificationEtat =
        etat(BrouillonPrise.de(prises.du(jour).single { it.moment == moment }, a), a)

    private fun etat(b: BrouillonPrise, a: LocalDateTime) = modificationEtat(b, ExemplePrises.ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, a)

    @Test
    fun `une prise effectuée dit son heure et jusqu'à quand elle se modifie, tuiles cochées comme elle a été prise`() {
        val f = feuille(ExemplePrises.matinNote.noter(midi, setOf(ExemplePrises.RAMIPRIL), ExemplePrises.a(13)).prises, a14h)
        assertEquals("Midi 12h30", f.titre)
        assertEquals("effectuée en partie à 13h00 · modifiable jusqu'à demain 12h30", f.etat)
        assertEquals(RondFrise.EN_PARTIE, f.rond)
        val s = f.saisie!!
        assertEquals("Pris à" to "13h00", s.libelleHeure to s.heure)
        assertEquals("prévue à 12h30", s.precisionHeure)
        assertEquals(listOf(ExemplePrises.RAMIPRIL), s.tuiles.filterNot { it.cochee }.map { it.id })
        assertTrue(s.annulable)
    }

    @Test
    fun `à l'heure actuelle, le plus se désactive et la feuille dit « pas après maintenant »`() {
        val s = feuille(ExemplePrises.matinNote.noter(midi, emptySet(), ExemplePrises.a(13)).prises, ExemplePrises.a(13)).saisie!!
        assertFalse(s.peutPlusTard)
        assertTrue(s.peutPlusTot)
        assertEquals("pas après maintenant", s.precisionHeure)
    }

    @Test
    fun `une prise manquée ou sautée s'ouvre décochée à l'heure prévue, avec la consigne, et seule la sautée s'annule`() {
        val toutes = ExemplePrises.journee.prise(midi)!!.prescriptions.map { it.ligne }.toSet()
        val manquee = feuille(ExemplePrises.matinNote, ExemplePrises.a(15))
        val sautee = feuille(ExemplePrises.matinNote.noter(midi, toutes, ExemplePrises.a(13)).prises, ExemplePrises.a(15))
        assertEquals("manquée · modifiable jusqu'à demain 12h30. Coche ce que tu as pris, et quand.", manquee.etat)
        assertEquals("sautée · modifiable jusqu'à demain 12h30. Coche ce que tu as pris, et quand.", sautee.etat)
        for (f in listOf(manquee, sautee)) {
            assertEquals("12h30", f.saisie!!.heure)
            assertTrue(f.saisie!!.tuiles.none { it.cochee })
        }
        assertFalse(manquee.saisie!!.annulable)
        assertTrue(sautee.saisie!!.annulable)
    }

    @Test
    fun `une prise d'hier le dit, et une fois figée elle ne se règle plus`() {
        val ouverte = feuille(ExemplePrises.avecHier, ExemplePrises.a(12, 20), jour = ExemplePrises.LUNDI)
        assertEquals("Midi 12h30, hier", ouverte.titre)
        assertEquals("effectuée en partie à 12h45 · modifiable jusqu'à aujourd'hui 12h30", ouverte.etat)

        val figee = feuille(ExemplePrises.avecHier, ExemplePrises.a(12, 20), Moment.MATIN, ExemplePrises.LUNDI)
        assertEquals("effectuée à 8h10", figee.etat)
        assertNull(figee.saisie)
    }

    @Test
    fun `une prise rattrapée dit son jour, et l'heure réglée passé minuit dit le sien`() {
        val dimanche = LocalDate(2026, 12, 20)
        assertEquals("Soir 19h30, dimanche 20", feuille(ExemplePrises.apresRattrapage, ExemplePrises.a(10), Moment.SOIR, dimanche).titre)
        val coucher = ExemplePrises.apresRattrapage.du(dimanche).single { it.moment == Moment.COUCHER }
        val s = etat(BrouillonPrise(coucher, LocalDateTime(2026, 12, 21, 0, 10), emptySet()), ExemplePrises.a(10)).saisie!!
        assertEquals("Pris lundi 21 à" to "0h10", s.libelleHeure to s.heure)
    }
}
