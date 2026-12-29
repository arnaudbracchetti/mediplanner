package app.mediplanner.ui.ordonnances

import app.mediplanner.core.Duree
import app.mediplanner.core.GesteOrdonnance
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Posologie
import app.mediplanner.core.Quantite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.TypeGeste
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val LE = LocalDateTime(2026, 12, 20, 14, 30)
private val RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val MARTIN = Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 10, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ARCHIVEE, listOf(RAMIPRIL))

/** Le bandeau pervenche d'une ordonnance archivée ou commencée depuis moins de 24 h, et la feuille « Prolonger » (ADR 0019). */
class GesteFicheEtatTest {
    @Test
    fun `une ordonnance archivée depuis moins de 24 h dit quand, jusqu'à quand, et propose « Annuler »`() {
        val etat = gesteFiche(GesteOrdonnance(TypeGeste.ARCHIVAGE, MARTIN.id, LE), MARTIN, LocalDateTime(2026, 12, 20, 18, 0))

        assertEquals(GesteFicheEtat("Archivée aujourd'hui à 14h30", "Tu peux l'annuler jusqu'à demain 14h30.", "Annuler", ActionGeste.ANNULER), etat)
    }

    @Test
    fun `le lendemain, le bandeau dit hier puis disparaît à l'heure dite`() {
        val geste = GesteOrdonnance(TypeGeste.ARCHIVAGE, MARTIN.id, LE)

        assertEquals("Archivée hier à 14h30", gesteFiche(geste, MARTIN, LocalDateTime(2026, 12, 21, 9, 0))?.titre)
        assertEquals("Tu peux l'annuler jusqu'à aujourd'hui 14h30.", gesteFiche(geste, MARTIN, LocalDateTime(2026, 12, 21, 9, 0))?.texte)
        assertNull(gesteFiche(geste, MARTIN, LocalDateTime(2026, 12, 21, 14, 30)))
    }

    @Test
    fun `une ordonnance commencée propose de la remettre en attente, sauf une fois une prise notée`() {
        val active = MARTIN.copy(statut = StatutOrdonnance.ACTIVE)
        val geste = GesteOrdonnance(TypeGeste.DEMARRAGE, active.id, LE)

        assertEquals(
            GesteFicheEtat("Commencée aujourd'hui à 14h30", "Tu peux la remettre en attente jusqu'à demain 14h30.", "Annuler", ActionGeste.ANNULER),
            gesteFiche(geste, active, LE),
        )
        assertEquals(GesteFicheEtat("Commencée aujourd'hui à 14h30", null, null, null), gesteFiche(geste.copy(prisesNotees = true), active, LE))
    }

    @Test
    fun `une ordonnance qui a changé de statut depuis le geste n'a pas de bandeau`() {
        assertNull(gesteFiche(GesteOrdonnance(TypeGeste.ARCHIVAGE, MARTIN.id, LE), MARTIN.copy(statut = StatutOrdonnance.ACTIVE), LE))
    }

    @Test
    fun `une ponctuelle archivée à la fin de sa durée propose « Prolonger »`() {
        val ponctuelle = MARTIN.copy(nature = Nature.Ponctuelle(Duree(7, UniteDuree.JOURS)), date = LocalDate(2026, 12, 10))

        val etat = gesteFiche(GesteOrdonnance(TypeGeste.FIN_DE_DUREE, ponctuelle.id, LE), ponctuelle, LE)

        assertEquals(GesteFicheEtat("Archivée à la fin du traitement", "Tu peux la prolonger jusqu'à demain 14h30.", "Prolonger", ActionGeste.PROLONGER), etat)
    }

    @Test
    fun `« Prolonger » propose une durée qui va au moins jusqu'à aujourd'hui, sans descendre en dessous`() {
        // du 10 décembre, 7 jours : fini le 16 ; il faut 11 jours pour aller jusqu'au 20
        val ponctuelle = MARTIN.copy(nature = Nature.Ponctuelle(Duree(7, UniteDuree.JOURS)), date = LocalDate(2026, 12, 10))
        val aujourdhui = LocalDate(2026, 12, 20)

        val proposee = dureeProposee(ponctuelle, aujourdhui)
        assertEquals(Duree(11, UniteDuree.JOURS), proposee)
        val etat = prolongerEtat(ponctuelle, proposee, aujourdhui)
        assertEquals("11 jours", etat.compteur.valeur)
        assertEquals("jusqu'au 20 déc. 2026", etat.jusqua)
        assertFalse(etat.compteur.moinsActif)
        assertTrue(prolongerEtat(ponctuelle, Duree(12, UniteDuree.JOURS), aujourdhui).compteur.moinsActif)
    }
}
