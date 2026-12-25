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
    fun `à la relance, l'alarme suit 30 min après l'heure prévue`() {
        assertEquals(Escalade(EtapeEscalade.RELANCE, a(13)), MIDI.escalade(a(12, 45)))
    }

    @Test
    fun `l'alarme revient toutes les 15 min, jusqu'au passage en manquée`() {
        assertEquals(Escalade(EtapeEscalade.ALARME, a(13, 15)), MIDI.escalade(a(13)))
        assertEquals(Escalade(EtapeEscalade.ALARME, a(13, 15)), MIDI.escalade(a(13, 14, 59)))
        assertEquals(Escalade(EtapeEscalade.ALARME, a(13, 30)), MIDI.escalade(a(13, 15)))
        assertEquals(Escalade(EtapeEscalade.ALARME, a(14, 30)), MIDI.escalade(a(14, 15)))
        assertEquals(Escalade(EtapeEscalade.ALARME, a(14, 30)), MIDI.escalade(a(14, 29)))
    }

    @Test
    fun `après un report, l'alarme sonne à sa fin puis revient 15 min plus tard`() {
        val reporte = reporter(a(13, 14))

        assertEquals(Escalade(EtapeEscalade.REPORTEE, a(13, 29)), reporte.escalade(a(13, 15)))
        assertEquals(Escalade(EtapeEscalade.ALARME, a(13, 44)), reporte.escalade(a(13, 29)))
        assertEquals(Escalade(EtapeEscalade.ALARME, a(14, 30)), reporte.escalade(a(14, 29)))
    }

    @Test
    fun `un report fini avant l'étape alarme ne décale pas l'alarme`() {
        assertEquals(Escalade(EtapeEscalade.ALARME, a(13, 15)), reporter(a(12, 32)).escalade(a(13)))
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
        assertEquals(Escalade(EtapeEscalade.RELANCE, a(13)), reporte.escalade(a(12, 47)))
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
        assertEquals(EtapeEscalade.RELANCE, rappel(MIDI, a(12, 50))?.etape)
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
    private val coucher = MIDI.copy(id = PriseId("coucher"), moment = Moment.COUCHER, heurePrevue = LocalTime(12, 40))
    private val soir = MIDI.copy(id = PriseId("soir"), moment = Moment.SOIR, heurePrevue = LocalTime(19, 30))

    private fun reprise(prises: List<Prise>, maintenant: LocalDateTime, montrees: Map<PriseId, EtapeEscalade> = emptyMap()) =
        prises.rappelsAMontrer(OccasionDeRappel.REPRISE, montrees, HEURES, maintenant).map { Triple(it.prise.id.valeur, it.etape, it.sonore) }

    @Test
    fun `une prise dont l'heure est passée reprend à l'étape atteinte`() {
        assertEquals(listOf(Triple("midi", EtapeEscalade.RELANCE, true)), reprise(listOf(MIDI, soir), a(12, 50)))
    }

    @Test
    fun `une prise dépassée de 2 h est manquée et rien ne sonne`() {
        assertEquals(listOf(Triple("midi", EtapeEscalade.MANQUEE, false)), reprise(listOf(MIDI, soir), a(14, 40)))
    }

    @Test
    fun `plusieurs prises en cours ne sonnent qu'une fois`() {
        assertEquals(
            listOf(Triple("midi", EtapeEscalade.RELANCE, true), Triple("coucher", EtapeEscalade.A_L_HEURE, false)),
            reprise(listOf(coucher, MIDI), a(12, 50)),
        )
    }

    @Test
    fun `une prise annulée dans l'appli retrouve son rappel, ou sa notification « manquée », sans son`() {
        val annulee = { maintenant: LocalDateTime ->
            listOf(MIDI).rappelsAMontrer(OccasionDeRappel.COMMANDE, emptyMap(), HEURES, maintenant).map { it.etape to it.sonore }
        }
        assertEquals(listOf(EtapeEscalade.RELANCE to false), annulee(a(12, 50)))
        assertEquals(listOf(EtapeEscalade.MANQUEE to false), annulee(a(15)))
    }

    @Test
    fun `un rappel déjà affiché à cette étape ne revient pas`() {
        assertEquals(emptyList(), reprise(listOf(MIDI), a(12, 40), mapOf(MIDI.id to EtapeEscalade.A_L_HEURE)))
        assertEquals(1, reprise(listOf(MIDI), a(12, 50), mapOf(MIDI.id to EtapeEscalade.A_L_HEURE)).size)
    }
}

/** Une seule alarme pour toutes les prises qui en sont à l'étape alarme. */
class AlarmeGroupeeTest {
    /** Le soir à 20h00 et le coucher à 21h00 : à 21h30, les deux en sont à l'étape alarme. */
    private val soir = MIDI.copy(id = PriseId("soir"), moment = Moment.SOIR, heurePrevue = LocalTime(20, 0))
    private val coucher = MIDI.copy(id = PriseId("coucher"), moment = Moment.COUCHER, heurePrevue = LocalTime(21, 0))
    private val prises = listOf(coucher, soir)
    private val lesDeux = AlarmeASuivre.Montrer(listOf(soir, coucher), sonne = true)

    private fun echeance(touchee: Prise, maintenant: LocalDateTime, montrees: Set<PriseId> = emptySet(), de: List<Prise> = prises) =
        de.alarmeASuivre(OccasionDeRappel.ECHEANCE, setOf(touchee.id), montrees, maintenant)

    @Test
    fun `une échéance fait sonner une seule alarme, de la prise la plus ancienne à la plus récente`() {
        assertEquals(lesDeux, echeance(coucher, a(21, 30)))
        assertEquals(lesDeux, echeance(soir, a(21, 30)))
    }

    @Test
    fun `une prise qui n'en est pas à l'étape alarme n'y entre pas`() {
        assertEquals(AlarmeASuivre.Montrer(listOf(soir), sonne = true), echeance(soir, a(21, 15)))
    }

    @Test
    fun `la relance d'une autre prise ne fait pas sonner l'alarme`() {
        assertEquals(AlarmeASuivre.Inchangee, echeance(coucher, a(21, 15), montrees = setOf(soir.id)))
    }

    @Test
    fun `l'alarme revient même si elle est encore affichée`() {
        assertEquals(lesDeux, echeance(soir, a(21, 45), montrees = setOf(soir.id, coucher.id)))
    }

    @Test
    fun `une prise réglée quitte l'alarme sans la refaire sonner, la dernière la retire`() {
        val soirNote = noter(soir, a(21, 30))
        val apres = { de: List<Prise>, touchee: Prise, montrees: Set<PriseId> ->
            de.alarmeASuivre(OccasionDeRappel.COMMANDE, setOf(touchee.id), montrees, a(21, 31))
        }
        assertEquals(AlarmeASuivre.Montrer(listOf(coucher), sonne = false), apres(listOf(soirNote, coucher), soir, setOf(soir.id, coucher.id)))
        assertEquals(AlarmeASuivre.Retirer, apres(listOf(soirNote, noter(coucher, a(21, 31))), coucher, setOf(coucher.id)))
    }

    @Test
    fun `une prise annulée à l'étape alarme y revient sans sonner`() {
        assertEquals(
            AlarmeASuivre.Montrer(listOf(soir), sonne = false),
            listOf(soir).alarmeASuivre(OccasionDeRappel.COMMANDE, setOf(soir.id), emptySet(), a(20, 50)),
        )
    }

    @Test
    fun `une alarme balayée ne revient pas parce qu'on touche à une autre prise`() {
        assertEquals(AlarmeASuivre.Inchangee, prises.alarmeASuivre(OccasionDeRappel.COMMANDE, setOf(MIDI.id), emptySet(), a(21, 31)))
    }

    @Test
    fun `au redémarrage l'alarme sonne tout de suite, sauf si elle est déjà affichée`() {
        val reprise = { montrees: Set<PriseId> -> prises.alarmeASuivre(OccasionDeRappel.REPRISE, prises.map { it.id }.toSet(), montrees, a(21, 40)) }
        assertEquals(lesDeux, reprise(emptySet()))
        assertEquals(AlarmeASuivre.Inchangee, reprise(setOf(soir.id, coucher.id)))
    }

    @Test
    fun `à l'étape alarme, une prise n'a plus sa propre notification`() {
        assertEquals(emptyList(), prises.rappelsAMontrer(OccasionDeRappel.ECHEANCE, emptyMap(), HEURES, a(21, 30)))
        assertEquals(false, notificationReste(soir, EtapeEscalade.RELANCE, HEURES, a(20, 30)))
    }

    @Test
    fun `reporter l'alarme reporte toutes ses prises, et elles seules`() {
        val matin = MIDI.copy(id = PriseId("matin"), heurePrevue = LocalTime(21, 20))
        val r = Prises(prises + matin).reporterAlarme(a(21, 30))

        assertEquals(listOf(a(21, 45), a(21, 45), null), listOf(soir, coucher, matin).map { r.prises.prise(it.id)!!.reporteeJusqua })
        assertEquals(setOf(soir.id, coucher.id), r.effets.map { (it as Effet.PriseModifiee).prise.id }.toSet())
        assertEquals(AlarmeASuivre.Retirer, r.prises.liste.alarmeASuivre(OccasionDeRappel.COMMANDE, setOf(soir.id, coucher.id), setOf(soir.id, coucher.id), a(21, 30)))
    }
}

class NotificationARetirerTest {
    private fun reste(prise: Prise?, montree: EtapeEscalade, maintenant: LocalDateTime) = notificationReste(prise, montree, HEURES, maintenant)

    @Test
    fun `une prise réglée ou disparue retire son rappel, et garde sa confirmation`() {
        assertEquals(false, reste(notee(a(12, 40)), EtapeEscalade.A_L_HEURE, a(12, 41)))
        val rattrapee = Prises(listOf(MIDI)).modifier(MIDI.id, emptySet(), a(12, 30), Ordonnances(emptyList()), emptyList(), VIDE, a(15), SANS_IDENTIFIANTS).prises.prise(MIDI.id)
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
