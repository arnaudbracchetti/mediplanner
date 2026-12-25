package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.DelaiEntrePrises
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.accueil.ExemplePrises.DOLIPRANE
import app.mediplanner.ui.accueil.ExemplePrises.SPASFON
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.declaree
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La feuille « Dernières prises ». */
class DernieresPrisesEtatTest {
    private val ordonnances = ExemplePrises.avecSiBesoin(delai = DelaiEntrePrises(6))
    private val doliprane = declaree("d", a(11, 40))
    private val spasfon = declaree("s", a(11, 40), SPASFON, Quantite.unites(2))

    private fun lundi(h: Int, m: Int = 0) = LocalDateTime(2026, 12, 21, h, m)
    private fun feuille(maintenant: LocalDateTime, vararg cartes: BrouillonPriseDeclaree, ordonnances: Ordonnances = this.ordonnances) =
        dernieresPrisesEtat(BrouillonDernieresPrises(cartes.toList()), ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, maintenant)
    private fun carte(maintenant: LocalDateTime, b: BrouillonPriseDeclaree, ordonnances: Ordonnances = this.ordonnances) =
        feuille(maintenant, b, ordonnances = ordonnances).cartes.single()

    @Test
    fun `une carte par médicament, avec son heure et sa dose, et le titre suit leur nombre`() {
        val deux = feuille(a(13), BrouillonPriseDeclaree.de(doliprane), BrouillonPriseDeclaree.de(spasfon))
        assertEquals("Dernières prises", deux.titre)
        assertEquals(listOf("Doliprane 1000 mg", "Spasfon 80 mg"), deux.cartes.map { it.tuile.nom })
        assertEquals(listOf("11h40", "11h40"), deux.cartes.map { it.reglage?.heure })
        assertEquals(listOf("1" to "1 comprimé", "2" to "2 comprimés"), deux.cartes.map { it.reglage?.dose to it.reglage?.doseEnMots })
        assertTrue(deux.enregistrable)

        assertEquals("Dernière prise", feuille(a(13), BrouillonPriseDeclaree.de(doliprane)).titre)
    }

    @Test
    fun `sous le nom, la prochaine prise suit le réglage de l'heure, et rien sans délai`() {
        val b = BrouillonPriseDeclaree.de(doliprane)
        assertEquals("Prochaine prise pas avant 17h40", carte(a(13), b).precision)
        assertEquals("Prochaine prise pas avant 17h35", carte(a(13), b.plusTot()).precision)
        assertNull(carte(a(13), BrouillonPriseDeclaree.de(spasfon)).precision)
    }

    @Test
    fun `une prochaine prise d'un autre jour dit lequel`() {
        val soir = BrouillonPriseDeclaree.de(declaree("d", a(22, 10)))
        assertEquals("Prochaine prise pas avant demain 4h10", carte(a(23), soir).precision)
        val hier = BrouillonPriseDeclaree.de(declaree("d", lundi(14)))
        assertEquals("Prochaine prise pas avant hier 20h00", carte(a(8), hier).precision)
    }

    @Test
    fun `après un renouvellement, le délai est celui de la nouvelle ordonnance`() {
        val ancienne = ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE, delai = DelaiEntrePrises(6))
        val o2 = ancienne.liste.last()
        val reprise: LigneOrdonnance = o2.lignes.first().copy(id = LigneId("doliprane2"), rythme = Rythme.SiBesoin(Quantite.unites(1), DelaiEntrePrises(8)), reprend = DOLIPRANE)
        val renouvelee = Ordonnances(ancienne.liste + o2.copy(id = app.mediplanner.core.OrdonnanceId("o3"), statut = StatutOrdonnance.ACTIVE, lignes = listOf(reprise)))
        assertEquals("Prochaine prise pas avant 19h40", carte(a(13), BrouillonPriseDeclaree.de(doliprane), renouvelee).precision)
    }

    @Test
    fun `l'heure va du début de la veille à maintenant, et dit son jour quand ce n'est pas aujourd'hui`() {
        val b = BrouillonPriseDeclaree.de(doliprane)
        assertNull(carte(a(13), b).reglage!!.jour)
        assertFalse(carte(a(11, 40), b).reglage!!.peutPlusTard)
        val laVeille = carte(a(13), b.copy(heure = lundi(0))).reglage!!
        assertEquals("hier" to "0h00", laVeille.jour to laVeille.heure)
        assertFalse(laVeille.peutPlusTot)
        val priseHier = BrouillonPriseDeclaree.de(declaree("d", lundi(14)))
        assertEquals("avant-hier", carte(a(8), priseHier.copy(heure = LocalDateTime(2026, 12, 20, 23, 0))).reglage!!.jour)
    }

    @Test
    fun `la dose s'arrête à la plus petite et au maximum de l'unité`() {
        val b = BrouillonPriseDeclaree.de(doliprane)
        val bas = carte(a(13), b.copy(dose = Quantite.DEMI)).reglage!!
        assertEquals("½", bas.dose)
        assertFalse(bas.peutMoins)
        assertTrue(bas.peutPlus)
        assertFalse(carte(a(13), b.copy(dose = Quantite.unites(4))).reglage!!.peutPlus)
    }

    @Test
    fun `annulée, une carte le dit et ne se règle plus, « Garder » la retrouve telle qu'elle était réglée`() {
        val reglee = BrouillonPriseDeclaree.de(doliprane).plusTot()
        val annulee = carte(a(13), reglee.basculerAnnulation())
        assertTrue(annulee.annulee)
        assertEquals("sera annulée", annulee.precision)
        assertNull(annulee.reglage)
        assertEquals(carte(a(13), reglee), carte(a(13), reglee.basculerAnnulation().basculerAnnulation()))
    }

    @Test
    fun `une prise de plus de 24 h n'a plus de réglage, les autres s'enregistrent encore`() {
        // figée pendant que la feuille était ouverte : ce qu'on y avait réglé ne compte plus
        val figee = BrouillonPriseDeclaree.de(declaree("d", lundi(11, 40))).plusTot().basculerAnnulation()
        val f = feuille(a(11, 40), figee, BrouillonPriseDeclaree.de(spasfon))
        val carte = f.cartes.first()
        assertTrue(carte.figee)
        assertFalse(carte.annulee)
        assertEquals("hier 11h40, ne se modifie plus", carte.precision)
        assertNull(carte.reglage)
        assertNotNull(f.cartes.last().reglage)
        assertTrue(f.enregistrable)

        assertFalse(feuille(a(13), figee).enregistrable)
        val ancienne = BrouillonPriseDeclaree.de(declaree("d", LocalDateTime(2026, 12, 3, 18, 5)))
        assertEquals("3 déc. 18h05, ne se modifie plus", carte(a(13), ancienne).precision)
    }
}
