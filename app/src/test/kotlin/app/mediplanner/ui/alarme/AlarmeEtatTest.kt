package app.mediplanner.ui.alarme

import app.mediplanner.core.Moment
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.priseDEssai
import app.mediplanner.ui.accueil.ExemplePrises
import app.mediplanner.ui.accueil.noter
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Comme dans le prototype : le soir prévu à 20h00 et le coucher à 21h00. À 21h30, les deux en sont à l'étape alarme. */
internal val SOIREE_EN_ALARME = Prises(
    ExemplePrises.soireeRapprochee.liste.map { if (it.id == ExemplePrises.prise(Moment.COUCHER)) it.copy(heurePrevue = LocalTime(21, 0)) else it },
)

class AlarmeEtatTest {
    private val soir = ExemplePrises.prise(Moment.SOIR)
    private val coucher = ExemplePrises.prise(Moment.COUCHER)
    private val soiree = SOIREE_EN_ALARME
    private val a21h30 = ExemplePrises.a(21, 30)

    private fun etat(prises: Prises, maintenant: LocalDateTime, vues: Set<PriseId> = emptySet()) =
        alarmeEtat(prises, vues, ExemplePrises.ordonnances, { _, ligne -> ExemplePrises.produitsRamipril10[ligne.id] }, maintenant)

    @Test
    fun `une seule prise, sans compte ni pluriel`() {
        val e = etat(soiree, ExemplePrises.a(21, 20))!!

        assertEquals("21h20", e.heure)
        assertNull(e.titre)
        assertEquals("Reporter 15 min", e.reporter)
        val c = e.cartouches.single() as CartoucheAlarme.EnAttente
        assertEquals(listOf("Soir", "20h00", "+1h20"), listOf(c.moment, c.heurePrevue, c.retard))
        assertEquals(listOf("Metformine 1000 mg" to "1 comprimé"), c.medicaments.map { it.nom to it.quantite })
    }

    @Test
    fun `une vraie alarme n'a pas de bandeau d'essai`() {
        assertNull(etat(soiree, a21h30)!!.essai)
    }

    @Test
    fun `l'essai a son bandeau, et un bouton pour le fermer au lieu de reporter`() {
        val e = alarmeDEssaiEtat(soiree.liste.priseDEssai(ExemplePrises.a(14, 2))!!, ExemplePrises.ordonnances, { _, _ -> null }, ExemplePrises.a(14, 2))!!

        assertEquals("Essai : rien n'est noté ni décompté.", e.essai)
        assertEquals("Fermer l'essai", e.reporter)
        assertEquals("+30 min", (e.cartouches.single() as CartoucheAlarme.EnAttente).retard)
    }

    @Test
    fun `deux prises en retard, de la plus ancienne à la plus récente`() {
        val e = etat(soiree, a21h30)!!

        assertEquals("2 prises en retard", e.titre)
        assertEquals("Reporter les 2 prises 15 min", e.reporter)
        assertEquals(listOf(soir, coucher), e.cartouches.map { it.prise })
        assertEquals(listOf("+1h30", "+30 min"), e.cartouches.map { (it as CartoucheAlarme.EnAttente).retard })
    }

    @Test
    fun `une prise validée se réduit à une ligne pendant que l'autre reste`() {
        val e = etat(soiree.noter(soir, emptySet(), ExemplePrises.a(21, 29)).prises, a21h30, vues = setOf(soir, coucher))!!

        assertEquals(CartoucheAlarme.Reglee(soir, "Soir pris à 21h29"), e.cartouches.first())
        assertEquals(coucher, (e.cartouches.last() as CartoucheAlarme.EnAttente).prise)
        assertNull(e.titre)
        assertEquals("Reporter 15 min", e.reporter)
    }

    @Test
    fun `une prise réglée avant l'alarme n'y figure pas`() {
        val e = etat(soiree.noter(soir, emptySet(), ExemplePrises.a(21, 29)).prises, a21h30)!!

        assertEquals(listOf(coucher), e.cartouches.map { it.prise })
    }

    @Test
    fun `plus rien à afficher quand toutes sont réglées ou reportées`() {
        val vues = setOf(soir, coucher)
        assertNull(etat(soiree.reporterAlarme(a21h30).prises, a21h30, vues))
        val soirNote = soiree.noter(soir, emptySet(), ExemplePrises.a(21, 29)).prises
        assertNull(etat(soirNote.reporterAlarme(a21h30).prises, a21h30, vues))
        assertNull(etat(soirNote.noter(coucher, emptySet(), a21h30).prises, a21h30, vues))
    }
}
