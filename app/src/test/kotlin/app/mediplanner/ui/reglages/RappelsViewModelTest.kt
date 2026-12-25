package app.mediplanner.ui.reglages

import android.os.Looper
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.FiabiliteRappels
import app.mediplanner.core.Moment
import app.mediplanner.core.Ordonnances
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.IdentifiantsAleatoires
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.fail

/** La section « Rappels », de l'écran à la base. */
@RunWith(RobolectricTestRunner::class)
class RappelsViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private var heure = LocalDateTime(2026, 12, 22, 14, 0)
    private var telephone = SAMSUNG_REGLE
    private val essais = mutableListOf<LocalDateTime>()

    private fun prescrire() {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(BrouillonLigne("Ramipril 5 mg").plus(Moment.SOIR))
        base.executer(Ordonnances(emptyList()).creer(brouillon, IdentifiantsAleatoires).effets)
    }

    private fun rappels() = RappelsViewModel(base, base, base, { telephone }, { essais += it }) { heure }.also { vm ->
        vm.rafraichir()
        attendre { vm.etat.value != null }
    }

    private fun RappelsViewModel.ligne(reglage: ReglageRappel) = etat.value!!.section.lignes.single { it.reglage == reglage }

    @Test
    fun `au retour dans l'appli, l'état suit le réglage du téléphone`() {
        prescrire()
        telephone = SAMSUNG_REGLE.copy(notifications = false)
        val vm = rappels()
        assertEquals("à faire", vm.ligne(ReglageRappel.NOTIFICATIONS).etat)
        assertEquals(FiabiliteRappels.BLOQUEE, vm.etat.value!!.fiabilite)

        telephone = SAMSUNG_REGLE
        vm.rafraichir()

        attendre { vm.ligne(ReglageRappel.NOTIFICATIONS).etat == "fait" }
        assertEquals(FiabiliteRappels.SURE, vm.etat.value!!.fiabilite)
    }

    @Test
    fun `« C'est vérifié » retire la ligne du retard et éteint la pastille, jusqu'au prochain retard`() {
        prescrire()
        base.enregistrerRetardAVerifier(true)
        val vm = rappels()
        assertEquals("à vérifier", vm.ligne(ReglageRappel.VEILLE_SAMSUNG).etat)
        assertEquals(FiabiliteRappels.FRAGILE, vm.etat.value!!.fiabilite)

        vm.confirmerVerification()

        attendre { vm.etat.value!!.fiabilite == FiabiliteRappels.SURE }
        assertEquals(listOf(ReglageRappel.NOTIFICATIONS, ReglageRappel.BATTERIE), rappels().etat.value!!.section.lignes.map { it.reglage })
    }

    @Test
    fun `l'essai est programmé dans 1 minute, et son invitation s'en va une fois l'heure passée`() {
        prescrire()
        val vm = rappels()

        vm.essayer()
        attendre { "Verrouille" in vm.etat.value!!.section.texteEssai }
        assertEquals(listOf(LocalDateTime(2026, 12, 22, 14, 1)), essais)

        heure = LocalDateTime(2026, 12, 22, 14, 2)
        vm.rafraichir()
        attendre { "Verrouille" !in vm.etat.value!!.section.texteEssai }
    }

    @Test
    fun `sans ordonnance, rien ne s'allume et l'essai est inactif`() {
        telephone = SAMSUNG_NEUF
        val vm = rappels()
        assertEquals(FiabiliteRappels.SURE, vm.etat.value!!.fiabilite)
        assertFalse(vm.etat.value!!.section.essaiActif)
    }

    @Test
    fun `pendant une vraie alarme, l'essai est inactif et dit pourquoi`() {
        prescrire()
        base.genererPrises(heure)
        heure = LocalDateTime(2026, 12, 22, 20, 0)
        val section = rappels().etat.value!!.section
        assertFalse(section.essaiActif)
        assertEquals("Pas pendant la vraie alarme d'une prise en retard.", section.texteEssai)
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
