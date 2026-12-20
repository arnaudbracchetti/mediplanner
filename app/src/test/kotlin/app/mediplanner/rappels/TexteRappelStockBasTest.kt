package app.mediplanner.rappels

import app.mediplanner.core.Duree
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Posologie
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.SituationStock
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private val ORDONNANCE = Ordonnance(
    OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, emptyList(),
)

private fun planifiee(libelle: String, couverture: Int, sansBoite: Boolean = false) = SituationStock(
    LigneOrdonnance(LigneId(libelle), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), Rythme.TousLesJours),
    ORDONNANCE, Quantite.unites(couverture), couverture, 7, null, null, sansBoite, enStockBas = true,
)

private fun siBesoin(libelle: String, stock: Int) = SituationStock(
    LigneOrdonnance(LigneId(libelle), libelle, UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1))),
    ORDONNANCE, Quantite.unites(stock), null, null, Quantite.unites(6), null, sansBoite = false, enStockBas = true,
)

/** Ce que dit la notification de stock bas : combien de prescriptions, et pour chacune ce qu'il en reste. */
class TexteRappelStockBasTest {
    @Test
    fun `la notification liste chaque prescription avec sa couverture en jours`() {
        val texte = texteRappelStockBas(listOf(planifiee("Ramipril 5 mg", 3), planifiee("Kardégic 75 mg", 1)))

        assertEquals("2 prescriptions bientôt épuisées", texte.titre)
        assertEquals(listOf("Ramipril 5 mg : 3 jours", "Kardégic 75 mg : 1 jour"), texte.details)
    }

    @Test
    fun `une prescription sans boîte le dit, et un « si besoin » compte ses unités`() {
        val texte = texteRappelStockBas(listOf(planifiee("Ramipril 5 mg", 0, sansBoite = true), siBesoin("Spasfon", 4)))

        assertEquals(listOf("Ramipril 5 mg : aucune boîte", "Spasfon : 4 comprimés"), texte.details)
    }

    @Test
    fun `une seule prescription, le titre est au singulier`() {
        assertEquals("1 prescription bientôt épuisée", texteRappelStockBas(listOf(planifiee("Ramipril 5 mg", 3))).titre)
    }
}
