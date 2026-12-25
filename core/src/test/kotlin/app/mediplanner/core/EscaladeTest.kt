package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Le 22 décembre 2026, un mardi, à [h]:[m]. */
private fun a(h: Int, m: Int = 0, s: Int = 0) = LocalDateTime(2026, 12, 22, h, m, s)

private val RAMIPRIL = LigneId("ramipril")

/** Le midi de mardi, prévu à 12h30, pas encore réglé. */
private val MIDI = Prise(
    PriseId("midi"), LocalDate(2026, 12, 22), Moment.MIDI, LocalTime(12, 30), listOf(PrescriptionDePrise(RAMIPRIL, Quantite.unites(1))),
)

class EscaladeTest {
    @Test
    fun `avant l'heure, rien à montrer et l'échéance est l'heure prévue`() {
        assertEquals(Escalade(EtapeEscalade.AVANT, a(12, 30)), MIDI.escalade(a(9)))
    }

    @Test
    fun `à l'heure, la relance suit 15 min après`() {
        assertEquals(Escalade(EtapeEscalade.A_L_HEURE, a(12, 45)), MIDI.escalade(a(12, 30)))
        assertEquals(Escalade(EtapeEscalade.A_L_HEURE, a(12, 45)), MIDI.escalade(a(12, 44, 59)))
    }

    @Test
    fun `à la relance, la suite est le passage en manquée, 2 h après l'heure prévue`() {
        assertEquals(Escalade(EtapeEscalade.RELANCE, a(14, 30)), MIDI.escalade(a(12, 45)))
    }

    @Test
    fun `manquée, il n'y a plus d'échéance`() {
        assertEquals(Escalade(EtapeEscalade.MANQUEE, null), MIDI.escalade(a(14, 30)))
    }

    @Test
    fun `reporter coupe les rappels 15 min, puis reprend à l'étape que l'horloge a atteinte`() {
        val reporte = reporter(a(12, 32, 40))

        assertEquals(a(12, 47), reporte.reporteeJusqua)
        assertEquals(Escalade(EtapeEscalade.REPORTEE, a(12, 47)), reporte.escalade(a(12, 45)))
        assertEquals(Escalade(EtapeEscalade.RELANCE, a(14, 30)), reporte.escalade(a(12, 47)))
    }

    @Test
    fun `reporter ne repousse jamais le passage en manquée`() {
        val reporte = reporter(a(14, 20))

        assertEquals(a(14, 30), reporte.reporteeJusqua)
        assertEquals(Escalade(EtapeEscalade.REPORTEE, a(14, 30)), reporte.escalade(a(14, 25)))
        assertEquals(Escalade(EtapeEscalade.MANQUEE, null), reporte.escalade(a(14, 30)))
    }

    @Test
    fun `on reporte autant de fois qu'on veut`() {
        val deuxFois = Prises(listOf(reporter(a(12, 30)))).reporter(MIDI.id, a(12, 40)).prises.prise(MIDI.id)!!

        assertEquals(Escalade(EtapeEscalade.REPORTEE, a(12, 55)), deuxFois.escalade(a(12, 50)))
    }

    @Test
    fun `seule une prise dont l'heure est arrivée, ni réglée ni manquée, se reporte`() {
        assertFailsWith<IllegalStateException> { reporter(a(12, 29)) }
        assertFailsWith<IllegalStateException> { reporter(a(14, 30)) }
        assertFailsWith<IllegalStateException> { Prises(listOf(notee(a(12, 40)))).reporter(MIDI.id, a(12, 41)) }
    }

    @Test
    fun `un report ne tient plus si l'horloge du téléphone a reculé`() {
        val reporte = reporter(a(14, 0))

        assertEquals(Escalade(EtapeEscalade.AVANT, a(12, 30)), reporte.escalade(a(11)))
        assertEquals(Escalade(EtapeEscalade.A_L_HEURE, a(12, 45)), reporte.escalade(a(12, 30)))
    }

    @Test
    fun `une prise réglée n'a plus d'échéance, même notée avant l'heure ou après un report`() {
        assertEquals(Escalade(EtapeEscalade.TERMINEE, null), notee(a(9)).escalade(a(9)))
        assertEquals(Escalade(EtapeEscalade.TERMINEE, null), notee(a(9)).escalade(a(12, 30)))
        val apresReport = noter(reporter(a(12, 30)), a(12, 35))
        assertEquals(Escalade(EtapeEscalade.TERMINEE, null), apresReport.escalade(a(12, 36)))
    }

    @Test
    fun `une prise annulée reprend à l'étape atteinte, sans le report d'avant`() {
        val notee = noter(reporter(a(12, 30)), a(12, 35))
        val annulee = Prises(listOf(notee)).annuler(MIDI.id, emptyList(), VIDE, a(12, 36), SANS_IDENTIFIANTS).prises.prise(MIDI.id)!!

        assertEquals(Escalade(EtapeEscalade.A_L_HEURE, a(12, 45)), annulee.escalade(a(12, 36)))
    }

    @Test
    fun `une prise créée après coup n'a jamais d'échéance`() {
        val creee = MIDI.copy(creeeApresCoupLe = a(20))

        assertEquals(Escalade(EtapeEscalade.TERMINEE, null), creee.escalade(a(20)))
    }
}

class RappelAMontrerTest {
    @Test
    fun `une échéance montre l'étape atteinte, avec son sauf pour la manquée`() {
        assertEquals(RappelDePrise(MIDI, EtapeEscalade.A_L_HEURE, sonore = true), rappel(MIDI, a(12, 30)))
        assertEquals(RappelDePrise(MIDI, EtapeEscalade.RELANCE, sonore = true), rappel(MIDI, a(12, 45)))
        assertEquals(RappelDePrise(MIDI, EtapeEscalade.MANQUEE, sonore = false), rappel(MIDI, a(14, 30)))
    }

    @Test
    fun `une échéance qui arrive en retard ne rejoue pas l'étape passée`() {
        assertEquals(EtapeEscalade.RELANCE, rappel(MIDI, a(13, 10))?.etape)
    }

    @Test
    fun `rien à montrer avant l'heure, pendant un report, ni pour une prise réglée ou créée après coup`() {
        assertNull(rappel(MIDI, a(12, 29)))
        assertNull(rappel(reporter(a(12, 32)), a(12, 45)))
        assertNull(rappel(notee(a(12, 40)), a(12, 45)))
        assertNull(rappel(MIDI.copy(creeeApresCoupLe = a(20)), a(20)))
    }

    @Test
    fun `la manquée part au retour du même moment le lendemain, à l'heure réglée pour ce jour-là`() {
        assertEquals(LocalDateTime(2026, 12, 23, 12, 30), MIDI.finDeManquee(HEURES))
        val plusTot = HEURES.avecHabituelle(Moment.MIDI, LocalTime(12, 0))!!
        assertEquals(LocalDateTime(2026, 12, 23, 12, 0), MIDI.finDeManquee(plusTot))
        // figée 24 h après son heure prévue : la notification ne propose pas de noter une prise figée
        val plusTard = HEURES.avecHabituelle(Moment.MIDI, LocalTime(13, 0))!!
        assertEquals(LocalDateTime(2026, 12, 23, 12, 30), MIDI.finDeManquee(plusTard))

        assertNull(rappel(MIDI, LocalDateTime(2026, 12, 23, 12, 30)))
    }
}

/** Le téléphone redémarre, l'appli est mise à jour ou l'horloge change. */
class RepriseDesRappelsTest {
    private val coucher = MIDI.copy(id = PriseId("coucher"), moment = Moment.COUCHER, heurePrevue = LocalTime(13, 30))
    private val soir = MIDI.copy(id = PriseId("soir"), moment = Moment.SOIR, heurePrevue = LocalTime(19, 30))

    private fun reprise(prises: List<Prise>, maintenant: LocalDateTime, montrees: Map<PriseId, EtapeEscalade> = emptyMap()) =
        prises.rappelsAMontrer(OccasionDeRappel.REPRISE, montrees, HEURES, maintenant).map { Triple(it.prise.id.valeur, it.etape, it.sonore) }

    @Test
    fun `une prise dont l'heure est passée reprend à l'étape atteinte`() {
        assertEquals(listOf(Triple("midi", EtapeEscalade.RELANCE, true)), reprise(listOf(MIDI, soir), a(13, 10)))
    }

    @Test
    fun `une prise dépassée de 2 h est manquée et rien ne sonne`() {
        assertEquals(listOf(Triple("midi", EtapeEscalade.MANQUEE, false)), reprise(listOf(MIDI, soir), a(14, 40)))
    }

    @Test
    fun `plusieurs prises en cours ne sonnent qu'une fois`() {
        assertEquals(
            listOf(Triple("midi", EtapeEscalade.RELANCE, true), Triple("coucher", EtapeEscalade.A_L_HEURE, false)),
            reprise(listOf(coucher, MIDI), a(13, 40)),
        )
    }

    @Test
    fun `une prise annulée dans l'appli retrouve son rappel, ou sa notification « manquée », sans son`() {
        val annulee = { maintenant: LocalDateTime ->
            listOf(MIDI).rappelsAMontrer(OccasionDeRappel.COMMANDE, emptyMap(), HEURES, maintenant).map { it.etape to it.sonore }
        }
        assertEquals(listOf(EtapeEscalade.RELANCE to false), annulee(a(13)))
        assertEquals(listOf(EtapeEscalade.MANQUEE to false), annulee(a(15)))
    }

    @Test
    fun `un rappel déjà affiché à cette étape ne revient pas`() {
        assertEquals(emptyList(), reprise(listOf(MIDI), a(12, 40), mapOf(MIDI.id to EtapeEscalade.A_L_HEURE)))
        assertEquals(1, reprise(listOf(MIDI), a(12, 50), mapOf(MIDI.id to EtapeEscalade.A_L_HEURE)).size)
    }
}

class NotificationARetirerTest {
    private fun reste(prise: Prise?, montree: EtapeEscalade, maintenant: LocalDateTime) = notificationReste(prise, montree, HEURES, maintenant)

    @Test
    fun `une prise réglée ou disparue retire son rappel, et garde sa confirmation`() {
        assertEquals(false, reste(notee(a(12, 40)), EtapeEscalade.A_L_HEURE, a(12, 41)))
        val rattrapee = Prises(listOf(MIDI)).modifier(MIDI.id, emptySet(), a(12, 30), emptyList(), VIDE, a(15), SANS_IDENTIFIANTS).prises.prise(MIDI.id)
        assertEquals(false, reste(rattrapee, EtapeEscalade.MANQUEE, a(15)))
        assertEquals(false, reste(null, EtapeEscalade.MANQUEE, a(15)))
        assertEquals(true, reste(notee(a(12, 40)), EtapeEscalade.TERMINEE, a(12, 41)))
        // corrigée dans l'appli : « Midi pris à 12h40 » ne dit plus vrai
        assertEquals(false, notificationReste(notee(a(12, 35)), EtapeEscalade.TERMINEE, HEURES, a(12, 41), changee = true))
    }

    @Test
    fun `une prise en cours, reportée ou manquée garde la sienne, jusqu'au retour du même moment`() {
        assertEquals(true, reste(MIDI, EtapeEscalade.A_L_HEURE, a(12, 40)))
        assertEquals(true, reste(reporter(a(12, 32)), EtapeEscalade.REPORTEE, a(12, 40)))
        assertEquals(true, reste(MIDI, EtapeEscalade.MANQUEE, a(20)))
        assertEquals(false, reste(MIDI, EtapeEscalade.MANQUEE, LocalDateTime(2026, 12, 23, 12, 30)))
    }

    @Test
    fun `l'horloge a reculé avant l'heure prévue, le rappel part`() {
        assertEquals(false, reste(MIDI, EtapeEscalade.A_L_HEURE, a(11)))
    }
}

private val HEURES = HeuresReglees()

/** Le rappel que montre l'échéance qui arrive à cette heure. */
private fun rappel(prise: Prise, maintenant: LocalDateTime): RappelDePrise? =
    listOf(prise).rappelsAMontrer(OccasionDeRappel.ECHEANCE, emptyMap(), HEURES, maintenant).singleOrNull()

private val VIDE = Stock(emptyList(), emptyList(), emptyList())
private val SANS_IDENTIFIANTS = object : Identifiants {
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = error("aucune boîte à décompter")
    override fun produit() = error("inutile")
}

private fun reporter(quand: LocalDateTime): Prise = Prises(listOf(MIDI)).reporter(MIDI.id, quand).prises.prise(MIDI.id)!!
private fun noter(prise: Prise, quand: LocalDateTime): Prise =
    Prises(listOf(prise)).noter(prise.id, emptySet(), VIDE, quand, SANS_IDENTIFIANTS).prises.prise(prise.id)!!
private fun notee(quand: LocalDateTime): Prise = noter(MIDI, quand)
