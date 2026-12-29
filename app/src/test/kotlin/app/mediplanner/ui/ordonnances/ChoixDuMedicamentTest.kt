package app.mediplanner.ui.ordonnances

import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Specialite
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.BrouillonLigne
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ce qui évite une erreur de saisie dès le choix du médicament : son unité, et le doublon d'une autre ordonnance. */
class ChoixDuMedicamentTest {
    private val aujourdhui = LocalDate(2026, 12, 13)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private fun recherche(existantes: Ordonnances = Ordonnances(emptyList())) =
        SaisieOrdonnance.nouvelle(aujourdhui, existantes).avecPrescripteur("Dr Martin").avecDuree("12").ouvrirRecherche()

    private val durand = Ordonnances(emptyList()).creer(
        SaisieOrdonnance.nouvelle(aujourdhui).avecPrescripteur("Dr Durand").avecDuree("12")
            .ouvrirRecherche().taper("Kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne().brouillon,
        ids,
    ).ordonnances

    /** Kardégic tapé tel quel chez le Dr Martin, son doublon cherché comme le fait le ViewModel. */
    private fun kardegicAverti(): SaisieOrdonnance {
        val s = recherche(durand).taper("kardégic 75 mg").utiliserTelQuel()
        return s.doublonAuChoix(s.doublonDeLaLigne(SANS_GROUPE))
    }

    @Test
    fun `un médicament tapé tel quel a son unité à choisir, et ne s'ajoute pas avant`() {
        val s = recherche().taper("Préparation magistrale").utiliserTelQuel().plus(Moment.MATIN)
        assertTrue(assertIs<Etape.Posologie>(s.etape).uniteAChoisir)
        val refuse = s.ajouterLigne()
        assertIs<Etape.Posologie>(refuse.etape)
        assertEquals(emptyList(), refuse.brouillon.lignes)
        val ajoutee = s.avecUnite(UniteLigne.SACHET).ajouterLigne()
        assertEquals(Etape.EnTete, ajoutee.etape)
        assertEquals(UniteLigne.SACHET, ajoutee.brouillon.lignes.single().unite)
    }

    @Test
    fun `un médicament de la base dont la forme est connue garde son unité`() {
        val triatec = Specialite("60001", "TRIATEC 5 mg, comprimé sécable")
        val s = recherche().taper("triatec").avecResultats("triatec", listOf(triatec)).choisir(triatec)
        assertFalse(assertIs<Etape.Posologie>(s.etape).uniteAChoisir)
    }

    @Test
    fun `l'écran dit à choisir, grise le bouton et demande l'unité`() {
        val e = posologieEtat(BrouillonLigne.libre("Préparation").plus(Moment.MATIN), uniteAChoisir = true)
        assertEquals("à choisir", e.unite)
        assertTrue(e.uniteAChoisir)
        assertFalse(e.peutAjouter)
        assertEquals("Choisis l'unité.", e.resume)
        assertTrue(e.unites.none { it.choisie })
    }

    @Test
    fun `le doublon s'annonce dès le choix du médicament, avant la posologie`() {
        val avant = recherche(durand).taper("kardégic 75 mg").utiliserTelQuel()
        assertFalse(assertIs<Etape.Posologie>(avant.etape).doublonCherche)
        val etape = assertIs<Etape.Posologie>(kardegicAverti().etape)
        assertEquals("Dr Durand", etape.doublon?.prescripteur)
        assertTrue(etape.doublonAuChoix)
        assertTrue(etape.doublonCherche)
    }

    @Test
    fun `C'est le même, au choix du médicament, revient à l'ordonnance sans rien avoir saisi`() {
        val s = kardegicAverti().nePasAjouter()
        assertEquals(Etape.EnTete, s.etape)
        assertEquals(emptyList(), s.brouillon.lignes)
    }

    @Test
    fun `L'ajouter quand même ouvre la posologie, et l'ajout ne redemande pas`() {
        val s = kardegicAverti().accepterDoublon()
        val etape = assertIs<Etape.Posologie>(s.etape)
        assertNull(etape.doublon)
        assertNotNull(etape.doublonAccepte)
        val ajoutee = s.avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne()
        assertEquals(Etape.EnTete, ajoutee.etape)
        assertEquals(listOf("kardégic 75 mg"), ajoutee.brouillon.lignes.map { it.libelle })
    }

    @Test
    fun `sans doublon, rien ne s'ouvre`() {
        val s = recherche().taper("Préparation").utiliserTelQuel()
        val etape = assertIs<Etape.Posologie>(s.doublonAuChoix(null).etape)
        assertTrue(etape.doublonCherche)
        assertNull(etape.doublon)
        assertFalse(etape.doublonAuChoix)
    }
}
