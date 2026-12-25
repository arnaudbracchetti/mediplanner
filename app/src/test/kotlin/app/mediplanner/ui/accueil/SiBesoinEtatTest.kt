package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.accueil.ExemplePrises.DOLIPRANE
import app.mediplanner.ui.accueil.ExemplePrises.SPASFON
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.declaree
import app.mediplanner.ui.composants.ecarter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La feuille « Si besoin », ses repères dans la frise et le message de confirmation. */
class SiBesoinEtatTest {
    private val ordonnances = ExemplePrises.avecSiBesoin()
    private val sans = ExemplePrises.matinNote

    private fun avec(vararg declarees: PriseDeclaree) = sans.copy(declarees = declarees.toList())
    private fun avecSeulement(vararg declarees: PriseDeclaree) = Prises(declarees = declarees.toList())
    private fun ecran(prises: Prises, a: LocalDateTime, jourFrise: JourFrise? = null, seulement: Set<LigneId> = setOf(DOLIPRANE, SPASFON)) =
        requireNotNull(ExemplePrises.etat(prises, a, jourFrise = jourFrise, ordonnances = ExemplePrises.avecSiBesoin(seulement = seulement)))
    private fun liste(prises: Prises, a: LocalDateTime, b: BrouillonSiBesoin = BrouillonSiBesoin()) =
        siBesoinEtat(b, prises, ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, a)

    @Test
    fun `le bouton n'est là que s'il existe une prescription « si besoin » active`() {
        assertTrue(ecran(sans, a(13)).siBesoin)
        assertFalse(ExemplePrises.etat(sans, a(13))!!.siBesoin)
        for (statut in listOf(StatutOrdonnance.ARCHIVEE, StatutOrdonnance.EN_ATTENTE)) {
            assertFalse(ExemplePrises.etat(sans, a(13), ordonnances = ExemplePrises.avecSiBesoin(statut))!!.siBesoin)
        }
    }

    @Test
    fun `sans prise planifiée aujourd'hui, l'accueil garde le bouton « si besoin » et la frise`() {
        val e = ecran(Prises(), a(13))
        assertNull(e.prise)
        assertTrue(e.siBesoin)
        assertNotNull(e.frise.rangees)
        assertEquals("Rien de prévu aujourd'hui", e.resume)
    }

    @Test
    fun `rien n'est coché, la dose prescrite est là, et la pastille attend qu'on coche`() {
        val vide = liste(sans, a(13))
        assertEquals(listOf("1 comprimé", "2 comprimés"), vide.rangees.map { it.dose.tuile.quantite })
        assertTrue(vide.rangees.none { it.dose.tuile.cochee })
        assertFalse(vide.pastille.active)
        assertEquals("Coche ce que tu prends", vide.libellePastille)

        val coche = liste(sans, a(13), BrouillonSiBesoin().basculer(DOLIPRANE))
        assertEquals(listOf(true, false), coche.rangees.map { it.dose.tuile.cochee })
        assertEquals(EtatPastille.A_NOTER, coche.pastille)
        assertEquals("Maintiens", coche.libellePastille)
    }

    @Test
    fun `« Corriger une prise » porte sur la dernière prise de chaque médicament déjà pris, dans l'ordre des rangées`() {
        val spasfon = declaree("s", LocalDateTime(2026, 12, 3, 18, 5), SPASFON)
        assertEquals(listOf("d2", "s"), liste(avec(spasfon, declaree("d1", a(4)), declaree("d2", a(11, 40))), a(13)).dernieres.map { it.valeur })
        assertEquals(listOf("s"), liste(avec(spasfon), a(13)).dernieres.map { it.valeur })
        assertEquals(emptyList(), liste(sans, a(13)).dernieres)
    }

    @Test
    fun `le compteur s'arrête à la plus petite dose et au maximum de l'unité`() {
        val ligne = ordonnances.siBesoin.first()
        val bas = liste(sans, a(13), BrouillonSiBesoin().moins(ligne)).rangees.first().dose
        assertEquals("½ comprimé", bas.tuile.quantite)
        assertFalse(bas.peutMoins)
        assertTrue(bas.peutPlus)
        val haut = (1..6).fold(BrouillonSiBesoin()) { b, _ -> b.plus(ligne) }
        assertFalse(liste(sans, a(13), haut).rangees.first().dose.peutPlus)
    }

    @Test
    fun `les prises « si besoin » du jour sont des repères sur la piste, jamais sur la pastille`() {
        val e = ecran(avec(declaree("soir", a(18)), declaree("nuit", a(2, 5)), declaree("hier", LocalDateTime(2026, 12, 21, 20, 0))), a(19), seulement = setOf(DOLIPRANE))
        assertEquals(listOf("2h05", "18h00"), e.frise.reperes.map { it.heure })
        assertEquals(listOf(0f, 12f / 18f), e.frise.reperes.map { it.place })
        assertEquals("Doliprane 1000 mg", e.frise.reperes.last().nom)
        assertEquals(ecran(sans, a(19)).prise, e.prise)
    }

    @Test
    fun `une prise « si besoin » d'hier encore modifiable ouvre la veille, figée elle s'atténue`() {
        val hier = avec(declaree("h1", LocalDateTime(2026, 12, 21, 10, 0)), declaree("h2", LocalDateTime(2026, 12, 21, 20, 0)))
        assertEquals("Hier", ecran(hier, a(12)).frise.precedent)
        val f = ecran(hier, a(12), JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)).frise
        assertEquals(listOf(true, false), f.reperes.map { it.figee })
        assertNull(ecran(hier, a(20)).frise.precedent)
    }

    @Test
    fun `la prise d'hier soir reste accessible même si plus rien n'est à prendre ce matin`() {
        val hier = avecSeulement(declaree("d", LocalDateTime(2026, 12, 21, 22, 0)))
        val archivee = ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE)
        assertEquals("Hier", ExemplePrises.etat(hier, a(8), ordonnances = archivee)?.frise?.precedent)
        assertNull(ExemplePrises.etat(hier, a(22), ordonnances = archivee))
    }

    @Test
    fun `un repère reste accessible quand sa prescription sort du traitement`() {
        val f = ExemplePrises.etat(avec(declaree("d", a(10))), a(13), ordonnances = ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE))!!.frise
        assertTrue(f.piste)
        assertEquals("Doliprane 1000 mg", f.reperes.single().nom)
    }

    @Test
    fun `des repères trop proches s'écartent vers la gauche, sans sortir de la piste ni changer d'ordre`() {
        assertEquals(listOf(10f, 100f), ecarter(listOf(10f, 100f), List(2) { 0f }, 200f, 30f))
        assertEquals(listOf(70f, 100f), ecarter(listOf(95f, 100f), List(2) { 0f }, 200f, 30f))
        assertEquals(listOf(0f, 30f, 60f), ecarter(listOf(0f, 5f, 10f), List(3) { 0f }, 200f, 30f))
        // plus de repères que la piste n'en porte à cet écart : ils se serrent
        assertEquals(listOf(0f, 25f, 50f), ecarter(listOf(10f, 20f, 30f), List(3) { 0f }, 50f, 30f))
        assertEquals(emptyList(), ecarter(emptyList(), emptyList(), 50f, 30f))
    }

    @Test
    fun `un seul message dit tout ce qui a été pris ensemble, et l'heure`() {
        val doliprane = declaree("d", a(16, 40))
        assertEquals("Doliprane 1000 mg pris à 16h40", messageConfirmation(listOf(doliprane), ordonnances))
        val deux = listOf(doliprane, declaree("s", a(16, 40), ExemplePrises.SPASFON, Quantite.unites(2)))
        assertEquals("Doliprane 1000 mg et Spasfon 80 mg pris à 16h40", messageConfirmation(deux, ordonnances))
    }
}
