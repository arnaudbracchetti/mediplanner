package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.accueil.ExemplePrises.DOLIPRANE
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.declaree
import app.mediplanner.ui.composants.placerReperes
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La liste « Si besoin », ses repères dans la frise et leur feuille « Modifier ». */
class SiBesoinEtatTest {
    private val ordonnances = ExemplePrises.avecSiBesoin()
    private val sans = ExemplePrises.matinNote

    private fun avec(vararg declarees: PriseDeclaree) = sans.copy(declarees = declarees.toList())
    private fun avecSeulement(vararg declarees: PriseDeclaree) = Prises(declarees = declarees.toList())
    private fun ecran(prises: Prises, a: LocalDateTime, jourFrise: JourFrise? = null) =
        requireNotNull(ExemplePrises.etat(prises, a, jourFrise = jourFrise, ordonnances = ordonnances))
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
        assertTrue(e.frise.piste)
        assertEquals("Rien de prévu aujourd'hui", e.resume)
    }

    @Test
    fun `la dernière prise se dit avec son jour et le temps écoulé, et rien quand aucune n'a été notée`() {
        fun derniere(prises: Prises, a: LocalDateTime) = liste(prises, a).tuiles.first().derniere
        assertNull(derniere(sans, a(16, 25)))
        val a1410 = avec(declaree("d", a(14, 10)))
        assertEquals("Dernière : aujourd'hui 14h10, il y a 2 h 15", derniere(a1410, a(16, 25)))
        val avecSecondes = avec(declaree("d", LocalDateTime(2026, 12, 22, 14, 10, 50)))
        assertEquals("Dernière : aujourd'hui 14h10, il y a 2 h 15", derniere(avecSecondes, LocalDateTime(2026, 12, 22, 16, 25, 10)))
        assertEquals("Dernière : aujourd'hui 14h10, à l'instant", derniere(a1410, a(14, 10)))
        assertEquals("Dernière : aujourd'hui 14h10, il y a 20 min", derniere(a1410, a(14, 30)))
        val hier = avec(declaree("d", LocalDateTime(2026, 12, 21, 22, 0)))
        assertEquals("Dernière : hier 22h00, il y a 10 h", derniere(hier, a(8)))
        val ancienne = avec(declaree("d", LocalDateTime(2026, 12, 3, 18, 5)))
        assertEquals("Dernière : 3 déc. 18h05, il y a 19 jours", derniere(ancienne, a(8)))
    }

    @Test
    fun `rien n'est coché, la dose prescrite est là, et la pastille attend qu'on coche`() {
        val vide = liste(sans, a(13))
        assertEquals(listOf("1 comprimé", "2 comprimés"), vide.tuiles.map { it.tuile.quantite })
        assertTrue(vide.tuiles.none { it.tuile.cochee })
        assertFalse(vide.pastille.active)
        assertEquals("Coche ce que tu prends", vide.libellePastille)

        val coche = liste(sans, a(13), BrouillonSiBesoin().basculer(DOLIPRANE))
        assertEquals(listOf(true, false), coche.tuiles.map { it.tuile.cochee })
        assertEquals(EtatPastille.A_NOTER, coche.pastille)
        assertEquals("Maintiens", coche.libellePastille)
    }

    @Test
    fun `le compteur s'arrête à la plus petite dose et au maximum de l'unité`() {
        val ligne = ordonnances.siBesoin.first()
        val bas = liste(sans, a(13), BrouillonSiBesoin().moins(ligne)).tuiles.first()
        assertEquals("½ comprimé", bas.tuile.quantite)
        assertFalse(bas.peutMoins)
        assertTrue(bas.peutPlus)
        val haut = (1..6).fold(BrouillonSiBesoin()) { b, _ -> b.plus(ligne) }
        assertFalse(liste(sans, a(13), haut).tuiles.first().peutPlus)
    }

    @Test
    fun `les prises « si besoin » du jour sont des repères sur la piste, jamais sur la pastille`() {
        val e = ecran(avec(declaree("soir", a(18)), declaree("nuit", a(2, 5)), declaree("hier", LocalDateTime(2026, 12, 21, 20, 0))), a(19))
        assertEquals(listOf("2h05", "18h00"), e.frise.reperes.map { it.heure })
        assertEquals(listOf(0f, 12f / 18f), e.frise.reperes.map { it.place })
        assertEquals("Doliprane 1000 mg", e.frise.reperes.last().noms)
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
        assertEquals("Doliprane 1000 mg", f.reperes.single().noms)
    }

    @Test
    fun `des repères trop proches s'écartent vers la gauche, sans sortir de la piste ni changer d'ordre`() {
        assertEquals(listOf(10f, 100f), placerReperes(listOf(10f, 100f), 200f, 30f))
        assertEquals(listOf(70f, 100f), placerReperes(listOf(95f, 100f), 200f, 30f))
        assertEquals(listOf(0f, 30f, 60f), placerReperes(listOf(0f, 5f, 10f), 200f, 30f))
        // plus de repères que la piste n'en porte à cet écart : ils se serrent
        assertEquals(listOf(0f, 25f, 50f), placerReperes(listOf(10f, 20f, 30f), 50f, 30f))
        assertEquals(emptyList(), placerReperes(emptyList(), 50f, 30f))
    }

    @Test
    fun `« Modifier » règle l'heure et la dose, la tuile ne se décoche pas`() {
        val prise = declaree("d", a(16, 40), DOLIPRANE to Quantite.unites(1))
        fun feuille(b: BrouillonPriseDeclaree, a: LocalDateTime) = modificationEtat(b, ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, a)
        val f = feuille(BrouillonPriseDeclaree.de(prise), a(17))
        assertEquals("Si besoin", f.titre)
        assertEquals(RondFrise.SI_BESOIN, f.rond)
        assertEquals("effectuée à 16h40 · modifiable jusqu'à demain 16h40", f.etat)
        val s = assertNotNull(f.saisie)
        assertEquals("Pris à" to "16h40", s.libelleHeure to s.heure)
        assertEquals(emptyList(), s.tuiles)
        assertEquals("1 comprimé", s.doses.single().tuile.quantite)
        assertNull(s.doses.single().derniere)
        assertTrue(s.annulable)

        val laVeille = feuille(BrouillonPriseDeclaree.de(prise).copy(heure = LocalDateTime(2026, 12, 21, 0, 0)), a(17)).saisie!!
        assertEquals("Pris lundi 21 à" to "pas avant la veille", laVeille.libelleHeure to laVeille.precisionHeure)
        assertFalse(laVeille.peutPlusTot)

        val figee = feuille(BrouillonPriseDeclaree.de(prise), LocalDateTime(LocalDate(2026, 12, 23), a(16, 40).time))
        assertEquals("Si besoin, hier", figee.titre)
        assertEquals("effectuée à 16h40", figee.etat)
        assertNull(figee.saisie)
    }

    @Test
    fun `le message dit ce qui a été pris et l'heure`() {
        assertEquals("Doliprane 1000 mg pris à 16h40", messageConfirmation(declaree("d", a(16, 40)), ordonnances))
        val deux = declaree("d", a(16, 40), DOLIPRANE to Quantite.unites(1), ExemplePrises.SPASFON to Quantite.unites(2))
        assertEquals("Doliprane 1000 mg et Spasfon 80 mg pris à 16h40", messageConfirmation(deux, ordonnances))
    }
}
