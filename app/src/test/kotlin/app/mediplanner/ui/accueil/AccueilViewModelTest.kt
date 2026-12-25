package app.mediplanner.ui.accueil

import android.os.Looper
import app.mediplanner.core.BoiteId
import app.mediplanner.core.TypeMouvement
import app.mediplanner.core.Quantite
import app.mediplanner.core.Produit
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Effet
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.MouvementId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Prises
import app.mediplanner.core.ProduitId
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.IdentifiantsAleatoires
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/**
 * L'annonce des prises créées après coup, vue une seule fois, même quand l'accueil relit les prises deux fois de suite ; et
 * la feuille « Modifier », de l'écran à la base.
 */
@RunWith(RobolectricTestRunner::class)
class AccueilViewModelTest {
    private val base = BaseUtilisateur(RuntimeEnvironment.getApplication(), nom = null)
    private val maintenant = LocalDateTime(2026, 12, 22, 13, 0)
    private var heure = maintenant

    /** Appelé après chaque lecture du stock, sur son fil : pour glisser un geste au milieu d'une correction. */
    @Volatile private var apresLectureDuStock: () -> Unit = {}

    /** Compte les lectures terminées : la lecture des aspects est la dernière de l'accueil. */
    private val lectures = AtomicInteger()
    private val stock = object : DepotStock by base {
        override fun lireAspects() = base.lireAspects().also { lectures.incrementAndGet() }
        override fun lireStock() = base.lireStock().also { apresLectureDuStock() }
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
            .ajouterLigne(BrouillonLigne("Ramipril 5 mg").plus(Moment.SOIR).plus(Moment.COUCHER))
        base.executer(Ordonnances(emptyList()).creer(brouillon, ids).effets)
        base.executerPrises(listOf(Effet.PrisesAAnnoncer(3)))
    }

    private fun accueil() = AccueilViewModel(base, base, stock, null) { heure }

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

    /** À 19h45, le soir (19h30) attend ; une boîte de Ramipril en stock. */
    private fun accueilDuSoir(): AccueilViewModel {
        val o = base.lire()
        val ramipril = o.traitement.single().id
        val produit = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette de 30 comprimés", 30)
        base.executer(listOf(Effet.ProduitCree(produit), Effet.EquivalenceCreee(Equivalence(produit.id, ramipril, Quantite.unites(1)))))
        base.executer(base.lireStock().entrer(BrouillonEntree().ajouter(produit, ramipril), o, maintenant, ids).effets)
        base.genererPrises(maintenant)
        heure = LocalDateTime(2026, 12, 22, 19, 45)
        return accueil().also { vm ->
            vm.rafraichir()
            attendre { vm.etat.value?.prise != null }
        }
    }

    private fun unites() = base.lireStock().boites.single().unitesRestantes

    @Test
    fun `l'appui sur la notification d'une prise l'affiche, même avant la première lecture`() {
        base.genererPrises(LocalDateTime(2026, 12, 22, 13, 0))
        heure = LocalDateTime(2026, 12, 22, 22, 35)
        val coucher = base.genererPrises(heure).liste.first { it.moment == Moment.COUCHER }
        val vm = accueil()

        vm.ouvrirPrise(coucher.id)
        vm.rafraichir()

        attendre { vm.etat.value?.prise?.id == coucher.id }
        assertNull(vm.modification.value)
    }

    @Test
    fun `l'appui sur la notification d'une prise manquée ouvre sa feuille « Modifier », une seule fois`() {
        base.genererPrises(maintenant)
        heure = LocalDateTime(2026, 12, 22, 21, 40)
        val soir = base.genererPrises(heure).liste.first { it.moment == Moment.SOIR }
        val vm = accueil()

        vm.ouvrirPrise(soir.id)

        attendre { vm.modification.value != null }
        vm.fermerModification()
        val avant = lectures.get()
        vm.rafraichir()
        attendre { lectures.get() == avant + 1 }
        assertNull(vm.modification.value)
    }

    @Test
    fun `« Modifier » de la snackbar ouvre la prise notée, et tout décocher la rend sautée et rend ses unités`() {
        val vm = accueilDuSoir()
        vm.noter()
        vm.ouvrirModificationNotee()
        assertNull(vm.confirmation.value)
        attendre { vm.modification.value != null }
        val tuile = vm.modification.value!!.saisie!!.tuiles.single()
        vm.basculerModification(tuile.id)
        vm.enregistrerModification()
        attendre { vm.modification.value == null && vm.etat.value?.prise?.etiquette == Etiquette.Neutre("sautée") }
        attendre { unites() == Quantite.unites(30) }
        assertEquals(
            listOf(TypeMouvement.ENTREE_DE_BOITE, TypeMouvement.OUVERTURE, TypeMouvement.PRISE, TypeMouvement.PRISE_ANNULEE),
            base.mouvements().map { it.type },
        )
    }

    @Test
    fun `une prise notée garde le produit qu'elle a décompté, même quand la suivante sortira d'une autre boîte`() {
        accueilDuSoir()
        val ramipril = base.lire().traitement.single().id
        val dix = Produit("3400930000052", "Ramipril 10 mg", "plaquette de 30 comprimés", 30)
        base.executer(listOf(Effet.ProduitCree(dix), Effet.EquivalenceCreee(Equivalence(dix.id, ramipril, Quantite.unites(2)))))
        base.executer(base.lireStock().entrer(BrouillonEntree().ajouter(dix, ramipril), base.lire(), maintenant, ids).effets)
        // le 10 mg n'a plus qu'un quart de comprimé : entamé, il passe d'abord, et la prise du soir le vide
        val boite = base.lireStock().boites.single { it.produit == dix.id }.id
        base.executer(base.lireStock().ajuster(boite, RaisonAjustement.INVENTAIRE, Quantite.QUART, null, maintenant, ids).effets)
        val vm = accueil().also { it.rafraichir() }
        fun quantite() = vm.etat.value?.prise?.tuiles?.single()?.quantite
        attendre { vm.etat.value?.prise != null }
        assertEquals("¼ comprimé de Ramipril 10 mg", quantite())

        vm.noter()
        assertEquals("¼ comprimé de Ramipril 10 mg", quantite())
        vm.ouvrirModificationNotee()
        assertEquals("¼ comprimé de Ramipril 10 mg", vm.modification.value!!.saisie!!.tuiles.single().quantite)

        // relu en base : pareil
        attendre { base.lireStock().boites.single { it.id == boite }.unitesRestantes.estZero }
        val relu = accueil().also { it.rafraichir() }
        attendre { relu.etat.value?.prise != null }
        assertEquals("¼ comprimé de Ramipril 10 mg", relu.etat.value?.prise?.tuiles?.single()?.quantite)
    }

    @Test
    fun `annuler la prise la remet en retard et rend ses unités`() {
        val vm = accueilDuSoir()
        val id = vm.etat.value!!.prise!!.id
        vm.noter()
        attendre { unites() == Quantite.parse("29,5") }
        vm.ouvrirModification(id)
        vm.annulerPrise()
        attendre { vm.etat.value?.prise?.pastille == EtatPastille.A_NOTER && unites() == Quantite.unites(30) }
        assertNull(vm.modification.value)
    }

    @Test
    fun `une prise en attente n'ouvre pas la feuille, et une prise figée feuille ouverte n'est plus touchée`() {
        val vm = accueilDuSoir()
        val id = vm.etat.value!!.prise!!.id
        vm.ouvrirModification(id)
        assertNull(vm.modification.value)
        vm.noter()
        vm.ouvrirModification(id)
        attendre { vm.modification.value?.saisie != null }
        heure = LocalDateTime(2026, 12, 23, 19, 30)
        vm.annulerPrise()
        attendre { vm.modification.value != null && vm.modification.value?.saisie == null }
        assertEquals(Quantite.parse("29,5"), unites())
    }

    @Test
    fun `une prise notée pendant qu'une autre se corrige garde son décompte`() {
        val vm = accueilDuSoir()
        val soir = vm.etat.value!!.prise!!.id
        vm.noter()
        attendre { unites() == Quantite.parse("29,5") }
        heure = LocalDateTime(2026, 12, 22, 22, 45)
        vm.rafraichir()
        attendre { vm.etat.value?.prise?.moment == "Coucher" }

        val lu = CountDownLatch(1)
        val suite = CountDownLatch(1)
        apresLectureDuStock = { lu.countDown(); suite.await(5, TimeUnit.SECONDS) }
        vm.ouvrirModification(soir)
        vm.annulerPrise()
        attendre { lu.count == 0L }
        apresLectureDuStock = {}
        vm.noter()
        suite.countDown()

        // le soir rendu, le coucher décompté : 30 - ½
        attendre { base.mouvements().any { it.type == TypeMouvement.PRISE_ANNULEE } }
        assertEquals(Quantite.parse("29,5"), unites())
        assertEquals(EtatPastille.NOTEE, vm.etat.value?.prise?.pastille)
    }

    /** À 14h10, un Doliprane « si besoin » au traitement, une boîte de 8, et un Spasfon sans boîte. */
    private fun accueilSiBesoin(): AccueilViewModel {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Nguyen").ponctuelle()
            .ajouterLigne(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.unites(1)))
            .ajouterLigne(BrouillonLigne.libre("Spasfon 80 mg").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.unites(2)))
        base.executer(base.lire().creer(brouillon, ids).effets)
        val doliprane = base.lire().siBesoin.first().id
        val produit = Produit("3400930000069", "Doliprane 1000 mg", "plaquette de 8 comprimés", 8)
        base.executer(listOf(Effet.ProduitCree(produit), Effet.EquivalenceCreee(Equivalence(produit.id, doliprane, Quantite.unites(1)))))
        base.executer(base.lireStock().entrer(BrouillonEntree().ajouter(produit, doliprane), base.lire(), maintenant, ids).effets)
        heure = LocalDateTime(2026, 12, 22, 14, 10)
        return accueil().also { vm ->
            vm.rafraichir()
            attendre { vm.etat.value != null }
        }
    }

    private fun petites(vm: AccueilViewModel) = vm.etat.value!!.petitesPastilles

    /** Les prises « si besoin » en base, « 14h10 », dans l'ordre des prescriptions ; elles suivent les gestes avec un temps de retard. */
    private fun enBase() = base.lire().siBesoin.let { lignes -> base.genererPrises(heure).declarees.sortedBy { p -> lignes.indexOfFirst { it.id == p.ligne } } }

    private fun ouvrirSansRienCocher(vm: AccueilViewModel) {
        val premiere = petites(vm).first().tuile.id
        vm.ouvrirSiBesoin(premiere)
        vm.basculerSiBesoin(premiere)
        attendre { vm.siBesoin.value?.rangees?.none { it.dose.tuile.cochee } == true }
    }

    @Test
    fun `maintenir une petite pastille note tout de suite sa dose prescrite, délai en cours ou non, sans toucher à la prise affichée`() {
        val vm = accueilSiBesoin()
        val affichee = vm.etat.value!!.prise
        val (doliprane, spasfon) = petites(vm).map { it.tuile.id }
        // une dose ajustée dans la feuille puis abandonnée ne compte pas
        vm.ouvrirSiBesoin(spasfon)
        vm.plusSiBesoin(spasfon)
        vm.fermerSiBesoin()

        vm.noterPetitePastille(spasfon)
        assertEquals("Spasfon 80 mg pris à 14h10", vm.confirmation.value)
        attendre { enBase().map { it.ligne to it.dose } == listOf(spasfon to Quantite.unites(2)) }
        assertNull(vm.siBesoin.value)
        assertEquals(affichee, vm.etat.value!!.prise)

        vm.noterPetitePastille(doliprane)
        vm.noterPetitePastille(doliprane)
        assertEquals("Doliprane 1000 mg pris à 14h10", vm.confirmation.value)
        attendre { enBase().size == 3 && unites() == Quantite.unites(6) }
        vm.ouvrirModificationNotee()
        attendre { vm.dernieresPrises.value?.cartes?.single()?.tuile?.nom == "Doliprane 1000 mg" }
    }

    @Test
    fun `une petite pastille reste utilisable quand la prise est notée, et ne la change pas`() {
        val vm = accueilSiBesoin()
        val soir = vm.etat.value!!.prise!!.id
        vm.choisir(soir)
        vm.noter()
        attendre { vm.etat.value?.prise?.pastille == EtatPastille.NOTEE }
        val notee = vm.etat.value!!.prise
        vm.noterPetitePastille(petites(vm).first().tuile.id)
        attendre { enBase().size == 1 }
        assertEquals(notee, vm.etat.value!!.prise)
    }

    @Test
    fun `une prise « si besoin » se coche, s'ajuste, se note, puis se modifie et s'annule, et sa boîte suit`() {
        val vm = accueilSiBesoin()
        ouvrirSansRienCocher(vm)
        val doliprane = vm.siBesoin.value!!.rangees.first().dose.tuile.id

        // rien de coché : maintenir ne note rien
        vm.noterCochees()
        assertNull(vm.confirmation.value)
        assertEquals(emptyList(), enBase())

        vm.basculerSiBesoin(doliprane)
        vm.plusSiBesoin(doliprane)
        vm.noterCochees()
        attendre { vm.siBesoin.value == null && enBase().size == 1 }
        assertEquals("Doliprane 1000 mg pris à 14h10", vm.confirmation.value)
        attendre { unites() == Quantite.parse("6,5") }

        vm.ouvrirModificationNotee()
        attendre { vm.dernieresPrises.value != null }
        assertNull(vm.confirmation.value)
        val prise = vm.dernieresPrises.value!!.cartes.single().prise
        vm.moinsDose(prise)
        vm.plusTotSiBesoin(prise)
        vm.enregistrerDernieresPrises()
        attendre { unites() == Quantite.unites(7) }
        attendre { enBase().single().heureReelle.time == LocalTime(14, 5) }

        vm.ouvrirModification(prise)
        attendre { vm.dernieresPrises.value != null }
        assertNull(vm.modification.value)
        vm.basculerAnnulation(prise)
        vm.enregistrerDernieresPrises()
        attendre { unites() == Quantite.unites(8) }
        attendre { enBase().isEmpty() }
        vm.ouvrirSiBesoin(doliprane)
        attendre { vm.siBesoin.value != null }
        assertEquals("jamais prise", vm.siBesoin.value!!.rangees.first().derniere)
    }

    @Test
    fun `la feuille « si besoin » s'ouvre sur un médicament déjà coché à sa dose prescrite`() {
        val vm = accueilSiBesoin()
        val (doliprane, spasfon) = base.lire().siBesoin.map { it.id }
        fun cochees() = vm.siBesoin.value?.rangees?.filter { it.dose.tuile.cochee }?.map { it.dose.tuile.id to it.dose.tuile.quantite }
        vm.ouvrirSiBesoin(spasfon)
        attendre { cochees() == listOf(spasfon to "2 comprimés") }
        vm.plusSiBesoin(spasfon)
        vm.fermerSiBesoin()

        // une dose ajustée puis abandonnée ne revient pas
        vm.ouvrirSiBesoin(spasfon)
        attendre { cochees() == listOf(spasfon to "2 comprimés") }
        vm.ouvrirSiBesoin(doliprane)
        attendre { cochees() == listOf(doliprane to "1 comprimé") }
    }

    /** Doliprane et Spasfon notés ensemble à 14h10. */
    private fun noterLesDeux(vm: AccueilViewModel) {
        ouvrirSansRienCocher(vm)
        vm.siBesoin.value!!.rangees.forEach { vm.basculerSiBesoin(it.dose.tuile.id) }
        vm.noterCochees()
        attendre { enBase().size == 2 && unites() == Quantite.unites(7) }
    }

    @Test
    fun `« Modifier » de la snackbar ouvre les prises notées ensemble, une prise seulement la sienne, et fermer ne change rien`() {
        val vm = accueilSiBesoin()
        noterLesDeux(vm)
        assertEquals("Doliprane 1000 mg et Spasfon 80 mg pris à 14h10", vm.confirmation.value)

        vm.ouvrirModificationNotee()
        attendre { vm.dernieresPrises.value != null }
        val cartes = vm.dernieresPrises.value!!.cartes
        assertEquals(listOf("Doliprane 1000 mg", "Spasfon 80 mg"), cartes.map { it.tuile.nom })
        vm.basculerAnnulation(cartes[0].prise)
        vm.plusDose(cartes[1].prise)
        vm.fermerDernieresPrises()
        attendre { vm.dernieresPrises.value == null }
        assertEquals(2, base.genererPrises(heure).declarees.size)
        assertEquals(Quantite.unites(7), unites())

        vm.ouvrirModification(enBase().last().id)
        attendre { vm.dernieresPrises.value != null }
        assertEquals(listOf("Spasfon 80 mg"), vm.dernieresPrises.value!!.cartes.map { it.tuile.nom })
        // rouverte, la carte repart de la prise, pas de ce qu'on avait réglé
        assertEquals("2", vm.dernieresPrises.value!!.cartes.single().reglage?.dose)
    }

    @Test
    fun `« Corriger une prise » remplace la feuille « si besoin » par « Dernières prises », sans rien noter de ce qui était coché`() {
        val vm = accueilSiBesoin()
        noterLesDeux(vm)
        ouvrirSansRienCocher(vm)
        val feuille = vm.siBesoin.value!!
        vm.plusSiBesoin(feuille.rangees.first().dose.tuile.id)

        vm.ouvrirDernieresPrises(feuille.dernieres)
        attendre { vm.dernieresPrises.value != null }
        assertNull(vm.siBesoin.value)
        assertEquals(listOf("Doliprane 1000 mg", "Spasfon 80 mg"), vm.dernieresPrises.value!!.cartes.map { it.tuile.nom })
        assertEquals(2, base.genererPrises(heure).declarees.size)
        assertEquals(Quantite.unites(7), unites())

        vm.fermerDernieresPrises()
        attendre { vm.dernieresPrises.value == null }
        assertNull(vm.siBesoin.value)
    }

    @Test
    fun `une prise figée pendant que la feuille est ouverte reste telle quelle, l'autre est enregistrée, et la feuille reste si toutes le sont`() {
        val vm = accueilSiBesoin()
        noterLesDeux(vm)
        val (doliprane, spasfon) = base.genererPrises(heure).declarees.map { it.id }
        // le Spasfon passe à 14h05 : il se figera 5 minutes avant le Doliprane
        vm.ouvrirDernieresPrises(listOf(spasfon))
        vm.plusTotSiBesoin(spasfon)
        vm.enregistrerDernieresPrises()
        attendre { enBase().map { it.heureReelle.time } == listOf(LocalTime(14, 10), LocalTime(14, 5)) }

        vm.ouvrirDernieresPrises(listOf(doliprane, spasfon))
        vm.basculerAnnulation(doliprane)
        vm.basculerAnnulation(spasfon)
        heure = LocalDateTime(2026, 12, 23, 14, 5)
        vm.enregistrerDernieresPrises()
        attendre { unites() == Quantite.unites(8) }
        assertNull(vm.dernieresPrises.value)
        assertEquals(listOf(spasfon), base.genererPrises(heure).declarees.map { it.id })

        vm.ouvrirDernieresPrises(listOf(spasfon))
        vm.basculerAnnulation(spasfon)
        vm.enregistrerDernieresPrises()
        attendre { vm.dernieresPrises.value?.enregistrable == false }
        assertEquals(listOf(spasfon), base.genererPrises(heure).declarees.map { it.id })
    }

    @Test
    fun `la feuille « si besoin » retrouve une dernière prise notée des jours plus tôt, même après avoir annulé la suivante`() {
        val vm = accueilSiBesoin()
        val doliprane = base.lire().siBesoin.first().id
        val ancienne = LocalDateTime(2026, 12, 14, 9, 0)
        base.executerPrises(
            Prises().declarer(mapOf(doliprane to Quantite.unites(1)), base.lire(), base.lireStock(), ancienne, ids, IdentifiantsAleatoires).effets,
        )
        vm.rafraichir()
        vm.ouvrirSiBesoin(doliprane)
        attendre { vm.siBesoin.value?.rangees?.first()?.derniere == "dernière prise 14 déc. 9h00" }

        vm.noterCochees()
        attendre { vm.siBesoin.value == null }
        vm.ouvrirSiBesoin(doliprane)
        attendre { vm.siBesoin.value?.rangees?.first()?.derniere == "dernière prise aujourd'hui 14h10" }

        val prise = vm.siBesoin.value!!.dernieres.first()
        vm.ouvrirDernieresPrises(listOf(prise))
        vm.basculerAnnulation(prise)
        vm.enregistrerDernieresPrises()
        attendre { vm.dernieresPrises.value == null }
        vm.ouvrirSiBesoin(doliprane)
        attendre { vm.siBesoin.value?.rangees?.first()?.derniere == "dernière prise 14 déc. 9h00" }
    }

    /** L'appli reste ouverte, sans un geste : l'horloge du téléphone passe à [a], et l'accueil la relit de lui-même. */
    private fun laisserPasser(a: LocalDateTime) {
        heure = a
        shadowOf(Looper.getMainLooper()).idleFor(30, TimeUnit.SECONDS)
    }

    @Test
    fun `sans rien toucher, l'accueil suit la fin du délai, et minuit n'y change rien`() {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Nguyen").ponctuelle().ajouterLigne(
            (1..6).fold(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.unites(1))) { b, _ -> b.plusDelai() },
        )
        base.executer(base.lire().creer(brouillon, ids).effets)
        val doliprane = base.lire().siBesoin.single().id
        fun prendre(a: LocalDateTime) = base.executerPrises(
            Prises().declarer(mapOf(doliprane to Quantite.unites(1)), base.lire(), base.lireStock(), a, ids, IdentifiantsAleatoires).effets,
        )
        prendre(LocalDateTime(2026, 12, 22, 11, 40))
        heure = LocalDateTime(2026, 12, 22, 17, 39)
        val vm = accueil().also { it.rafraichir() }
        fun attente() = vm.etat.value?.petitesPastilles?.single()?.attente
        attendre { attente() == Attente("17h40", 1 / 360f) }
        laisserPasser(LocalDateTime(2026, 12, 22, 17, 40))
        assertNull(attente())

        prendre(LocalDateTime(2026, 12, 22, 22, 10))
        vm.rafraichir()
        attendre { attente()?.heure == "4h10" }
        laisserPasser(LocalDateTime(2026, 12, 23, 0, 0))
        assertEquals("4h10", attente()?.heure)
        laisserPasser(LocalDateTime(2026, 12, 23, 1, 10))
        attendre { attente() == Attente("4h10", .5f) }
        laisserPasser(LocalDateTime(2026, 12, 23, 4, 10))
        assertNull(attente())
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
