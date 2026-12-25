package app.mediplanner.ui.alarme

import android.os.Looper
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Ordonnances
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.IdentifiantsAleatoires
import app.mediplanner.ui.accueil.noter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.fail

/** L'alarme ouverte, de l'écran à la base. */
@RunWith(RobolectricTestRunner::class)
class AlarmeViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private var heure = LocalDateTime(2026, 12, 22, 13, 0)

    init {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(BrouillonLigne("Ramipril 5 mg").plus(Moment.SOIR))
        base.executer(Ordonnances(emptyList()).creer(brouillon, IdentifiantsAleatoires).effets)
        base.genererPrises(heure)
        heure = LocalDateTime(2026, 12, 22, 20, 0)
    }

    private fun alarme() = AlarmeViewModel(
        base, base, base, null,
        ActionsAlarme(
            noter = { base.executerPrises(base.genererPrises(heure).noter(it, emptySet(), heure).effets) },
            reporter = { base.executerPrises(base.genererPrises(heure).reporterAlarme(heure).effets) },
        ),
    ) { heure }.also { vm ->
        vm.rafraichir()
        attendre { vm.etat.value != null }
    }

    @Test
    fun `la pastille note la prise et l'alarme se termine`() {
        val vm = alarme()
        assertFalse(vm.terminee.value)

        vm.noter(vm.etat.value!!.cartouches.single().prise)

        attendre { vm.terminee.value }
        assertEquals(heure, base.genererPrises(heure).du(heure.date).single().heureReelle)
    }

    @Test
    fun `reporter termine l'alarme sans noter la prise`() {
        val vm = alarme()

        vm.reporter()

        attendre { vm.terminee.value }
        val soir = base.genererPrises(heure).du(heure.date).single()
        assertNull(soir.heureReelle)
        assertEquals(LocalDateTime(2026, 12, 22, 20, 15), soir.reporteeJusqua)
    }

    private fun attendre(condition: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() > limite) fail("condition jamais remplie")
            Thread.sleep(5)
        }
    }
}
