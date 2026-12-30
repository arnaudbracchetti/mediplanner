package app.mediplanner.ui.stock

import app.mediplanner.core.ProduitId
import android.os.Looper
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Affectation
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.Nature
import app.mediplanner.core.Effet
import app.mediplanner.core.Duree
import app.mediplanner.core.Devenir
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
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.DenominationCommune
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
import kotlin.test.assertNull
import kotlin.test.fail

/** L'entrée de boîtes en cours est gardée dans la base jusqu'à validation ou abandon, et se reprend à la réouverture. */
@RunWith(RobolectricTestRunner::class)
class EntreeEnCoursViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val ramipril = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = BoiteId("b${++n}")
        override fun mouvement() = MouvementId("m${++n}")
        override fun produit() = ProduitId("hors-base")
    }

    /** La base médicaments ne connaît que 25 paracétamols : le produit scanné vient du stock. */
    private val medicaments = object : BaseMedicaments {
        override fun groupesParSubstance(texte: String) = emptyList<GroupeGenerique>()
        override fun specialitesParNom(texte: String) =
            if ("paracetamol".startsWith(texte)) (1..25).map { Specialite("p$it", "PARACETAMOL %02d 500 mg, comprimé".format(it)) } else emptyList()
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

    private var horloge = 0L

    /** Deux prescriptions du Dr Martin, toutes deux équivalentes au Ramipril scanné à la saisie. */
    private val lignes: List<LigneId> = run {
        val brouillon = listOf("Ramipril 5 mg", "Ramipril 5 mg bis").fold(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(12),
        ) { b, libelle -> b.ajouterLigne(BrouillonLigne(libelle, produitScanne = ramipril).plus(Moment.SOIR)) }
        val creee = Ordonnances(emptyList()).creer(brouillon, ids)
        base.executer(creee.effets)
        creee.ordonnances.traitement.map { it.id }
    }

    private fun ouvrir(): StockViewModel =
        StockViewModel(base, base, base, medicaments, ids, { LocalDateTime(2026, 12, 19, 10, 30) }, { horloge += 2_000; horloge }).also {
            it.relire()
            attendre { it.stock.value != null }
        }

    /** Trois Ramipril scannés, la première rangée choisie et une boîte entamée, puis l'appli s'arrête. */
    private fun entreeLaissee(): StockViewModel {
        val vm = ouvrir()
        vm.commencerEntree()
        repeat(3) { vm.codeLu(checkNotNull(ramipril.cip13)) {} }
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 3 }
        vm.voirRecapitulatif()
        vm.choisir(0, lignes[0])
        vm.entamer(0)
        vm.restantes(1, "12")
        attendre { base.lireEntree() == vm.entree.value?.brouillon }
        return vm
    }

    @Test
    fun `« Annuler » sur le bandeau retire la boîte qu'on vient de scanner, qui peut être scannée de nouveau`() {
        val vm = ouvrir()
        vm.commencerEntree()
        vm.codeLu("(01)03400930000038(21)S1") {}
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 1 }
        vm.codeLu("(01)03400930000038(21)S2") {}
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 2 }
        assertEquals("Ramipril Biogaran 5 mg ajouté (2\u00A0boîtes) : prescription à choisir", vm.entree.value?.bandeau)

        vm.annulerScan()

        assertEquals(1, vm.entree.value?.brouillon?.nombreDeBoites)
        assertEquals("Scan annulé : Ramipril Biogaran 5 mg retiré", vm.entree.value?.bandeau)
        assertNull(vm.entree.value?.annulable)
        attendre { base.lireEntree() == vm.entree.value?.brouillon }
        vm.codeLu("(01)03400930000038(21)S2") {}
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 2 }
    }

    @Test
    fun `une lecture qui n'ajoute rien, ou le récapitulatif ouvert, ne laisse plus rien à annuler`() {
        val vm = ouvrir()
        vm.commencerEntree()
        vm.codeLu("(01)03400930000038(21)S1") {}
        attendre { vm.entree.value?.annulable != null }
        vm.codeLu("(01)03400930000038(21)S1") {}
        attendre { vm.entree.value?.bandeau == "Boîte déjà scannée" }
        assertNull(vm.entree.value?.annulable)
        vm.annulerScan()
        assertEquals(1, vm.entree.value?.brouillon?.nombreDeBoites)

        vm.codeLu("(01)03400930000038(21)S2") {}
        attendre { vm.entree.value?.annulable != null }
        vm.voirRecapitulatif()
        vm.reprendreScan()
        vm.annulerScan()
        assertEquals(2, vm.entree.value?.brouillon?.nombreDeBoites)
    }

    @Test
    fun `le bip au scan est lu dans les réglages, coupé tant qu'il n'a jamais été réglé`() {
        assertEquals(false, ouvrir().bipScan.value)
        base.enregistrerBipScan(true)
        val vm = ouvrir()
        attendre { vm.bipScan.value }
    }

    @Test
    fun `un produit inconnu de la base se complète, entre en stock, puis se retrouve par son CIP13 au scan suivant`() {
        val vm = ouvrir()
        vm.commencerEntree()
        vm.codeLu("(01)03400930000090(21)S1") {}
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 1 }
        assertEquals("Produit inconnu ajouté : complète-le au récapitulatif", vm.entree.value?.bandeau)
        vm.voirRecapitulatif()
        vm.nom(0, "Tahor 20 mg")
        vm.unites(0, "28")
        vm.ouvrirRattachement(0)
        attendre { vm.entree.value?.feuille != null }
        vm.rattacher(lignes[0])
        attendre { vm.entree.value?.brouillon?.rangees?.single()?.ligne == lignes[0] }
        attendre { base.lireEntree() == vm.entree.value?.brouillon }
        vm.valider()
        attendre { vm.entree.value == null }

        assertEquals(Produit("3400930000090", "Tahor 20 mg", "", 28), base.lireStock().produitDuCip13("3400930000090"))
        val suivant = ouvrir()
        suivant.commencerEntree()
        suivant.codeLu("(01)03400930000090(21)S2") {}
        attendre { suivant.entree.value?.brouillon?.nombreDeBoites == 1 }
        assertEquals("Tahor 20 mg ajouté", suivant.entree.value?.bandeau)
    }

    @Test
    fun `« Saisir à la main » hors base ajoute le produit au récapitulatif, et le retour remonte d'une étape`() {
        val vm = ouvrir()
        vm.commencerEntree()
        vm.ouvrirSaisie()
        vm.texteSaisie("Arnica")
        vm.ouvrirHorsBase()
        assertEquals(HorsBaseTape(nom = "Arnica"), vm.entree.value?.saisie?.horsBase)
        vm.retourSaisie()
        assertEquals(null, vm.entree.value?.saisie?.horsBase)
        vm.ouvrirHorsBase()
        vm.nomHorsBase("Arnica montana 9 CH")
        vm.unitesHorsBase("80 granules")
        vm.ajouterHorsBase()
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 1 }

        val rangee = checkNotNull(vm.entree.value).brouillon.rangees.single()
        assertEquals(Produit(ProduitId("hors-base"), null, "Arnica montana 9 CH", "", 80), rangee.produit)
        assertNull(vm.entree.value?.saisie)
        assertEquals(EtapeEntree.SCAN, vm.entree.value?.etape)
        attendre { base.lireEntree() == vm.entree.value?.brouillon }
    }

    @Test
    fun `« Voir plus » montre la suite d'une longue liste, et « Il n'est pas dans la base » n'apparaît qu'à la fin`() {
        val vm = ouvrir()
        vm.commencerEntree()
        vm.ouvrirSaisie()
        vm.texteSaisie("paracetamol")
        attendre { vm.entree.value?.saisie?.cherche == "paracetamol" }
        val premiere = saisieALaMain(checkNotNull(vm.entree.value?.saisie))
        assertEquals(20, premiere.options.size)
        assertEquals(null, premiere.horsBaseLien)

        vm.voirPlusSaisie()
        attendre { vm.entree.value?.saisie?.resultats?.size == 25 }

        val toutes = saisieALaMain(checkNotNull(vm.entree.value?.saisie))
        assertEquals("Paracetamol 25 500 mg", toutes.options.last().libelle)
        assertEquals(null, toutes.voirPlus)
        assertEquals("Je ne le trouve pas", toutes.horsBaseLien)
    }

    @Test
    fun `chaque geste du récapitulatif est gardé, et l'entrée se reprend à la réouverture`() {
        val laissee = checkNotNull(entreeLaissee().entree.value).brouillon

        val vm = ouvrir()
        vm.commencerEntree()

        assertEquals(laissee, vm.reprise.value)
        assertEquals("Reprendre l'entrée en cours (3 boîtes)", feuilleReprise(checkNotNull(vm.reprise.value).nombreDeBoites).reprendre)
        assertNull(vm.entree.value)
        vm.reprendreEntree()
        assertEquals(laissee, vm.entree.value?.brouillon)
        assertEquals(EtapeEntree.RECAPITULATIF, vm.entree.value?.etape)
        assertNull(vm.reprise.value)
    }

    @Test
    fun `« Recommencer » oublie l'entrée laissée et ouvre le scanner sur un récapitulatif vide`() {
        entreeLaissee()
        val vm = ouvrir()
        vm.commencerEntree()

        vm.recommencerEntree()

        assertEquals(EtapeEntree.SCAN, vm.entree.value?.etape)
        assertEquals(0, vm.entree.value?.brouillon?.nombreDeBoites)
        attendre { base.lireEntree() == null }
    }

    @Test
    fun `« Entrer en stock » efface l'entrée en cours avec l'entrée des boîtes`() {
        val vm = entreeLaissee()
        vm.choisir(1, lignes[1])
        vm.valider()

        attendre { vm.entree.value == null }
        attendre { base.lireStock().boites.size == 3 }
        assertNull(base.lireEntree())
    }

    @Test
    fun `« Entrer des boîtes » touché avant la lecture de la base n'efface pas l'entrée laissée`() {
        val laissee = checkNotNull(entreeLaissee().entree.value).brouillon
        val vm = StockViewModel(base, base, base, medicaments, ids, { LocalDateTime(2026, 12, 19, 10, 30) })

        vm.commencerEntree()
        vm.relire()
        attendre { vm.stock.value != null }
        vm.commencerEntree()

        assertEquals(laissee, vm.reprise.value)
        assertEquals(laissee, base.lireEntree())
    }

    @Test
    fun `l'abandon efface l'entrée en cours`() {
        val vm = entreeLaissee()

        vm.abandonner()

        attendre { base.lireEntree() == null }
        vm.commencerEntree()
        assertNull(vm.reprise.value)
    }

    /** Le Ramipril S1 entré en stock puis jeté : une boîte vide, et le scanner rouvert sur une nouvelle boîte S0. */
    private fun boiteVideePuisScan(): Pair<StockViewModel, BoiteId> {
        val vm = ouvrir()
        vm.commencerEntree()
        vm.codeLu("(01)03400930000038(21)S1") {}
        vm.choisirPuisEntrer()
        val boite = base.lireStock().boites.single()
        base.executer(base.lireStock().ajuster(boite.id, RaisonAjustement.JETE, null, null, LocalDateTime(2026, 12, 19, 11, 0), ids).effets)
        vm.relire()
        attendre { vm.stock.value?.boites?.single()?.statut == StatutBoite.VIDE }
        vm.commencerEntree()
        vm.codeLu("(01)03400930000038(21)S0") {}
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 1 }
        return vm to boite.id
    }

    @Test
    fun `une boîte vidée rescannée n'entre pas d'office, « Remettre en stock » la fait revenir elle-même à « Entrer en stock »`() {
        val (vm, vide) = boiteVideePuisScan()
        vm.codeLu("(01)03400930000038(21)S1") {}
        attendre { vm.entree.value?.aRemettre != null }

        assertEquals("Ramipril Biogaran 5 mg : boîte vidée le 19 déc.", vm.entree.value?.bandeau)
        assertEquals(1, vm.entree.value?.brouillon?.nombreDeBoites)
        vm.remettreDepuisScan()
        assertEquals(2, vm.entree.value?.brouillon?.nombreDeBoites)
        assertNull(vm.entree.value?.aRemettre)

        vm.voirRecapitulatif()
        vm.choisir(0, lignes[0])
        vm.restantes(1, "12")
        vm.valider()
        attendre { vm.entree.value == null && base.lireStock().boites.size == 2 }

        val boites = base.lireStock().boites
        assertEquals(listOf("S1", "S0"), boites.map { it.serie })
        assertEquals(vide, boites.first().id)
        assertEquals(StatutBoite.ENTAMEE, boites.first().statut)
        assertEquals(Quantite.unites(12), boites.first().unitesRestantes)
    }

    @Test
    fun `sans réponse au bandeau, la boîte vidée reste hors de l'entrée`() {
        val (vm, _) = boiteVideePuisScan()
        vm.codeLu("(01)03400930000038(21)S1") {}
        attendre { vm.entree.value?.aRemettre != null }

        vm.codeLu("(01)03400930000038(21)S2") {}
        attendre { vm.entree.value?.brouillon?.nombreDeBoites == 2 }

        assertNull(vm.entree.value?.aRemettre)
        assertEquals(listOf("S0", "S2"), vm.entree.value?.brouillon?.rangees?.flatMap { r -> r.codes.map { it?.serie } })
    }

    /**
     * Le renouvellement du Dr Martin, en attente : il reprend la première prescription seulement. Une boîte de Kardégic, rattachée
     * à la main, est déjà sur la seconde, qui ne sera pas reprise : aucune prescription de la nouvelle ordonnance ne lui convient.
     */
    private fun renouvellementEnAttente(): OrdonnanceId {
        val martin = base.lire().liste.single()
        val kardegic = BrouillonEntree().ajouter(Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", 30), Affectation.Manuelle(lignes[1], Quantite.unites(1)))
        val deja = base.lireStock().entrer(kardegic, base.lire(), LocalDateTime(2026, 12, 14, 9, 0), ids)
        base.executer(deja.effets)
        val enAttente = Ordonnance(
            OrdonnanceId("attente"), LocalDate(2026, 12, 18), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.EN_ATTENTE,
            listOf(martin.lignes[0].copy(id = LigneId("reprise"), reprend = lignes[0])), remplace = martin.id,
        )
        base.executer(listOf(Effet.OrdonnanceCreee(enAttente)))
        return enAttente.id
    }

    /** Un Ramipril scanné, puis le récapitulatif. */
    private fun StockViewModel.unRamiprilAuRecapitulatif() {
        commencerEntree()
        codeLu(checkNotNull(ramipril.cip13)) {}
        attendre { entree.value?.brouillon?.nombreDeBoites == 1 }
        voirRecapitulatif()
    }

    @Test
    fun `« Commencer » range la boîte sur la nouvelle ordonnance, qui démarre au bouton final avec la feuille des boîtes restantes`() {
        val attente = renouvellementEnAttente()
        val vm = ouvrir()
        vm.unRamiprilAuRecapitulatif()
        assertEquals(listOf(attente), vm.entree.value?.brouillon?.aProposer)

        vm.commencerOrdonnance(attente)
        attendre { vm.entree.value?.brouillon?.rangees?.single()?.ligne == LigneId("reprise") }
        attendre { base.lireEntree() == vm.entree.value?.brouillon }
        vm.valider()

        // la boîte de la prescription non reprise reste à décider : rien n'est encore écrit
        val devenir = checkNotNull(vm.entree.value?.devenir)
        assertEquals(StatutOrdonnance.EN_ATTENTE, base.lire().ordonnance(attente)?.statut)
        assertEquals(Devenir.HorsTraitement, devenir.rangees.single().boites.single().devenir)
        vm.confirmerDevenir()
        attendre { vm.entree.value == null }

        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(attente)?.statut)
        assertEquals(LocalDate(2026, 12, 19), base.lire().liste.first { it.id != attente }.archiveeLe)
        assertEquals(listOf(lignes[1], LigneId("reprise")), base.lireStock().boites.map { it.ligne })
        assertEquals(1, base.lireStock().horsTraitement(base.lire()).size)
        assertEquals(StatutOrdonnance.ACTIVE, vm.ordonnances.value?.ordonnance(attente)?.statut)
        assertNull(base.lireEntree())
    }

    @Test
    fun `abandonner l'entrée après « Commencer » ne démarre rien, et la réponse se reprend avec l'entrée laissée`() {
        val attente = renouvellementEnAttente()
        val vm = ouvrir()
        vm.unRamiprilAuRecapitulatif()
        vm.commencerOrdonnance(attente)
        attendre { base.lireEntree()?.commencees == listOf(attente) }

        val reprise = ouvrir()
        reprise.commencerEntree()
        reprise.reprendreEntree()
        assertEquals(LigneId("reprise"), reprise.entree.value?.brouillon?.rangees?.single()?.ligne)
        reprise.abandonner()
        attendre { base.lireEntree() == null }

        assertEquals(StatutOrdonnance.EN_ATTENTE, base.lire().ordonnance(attente)?.statut)
    }

    @Test
    fun `« Pas maintenant » laisse la boîte aux prescriptions actives et l'ordonnance en attente`() {
        val attente = renouvellementEnAttente()
        val vm = ouvrir()
        vm.unRamiprilAuRecapitulatif()

        vm.pasMaintenant(attente)
        assertEquals(emptyList(), vm.entree.value?.brouillon?.aProposer)
        vm.choisir(0, lignes[0])
        vm.valider()
        attendre { vm.entree.value == null }

        assertEquals(StatutOrdonnance.EN_ATTENTE, base.lire().ordonnance(attente)?.statut)
        assertEquals(listOf(lignes[1], lignes[0]), base.lireStock().boites.map { it.ligne })
    }

    /** Le Ramipril scanné est choisi sur la première prescription et entre en stock. */
    private fun StockViewModel.choisirPuisEntrer() {
        attendre { entree.value?.brouillon?.nombreDeBoites == 1 }
        voirRecapitulatif()
        choisir(0, lignes[0])
        valider()
        attendre { entree.value == null && base.lireStock().boites.size == 1 }
        relire()
        attendre { stock.value?.boites?.size == 1 }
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
