package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.accueil.ExemplePrises.DOLIPRANE
import app.mediplanner.ui.accueil.ExemplePrises.IBUPROFENE
import app.mediplanner.ui.accueil.ExemplePrises.SPASFON
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.declaree
import app.mediplanner.ui.composants.ecarter
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La feuille « Si besoin » : le délai de chaque prescription, en mots et sur sa ligne de temps. */
class LigneDeTempsEtatTest {
    private fun hier(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 21, h, m)
    private fun demain(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 23, h, m)
    private val un = Quantite.unites(1)

    private fun feuille(maintenant: LocalDateTime, vararg prises: PriseDeclaree, coches: Set<LigneId> = emptySet(), ordonnances: Ordonnances = ExemplePrises.avecDelais()) =
        siBesoinEtat(BrouillonSiBesoin(coches), Prises(declarees = prises.toList()), ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, maintenant)

    private fun SiBesoinEtat.de(ligne: LigneId) = rangees.single { it.dose.tuile.id == ligne }

    /** La place, sur l'axe, d'une heure à [minutes] de maintenant. */
    private fun assertPlace(minutes: Int, place: Float) = assertEquals(0.5f + minutes / 1080f, place, 0.0001f)

    private val ibuprofeneHier = declaree("i", hier(21), IBUPROFENE)
    private val doliprane1140 = declaree("d", a(11, 40))

    @Test
    fun `la phrase dit l'heure à attendre, le délai passé, jamais prise ou pas de délai saisi`() {
        fun phrases(e: SiBesoinEtat) = e.rangees.map { it.delai }
        assertEquals(listOf("pas avant 17h40", "8 h passées", "pas de délai saisi"), phrases(feuille(a(13), ibuprofeneHier, doliprane1140)))
        assertEquals(listOf("jamais prise", "jamais prise", "pas de délai saisi"), phrases(feuille(a(13))))
        assertEquals("pas avant 17h40", feuille(a(17, 39), doliprane1140).de(DOLIPRANE).delai)
        assertEquals("6 h passées", feuille(a(17, 40), doliprane1140).de(DOLIPRANE).delai)
        assertEquals("1 h passée", feuille(a(13), doliprane1140, ordonnances = ExemplePrises.avecDelais(1)).de(DOLIPRANE).delai)
        assertEquals("pas avant demain 4h10", feuille(a(22, 30), declaree("d", a(22, 10))).de(DOLIPRANE).delai)
    }

    @Test
    fun `l'axe va de 9 h avant à 9 h après maintenant, ses repères sont à 8 h`() {
        assertEquals(AxeSiBesoin("5h00", "21h00"), feuille(a(13)).axe)
        assertEquals(AxeSiBesoin("16h30", "8h30"), feuille(demain(0, 30)).axe)
    }

    @Test
    fun `chaque prise de la fenêtre a son rond et son heure, les autres médicaments n'y sont pas`() {
        val e = feuille(
            a(13), ibuprofeneHier, declaree("tôt", a(3, 59)), declaree("bord", a(4)),
            declaree("neuf", a(9)), declaree("autre", a(9), SPASFON), doliprane1140,
        )
        val ronds = e.de(DOLIPRANE).ligneDeTemps.prises
        assertEquals(listOf("4h00", "9h00", "11h40"), ronds.map { it.heure })
        assertPlace(-540, ronds[0].place)
        assertPlace(-80, ronds[2].place)
        assertEquals(listOf("9h00"), e.de(SPASFON).ligneDeTemps.prises.map { it.heure })
        assertEquals(emptyList(), e.de(IBUPROFENE).ligneDeTemps.prises)
    }

    @Test
    fun `la zone va de la dernière prise à la fin du délai, et reste après, jusqu'à sortir de la fenêtre`() {
        fun zone(maintenant: LocalDateTime) = feuille(maintenant, declaree("p", a(4)), doliprane1140).de(DOLIPRANE).ligneDeTemps.zone
        val enCours = zone(a(13))!!
        assertPlace(-80, enCours.debut)
        assertPlace(280, enCours.fin)
        assertEquals("17h40", enCours.heure)
        val passee = zone(a(19))!!
        assertPlace(-440, passee.debut)
        assertPlace(-80, passee.fin)
        val aMoitieSortie = zone(demain(0, 30))!!
        assertEquals(0f, aMoitieSortie.debut)
        assertPlace(-410, aMoitieSortie.fin)
        assertNull(zone(demain(2, 40)))
        assertNull(feuille(a(13), declaree("s", a(12), SPASFON)).de(SPASFON).ligneDeTemps.zone)
    }

    @Test
    fun `un délai plus long que la fenêtre s'arrête au bord et garde son heure`() {
        val zone = feuille(a(13), doliprane1140, ordonnances = ExemplePrises.avecDelais(doliprane = 24)).de(DOLIPRANE)
        assertEquals("pas avant demain 11h40", zone.delai)
        assertEquals(1f, zone.ligneDeTemps.zone!!.fin)
        assertEquals("11h40", zone.ligneDeTemps.zone.heure)
    }

    @Test
    fun `cocher montre la prise à venir et sa suite, sans délai seulement la prise`() {
        val e = feuille(a(13), doliprane1140, coches = setOf(DOLIPRANE, SPASFON))
        val suivante = e.de(DOLIPRANE).ligneDeTemps.suivante!!
        assertPlace(0, suivante.debut)
        assertPlace(360, suivante.fin)
        assertEquals("puis 19h00", suivante.heure)
        assertEquals("17h40", e.de(DOLIPRANE).ligneDeTemps.zone!!.heure)
        assertNull(e.de(SPASFON).ligneDeTemps.suivante)
        assertNull(e.de(IBUPROFENE).ligneDeTemps.suivante)
    }

    @Test
    fun `cocher trop tôt passe la pastille en orange et dit de combien, sans bloquer`() {
        val ibuprofene9h = declaree("i", a(9), IBUPROFENE)
        val e = feuille(a(13), ibuprofene9h, doliprane1140, coches = setOf(DOLIPRANE, IBUPROFENE, SPASFON))
        assertEquals(EtatPastille.TROP_TOT, e.pastille)
        assertTrue(e.pastille.active)
        assertEquals("Maintiens quand même", e.libellePastille)
        assertEquals(listOf("Doliprane : 4 h 40 trop tôt", "Ibuprofène : 4 h trop tôt"), e.tropTot)
        assertEquals("Maintenir quand même pour noter la prise si besoin. Doliprane : 4 h 40 trop tôt. Ibuprofène : 4 h trop tôt", e.descriptionPastille)

        // trop tôt pour le Doliprane, mais seul le Spasfon est coché
        val autre = feuille(a(13), doliprane1140, coches = setOf(SPASFON))
        assertEquals(EtatPastille.A_NOTER to emptyList(), autre.pastille to autre.tropTot)
        assertEquals("Maintenir pour noter la prise si besoin", autre.descriptionPastille)
        assertEquals(EtatPastille.A_NOTER, feuille(a(17, 40), doliprane1140, coches = setOf(DOLIPRANE)).pastille)
        assertFalse(feuille(a(13), doliprane1140).pastille.active)
    }

    @Test
    fun `passé minuit, les prises de la veille se lisent de la même façon`() {
        val e = feuille(demain(0, 30), declaree("1", a(16)), declaree("i", a(20), IBUPROFENE), declaree("2", a(22, 10)))
        val doliprane = e.de(DOLIPRANE)
        assertEquals("pas avant 4h10", doliprane.delai)
        assertEquals("dernière prise hier 22h10", doliprane.derniere)
        assertEquals(listOf("16h00", "22h10"), doliprane.ligneDeTemps.prises.map { it.heure })
        assertPlace(-140, doliprane.ligneDeTemps.zone!!.debut)
        assertPlace(220, doliprane.ligneDeTemps.zone.fin)
        assertEquals("pas avant 4h00", e.de(IBUPROFENE).delai)
    }

    @Test
    fun `la dernière prise se dit avec son jour, si ancienne soit-elle`() {
        fun derniere(maintenant: LocalDateTime, vararg p: PriseDeclaree) = feuille(maintenant, *p).de(DOLIPRANE).derniere
        assertEquals("dernière prise aujourd'hui 11h40", derniere(a(13), doliprane1140))
        assertEquals("dernière prise hier 22h00", derniere(a(8), declaree("d", hier(22))))
        val ancienne = declaree("d", LocalDateTime(2026, 12, 3, 18, 5))
        assertEquals("dernière prise 3 déc. 18h05", derniere(a(8), ancienne))
        assertEquals("6 h passées", feuille(a(8), ancienne).de(DOLIPRANE).delai)
        assertEquals("jamais prise", derniere(a(8)))
    }

    @Test
    fun `le nom court perd son dosage, sauf si deux médicaments ne s'en distinguent plus`() {
        fun courts(vararg libelles: String) = nomsCourts(
            libelles.map { LigneOrdonnance(LigneId(it), it, UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(un)) },
        ).values.toList()
        assertEquals(listOf("Doliprane", "Spasfon", "Oméga 3", "Uvedose"), courts("Doliprane 1000 mg", "Spasfon", "Oméga 3 1000 mg", "Uvedose 100 000 UI"))
        assertEquals(listOf("Lévothyrox", "Bisoprolol"), courts("Lévothyrox 75 µg", "Bisoprolol 2,5 mg, comprimé"))
        assertEquals(listOf("Doliprane 500 mg", "Doliprane 1000 mg"), courts("Doliprane 500 mg", "Doliprane 1000 mg"))
        assertEquals(listOf("Ibuprofène 400 mg + caféine 100 mg"), courts("Ibuprofène 400 mg + caféine 100 mg"))
    }

    @Test
    fun `des heures trop proches s'écartent sans se chevaucher ni sortir de la piste`() {
        assertEquals(listOf(50f, 150f), ecarter(listOf(50f, 150f), listOf(30f, 30f), 300f, 4f))
        assertEquals(listOf(66f, 100f), ecarter(listOf(90f, 100f), listOf(30f, 30f), 300f, 4f))
        // au bord, l'étiquette reste entière
        assertEquals(listOf(15f), ecarter(listOf(0f), listOf(30f), 300f, 4f))
        assertEquals(listOf(270f), ecarter(listOf(300f), listOf(60f), 300f, 4f))
        assertEquals(listOf(15f, 49f), ecarter(listOf(5f, 20f), listOf(30f, 30f), 300f, 4f))
        // plus d'heures que de place : elles se serrent
        assertEquals(listOf(15f, 30f, 45f), ecarter(listOf(10f, 20f, 30f), listOf(30f, 30f, 30f), 60f, 4f))
        assertEquals(emptyList(), ecarter(emptyList(), emptyList(), 300f, 4f))
    }
}
