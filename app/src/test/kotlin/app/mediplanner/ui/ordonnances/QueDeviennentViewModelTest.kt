package app.mediplanner.ui.ordonnances

import android.os.Looper
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Devenir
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
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.Specialite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.donnees.BaseUtilisateur
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail

/** « Que deviennent ces boîtes ? » s'ouvre sur le geste, l'annule avec « Annuler », ou l'enregistre avec ses réaffectations. */
@RunWith(RobolectricTestRunner::class)
class QueDeviennentViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val ramipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
    private val maintenant = LocalDateTime(2026, 12, 20, 10, 30)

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
        override fun presentation(cip13: String): Presentation? = null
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

    /** Le Ramipril du Dr Martin et celui du Dr Roux (ponctuelle), le même produit scanné ; une boîte sur celui du Dr Martin. */
    private val ordonnances: Ordonnances = run {
        fun brouillon(prescripteur: String, date: LocalDate, ponctuelle: Boolean) =
            BrouillonOrdonnance.nouvelle(date).avecPrescripteur(prescripteur).let { if (ponctuelle) it.ponctuelle() else it.avecDuree(3) }
                .ajouterLigne(BrouillonLigne("Ramipril 5 mg", produitScanne = ramipril).plus(Moment.SOIR))
        val martin = Ordonnances(emptyList()).creer(brouillon("Dr Martin", LocalDate(2026, 10, 1), ponctuelle = false), ids)
        val roux = martin.ordonnances.creer(brouillon("Dr Roux", LocalDate(2026, 12, 1), ponctuelle = true), ids)
        base.executer(martin.effets + roux.effets)
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(ramipril, roux.ordonnances.traitement[0].id), roux.ordonnances, maintenant, ids)
        base.executer(entree.effets)
        roux.ordonnances
    }
    private val martin = ordonnances.liste[0]
    private val roux = ordonnances.liste[1]

    private fun ouvrir() = OrdonnancesViewModel(base, base, base, medicaments, ids, { maintenant }).also {
        it.relire()
        attendre { it.ordonnances.value != null }
    }

    @Test
    fun `« Annuler » dans la feuille annule l'archivage lui-même`() {
        val vm = ouvrir()
        vm.archiver(martin.id)
        attendre { vm.devenir.value != null }

        val feuille = checkNotNull(vm.devenir.value).feuille
        assertEquals(listOf("Compter pour Ramipril 5 mg (Dr Roux)", "À rapporter en pharmacie"), feuille.rangees.single().boites.single().options.map { it.texte })
        vm.annulerDevenir()

        assertNull(vm.devenir.value)
        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(martin.id)?.statut)
        assertEquals(martin.lignes[0].id, base.lireStock().boites.single().ligne)
    }

    @Test
    fun `le bouton de la feuille archive et réaffecte ensemble`() {
        val vm = ouvrir()
        vm.archiver(martin.id)
        attendre { vm.devenir.value != null }
        vm.choisirDevenir(base.lireStock().boites.single().id, Devenir.CompterPour(roux.lignes[0].id))
        vm.confirmerDevenir()
        attendre { vm.devenir.value == null && vm.ordonnances.value?.ordonnance(martin.id)?.statut == StatutOrdonnance.ARCHIVEE }

        assertEquals(StatutOrdonnance.ARCHIVEE, base.lire().ordonnance(martin.id)?.statut)
        assertEquals(roux.lignes[0].id, base.lireStock().boites.single().ligne)
    }

    @Test
    fun `« Hors traitement » archive sans toucher la boîte`() {
        val vm = ouvrir()
        vm.archiver(martin.id)
        attendre { vm.devenir.value != null }
        vm.choisirDevenir(base.lireStock().boites.single().id, Devenir.HorsTraitement)
        vm.confirmerDevenir()
        attendre { vm.devenir.value == null && vm.ordonnances.value?.ordonnance(martin.id)?.statut == StatutOrdonnance.ARCHIVEE }

        assertEquals(martin.lignes[0].id, base.lireStock().boites.single().ligne)
        assertEquals(1, base.lireStock().horsTraitement(base.lire()).size)
    }

    @Test
    fun `une ponctuelle arrivée au bout de sa durée s'archive sans question`() {
        val vm = ouvrir()
        // la boîte passe d'abord sur le Dr Roux, dont la durée de 3 jours depuis le 1er décembre est écoulée
        vm.archiver(martin.id)
        attendre { vm.devenir.value != null }
        vm.confirmerDevenir()
        attendre { vm.devenir.value == null && vm.ordonnances.value?.ordonnance(martin.id)?.statut == StatutOrdonnance.ARCHIVEE }

        vm.commencerModification(roux.id)
        vm.reviser { it.avecDuree("3").ouvrirRecapitulatif() }
        assertNotNull(vm.modification.value)
        vm.validerModification()
        attendre { vm.modification.value == null }

        assertNull(vm.devenir.value)
        assertEquals(StatutOrdonnance.ARCHIVEE, base.lire().ordonnance(roux.id)?.statut)
        assertEquals(roux.lignes[0].id, base.lireStock().boites.single().ligne)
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
