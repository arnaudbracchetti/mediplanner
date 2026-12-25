package app.mediplanner.ui.accueil

import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.Prises
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.accueil.ExemplePrises.CINQ
import app.mediplanner.ui.accueil.ExemplePrises.DOLIPRANE
import app.mediplanner.ui.accueil.ExemplePrises.IBUPROFENE
import app.mediplanner.ui.accueil.ExemplePrises.SPASFON
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.declaree
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Les petites pastilles de l'accueil, une par prescription « si besoin » active, et ce qui quitte la frise du jour. */
class PetitesPastillesEtatTest {
    private fun hier(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 21, h, m)
    private fun demain(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 23, h, m)
    private val doliprane1140 = declaree("d", a(11, 40))

    private fun ecran(ordonnances: Ordonnances, maintenant: LocalDateTime, vararg prises: PriseDeclaree, jourFrise: JourFrise? = null) =
        ExemplePrises.etat(ExemplePrises.avecHier.copy(declarees = prises.toList()), maintenant, jourFrise = jourFrise, ordonnances = ordonnances)!!

    /** « Doliprane | pas avant 17h40 », ou le nom seul : une petite pastille comme on la voit. */
    private fun AccueilEtat.enMots() = petitesPastilles.map { p -> p.nom + p.attente?.let { " | pas avant ${it.heure}" }.orEmpty() }

    @Test
    fun `une petite pastille par prescription active, dans l'ordre de la feuille, avec le nom sans son dosage et la dose`() {
        val e = ecran(ExemplePrises.avecDelais(seulement = CINQ.toSet()), a(13))
        assertEquals(listOf("Doliprane", "Ibuprofène", "Spasfon", "Gaviscon", "Tiorfan"), e.enMots())
        assertEquals(CINQ, e.petitesPastilles.map { it.tuile.id })
        assertEquals("2 comprimés", e.petitesPastilles[2].tuile.quantite)
        assertEquals(ExemplePrises.produits[SPASFON]!!.aspect, e.petitesPastilles[2].tuile.aspect)
    }

    @Test
    fun `sans prescription « si besoin » active, pas de petite pastille`() {
        assertEquals(emptyList(), ecran(ExemplePrises.ordonnances, a(13)).petitesPastilles)
        for (statut in listOf(StatutOrdonnance.ARCHIVEE, StatutOrdonnance.EN_ATTENTE)) {
            assertEquals(emptyList(), ecran(ExemplePrises.avecSiBesoin(statut), a(13)).petitesPastilles)
        }
        assertEquals(emptyList(), ecran(ExemplePrises.avecSiBesoin(retireeLe = ExemplePrises.LUNDI), a(13)).petitesPastilles)
    }

    @Test
    fun `« pas avant » seulement tant que le délai court, rien si le délai est passé, absent, ou le médicament jamais pris`() {
        val trois = ExemplePrises.avecDelais()
        // Ibuprofène jamais pris, Spasfon pris sans délai saisi
        assertEquals(listOf("Doliprane | pas avant 17h40", "Ibuprofène", "Spasfon"), ecran(trois, a(13), doliprane1140, declaree("s", a(12), SPASFON)).enMots())
        assertEquals("Doliprane | pas avant 17h40", ecran(trois, a(17, 39), doliprane1140).enMots().first())
        assertEquals("Doliprane", ecran(trois, a(17, 40), doliprane1140).enMots().first())
    }

    @Test
    fun `l'arc est la part du délai qui reste`() {
        fun part(maintenant: LocalDateTime) = ecran(ExemplePrises.avecDelais(), maintenant, doliprane1140).petitesPastilles.first().attente?.part
        assertEquals(1f, part(a(11, 40)))
        assertEquals(.5f, part(a(14, 40)))
        assertEquals(1 / 360f, part(a(17, 39)))
        assertNull(part(a(17, 40)))
    }

    @Test
    fun `passé minuit, la petite pastille ne change pas de forme`() {
        val soir = declaree("d", a(22, 10))
        for (maintenant in listOf(a(23, 59), demain(0), demain(0, 30), demain(4, 9))) {
            assertEquals("Doliprane | pas avant 4h10", ecran(ExemplePrises.avecDelais(), maintenant, soir).enMots().first())
        }
        assertEquals("Doliprane", ecran(ExemplePrises.avecDelais(), demain(4, 10), soir).enMots().first())
    }

    @Test
    fun `les lecteurs d'écran disent le nom, la dose et l'attente, avec le jour quand c'est demain`() {
        fun descriptions(maintenant: LocalDateTime, vararg prises: PriseDeclaree) = ecran(ExemplePrises.avecDelais(), maintenant, *prises).petitesPastilles.map { it.description }
        assertEquals(
            listOf("Doliprane 1000 mg, 1 comprimé, pas avant 17h40", "Ibuprofène 400 mg, 1 comprimé", "Spasfon 80 mg, 2 comprimés"),
            descriptions(a(13), doliprane1140),
        )
        assertEquals("Doliprane 1000 mg, 1 comprimé, pas avant demain 4h10", descriptions(a(22, 30), declaree("d", a(22, 10))).first())
    }

    @Test
    fun `elles restent quand la prise est notée et quand il n'y a rien à prendre`() {
        val o = ExemplePrises.avecDelais()
        val noms = listOf("Doliprane", "Ibuprofène", "Spasfon")
        val midi = ExemplePrises.prise(Moment.MIDI)
        assertEquals(noms, ExemplePrises.etat(ExemplePrises.matinNote.noter(midi, emptySet(), a(13)).prises, a(13), ordonnances = o)!!.enMots())
        val rien = ExemplePrises.etat(Prises(), a(13), ordonnances = o)!!
        assertNull(rien.prise)
        assertEquals(noms, rien.enMots())
    }

    @Test
    fun `elles quittent l'accueil quand la frise montre un jour passé, et reviennent avec aujourd'hui, ou seules après minuit`() {
        val o = ExemplePrises.avecDelais()
        val lundi = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        assertEquals(emptyList(), ecran(o, a(13), doliprane1140, jourFrise = lundi).petitesPastilles)
        assertEquals(emptyList(), ExemplePrises.etat(ExemplePrises.plusRienAPrendre, a(22), jourFrise = lundi, ordonnances = o)!!.petitesPastilles)
        assertEquals(3, ecran(o, a(13), doliprane1140, jourFrise = null).petitesPastilles.size)
        assertEquals(3, ecran(o, demain(0), doliprane1140, jourFrise = lundi).petitesPastilles.size)
    }

    @Test
    fun `aujourd'hui, la frise n'a ni piste ni ronds « si besoin », un jour passé les garde`() {
        val lundi = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        val prises = arrayOf(declaree("h", hier(21), IBUPROFENE), doliprane1140)
        for (o in listOf(ExemplePrises.avecDelais(seulement = setOf(DOLIPRANE)), ExemplePrises.avecDelais(), ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE))) {
            val aujourdhui = ecran(o, a(13), *prises)
            assertEquals(false, aujourdhui.frise.piste)
            assertEquals(emptyList(), aujourdhui.frise.reperes)
            assertEquals("Hier", aujourdhui.frise.precedent)
            val passe = ecran(o, a(13), *prises, jourFrise = lundi)
            assertEquals(true, passe.frise.piste)
            assertEquals(listOf("21h00"), passe.frise.reperes.map { it.heure })
            assertNotNull(passe.frise.aujourdhui)
        }
    }
}
