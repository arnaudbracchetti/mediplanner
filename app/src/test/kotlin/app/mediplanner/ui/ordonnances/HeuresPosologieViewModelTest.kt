package app.mediplanner.ui.ordonnances

import android.os.Looper
import app.mediplanner.core.BoiteId
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.MouvementId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.ProduitId
import app.mediplanner.donnees.BaseUtilisateur
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.fail

/** L'écran de posologie affiche les heures habituelles réglées par le patient, relues quand il revient aux ordonnances. */
@RunWith(RobolectricTestRunner::class)
class HeuresPosologieViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val maintenant = LocalDateTime(2026, 12, 20, 10, 30)

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = BoiteId("b${++n}")
        override fun mouvement() = MouvementId("m${++n}")
        override fun produit() = ProduitId("hors-base")
    }

    private fun reglerMatin(heure: LocalTime) =
        base.enregistrer(HeuresReglees(checkNotNull(HeuresDesMoments.PAR_DEFAUT.avec(Moment.MATIN, heure))))

    @Test
    fun `les heures de la posologie sont les heures habituelles réglées, et suivent leur changement`() {
        reglerMatin(LocalTime(7, 15))
        val vm = OrdonnancesViewModel(base, base, base, BaseMedicamentsDeTest(), ids, { maintenant })

        vm.relire()
        attendre { vm.heures.value.heure(Moment.MATIN) == LocalTime(7, 15) }

        reglerMatin(LocalTime(6, 45))
        vm.relire()
        attendre { vm.heures.value.heure(Moment.MATIN) == LocalTime(6, 45) }
    }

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
