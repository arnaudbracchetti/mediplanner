package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

private val SAMEDI = LocalDate(2026, 12, 12)
private fun a(h: Int, m: Int) = LocalDateTime(SAMEDI, LocalTime(h, m))

private fun ligne(id: String) = LignePrise(id = id, nom = id, dosage = "", dose = Quantite.unites(1))

/** Journée type : matin 8h, midi 12h30, soir 19h30, coucher 22h30. */
private fun journee() = Journee(
    date = SAMEDI,
    prises = listOf(
        Prise(Moment.MATIN, LocalTime(8, 0), listOf(ligne("Levothyrox"))),
        Prise(Moment.MIDI, LocalTime(12, 30), listOf(ligne("Atorvastatine"), ligne("Ramipril"))),
        Prise(Moment.SOIR, LocalTime(19, 30), listOf(ligne("Metformine"))),
        Prise(Moment.COUCHER, LocalTime(22, 30), listOf(ligne("Bisoprolol"))),
    ),
)

class PriseCouranteTest {
    @Test
    fun `avant la première heure, la prise courante est celle du matin, sans retard`() {
        val j = journee()
        val courante = j.priseCourante(a(6, 0))
        assertEquals(Moment.MATIN, courante?.moment)
        assertEquals(0, j.retardMinutes(courante!!, a(6, 0)))
    }

    @Test
    fun `une prise passée non notée reste la prise courante, avec son retard`() {
        val j = journee().valider(Moment.MATIN, emptySet(), a(8, 4))
        val courante = j.priseCourante(a(12, 41))!!
        assertEquals(Moment.MIDI, courante.moment)
        assertEquals(11, j.retardMinutes(courante, a(12, 41)))
    }

    @Test
    fun `la prise la plus ancienne non notée passe avant une plus récente`() {
        val courante = journee().priseCourante(a(12, 41))
        assertEquals(Moment.MATIN, courante?.moment)
    }

    @Test
    fun `une fois notée, la prise reste affichée jusqu'à l'heure de la suivante`() {
        val j = journee()
            .valider(Moment.MATIN, emptySet(), a(8, 4))
            .valider(Moment.MIDI, emptySet(), a(12, 41))
        assertEquals(Moment.MIDI, j.priseCourante(a(15, 0))?.moment)
        assertEquals(Moment.SOIR, j.priseCourante(a(19, 31))?.moment)
    }

    @Test
    fun `une prise manquée n'est plus la prise courante`() {
        val j = journee().marquerManquee(Moment.MATIN)
        assertEquals(Moment.MIDI, j.priseCourante(a(12, 41))?.moment)
    }
}

class RestantesTest {
    @Test
    fun `les prises notées ou manquées ne comptent plus parmi celles à faire`() {
        val j = journee()
            .valider(Moment.MATIN, emptySet(), a(8, 4))
            .marquerManquee(Moment.MIDI)
        assertEquals(2, j.restantesAFaire())
        assertEquals(4, j.prises.size)
    }
}

class EtatFriseTest {
    @Test
    fun `chaque moment de la frise reflète sa prise à 12h41`() {
        val j = journee()
            .valider(Moment.MATIN, setOf("Levothyrox"), a(8, 4))
            .valider(Moment.MIDI, emptySet(), a(12, 35))
            .valider(Moment.SOIR, emptySet(), a(12, 36))
        val maintenant = a(12, 41)
        assertEquals(EtatFrise.PRIS_EN_PARTIE, j.etatFrise(j.prise(Moment.MATIN)!!, maintenant))
        assertEquals(EtatFrise.PRIS, j.etatFrise(j.prise(Moment.MIDI)!!, maintenant))
        assertEquals(EtatFrise.PRIS, j.etatFrise(j.prise(Moment.SOIR)!!, maintenant))
        assertEquals(EtatFrise.A_VENIR, j.etatFrise(j.prise(Moment.COUCHER)!!, maintenant))
    }

    @Test
    fun `une prise dont l'heure est passée est à faire maintenant, une manquée reste manquée`() {
        val j = journee().marquerManquee(Moment.MATIN)
        val maintenant = a(12, 41)
        assertEquals(EtatFrise.MANQUEE, j.etatFrise(j.prise(Moment.MATIN)!!, maintenant))
        assertEquals(EtatFrise.MAINTENANT, j.etatFrise(j.prise(Moment.MIDI)!!, maintenant))
    }
}

class AnnulationTest {
    @Test
    fun `annuler une prise notée la remet à faire`() {
        val avant = journee()
        val apres = avant.valider(Moment.MIDI, setOf("Ramipril"), a(12, 41)).annuler(Moment.MIDI)
        assertEquals(avant, apres)
    }
}
