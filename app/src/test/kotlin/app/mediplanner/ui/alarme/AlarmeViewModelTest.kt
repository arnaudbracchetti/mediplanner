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
import kotlin.test.assertTrue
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

    private var essaiFini = false

    private fun alarme(essai: Boolean = false) = AlarmeViewModel(
        base, base, base, null,
        ActionsAlarme(
            noter = { base.executerPrises(base.genererPrises(heure).noter(it, emptySet(), heure).effets) },
            reporter = { base.executerPrises(base.genererPrises(heure).reporterAlarme(heure).effets) },
            finirEssai = { essaiFini = true },
        ),
    ) { heure }.also { vm ->
        vm.recommencer(essai)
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

    @Test
    fun `l'essai montre une vraie prise, et « pris » le ferme sans rien noter ni décompter`() {
        heure = LocalDateTime(2026, 12, 22, 14, 0)
        val avant = base.genererPrises(heure)
        val vm = alarme(essai = true)
        val etat = vm.etat.value!!
        assertEquals(TEXTE_ESSAI, etat.essai)
        assertEquals(listOf("Ramipril 5 mg"), (etat.cartouches.single() as CartoucheAlarme.EnAttente).medicaments.map { it.nom })

        vm.noter(etat.cartouches.single().prise)

        attendre { vm.terminee.value }
        assertTrue(essaiFini)
        assertEquals(avant, base.genererPrises(heure))
    }

    @Test
    fun `fermer l'essai ne reporte rien`() {
        heure = LocalDateTime(2026, 12, 22, 14, 0)
        val avant = base.genererPrises(heure)
        val vm = alarme(essai = true)

        vm.reporter()

        attendre { vm.terminee.value }
        assertEquals(avant, base.genererPrises(heure))
    }

    @Test
    fun `une vraie alarme prend la place de l'essai`() {
        heure = LocalDateTime(2026, 12, 22, 19, 59)
        val vm = alarme(essai = true)

        heure = LocalDateTime(2026, 12, 22, 20, 0)
        vm.rafraichir()

        attendre { vm.etat.value!!.essai == null }
        vm.noter(vm.etat.value!!.cartouches.single().prise)
        attendre { vm.terminee.value }
        assertEquals(heure, base.genererPrises(heure).du(heure.date).single().heureReelle)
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
