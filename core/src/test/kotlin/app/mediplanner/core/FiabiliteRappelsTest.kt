package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Le 22 décembre 2026, un mardi, à [h]:[m]. */
private fun a(h: Int, m: Int = 0, s: Int = 0) = LocalDateTime(2026, 12, 22, h, m, s)

private fun prise(id: String, moment: Moment, h: Int, m: Int = 0, jour: Int = 22) =
    Prise(PriseId(id), LocalDate(2026, 12, jour), moment, LocalTime(h, m), listOf(PrescriptionDePrise(LigneId("ligne-$id"), Quantite.unites(1))))

private val MIDI = prise("midi", Moment.MIDI, 12, 30)
private val SOIR = prise("soir", Moment.SOIR, 19, 30)

/** Un Samsung où tout est réglé. */
private val TOUT_REGLE = ReglagesTelephone(
    notifications = true, batterieSansRestriction = true, samsung = true, pleinEcran = true, volumeAlarmesNul = false,
)

class FiabiliteRappelsTest {
    private fun fiabilite(telephone: ReglagesTelephone, veille: VeilleSamsung = VeilleSamsung.FAIT, ordonnances: Ordonnances = traitement(Rythme.TousLesJours)) =
        ordonnances.fiabiliteRappels(telephone, veille)

    private fun traitement(rythme: Rythme, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE) = Ordonnances(
        listOf(
            Ordonnance(
                OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut,
                listOf(LigneOrdonnance(LigneId("ramipril"), "Ramipril 5 mg", UniteLigne.COMPRIME, if (rythme is Rythme.SiBesoin) Posologie.de() else Posologie.de(Moment.SOIR to Quantite.unites(1)), rythme)),
            ),
        ),
    )

    @Test
    fun `tout est réglé, rien à signaler`() {
        assertEquals(FiabiliteRappels.SURE, fiabilite(TOUT_REGLE))
    }

    @Test
    fun `notifications refusées ou plein écran coupé, les rappels sont bloqués`() {
        assertEquals(FiabiliteRappels.BLOQUEE, fiabilite(TOUT_REGLE.copy(notifications = false)))
        assertEquals(FiabiliteRappels.BLOQUEE, fiabilite(TOUT_REGLE.copy(pleinEcran = false)))
        // le plus grave l'emporte
        assertEquals(FiabiliteRappels.BLOQUEE, fiabilite(TOUT_REGLE.copy(pleinEcran = false, volumeAlarmesNul = true)))
    }

    @Test
    fun `batterie, veille Samsung ou volume à zéro, les rappels sont fragilisés`() {
        assertEquals(FiabiliteRappels.FRAGILE, fiabilite(TOUT_REGLE.copy(batterieSansRestriction = false)))
        assertEquals(FiabiliteRappels.FRAGILE, fiabilite(TOUT_REGLE.copy(volumeAlarmesNul = true)))
        assertEquals(FiabiliteRappels.FRAGILE, fiabilite(TOUT_REGLE, VeilleSamsung.A_FAIRE))
        assertEquals(FiabiliteRappels.FRAGILE, fiabilite(TOUT_REGLE, VeilleSamsung.A_VERIFIER))
    }

    @Test
    fun `la veille Samsung ne compte pas sur un autre téléphone`() {
        assertEquals(FiabiliteRappels.SURE, fiabilite(TOUT_REGLE.copy(samsung = false), VeilleSamsung.A_FAIRE))
    }

    @Test
    fun `sans prise programmée, rien ne s'allume`() {
        val rienDeRegle = TOUT_REGLE.copy(notifications = false, batterieSansRestriction = false)
        assertEquals(FiabiliteRappels.SURE, fiabilite(rienDeRegle, ordonnances = Ordonnances(emptyList())))
        assertEquals(FiabiliteRappels.SURE, fiabilite(rienDeRegle, ordonnances = traitement(Rythme.SiBesoin(Quantite.unites(1)))))
        assertEquals(FiabiliteRappels.SURE, fiabilite(rienDeRegle, ordonnances = traitement(Rythme.TousLesJours, StatutOrdonnance.ARCHIVEE)))
        // la prise du lundi n'est pas encore créée le mardi, mais elle est bien programmée
        assertEquals(FiabiliteRappels.BLOQUEE, fiabilite(rienDeRegle, ordonnances = traitement(Rythme.CertainsJours(setOf(DayOfWeek.MONDAY)))))
    }

    @Test
    fun `une alarme est en retard à plus de 10 min de son heure`() {
        assertEquals(false, alarmeEnRetard(a(13), a(13), alarmesReposeesLe = null))
        assertEquals(false, alarmeEnRetard(a(13), a(13, 10), alarmesReposeesLe = null))
        assertEquals(true, alarmeEnRetard(a(13), a(13, 10, 1), alarmesReposeesLe = null))
        assertEquals(true, alarmeEnRetard(a(13), a(13, 11), alarmesReposeesLe = null))
    }

    @Test
    fun `les alarmes à peine reposées après un redémarrage ne sont pas en retard`() {
        assertEquals(false, alarmeEnRetard(a(13), a(13, 15), alarmesReposeesLe = a(12, 55)))
        // reposée depuis longtemps : le redémarrage n'y est pour rien
        assertEquals(true, alarmeEnRetard(a(13), a(13, 15), alarmesReposeesLe = a(9)))
        // l'horloge a reculé depuis ce redémarrage : il ne compte plus
        assertEquals(true, alarmeEnRetard(a(13), a(13, 15), alarmesReposeesLe = a(18)))
    }

    @Test
    fun `une alarme en retard fait revérifier la veille Samsung cochée, pas celle qui reste à faire`() {
        assertEquals(VeilleSamsung.A_VERIFIER, VeilleSamsung.FAIT.apresAlarmeEnRetard())
        assertEquals(VeilleSamsung.A_VERIFIER, VeilleSamsung.A_VERIFIER.apresAlarmeEnRetard())
        assertEquals(VeilleSamsung.A_FAIRE, VeilleSamsung.A_FAIRE.apresAlarmeEnRetard())
    }

    @Test
    fun `« C'est fait » coche la ligne, et la décoche`() {
        assertEquals(VeilleSamsung.FAIT, VeilleSamsung.A_FAIRE.basculer())
        assertEquals(VeilleSamsung.FAIT, VeilleSamsung.A_VERIFIER.basculer())
        assertEquals(VeilleSamsung.A_FAIRE, VeilleSamsung.FAIT.basculer())
    }

    @Test
    fun `l'essai montre la prochaine prise à venir, comme si son alarme arrivait`() {
        val essai = listOf(SOIR, MIDI.copy(heureReelle = a(12, 40)), prise("coucher", Moment.COUCHER, 22, 30)).priseDEssai(a(14, 2))!!

        assertEquals(Moment.SOIR, essai.moment)
        assertEquals(SOIR.prescriptions, essai.prescriptions)
        assertEquals(a(13, 32), essai.prevue)
        assertEquals(EtapeEscalade.ALARME, essai.escalade(a(14, 2)).etape)
    }

    @Test
    fun `l'essai ne porte l'identifiant d'aucune vraie prise`() {
        assertEquals(ID_ESSAI, listOf(SOIR).priseDEssai(a(14))!!.id)
    }

    @Test
    fun `sans prise à venir, l'essai reprend la dernière, comme si elle n'était pas réglée`() {
        val notee = SOIR.copy(
            heureReelle = a(19, 40), reporteeJusqua = a(19, 45),
            prescriptions = SOIR.prescriptions.map { it.copy(etat = EtatPrescription.NON_PRISE) },
        )
        val essai = listOf(MIDI, notee).priseDEssai(a(23))!!

        assertEquals(SOIR.prescriptions, essai.prescriptions)
        assertEquals(EtapeEscalade.ALARME, essai.escalade(a(23)).etape)
    }

    @Test
    fun `pas d'essai pendant une vraie alarme`() {
        assertNull(listOf(MIDI, SOIR).priseDEssai(a(13)))
    }

    @Test
    fun `l'essai passe minuit, et il n'y en a pas sans prise`() {
        assertEquals(LocalDateTime(2026, 12, 21, 23, 40), listOf(MIDI).priseDEssai(a(0, 10))!!.prevue)
        assertNull(emptyList<Prise>().priseDEssai(a(14)))
    }
}
