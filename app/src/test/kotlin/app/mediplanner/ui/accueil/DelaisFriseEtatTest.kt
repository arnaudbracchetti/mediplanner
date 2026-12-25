package app.mediplanner.ui.accueil

import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.accueil.ExemplePrises.DOLIPRANE
import app.mediplanner.ui.accueil.ExemplePrises.IBUPROFENE
import app.mediplanner.ui.accueil.ExemplePrises.SPASFON
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.declaree
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dans la frise de l'accueil, le délai des médicaments « si besoin » : sur la piste pour un seul, en rangées pour plusieurs. */
class DelaisFriseEtatTest {
    private fun hier(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 21, h, m)
    private fun demain(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 23, h, m)
    private val doliprane1140 = declaree("d", a(11, 40))

    private fun frise(ordonnances: Ordonnances, maintenant: LocalDateTime, vararg prises: PriseDeclaree, jourFrise: JourFrise? = null) =
        ExemplePrises.etat(ExemplePrises.avecHier.copy(declarees = prises.toList()), maintenant, jourFrise = jourFrise, ordonnances = ordonnances)!!.frise

    private val dolipraneSeul = ExemplePrises.avecDelais(seulement = setOf(DOLIPRANE))

    /** La place, sur la piste de 6h à minuit. */
    private fun assertPlace(heures: Float, place: Float?) = assertEquals((heures - 6) / 18, place!!, 0.0001f)

    @Test
    fun `un seul médicament, la piste porte la zone de sa dernière prise, gardée une fois le délai passé`() {
        fun zone(maintenant: LocalDateTime) = frise(dolipraneSeul, maintenant, declaree("tôt", a(4)), doliprane1140).delai!!
        val enCours = zone(a(13))
        assertPlace(11 + 40 / 60f, enCours.zone.debut)
        assertPlace(17 + 40 / 60f, enCours.zone.fin)
        assertEquals("17h40", enCours.zone.heure)
        assertEquals("Doliprane 1000 mg, pas avant 17h40", enCours.description)

        val passe = zone(a(19))
        assertEquals(enCours.zone, passe.zone)
        assertEquals("Doliprane 1000 mg, 6 h passées, 17h40", passe.description)
        val uneHeure = frise(ExemplePrises.avecDelais(1, setOf(DOLIPRANE)), a(13), doliprane1140).delai!!
        assertEquals("Doliprane 1000 mg, 1 h passée, 12h40", uneHeure.description)
    }

    @Test
    fun `un délai qui finit après minuit va jusqu'au bout de la piste, et le lendemain n'y est que s'il finit après 6h`() {
        val soir = frise(dolipraneSeul, a(22, 30), declaree("d", a(22, 10))).delai!!
        assertEquals(1f, soir.zone.fin)
        assertEquals("demain 4h10", soir.zone.heure)
        assertEquals("Doliprane 1000 mg, pas avant demain 4h10", soir.description)
        assertNull(frise(dolipraneSeul, demain(6), declaree("d", a(22, 10))).delai)

        // pris à 0h00 : le délai finit à 6h00 pile, rien n'en tombe sur la piste ; à 0h01, il en reste une minute
        assertNull(frise(dolipraneSeul, a(6), declaree("d", a(0))).delai)
        assertPlace(6 + 1 / 60f, frise(dolipraneSeul, a(6), declaree("d", a(0, 1))).delai!!.zone.fin)
        val long = frise(ExemplePrises.avecDelais(doliprane = 12, seulement = setOf(DOLIPRANE)), demain(7), declaree("d", a(22, 10))).delai!!
        assertEquals(0f, long.zone.debut)
        assertPlace(10 + 10 / 60f, long.zone.fin)
        assertEquals("10h10", long.zone.heure)
    }

    @Test
    fun `pas de zone sans délai saisi, sans prise, ni sur un jour passé`() {
        assertNull(frise(ExemplePrises.avecDelais(seulement = setOf(SPASFON)), a(13), declaree("s", a(12), SPASFON)).delai)
        assertNull(frise(dolipraneSeul, a(13)).delai)
        val passe = frise(dolipraneSeul, a(10), declaree("d", hier(11, 40)), jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI))
        assertNull(passe.delai)
        assertEquals(listOf("11h40"), passe.reperes.map { it.heure })
    }

    /** « EN_COURS Doliprane | encore 4 h 40 | (17h40) » : une rangée d'un coup d'œil. */
    private fun FriseEtat.enRangees() = rangees!!.liste.map { r -> listOfNotNull("${r.carre} ${r.nom}", r.reste, r.texte).joinToString(" | ") }

    @Test
    fun `plusieurs médicaments, une rangée chacun remplace la piste, dans l'ordre de la feuille`() {
        val f = frise(ExemplePrises.avecDelais(), a(13), doliprane1140, declaree("s", a(9), SPASFON))
        assertEquals(listOf("EN_COURS Doliprane | encore 4 h 40 | (17h40)", "SANS_DELAI Ibuprofène | jamais prise", "SANS_DELAI Spasfon | prise 9h00"), f.enRangees())
        assertFalse(f.piste)
        assertNull(f.maintenant)
        assertNull(f.delai)
        assertEquals(emptyList(), f.reperes)
    }

    @Test
    fun `une rangée dit le délai passé et l'heure, et le jour quand ce n'est pas aujourd'hui`() {
        val f = frise(ExemplePrises.avecDelais(), a(17, 40), doliprane1140, declaree("i", hier(9), IBUPROFENE), declaree("s", hier(22), SPASFON))
        assertEquals(listOf("PASSE Doliprane | 6 h passées (17h40)", "PASSE Ibuprofène | 8 h passées (hier 17h00)", "SANS_DELAI Spasfon | prise hier 22h00"), f.enRangees())
        val uneHeure = frise(ExemplePrises.avecDelais(1, setOf(DOLIPRANE, SPASFON)), a(13), doliprane1140).rangees!!
        assertEquals("1 h passée (12h40)", uneHeure.liste.first().texte)
        assertEquals("Si besoin. Doliprane : 1 h passée (12h40). Spasfon : jamais prise", uneHeure.description)
        // le reste dit déjà quand : l'heure de demain suffit
        assertEquals("EN_COURS Doliprane | encore 5 h 40 | (4h10)", frise(ExemplePrises.avecDelais(), a(22, 30), declaree("d", a(22, 10))).enRangees().first())
        assertEquals("EN_COURS Doliprane | encore 1 min | (17h40)", frise(ExemplePrises.avecDelais(), a(17, 39), doliprane1140).enRangees().first())
    }

    @Test
    fun `sans délai saisi, un médicament jamais pris le dit aussi`() {
        assertEquals("SANS_DELAI Spasfon | jamais prise", frise(ExemplePrises.avecDelais(), a(13)).enRangees().last())
    }

    @Test
    fun `de minuit à 6h, un seul médicament a sa rangée, puis la piste revient`() {
        val soir = declaree("d", a(22, 10))
        for (nuit in listOf(demain(0), demain(0, 30), demain(3))) {
            val f = frise(dolipraneSeul, nuit, soir)
            assertEquals(listOf("Doliprane"), f.rangees!!.liste.map { it.nom })
            assertFalse(f.piste)
        }
        assertEquals(listOf("PASSE Doliprane | 6 h passées (4h10)"), frise(dolipraneSeul, demain(5, 59), soir).enRangees())
        val matin = frise(dolipraneSeul, demain(6), soir)
        assertNull(matin.rangees)
        assertTrue(matin.piste)
    }

    @Test
    fun `la zone ouvre la dernière prise de chaque médicament déjà pris, si ancienne soit-elle, et se dit aux lecteurs d'écran`() {
        val o = ExemplePrises.avecDelais()
        val r = frise(o, a(13), declaree("d1", a(4)), doliprane1140, declaree("s", LocalDateTime(2026, 12, 3, 18, 5), SPASFON)).rangees!!
        assertEquals(listOf(PriseId("d"), PriseId("s")), r.dernieres)
        assertEquals("Si besoin. Doliprane : encore 4 h 40 (17h40). Ibuprofène : jamais prise. Spasfon : prise 3 déc. 18h05", r.description)
        assertEquals(emptyList(), frise(o, a(13)).rangees!!.dernieres)
    }

    @Test
    fun `un jour passé garde la piste et ses ronds, sans zone ni rangées, la nuit aussi`() {
        val lundi = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        for (o in listOf(dolipraneSeul, ExemplePrises.avecDelais())) for (h in listOf(3, 13)) {
            val f = frise(o, a(h), declaree("d", hier(21)), jourFrise = lundi)
            assertTrue(f.piste)
            assertEquals(listOf("21h00"), f.reperes.map { it.heure })
            assertNull(f.delai)
            assertNull(f.rangees)
        }
    }

    @Test
    fun `sans prescription « si besoin » active, la frise ne change pas, la nuit non plus`() {
        val archivee = ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE)
        for (maintenant in listOf(a(1), a(13))) {
            val f = frise(archivee, maintenant, declaree("d", a(0, 30)))
            assertNull(f.rangees)
            assertNull(f.delai)
            assertEquals(listOf("0h30"), f.reperes.map { it.heure })
            assertNull(frise(archivee, maintenant).rangees)
            assertFalse(frise(archivee, maintenant).piste)
        }
    }
}
