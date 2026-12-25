package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun le(jour: Int, h: Int, m: Int = 0, s: Int = 0) = LocalDateTime(2026, 12, jour, h, m, s)

private fun siBesoin(id: String, delai: Int?, reprend: LigneId? = null) = LigneOrdonnance(
    LigneId(id), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(),
    Rythme.SiBesoin(Quantite.unites(1), delai?.let(::DelaiEntrePrises)), reprend = reprend,
)

private fun ordonnances(vararg lignes: Pair<LigneOrdonnance, StatutOrdonnance>) = Ordonnances(
    lignes.mapIndexed { i, (ligne, statut) ->
        Ordonnance(OrdonnanceId("o$i"), LocalDate(2026, 12, 1), "Dr Martin", Nature.Ponctuelle(null), statut, listOf(ligne))
    },
)

private fun prise(id: String, quand: LocalDateTime, vararg lignes: String) =
    PriseDeclaree(PriseId(id), quand, lignes.map { PrescriptionDePrise(LigneId(it), Quantite.unites(1), EtatPrescription.PRISE) })

/** Où en est le délai d'une prescription « si besoin » : dernière prise, fin du délai, temps qui reste. */
class SituationSiBesoinTest {
    private val doliprane = siBesoin("doliprane", 6)

    private fun situation(vararg prises: PriseDeclaree, ligne: LigneOrdonnance = doliprane) =
        Prises(declarees = prises.toList()).situation(ligne, ordonnances(ligne to StatutOrdonnance.ACTIVE))

    @Test
    fun `le délai finit autant d'heures après la prise, à la minute, même le lendemain`() {
        assertEquals(le(22, 17, 40), DelaiEntrePrises(6).finApres(le(22, 11, 40)))
        assertEquals(le(22, 17, 40), DelaiEntrePrises(6).finApres(le(22, 11, 40, 59)))
        assertEquals(le(23, 4, 10), DelaiEntrePrises(6).finApres(le(22, 22, 10)))
        assertEquals(LocalDateTime(2027, 1, 1, 21, 5), DelaiEntrePrises(24).finApres(le(31, 21, 5)))
    }

    @Test
    fun `le temps qui reste se compte à la minute, et à l'heure pile le délai est passé`() {
        val s = situation(prise("p", le(22, 11, 40, 50), "doliprane"))
        assertEquals(le(22, 17, 40), s.fin)
        assertEquals(4 * 60 + 40, s.minutesRestantes(le(22, 13, 0, 30)))
        assertEquals(1, s.minutesRestantes(le(22, 17, 39, 59)))
        assertTrue(s.delaiEnCours(le(22, 17, 39, 59)))
        assertEquals(0, s.minutesRestantes(le(22, 17, 40)))
        assertFalse(s.delaiEnCours(le(22, 17, 40)))
        assertEquals(0, s.minutesRestantes(le(25, 9)))
    }

    @Test
    fun `jamais prise, ou sans délai saisi, il n'y a rien à attendre`() {
        val jamais = situation(prise("p", le(22, 11, 40), "spasfon"))
        assertNull(jamais.derniere)
        assertNull(jamais.fin)
        assertFalse(jamais.delaiEnCours(le(22, 12)))
        val sansDelai = situation(prise("p", le(22, 11, 40), "doliprane"), ligne = siBesoin("doliprane", null))
        assertEquals(le(22, 11, 40), sansDelai.derniere?.heureReelle)
        assertNull(sansDelai.fin)
        assertEquals(0, sansDelai.minutesRestantes(le(22, 12)))
    }

    @Test
    fun `le délai part de l'heure réelle la plus récente, dans l'ordre des heures et non des notes`() {
        val s = situation(prise("b", le(22, 11, 40), "doliprane"), prise("a", le(22, 9), "spasfon", "doliprane"), prise("c", le(22, 12), "spasfon"))
        assertEquals(listOf("a", "b"), s.prises.map { it.id.valeur })
        assertEquals(le(22, 17, 40), s.fin)
    }

    @Test
    fun `après deux renouvellements, le délai de la nouvelle ligne part de la prise notée sur la première`() {
        val deuxieme = siBesoin("d2", 6, reprend = LigneId("doliprane"))
        val troisieme = siBesoin("d3", 8, reprend = LigneId("d2"))
        val o = ordonnances(doliprane to StatutOrdonnance.ARCHIVEE, deuxieme to StatutOrdonnance.ARCHIVEE, troisieme to StatutOrdonnance.ACTIVE)
        val s = Prises(declarees = listOf(prise("p", le(22, 9), "doliprane"))).situation(troisieme, o)
        assertEquals(le(22, 17), s.fin)
    }
}
