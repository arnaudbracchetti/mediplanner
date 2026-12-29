package app.mediplanner.ui.ordonnances

import android.os.Looper
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Devenir
import app.mediplanner.core.Duree
import app.mediplanner.core.Effet
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Quantite
import app.mediplanner.core.TypeGeste
import app.mediplanner.core.UniteDuree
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
import kotlin.test.assertTrue
import kotlin.test.fail

/** Archiver et Commencer s'appliquent sans confirmation et s'annulent pendant 24 h ; une fin de durée se prolonge (ADR 0019). */
@RunWith(RobolectricTestRunner::class)
class AnnulerUnGesteViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val ramipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
    private var maintenant = LocalDateTime(2026, 12, 20, 10, 30)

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
    fun `archiver sans confirmation montre le bandeau, et « Annuler » rend l'ordonnance active et la boîte à sa prescription`() {
        val vm = ouvrir()
        vm.archiver(martin.id)
        attendre { vm.devenir.value != null }
        vm.choisirDevenir(base.lireStock().boites.single().id, Devenir.CompterPour(roux.lignes[0].id))
        vm.confirmerDevenir()
        attendre { vm.bandeau.value != null }

        assertEquals("Ordonnance archivée", vm.bandeau.value?.texte)
        val geste = base.gestes().single()
        assertEquals(TypeGeste.ARCHIVAGE, geste.type)
        assertEquals(maintenant, geste.le)
        assertEquals(1, geste.deplacements.size)

        maintenant = LocalDateTime(2026, 12, 21, 9, 0)
        vm.annulerGeste(martin.id)
        attendre { vm.ordonnances.value?.ordonnance(martin.id)?.statut == StatutOrdonnance.ACTIVE }

        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(martin.id)?.statut)
        assertNull(base.lire().ordonnance(martin.id)?.archiveeLe)
        assertEquals(martin.lignes[0].id, base.lireStock().boites.single().ligne)
        assertEquals(emptyList(), base.gestes())
        assertNull(vm.bandeau.value)
    }

    @Test
    fun `24 h après, l'archivage ne s'annule plus`() {
        val vm = ouvrir()
        vm.archiver(roux.id)
        attendre { vm.bandeau.value != null }

        maintenant = LocalDateTime(2026, 12, 21, 10, 30)
        vm.annulerGeste(roux.id)
        attendre { vm.erreur.value != null }

        assertEquals("Ce n'est plus possible : une prise a été notée, ou 24 h sont passées.", vm.erreur.value)
        assertEquals(StatutOrdonnance.ARCHIVEE, base.lire().ordonnance(roux.id)?.statut)
    }

    /** Le renouvellement en attente de l'ordonnance du Dr Martin : il reprend son Ramipril. */
    private fun renouvellement(): Ordonnance {
        val repris = martin.lignes[0].copy(id = LigneId("repris"), reprend = martin.lignes[0].id)
        val o = Ordonnance(OrdonnanceId("nouvelle"), LocalDate(2026, 12, 18), "Dr Martin", martin.nature, StatutOrdonnance.EN_ATTENTE, listOf(repris), remplace = martin.id)
        base.executer(listOf(Effet.OrdonnanceCreee(o)))
        return o
    }

    @Test
    fun `annuler « Commencer » remet la nouvelle en attente, l'ancienne active, et la boîte sur l'ancienne prescription`() {
        val nouvelle = renouvellement()
        val vm = ouvrir()
        vm.demarrer(nouvelle.id)
        attendre { vm.bandeau.value != null }
        assertEquals("Ordonnance commencée", vm.bandeau.value?.texte)
        assertEquals(LigneId("repris"), base.lireStock().boites.single().ligne)
        assertEquals(martin.id, base.gestes().single().remplacee)

        vm.annulerGeste(nouvelle.id)
        attendre { vm.ordonnances.value?.ordonnance(nouvelle.id)?.statut == StatutOrdonnance.EN_ATTENTE }

        assertEquals(StatutOrdonnance.EN_ATTENTE, base.lire().ordonnance(nouvelle.id)?.statut)
        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(martin.id)?.statut)
        assertEquals(martin.lignes[0].id, base.lireStock().boites.single().ligne)
    }

    @Test
    fun `une prise notée sur la nouvelle ordonnance fige « Commencer »`() {
        val nouvelle = renouvellement()
        val vm = ouvrir()
        vm.demarrer(nouvelle.id)
        attendre { vm.bandeau.value != null }
        base.executer(listOf(Effet.PriseDeclareeCreee(PriseDeclaree(PriseId("p1"), maintenant, LigneId("repris"), Quantite.unites(1)))))

        assertTrue(base.gestes().single().prisesNotees)
        vm.annulerGeste(nouvelle.id)
        attendre { vm.erreur.value != null }

        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(nouvelle.id)?.statut)
    }

    @Test
    fun `une ponctuelle archivée à la fin de sa durée se prolonge pendant 24 h`() {
        // 3 jours depuis le 1er décembre : finie le 3
        base.executer(listOf(Effet.OrdonnanceModifiee(roux.copy(nature = Nature.Ponctuelle(Duree(3, UniteDuree.JOURS))))))
        val vm = ouvrir()
        assertEquals(StatutOrdonnance.ARCHIVEE, vm.ordonnances.value?.ordonnance(roux.id)?.statut)
        assertEquals(TypeGeste.FIN_DE_DUREE, vm.gestes.value.single().type)

        vm.prolonger(roux.id, Duree(30, UniteDuree.JOURS))
        attendre { vm.ordonnances.value?.ordonnance(roux.id)?.statut == StatutOrdonnance.ACTIVE }

        assertEquals(Nature.Ponctuelle(Duree(30, UniteDuree.JOURS)), base.lire().ordonnance(roux.id)?.nature)
        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(roux.id)?.statut)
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
