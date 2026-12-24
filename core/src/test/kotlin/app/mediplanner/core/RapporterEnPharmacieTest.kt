package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

private val AUJOURDHUI = LocalDate(2026, 12, 20)
private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 15)

private class IdsRapport : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = error("inutile")
}

private fun ligne(id: String, libelle: String) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))

private val RAMIPRIL = ligne("l1", "Ramipril 5 mg")
private val KARDEGIC = ligne("l2", "Kardégic 75 mg")
private val RAMIPRIL_ROUX = ligne("l3", "Ramipril 5 mg")

private val MARTIN = Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 10, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL, KARDEGIC))
private val ROUX = Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL_ROUX))

private val P_RAMIPRIL = Produit("3400930000069", "Ramipril Arrow 5 mg", "30 comprimé(s)", 30)

private fun boite(id: String, ligne: LigneOrdonnance, restantes: Int = 30, statut: StatutBoite = StatutBoite.FERMEE) =
    Boite(BoiteId(id), P_RAMIPRIL.id, ligne.id, Quantite.unites(30), Quantite.unites(restantes), statut, LocalDate(2026, 12, 1), serie = "S$id")

private fun eq(ligne: LigneOrdonnance) = Equivalence(P_RAMIPRIL.id, ligne.id, Quantite.unites(1))

/** Martin archivée : ses boîtes de Ramipril passent hors traitement ; Roux, active, prescrit aussi du Ramipril. */
private val ARCHIVEE = Ordonnances(listOf(MARTIN, ROUX)).archiver(MARTIN.id, AUJOURDHUI).ordonnances

class RapporterEnPharmacieTest {
    private val b1 = boite("b1", RAMIPRIL)
    private val b2 = boite("b2", RAMIPRIL, restantes = 12, statut = StatutBoite.ENTAMEE)
    private val roux = boite("b3", RAMIPRIL_ROUX)
    private val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(RAMIPRIL), eq(RAMIPRIL_ROUX)), listOf(b1, b2, roux))

    @Test
    fun `« Rapportées en pharmacie » met chaque boîte cochée à 0, en vide, par un ajustement « rapportée »`() {
        val resultat = stock.sortirHorsTraitement(listOf(b1.id, b2.id), RaisonAjustement.RAPPORTEE, ARCHIVEE, MAINTENANT, IdsRapport())

        val vide1 = b1.copy(unitesRestantes = Quantite.ZERO, statut = StatutBoite.VIDE, videeLe = AUJOURDHUI, videePar = RaisonAjustement.RAPPORTEE)
        val vide2 = b2.copy(unitesRestantes = Quantite.ZERO, statut = StatutBoite.VIDE, videeLe = AUJOURDHUI, videePar = RaisonAjustement.RAPPORTEE)
        assertEquals(listOf(vide1, vide2, roux), resultat.stock.boites)
        assertEquals(
            listOf(
                Effet.BoiteModifiee(vide1),
                Effet.MouvementAjoute(Mouvement(MouvementId("m1"), b1.id, RAMIPRIL.id, MAINTENANT, TypeMouvement.AJUSTEMENT, Quantite.unites(-30), RaisonAjustement.RAPPORTEE)),
                Effet.BoiteModifiee(vide2),
                Effet.MouvementAjoute(Mouvement(MouvementId("m2"), b2.id, RAMIPRIL.id, MAINTENANT, TypeMouvement.AJUSTEMENT, Quantite.unites(-12), RaisonAjustement.RAPPORTEE)),
            ),
            resultat.effets,
        )
        assertEquals(emptyList(), resultat.stock.horsTraitement(ARCHIVEE))
    }

    @Test
    fun `« Annuler » remet les boîtes rapportées hors traitement, et efface leurs mouvements`() {
        val resultat = stock.sortirHorsTraitement(listOf(b1.id, b2.id), RaisonAjustement.RAPPORTEE, ARCHIVEE, MAINTENANT, IdsRapport())

        val annule = resultat.stock.annuler(checkNotNull(resultat.annulation))

        assertEquals(stock.boites, annule.stock.boites)
        assertEquals(listOf(MouvementId("m1"), MouvementId("m2")), annule.effets.filterIsInstance<Effet.MouvementEfface>().map { it.mouvement })
    }

    @Test
    fun `« Garder hors suivi » met la boîte à 0 par un ajustement « sortie du suivi », et un inventaire peut la faire revenir`() {
        val sortie = stock.sortirHorsTraitement(listOf(b2.id), RaisonAjustement.SORTIE_DU_SUIVI, ARCHIVEE, MAINTENANT, IdsRapport())

        val vide = sortie.stock.boites.single { it.id == b2.id }
        assertEquals(StatutBoite.VIDE, vide.statut)
        assertEquals(RaisonAjustement.SORTIE_DU_SUIVI, vide.videePar)
        assertEquals(RaisonAjustement.SORTIE_DU_SUIVI, sortie.effets.filterIsInstance<Effet.MouvementAjoute>().single().mouvement.raison)

        val revenue = sortie.stock.ajuster(b2.id, RaisonAjustement.INVENTAIRE, Quantite.unites(10), null, MAINTENANT, IdsRapport())
        val apres = revenue.stock.boites.single { it.id == b2.id }
        assertEquals(StatutBoite.ENTAMEE, apres.statut)
        assertNull(apres.videePar)
        assertEquals(listOf(b1, apres), revenue.stock.horsTraitement(ARCHIVEE))
    }

    @Test
    fun `ces deux raisons ne s'offrent qu'aux boîtes hors traitement`() {
        assertFailsWith<IllegalStateException> {
            stock.sortirHorsTraitement(listOf(roux.id), RaisonAjustement.RAPPORTEE, ARCHIVEE, MAINTENANT, IdsRapport())
        }
        assertFailsWith<IllegalStateException> {
            stock.sortirHorsTraitement(listOf(b1.id), RaisonAjustement.JETE, ARCHIVEE, MAINTENANT, IdsRapport())
        }
        assertFalse(stock.peutAjuster(roux.id, RaisonAjustement.RAPPORTEE, null))
        assertFalse(stock.peutAjuster(b1.id, RaisonAjustement.SORTIE_DU_SUIVI, null))
        assertEquals(
            listOf(RaisonAjustement.INVENTAIRE, RaisonAjustement.PERTE, RaisonAjustement.CASSE, RaisonAjustement.JETE, RaisonAjustement.AUTRE),
            RaisonAjustement.entries.filterNot { it.horsTraitementSeulement },
        )
    }

    @Test
    fun `une boîte jetée garde sa cause de sortie, une boîte vidée par une perte n'en a pas`() {
        val depart = Stock(listOf(P_RAMIPRIL), listOf(eq(RAMIPRIL_ROUX)), listOf(roux))
        val jetee = depart.ajuster(roux.id, RaisonAjustement.JETE, null, null, MAINTENANT, IdsRapport()).stock.boites.single()
        val perdue = depart.ajuster(roux.id, RaisonAjustement.PERTE, roux.unitesRestantes, null, MAINTENANT, IdsRapport()).stock.boites.single()

        assertEquals(listOf(StatutBoite.VIDE, StatutBoite.VIDE), listOf(jetee.statut, perdue.statut))
        assertEquals(RaisonAjustement.JETE, jetee.videePar)
        assertNull(perdue.videePar)
    }

    @Test
    fun `au rescan, une boîte rapportée est signalée avec sa cause, sans pouvoir revenir`() {
        val rapportee = stock.sortirHorsTraitement(listOf(b1.id), RaisonAjustement.RAPPORTEE, ARCHIVEE, MAINTENANT, IdsRapport()).stock

        val lecture = BrouillonEntree().boiteLue("(01)03400930000069(21)Sb1", rapportee, ARCHIVEE, BaseMedicamentsEnMemoire(emptyList(), emptyList()))

        val videe = lecture as LectureBoite.Videe
        assertEquals(RaisonAjustement.RAPPORTEE, videe.boite.videePar)
        assertEquals(AUJOURDHUI, videe.boite.videeLe)
        assertFalse(videe.peutRevenir)
    }
}
