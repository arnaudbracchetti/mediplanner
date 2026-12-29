package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 20)
private val MAINTENANT = LocalDateTime(2026, 12, 20, 14, 30)
private val PLUS_TARD = LocalDateTime(2026, 12, 20, 18, 0)

private class IdsGeste : Identifiants {
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = error("inutile")
}

private fun ligne(id: String, libelle: String, reprend: LigneId? = null) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), reprend = reprend)

private val RAMIPRIL = ligne("l1", "Ramipril 5 mg")
private val RAMIPRIL_ROUX = ligne("l3", "Ramipril 5 mg")
private val RAMIPRIL_REPRIS = ligne("n1", "Ramipril 5 mg", reprend = RAMIPRIL.id)

private val MARTIN = Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 10, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL))
private val ROUX = Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(RAMIPRIL_ROUX))
private val RENOUVELLEMENT = Ordonnance(
    OrdonnanceId("o3"), LocalDate(2026, 12, 18), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)),
    StatutOrdonnance.EN_ATTENTE, listOf(RAMIPRIL_REPRIS), remplace = MARTIN.id,
)

private val P_RAMIPRIL = Produit("3400930000069", "Ramipril Arrow 5 mg", "30 comprimé(s)", 30)

private fun boite(id: String, ligne: LigneOrdonnance, restantes: Int = 30) =
    Boite(BoiteId(id), P_RAMIPRIL.id, ligne.id, Quantite.unites(30), Quantite.unites(restantes), if (restantes == 0) StatutBoite.VIDE else StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

private fun eq(ligne: LigneOrdonnance) = Equivalence(P_RAMIPRIL.id, ligne.id, Quantite.unites(1))

/** Le geste enregistré tel que l'appli le fait : les ordonnances, puis les boîtes, puis la trace. */
private fun gesteComplet(type: TypeGeste, id: OrdonnanceId, avant: Ordonnances, geste: Resultat, stock: Stock, devenir: (DevenirBoites) -> DevenirBoites = { it }): Pair<GesteOrdonnance, ResultatStock> {
    val choix = devenir(stock.queDeviennentCesBoites(avant, geste))
    val apresStock = stock.apresGeste(geste, choix, MAINTENANT, IdsGeste())
    return GesteOrdonnance.de(type, id, avant, geste.ordonnances, apresStock.effets, MAINTENANT) to apresStock
}

class AnnulerUnArchivageTest {
    @Test
    fun `annuler un archivage rend l'ordonnance active, sans date d'archivage, et recalcule les prises`() {
        val avant = Ordonnances(listOf(MARTIN))
        val archivee = avant.archiver(MARTIN.id, AUJOURDHUI).ordonnances
        val geste = GesteOrdonnance(TypeGeste.ARCHIVAGE, MARTIN.id, MAINTENANT)

        val r = archivee.annuler(geste, PLUS_TARD)

        assertEquals(MARTIN, r.ordonnances.ordonnance(MARTIN.id))
        assertEquals(listOf(Effet.OrdonnanceReactivee(MARTIN.id), Effet.GesteOublie(MARTIN.id), Effet.PrisesARecalculer), r.effets)
    }

    @Test
    fun `un geste s'annule jusqu'au même moment le lendemain, pas au-delà`() {
        val geste = GesteOrdonnance(TypeGeste.ARCHIVAGE, MARTIN.id, MAINTENANT)

        assertTrue(geste.annulable(LocalDateTime(2026, 12, 21, 14, 29)))
        assertFalse(geste.annulable(LocalDateTime(2026, 12, 21, 14, 30)))
        val archivee = Ordonnances(listOf(MARTIN)).archiver(MARTIN.id, AUJOURDHUI).ordonnances
        assertFailsWith<IllegalStateException> { archivee.annuler(geste, LocalDateTime(2026, 12, 21, 15, 0)) }
    }

    @Test
    fun `les boîtes passées sur une autre prescription à l'archivage y reviennent, sauf une boîte vidée entre-temps`() {
        val avant = Ordonnances(listOf(MARTIN, ROUX))
        val b1 = boite("b1", RAMIPRIL)
        val b2 = boite("b2", RAMIPRIL, restantes = 10)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(RAMIPRIL), eq(RAMIPRIL_ROUX)), listOf(b1, b2))
        val archivage = avant.archiver(MARTIN.id, AUJOURDHUI)
        val (geste, apres) = gesteComplet(TypeGeste.ARCHIVAGE, MARTIN.id, avant, archivage, stock) { d ->
            d.choisir(b1.id, Devenir.CompterPour(RAMIPRIL_ROUX.id)).choisir(b2.id, Devenir.CompterPour(RAMIPRIL_ROUX.id))
        }
        assertEquals(listOf(Deplacement(b1.id, RAMIPRIL.id, RAMIPRIL_ROUX.id), Deplacement(b2.id, RAMIPRIL.id, RAMIPRIL_ROUX.id)), geste.deplacements)
        // b2 a été finie pour le Dr Roux avant l'annulation
        val entreTemps = apres.stock.copy(boites = apres.stock.boites.map { if (it.id == b2.id) it.copy(unitesRestantes = Quantite.ZERO, statut = StatutBoite.VIDE) else it })

        val annule = archivage.ordonnances.annuler(geste, PLUS_TARD)
        val retour = entreTemps.annulerDeplacements(geste, annule.ordonnances, PLUS_TARD, IdsGeste())

        assertEquals(RAMIPRIL.id, retour.stock.boites.single { it.id == b1.id }.ligne)
        assertEquals(RAMIPRIL_ROUX.id, retour.stock.boites.single { it.id == b2.id }.ligne)
        val mouvement = retour.effets.filterIsInstance<Effet.MouvementAjoute>().single().mouvement
        assertEquals(TypeMouvement.REAFFECTATION, mouvement.type)
        assertEquals(RAMIPRIL_ROUX.id, mouvement.ligne)
        assertEquals(RAMIPRIL.id, mouvement.vers)
    }
}

class AnnulerUnDemarrageTest {
    @Test
    fun `annuler un démarrage remet l'ordonnance en attente et rend active celle qu'elle avait archivée`() {
        val avant = Ordonnances(listOf(MARTIN, RENOUVELLEMENT))
        val demarrage = avant.demarrer(RENOUVELLEMENT.id, AUJOURDHUI)
        val geste = GesteOrdonnance.de(TypeGeste.DEMARRAGE, RENOUVELLEMENT.id, avant, demarrage.ordonnances, emptyList(), MAINTENANT)
        assertEquals(MARTIN.id, geste.remplacee)

        val r = demarrage.ordonnances.annuler(geste, PLUS_TARD)

        assertEquals(StatutOrdonnance.EN_ATTENTE, r.ordonnances.ordonnance(RENOUVELLEMENT.id)?.statut)
        assertEquals(MARTIN, r.ordonnances.ordonnance(MARTIN.id))
        assertEquals(
            listOf(Effet.OrdonnanceRemiseEnAttente(RENOUVELLEMENT.id), Effet.OrdonnanceReactivee(MARTIN.id), Effet.GesteOublie(RENOUVELLEMENT.id), Effet.PrisesARecalculer),
            r.effets,
        )
    }

    @Test
    fun `les boîtes passées sur la ligne reprise reviennent sur l'ancienne ligne`() {
        val avant = Ordonnances(listOf(MARTIN, RENOUVELLEMENT))
        val b1 = boite("b1", RAMIPRIL)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(RAMIPRIL)), listOf(b1))
        val demarrage = avant.demarrer(RENOUVELLEMENT.id, AUJOURDHUI)
        val (geste, apres) = gesteComplet(TypeGeste.DEMARRAGE, RENOUVELLEMENT.id, avant, demarrage, stock)
        assertEquals(RAMIPRIL_REPRIS.id, apres.stock.boites.single().ligne)

        val annule = demarrage.ordonnances.annuler(geste, PLUS_TARD)
        val retour = apres.stock.annulerDeplacements(geste, annule.ordonnances, PLUS_TARD, IdsGeste())

        assertEquals(RAMIPRIL.id, retour.stock.boites.single().ligne)
    }

    @Test
    fun `une prise notée sur la nouvelle ordonnance fige le démarrage`() {
        val geste = GesteOrdonnance(TypeGeste.DEMARRAGE, RENOUVELLEMENT.id, MAINTENANT, remplacee = MARTIN.id, prisesNotees = true)

        assertFalse(geste.annulable(PLUS_TARD))
    }

    @Test
    fun `une ordonnance qui ne remplaçait rien repasse seule en attente`() {
        val enAttente = ROUX.copy(statut = StatutOrdonnance.EN_ATTENTE)
        val avant = Ordonnances(listOf(MARTIN, enAttente))
        val demarrage = avant.demarrer(enAttente.id, AUJOURDHUI)
        val geste = GesteOrdonnance.de(TypeGeste.DEMARRAGE, enAttente.id, avant, demarrage.ordonnances, emptyList(), MAINTENANT)
        assertNull(geste.remplacee)

        val r = demarrage.ordonnances.annuler(geste, PLUS_TARD)

        assertEquals(Ordonnances(listOf(MARTIN, enAttente)), r.ordonnances)
    }
}

class ProlongerUneFinDeDureeTest {
    private val ponctuelle = ROUX.copy(nature = Nature.Ponctuelle(Duree(7, UniteDuree.JOURS)), date = LocalDate(2026, 12, 10))

    @Test
    fun `l'archivage en fin de durée est un geste daté du moment où il a eu lieu`() {
        val fin = Ordonnances(listOf(ponctuelle)).archiverEnFinDeDuree(MAINTENANT)

        assertTrue(Effet.GesteEnregistre(GesteOrdonnance(TypeGeste.FIN_DE_DUREE, ponctuelle.id, MAINTENANT)) in fin.effets)
    }

    @Test
    fun `une fin de durée ne s'annule pas, elle se prolonge`() {
        val fin = Ordonnances(listOf(ponctuelle)).archiverEnFinDeDuree(MAINTENANT)
        val geste = GesteOrdonnance(TypeGeste.FIN_DE_DUREE, ponctuelle.id, MAINTENANT)

        assertFailsWith<IllegalStateException> { fin.ordonnances.annuler(geste, PLUS_TARD) }

        val r = fin.ordonnances.prolonger(geste, Duree(14, UniteDuree.JOURS), PLUS_TARD)
        val prolongee = r.ordonnances.ordonnance(ponctuelle.id)!!
        assertEquals(StatutOrdonnance.ACTIVE, prolongee.statut)
        assertNull(prolongee.archiveeLe)
        assertEquals(Nature.Ponctuelle(Duree(14, UniteDuree.JOURS)), prolongee.nature)
        assertEquals(listOf(Effet.OrdonnanceModifiee(prolongee), Effet.OrdonnanceReactivee(ponctuelle.id), Effet.GesteOublie(ponctuelle.id), Effet.PrisesARecalculer), r.effets)
    }

    @Test
    fun `une durée qui s'arrête avant aujourd'hui ne prolonge pas`() {
        val fin = Ordonnances(listOf(ponctuelle)).archiverEnFinDeDuree(MAINTENANT)
        val geste = GesteOrdonnance(TypeGeste.FIN_DE_DUREE, ponctuelle.id, MAINTENANT)

        // du 10 au 19 décembre : la veille d'aujourd'hui
        assertFalse(ponctuelle.prolongeableAvec(Duree(10, UniteDuree.JOURS), AUJOURDHUI))
        assertTrue(ponctuelle.prolongeableAvec(Duree(11, UniteDuree.JOURS), AUJOURDHUI))
        assertFailsWith<IllegalStateException> { fin.ordonnances.prolonger(geste, Duree(10, UniteDuree.JOURS), PLUS_TARD) }
    }
}
