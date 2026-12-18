package app.mediplanner.ui.reglages

import android.os.Looper
import app.mediplanner.donnees.EtatBaseMedicaments
import app.mediplanner.donnees.PublicationBase
import app.mediplanner.donnees.ResultatMiseAJour
import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** L'écran Réglages lit l'état de la base hors du fil principal et lance « Mettre à jour maintenant ». */
@RunWith(RobolectricTestRunner::class)
class ReglagesViewModelTest {
    private var publication = PublicationBase("base-v1-20261217-1945", LocalDate(2026, 12, 14), "ANSM Open Data")
    private var dernierResultat: ResultatMiseAJour? = null

    private fun etatBase() = EtatBaseMedicaments(publication, null, dernierResultat, appliTropAncienne = false)

    @Test
    fun `à l'ouverture, l'état de la base installée est lu`() {
        val vm = ReglagesViewModel(::etatBase) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals("Données du 14 décembre 2026", vm.etat.value!!.baseMedicaments.donnees)
    }

    @Test
    fun `pendant la vérification le bouton est inactif, puis le résultat et la nouvelle date des données s'affichent`() {
        val libere = CountDownLatch(1)
        val vm = ReglagesViewModel(::etatBase) {
            libere.await()
            publication = publication.copy(dateDonnees = LocalDate(2026, 12, 21))
            ResultatMiseAJour.MiseAJour(LocalDate(2026, 12, 21))
        }
        attendre { vm.etat.value != null }

        vm.mettreAJour()
        attendre { vm.etat.value?.baseMedicaments?.boutonActif == false }
        vm.mettreAJour() // ignoré : une vérification tourne déjà
        libere.countDown()
        attendre { vm.etat.value!!.baseMedicaments.boutonActif }

        val section = vm.etat.value!!.baseMedicaments
        assertEquals("Base mise à jour : données du 21 décembre 2026.", section.message)
        assertEquals("Données du 21 décembre 2026", section.donnees)
    }

    @Test
    fun `une erreur imprévue pendant la vérification s'affiche comme un échec, sans arrêter l'appli`() {
        val vm = ReglagesViewModel(::etatBase) { throw IllegalStateException("imprévu") }
        attendre { vm.etat.value != null }
        vm.mettreAJour()
        attendre { vm.etat.value!!.baseMedicaments.message != null }
        assertEquals("Le téléchargement a échoué, réessayez plus tard.", vm.etat.value!!.baseMedicaments.message)
        assertTrue(vm.etat.value!!.baseMedicaments.boutonActif)
    }

    @Test
    fun `une erreur imprévue à la lecture de l'état laisse l'écran utilisable`() {
        val vm = ReglagesViewModel({ throw IllegalStateException("imprévu") }) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals("Date des données inconnue", vm.etat.value!!.baseMedicaments.donnees)
        assertNull(vm.etat.value!!.baseMedicaments.message)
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
