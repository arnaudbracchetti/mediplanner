package app.mediplanner.ui.accueil

import android.os.Looper
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Effet
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.MouvementId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.ProduitId
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.DepotStock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/** L'annonce des prises créées après coup, vue une seule fois, même quand l'accueil relit les prises deux fois de suite. */
@RunWith(RobolectricTestRunner::class)
class AccueilViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val maintenant = LocalDateTime(2026, 12, 22, 13, 0)

    /** Compte les lectures terminées : la lecture des aspects est la dernière de l'accueil. */
    private val lectures = AtomicInteger()
    private val stock = object : DepotStock by base {
        override fun lireAspects() = base.lireAspects().also { lectures.incrementAndGet() }
    }

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = BoiteId("b${++n}")
        override fun mouvement() = MouvementId("m${++n}")
        override fun produit() = ProduitId("p${++n}")
    }

    init {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(BrouillonLigne("Ramipril 5 mg").plus(Moment.SOIR))
        base.executer(Ordonnances(emptyList()).creer(brouillon, ids).effets)
        base.executerPrises(listOf(Effet.PrisesAAnnoncer(3)))
    }

    private fun accueil() = AccueilViewModel(base, base, stock, null) { maintenant }

    @Test
    fun `une lecture remplacée par une autre avant d'avoir affiché l'annonce ne la perd pas`() {
        val vm = accueil()
        vm.rafraichir()
        // la première lecture est faite, mais l'écran ne l'a pas encore reçue : une seconde la remplace
        attendreSansAfficher { lectures.get() == 1 }
        vm.rafraichir()
        attendre { vm.etat.value != null && lectures.get() == 2 }
        assertEquals("3 prises manquées pendant que le téléphone était éteint", vm.etat.value?.annonce)
    }

    @Test
    fun `l'annonce affichée reste jusqu'à « OK », puis ne revient plus`() {
        val vm = accueil()
        vm.rafraichir()
        attendre { vm.etat.value != null }
        vm.rafraichir()
        attendre { lectures.get() == 2 }
        assertEquals("3 prises manquées pendant que le téléphone était éteint", vm.etat.value?.annonce)
        vm.fermerAnnonce()
        assertNull(vm.etat.value?.annonce)
        vm.rafraichir()
        attendre { lectures.get() == 3 }
        assertNull(vm.etat.value?.annonce)
        val autre = accueil().also { it.rafraichir() }
        attendre { lectures.get() == 4 }
        assertNull(autre.etat.value?.annonce)
    }

    private fun attendreSansAfficher(condition: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > limite) fail("condition jamais remplie")
            Thread.sleep(5)
        }
        // laisse la lecture finir de rendre son résultat au fil principal, sans l'y traiter
        Thread.sleep(50)
    }

    private fun attendre(condition: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) {
                Thread.sleep(20)
                shadowOf(Looper.getMainLooper()).idle()
                return
            }
            if (System.currentTimeMillis() > limite) fail("condition jamais remplie")
            Thread.sleep(5)
        }
    }
}
