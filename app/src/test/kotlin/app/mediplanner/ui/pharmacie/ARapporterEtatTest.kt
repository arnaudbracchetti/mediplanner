package app.mediplanner.ui.pharmacie

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.MouvementId
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 20)

private fun ligne(id: String, libelle: String, unite: UniteLigne = UniteLigne.COMPRIME, retireeLe: LocalDate? = null) =
    LigneOrdonnance(LigneId(id), libelle, unite, Posologie.de(Moment.SOIR to Quantite.unites(1)), retireeLe = retireeLe)

private val RAMIPRIL = ligne("l1", "Ramipril 5 mg")
private val KARDEGIC = ligne("l2", "Kardégic 75 mg", UniteLigne.SACHET)
private val RAMIPRIL_ROUX = ligne("l3", "Ramipril 5 mg")
private val AMOXICILLINE = ligne("l4", "Amoxicilline 1 g", retireeLe = LocalDate(2026, 12, 15))
private val DOLIPRANE = ligne("l5", "Doliprane 1 g")

private val MARTIN = Ordonnance(
    OrdonnanceId("o1"), LocalDate(2026, 10, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ARCHIVEE,
    listOf(RAMIPRIL, KARDEGIC), archiveeLe = LocalDate(2026, 12, 18),
)
private val ROUX = Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL_ROUX, AMOXICILLINE, DOLIPRANE))
private val ORDONNANCES = Ordonnances(listOf(MARTIN, ROUX))

private val P_RAMIPRIL = Produit("3400930000069", "Ramipril Arrow 5 mg", "30 comprimé(s)", 30)
private val P_KARDEGIC = Produit("3400930000076", "Kardégic 75 mg", "30 sachet(s)", 30)
private val P_AMOXICILLINE = Produit("3400930000090", "Amoxicilline Biogaran 1 g", "6 comprimé(s)", 6)

private fun boite(id: String, ligne: LigneOrdonnance, produit: Produit, restantes: Int, statut: StatutBoite = StatutBoite.ENTAMEE, peremption: LocalDate? = null) =
    Boite(BoiteId(id), produit.id, ligne.id, Quantite.unites(produit.unitesParBoite!!), Quantite.unites(restantes), statut, LocalDate(2026, 11, 2), peremption = peremption)

private val B_RAMIPRIL = boite("b1", RAMIPRIL, P_RAMIPRIL, 30, StatutBoite.FERMEE, peremption = LocalDate(2028, 4, 30))
private val B_KARDEGIC = boite("b2", KARDEGIC, P_KARDEGIC, 12)
private val B_AMOXICILLINE = boite("b3", AMOXICILLINE, P_AMOXICILLINE, 2)
private val B_DOLIPRANE_VIDE = boite("b4", DOLIPRANE, P_RAMIPRIL, 0, StatutBoite.VIDE)
private val B_ROUX = boite("b5", RAMIPRIL_ROUX, P_RAMIPRIL, 20)

private val STOCK = Stock(
    listOf(P_RAMIPRIL, P_KARDEGIC, P_AMOXICILLINE),
    listOf(
        Equivalence(P_RAMIPRIL.id, RAMIPRIL.id, Quantite.unites(1)),
        Equivalence(P_RAMIPRIL.id, RAMIPRIL_ROUX.id, Quantite.unites(1)),
        Equivalence(P_KARDEGIC.id, KARDEGIC.id, Quantite.unites(1)),
        Equivalence(P_AMOXICILLINE.id, AMOXICILLINE.id, Quantite.unites(1)),
    ),
    listOf(B_RAMIPRIL, B_KARDEGIC, B_AMOXICILLINE, B_DOLIPRANE_VIDE, B_ROUX),
)

private object Ids : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = error("inutile")
}

class ARapporterEtatTest {
    @Test
    fun `une rangée par boîte hors traitement, groupée par ordonnance d'origine, avec produit, statut et péremption`() {
        val etat = aRapporter(ORDONNANCES, STOCK, cochees = emptySet())

        assertEquals("À rapporter en pharmacie", etat.titre)
        assertEquals("3 boîtes hors traitement", etat.sousTitre)
        assertEquals(
            listOf(
                GroupeARapporter(
                    "Dr Martin · ordonnance du 01/10",
                    "archivée le 18 déc.",
                    listOf(
                        BoiteARapporter(
                            B_KARDEGIC.id, "Kardégic 75 mg", "entamée, il en reste 12 sachets", null, cochee = false, remettre = null,
                        ),
                        BoiteARapporter(
                            B_RAMIPRIL.id, "Ramipril Arrow 5 mg", "fermée", "périme le 30 avr. 2028", cochee = false,
                            remettre = RemiseTraitement(RAMIPRIL_ROUX.id, "Aussi prescrite par le Dr Roux : la remettre dans le traitement"),
                        ),
                    ),
                ),
                GroupeARapporter(
                    "Dr Roux · ordonnance du 01/12",
                    "prescription retirée le 15 déc.",
                    listOf(BoiteARapporter(B_AMOXICILLINE.id, "Amoxicilline Biogaran 1 g", "entamée, il en reste 2 comprimés", null, cochee = false, remettre = null)),
                ),
            ),
            etat.groupes,
        )
        assertNull(etat.vide)
    }

    @Test
    fun `rien n'est coché d'office, « Tout cocher » devient « Tout décocher », et les deux boutons attendent une boîte cochée`() {
        val rien = aRapporter(ORDONNANCES, STOCK, cochees = emptySet())
        assertEquals("Tout cocher", rien.toutCocher)
        assertFalse(rien.peutSortir)

        val une = aRapporter(ORDONNANCES, STOCK, cochees = setOf(B_KARDEGIC.id))
        assertEquals("Tout cocher", une.toutCocher)
        assertTrue(une.peutSortir)
        assertEquals(listOf(true, false), une.groupes[0].boites.map { it.cochee })

        val toutes = aRapporter(ORDONNANCES, STOCK, cochees = setOf(B_KARDEGIC.id, B_RAMIPRIL.id, B_AMOXICILLINE.id))
        assertEquals("Tout décocher", toutes.toutCocher)
        assertEquals("Rapportées en pharmacie", toutes.rapporter)
        assertEquals("Garder hors suivi", toutes.garder)
    }

    @Test
    fun `une boîte cochée qui n'est plus hors traitement ne compte plus`() {
        val etat = aRapporter(ORDONNANCES, STOCK, cochees = setOf(B_ROUX.id))

        assertFalse(etat.peutSortir)
        assertEquals(emptySet(), cocheesValides(ORDONNANCES, STOCK, setOf(B_ROUX.id)))
    }

    @Test
    fun `quand tout est rapporté, l'écran le dit`() {
        val rapportees = STOCK.sortirHorsTraitement(
            listOf(B_RAMIPRIL.id, B_KARDEGIC.id, B_AMOXICILLINE.id), RaisonAjustement.RAPPORTEE, ORDONNANCES, LocalDateTime(2026, 12, 20, 9, 0), Ids,
        ).stock

        val etat = aRapporter(ORDONNANCES, rapportees, cochees = emptySet())

        assertEquals(emptyList(), etat.groupes)
        assertEquals("Plus rien à rapporter.", etat.vide)
        assertEquals("aucune boîte hors traitement", etat.sousTitre)
    }

    @Test
    fun `les bandeaux qui suivent « Rapportées en pharmacie » et « Garder hors suivi »`() {
        assertEquals("2 boîtes rapportées en pharmacie", bandeauSortie(RaisonAjustement.RAPPORTEE, 2))
        assertEquals("1 boîte gardée hors suivi", bandeauSortie(RaisonAjustement.SORTIE_DU_SUIVI, 1))
    }
}

class BoutonARapporterTest {
    private fun onglet(stock: Stock) = ongletPharmacie(ORDONNANCES, stock, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, HorizonPharmacie.PAR_DEFAUT)

    @Test
    fun `en bas de l'onglet Pharmacie, « À rapporter en pharmacie (N) » quand N est plus grand que 0`() {
        assertEquals("À rapporter en pharmacie (3)", onglet(STOCK).aRapporter)
        assertNull(onglet(STOCK.copy(boites = listOf(B_ROUX))).aRapporter)
    }
}
