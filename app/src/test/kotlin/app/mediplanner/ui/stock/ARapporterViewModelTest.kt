package app.mediplanner.ui.stock

import android.os.Looper
import app.mediplanner.core.BaseMedicaments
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

/** « À rapporter en pharmacie » : cocher, sortir du stock d'un geste, annuler, ou remettre une boîte dans le traitement. */
@RunWith(RobolectricTestRunner::class)
class ARapporterViewModelTest {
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

    private fun ordonnance(ordonnances: Ordonnances, medecin: String): Ordonnances {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur(medecin).avecDuree(12)
            .ajouterLigne(BrouillonLigne("Ramipril 5 mg", produitScanne = ramipril).plus(Moment.SOIR))
        return ordonnances.creer(brouillon, ids).also { base.executer(it.effets) }.ordonnances
    }

    /** Deux boîtes de Ramipril sur la prescription du Dr Martin, archivée ; le Dr Roux prescrit aussi du Ramipril. */
    private val roux: LigneId
    private val boites: List<BoiteId>

    init {
        val martin = ordonnance(Ordonnances(emptyList()), "Dr Martin")
        val deux = ordonnance(martin, "Dr Roux")
        val ligneMartin = martin.traitement.single().id
        roux = deux.traitement.single { it.id != ligneMartin }.id
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(ramipril, ligneMartin).ajouter(ramipril, ligneMartin), deux, maintenant, ids)
        base.executer(entree.effets)
        base.executer(deux.archiver(deux.liste.first().id, LocalDate(2026, 12, 20)).effets)
        boites = entree.stock.boites.map { it.id }
    }

    private fun ouvrir(): StockViewModel =
        StockViewModel(base, base, base, medicaments, ids, { maintenant }).also {
            it.relire()
            attendre { it.stock.value != null }
        }

    @Test
    fun `« Tout cocher » puis « Rapportées en pharmacie » sort les boîtes du stock, et « Annuler » les rend`() {
        val vm = ouvrir()
        vm.ouvrirARapporter()
        assertEquals(emptySet(), vm.boitesCochees.value)

        vm.toutCocher()
        assertEquals(boites.toSet(), vm.boitesCochees.value)
        vm.rapporter()
        attendre { vm.bandeau.value != null }

        assertEquals("2 boîtes rapportées en pharmacie", vm.bandeau.value?.texte)
        assertEquals(listOf(StatutBoite.VIDE, StatutBoite.VIDE), base.lireStock().boites.map { it.statut })
        assertEquals(listOf(RaisonAjustement.RAPPORTEE, RaisonAjustement.RAPPORTEE), base.lireStock().boites.map { it.videePar })
        assertEquals(emptySet(), vm.boitesCochees.value)
        assertEquals("Plus rien à rapporter.", aRapporter(checkNotNull(vm.ordonnances.value), checkNotNull(vm.stock.value), emptySet()).vide)

        vm.annuler()
        attendre { vm.stock.value?.boites?.all { it.statut == StatutBoite.FERMEE } == true }
        assertEquals(listOf(StatutBoite.FERMEE, StatutBoite.FERMEE), base.lireStock().boites.map { it.statut })
    }

    @Test
    fun `« Garder hors suivi » ne sort que la boîte cochée`() {
        val vm = ouvrir()
        vm.ouvrirARapporter()
        vm.cocher(boites[0])
        vm.garderHorsSuivi()
        attendre { vm.bandeau.value != null }

        assertEquals("1 boîte gardée hors suivi", vm.bandeau.value?.texte)
        assertEquals(listOf(RaisonAjustement.SORTIE_DU_SUIVI, null), base.lireStock().boites.map { it.videePar })
    }

    @Test
    fun `« la remettre dans le traitement » fait passer la boîte sur la prescription du Dr Roux`() {
        val vm = ouvrir()
        vm.ouvrirARapporter()
        vm.cocher(boites[1])
        vm.remettreDansLeTraitement(boites[1], roux)
        attendre { vm.bandeau.value != null }

        assertEquals("Ramipril Biogaran 5 mg compté pour Ramipril 5 mg (Dr Roux)", vm.bandeau.value?.texte)
        assertEquals(roux, base.lireStock().boites.single { it.id == boites[1] }.ligne)
        assertEquals(emptySet(), vm.boitesCochees.value)

        vm.fermerARapporter()
        assertNull(vm.boitesCochees.value)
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
