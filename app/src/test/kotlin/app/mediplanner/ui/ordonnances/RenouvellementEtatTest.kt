package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RenouvellementEtatTest {
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }
    private val existantes = Ordonnances(emptyList()).creer(
        BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
            .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
            .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR)),
        ids,
    ).ordonnances
    private val martin = existantes.liste.single()
    private val saisie = SaisieOrdonnance.nouvelle(LocalDate(2026, 12, 13), SANS_GROUPE, existantes).avecPrescripteur("Dr Martin").avecDuree("3")

    @Test
    fun `la question nomme chaque ordonnance par son prescripteur, sa date et ses lignes`() {
        val e = saisieEtat(saisie)
        assertEquals(listOf(OptionRemplacement(martin.id, "Dr Martin", "du 13 sept. 2026 · 2 lignes")), e.question)
        assertFalse(e.peutValider)
        assertEquals("Dis quelle ordonnance elle remplace.", e.aide)
        assertNull(saisieEtat(saisie.aucuneRemplacee()).question)
    }

    @Test
    fun `après le choix, les lignes reprises s'affichent avec leur mention et le bouton ouvre le récapitulatif`() {
        val e = saisieEtat(saisie.choisirRemplacee(martin.id).retirerLigne(1))
        assertNull(e.question)
        assertEquals("Remplace l'ordonnance du Dr Martin du 13 sept. 2026", e.remplace)
        assertEquals(listOf("inchangée" to false, "retirée" to true), e.reprises!!.map { it.mention to it.barree })
        assertEquals("Voir le récapitulatif", e.bouton)
        assertTrue(e.peutValider)
    }

    @Test
    fun `le récapitulatif liste les changements, puis l'ordonnance qui sera archivée, et pose la question du démarrage`() {
        val r = saisie.choisirRemplacee(martin.id).modifierLigne(0).plus(Moment.MATIN).ajouterLigne().renouvellement!!
        val e = recapitulatifEtat(r)
        assertEquals(listOf(LigneEtat("Levothyrox 75", "modifiée : matin ½ → 1")), e.lignes)
        assertEquals("L'ordonnance du Dr Martin du 13 sept. 2026 sera archivée quand la nouvelle commencera.", e.avertissement)
        assertEquals("Valider l'ordonnance", e.bouton)
        assertTrue(e.demarrage)
        assertNull(e.sansChangement)
    }

    @Test
    fun `sans changement, le récapitulatif dit que toutes les lignes sont reprises telles quelles`() {
        val e = recapitulatifEtat(saisie.choisirRemplacee(martin.id).renouvellement!!)
        assertEquals(emptyList(), e.lignes)
        assertEquals("Toutes les lignes sont reprises telles quelles.", e.sansChangement)
    }
}
