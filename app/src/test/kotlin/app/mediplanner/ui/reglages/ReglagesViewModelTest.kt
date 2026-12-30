package app.mediplanner.ui.reglages

import android.os.Looper
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.donnees.DepotReglages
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

    private val seuils = object : DepotReglages {
        var seuil = SeuilCouverture(7)
        var horizon = HorizonPharmacie(30)
        var rappels = true
        override fun lireSeuilCouverture() = seuil
        override fun enregistrer(seuil: SeuilCouverture) {
            this.seuil = seuil
        }
        override fun lireHorizonPharmacie() = horizon
        override fun enregistrer(horizon: HorizonPharmacie) {
            this.horizon = horizon
        }
        override fun lireRappelsStockBas() = rappels
        override fun enregistrerRappelsStockBas(actifs: Boolean) {
            rappels = actifs
        }
        var bip = false
        override fun lireBipScan() = bip
        override fun enregistrerBipScan(actif: Boolean) {
            bip = actif
        }
    }

    private fun etatBase() = EtatBaseMedicaments(publication, null, dernierResultat, appliTropAncienne = false)

    @Test
    fun `à l'ouverture, l'état de la base installée est lu`() {
        val vm = ReglagesViewModel(seuils, ::etatBase) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals("Données du 14 décembre 2026", vm.etat.value!!.baseMedicaments.donnees)
    }

    @Test
    fun `pendant la vérification le bouton est inactif, puis le résultat et la nouvelle date des données s'affichent`() {
        val libere = CountDownLatch(1)
        val vm = ReglagesViewModel(seuils, ::etatBase) {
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
        val vm = ReglagesViewModel(seuils, ::etatBase) { throw IllegalStateException("imprévu") }
        attendre { vm.etat.value != null }
        vm.mettreAJour()
        attendre { vm.etat.value!!.baseMedicaments.message != null }
        assertEquals("Le téléchargement a échoué, réessayez plus tard.", vm.etat.value!!.baseMedicaments.message)
        assertTrue(vm.etat.value!!.baseMedicaments.boutonActif)
    }

    @Test
    fun `une erreur imprévue à la lecture de l'état laisse l'écran utilisable`() {
        val vm = ReglagesViewModel(seuils, { throw IllegalStateException("imprévu") }) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals("Date des données inconnue", vm.etat.value!!.baseMedicaments.donnees)
        assertNull(vm.etat.value!!.baseMedicaments.message)
    }

    @Test
    fun `le seuil de couverture réglé est lu à l'ouverture, puis chaque toucher sur − ou + l'enregistre`() {
        seuils.seuil = SeuilCouverture(10)
        val vm = ReglagesViewModel(seuils, ::etatBase) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals("10 jours", vm.etat.value!!.stock.seuil)

        vm.plusSeuil()
        attendre { vm.etat.value!!.stock.seuil == "11 jours" }
        vm.moinsSeuil()
        vm.moinsSeuil()
        attendre { vm.etat.value!!.stock.seuil == "9 jours" }

        attendre { seuils.seuil == SeuilCouverture(9) }
    }

    @Test
    fun `l'horizon de la liste pharmacie réglé est lu à l'ouverture, puis chaque toucher sur − ou + le change de 5 jours et l'enregistre`() {
        seuils.horizon = HorizonPharmacie(60)
        val vm = ReglagesViewModel(seuils, ::etatBase) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals("60 jours", vm.etat.value!!.stock.horizon)

        vm.plusHorizon()
        vm.plusHorizon()
        vm.moinsHorizon()
        attendre { vm.etat.value!!.stock.horizon == "65 jours" }

        attendre { seuils.horizon == HorizonPharmacie(65) }
    }

    /** Fait tourner le fil principal jusqu'à ce que [condition] soit vraie, les lectures se faisant sur un autre fil. */
    @Test
    fun `l'interrupteur des rappels de stock bas est lu à l'ouverture, puis chaque toucher le bascule et l'enregistre`() {
        seuils.rappels = false
        val vm = ReglagesViewModel(seuils, ::etatBase) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals(false, vm.etat.value!!.stock.rappels)

        vm.basculerRappels()

        attendre { vm.etat.value!!.stock.rappels }
        attendre { seuils.rappels }
    }

    @Test
    fun `le bip au scan, coupé au départ, s'active et s'enregistre`() {
        val vm = ReglagesViewModel(seuils, ::etatBase) { ResultatMiseAJour.AJour }
        attendre { vm.etat.value != null }
        assertEquals(false, vm.etat.value!!.stock.bip)

        vm.basculerBip()

        attendre { vm.etat.value!!.stock.bip }
        attendre { seuils.bip }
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
