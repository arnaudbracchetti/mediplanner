package app.mediplanner.ui.ordonnances

import android.database.SQLException
import android.os.Looper
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.MouvementId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Specialite
import app.mediplanner.donnees.BaseUtilisateur
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * « Ajouter la ligne » : le doublon se cherche dans la base médicaments hors du thread principal, et une base illisible
 * n'empêche pas d'ajouter la ligne.
 */
@RunWith(RobolectricTestRunner::class)
class DoublonViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val maintenant = LocalDateTime(2026, 12, 20, 10, 30)
    private val triatec = Specialite("60001", "TRIATEC 5 mg, comprimé sécable")
    private val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = BoiteId("b${++n}")
        override fun mouvement() = MouvementId("m${++n}")
        override fun produit() = ProduitId("hors-base")
    }

    init {
        // Triatec 5 mg chez le Dr Roux.
        val roux = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Roux").avecDuree(12)
            .ajouterLigne(BrouillonLigne("Triatec 5 mg", rattachement = Rattachement.Specialite(triatec.cis)).plus(Moment.SOIR))
        base.executer(Ordonnances(emptyList()).creer(roux, ids).effets)
    }

    /** Une base médicaments qui ne connaît que le groupe de Triatec, et note si on l'interroge sur le thread principal. */
    private class Medicaments(private val illisible: Boolean = false) : BaseMedicaments by BaseMedicamentsDeTest() {
        var surLeThreadPrincipal = false

        override fun groupeDeLaSpecialite(cis: String): GroupeGenerique? {
            if (Looper.myLooper() == Looper.getMainLooper()) surLeThreadPrincipal = true
            if (illisible) throw SQLException("base illisible")
            return if (cis == "60001") GroupeGenerique("9001", "") else null
        }
    }

    private fun ouvrir(medicaments: BaseMedicaments) = OrdonnancesViewModel(base, base, base, medicaments, ids, { maintenant }).also {
        it.relire()
        attendre { it.ordonnances.value != null }
        it.commencerSaisie()
        it.modifier { s -> s.avecPrescripteur("Dr Martin").avecDuree("12").ouvrirRecherche() }
    }

    private fun OrdonnancesViewModel.choisirEtAjouter(entree: EntreeMedicament) {
        modifier { it.taper("x").avecResultats("x", listOf(entree)).choisir(entree).plus(Moment.MATIN) }
        ajouterLigne()
    }

    @Test
    fun `Ramipril 5 mg avertit de Triatec 5 mg, cherché dans la base hors du thread principal`() {
        val medicaments = Medicaments()
        val vm = ouvrir(medicaments)

        vm.choisirEtAjouter(ramipril)
        attendre { (vm.saisie.value?.etape as? Etape.Posologie)?.doublon != null }

        assertEquals("Dr Roux", assertIs<Etape.Posologie>(vm.saisie.value?.etape).doublon?.prescripteur)
        assertFalse(medicaments.surLeThreadPrincipal)
    }

    @Test
    fun `le doublon s'annonce dès le choix du médicament, avant de remplir la posologie`() {
        val vm = ouvrir(Medicaments())

        vm.modifier { it.taper("x").avecResultats("x", listOf(ramipril)).choisir(ramipril) }
        attendre { (vm.saisie.value?.etape as? Etape.Posologie)?.doublon != null }

        val etape = assertIs<Etape.Posologie>(vm.saisie.value?.etape)
        assertEquals("Dr Roux", etape.doublon?.prescripteur)
        assertTrue(etape.doublonAuChoix)
    }

    @Test
    fun `une base illisible n'empêche pas d'ajouter la ligne`() {
        val vm = ouvrir(Medicaments(illisible = true))

        vm.choisirEtAjouter(ramipril)
        attendre { vm.saisie.value?.etape == Etape.EnTete }

        assertEquals(listOf("Ramipril 5 mg"), vm.saisie.value?.brouillon?.lignes?.map { it.libelle })
    }

    @Test
    fun `une base illisible avertit quand même du même rattachement`() {
        val vm = ouvrir(Medicaments(illisible = true))

        vm.choisirEtAjouter(triatec)
        attendre { (vm.saisie.value?.etape as? Etape.Posologie)?.doublon != null }

        assertEquals("Dr Roux", assertIs<Etape.Posologie>(vm.saisie.value?.etape).doublon?.prescripteur)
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
