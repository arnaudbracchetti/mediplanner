package app.mediplanner.ui.reglages

import android.os.Looper
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Moment
import app.mediplanner.donnees.DepotHeuresDesMoments
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/** La section « Heures des moments » lit les heures réglées à l'ouverture et enregistre chaque heure permise. */
@RunWith(RobolectricTestRunner::class)
class HeuresDesMomentsViewModelTest {
    private val depot = object : DepotHeuresDesMoments {
        var heures = HeuresReglees()
        override fun lireHeuresReglees() = heures
        override fun enregistrer(heures: HeuresReglees) {
            this.heures = heures
        }
    }

    @Test
    fun `les heures réglées sont lues à l'ouverture, puis une heure permise est affichée et enregistrée`() {
        depot.heures = HeuresReglees().avecHabituelle(Moment.MATIN, LocalTime(7, 0))!!
        val vm = HeuresDesMomentsViewModel(depot)
        attendre { vm.etat.value != null }
        assertEquals("7h00", vm.etat.value!!.habituelles.first().heure)

        vm.choisirHeure(Moment.SOIR, alternative = false, LocalTime(20, 45))

        attendre { vm.etat.value!!.habituelles[2].heure == "20h45" }
        attendre { depot.heures.habituelles.heure(Moment.SOIR) == LocalTime(20, 45) }
    }

    @Test
    fun `une heure qui casse l'ordre est refusée, l'heure reste et un message dit la plage, rien n'est enregistré`() {
        val vm = HeuresDesMomentsViewModel(depot)
        attendre { vm.etat.value != null }

        vm.choisirHeure(Moment.MIDI, alternative = false, LocalTime(7, 0))

        attendre { vm.etat.value!!.message != null }
        assertEquals("12h30", vm.etat.value!!.habituelles[1].heure)
        assertEquals(HeuresReglees(), depot.heures)
        vm.choisirHeure(Moment.MIDI, alternative = false, LocalTime(13, 0))
        attendre { vm.etat.value!!.message == null }
    }

    @Test
    fun `activer les autres heures, puis cocher un jour, s'enregistre`() {
        val vm = HeuresDesMomentsViewModel(depot)
        attendre { vm.etat.value != null }

        vm.basculerAlternatives()
        vm.basculerJour(DayOfWeek.FRIDAY)
        vm.choisirHeure(Moment.MATIN, alternative = true, LocalTime(9, 30))

        attendre { depot.heures.alternatives?.heures?.heure(Moment.MATIN) == LocalTime(9, 30) }
        assertEquals(setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), depot.heures.alternatives?.jours)
        vm.basculerAlternatives()
        attendre { depot.heures.alternatives == null }
        assertNull(vm.etat.value!!.alternatives.firstOrNull())
    }

    /** Fait tourner le fil principal jusqu'à ce que [condition] soit vraie, les lectures se faisant sur un autre fil. */
    private fun attendre(condition: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.currentTimeMillis() > limite) fail("condition jamais remplie")
            Thread.sleep(5)
        }
    }
}
