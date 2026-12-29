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

/** Ce que dit la notification de stock bas : combien de prescriptions, et ce qu'il reste de la plus urgente. */
class TexteRappelStockBasTest {
    private val sansBoite = planifiee("Kardégic 75 mg", 0, sansBoite = true)

    @Test
    fun `une seule prescription, ce qu'il en reste`() {
        assertEquals(TexteRappelStockBas("Stock bas : 1 prescription", "Il reste 3 jours"), texteRappelStockBas(listOf(planifiee("Ramipril 5 mg", 3))))
        assertEquals("Il reste 4 comprimés", texteRappelStockBas(listOf(siBesoin("Spasfon", 4))).texte)
        assertEquals("Aucune boîte", texteRappelStockBas(listOf(sansBoite)).texte)
    }

    @Test
    fun `plusieurs prescriptions, la plus petite couverture`() {
        assertEquals(
            TexteRappelStockBas("Stock bas : 3 prescriptions", "La plus urgente : 1 jour"),
            texteRappelStockBas(listOf(planifiee("Ramipril 5 mg", 3), planifiee("Kardégic 75 mg", 1), siBesoin("Spasfon", 4))),
        )
    }

    @Test
    fun `une prescription sans boîte passe avant les autres`() {
        assertEquals("La plus urgente : aucune boîte", texteRappelStockBas(listOf(planifiee("Ramipril 5 mg", 1), sansBoite)).texte)
    }

    @Test
    fun `seulement des « si besoin », aucune n'est dite plus urgente`() {
        assertEquals("Touche pour voir lesquelles", texteRappelStockBas(listOf(siBesoin("Spasfon", 4), siBesoin("Doliprane", 2))).texte)
    }

    @Test
    fun `aucun texte n'est assez long pour être coupé`() {
        val une = listOf(planifiee("Ramipril 5 mg", 30), siBesoin("Spasfon", 100), sansBoite).map(::listOf)
        val plusieurs = listOf(List(12) { planifiee("Ramipril 5 mg", 30) }, List(12) { sansBoite }, List(12) { siBesoin("Spasfon", 4) })
        (une + plusieurs).map(::texteRappelStockBas).forEach { assertTient(it.titre, it.texte) }
    }
}
