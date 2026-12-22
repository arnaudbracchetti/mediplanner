package app.mediplanner.ui.stock

import android.os.Looper
import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.CleAspect
import app.mediplanner.core.Forme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Teinte
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.MembreGroupe
import app.mediplanner.core.Moment
import app.mediplanner.core.MouvementId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Presentation
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.Specialite
import app.mediplanner.core.StatutBoite
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.ui.pharmacie.aRapporter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/** « Choisir son aspect » depuis le détail d'une prescription : l'aspect s'enregistre pour toute la spécialité du produit. */
@RunWith(RobolectricTestRunner::class)
class AspectViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val ramipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
    private val maintenant = LocalDateTime(2026, 12, 20, 9, 0)

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = BoiteId("b${++n}")
        override fun mouvement() = MouvementId("m${++n}")
        override fun produit() = ProduitId("hors-base")
    }

    private val medicaments = object : BaseMedicaments {
        override fun groupesParSubstance(texte: String) = emptyList<GroupeGenerique>()
        override fun specialitesParNom(texte: String) = emptyList<Specialite>()
        override fun specialitesHorsGroupeParSubstance(texte: String) = emptyList<Specialite>()
        override fun specialite(cis: String): Specialite? = null
        override fun groupe(code: String): GroupeGenerique? = null
        override fun presentation(cip13: String): Presentation? =
            Presentation(cip13, "60001111", "plaquette(s) de 30 comprimé(s)", 30).takeIf { cip13 == ramipril.cip13 }
        override fun presentations(cis: String) = emptyList<Presentation>()
        override fun groupeDeLaSpecialite(cis: String): GroupeGenerique? = null
        override fun membres(codeGroupe: String) = emptyList<MembreGroupe>()
        override fun substances(cis: String) = emptyList<String>()
        override fun denominationsCommunesParSubstance(texte: String) = emptyList<DenominationCommune>()
        override fun denominationCommune(cle: String): DenominationCommune? = null
        override fun specialitesDeLaDenominationCommune(cle: String) = emptyList<Specialite>()
        override fun denominationCommuneDeLaSpecialite(cis: String): DenominationCommune? = null
        override fun synonymes(cis: String): List<String> = emptyList()
        override fun groupesParSynonyme(texte: String): List<GroupeGenerique> = emptyList()
        override fun denominationsCommunesParSynonyme(texte: String): List<DenominationCommune> = emptyList()
    }

    private val ligne: LigneId

    init {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(BrouillonLigne("Ramipril 5 mg", produitScanne = ramipril).plus(Moment.SOIR))
        val ordonnances = Ordonnances(emptyList()).creer(brouillon, ids).also { base.executer(it.effets) }.ordonnances
        ligne = ordonnances.traitement.single().id
        base.executer(base.lireStock().entrer(BrouillonEntree().ajouter(ramipril, ligne), ordonnances, maintenant, ids).effets)
    }

    @Test
    fun `toucher le produit ouvre « Choisir son aspect », « Enregistrer » le garde pour sa spécialité et referme`() {
        val vm = StockViewModel(base, base, base, medicaments, ids, { maintenant }).also { it.relire() }
        attendre { vm.aspects.value.specialites.cis.isNotEmpty() }
        assertNull(vm.aspects.value.de(ramipril))
        vm.ouvrirDetail(ligne)

        vm.ouvrirAspect(ramipril.id)
        attendre { vm.detail.value?.aspect != null }
        vm.choisirForme(Forme.ROND)
        vm.choisirTeinte(Teinte.ROSE)
        vm.enregistrerAspect()
        attendre { vm.detail.value?.aspect == null }

        val rose = Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ROSE)
        assertEquals(Aspects(mapOf(CleAspect.DeSpecialite("60001111") to rose)), base.lireAspects())
        assertEquals(rose, vm.aspects.value.de(ramipril))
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
