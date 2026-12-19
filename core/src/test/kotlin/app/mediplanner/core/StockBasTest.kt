package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private val AUJOURDHUI = LocalDate(2026, 12, 19)
private val SEUIL = SeuilCouverture.PAR_DEFAUT

private val RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)

private fun ligne(id: String, libelle: String = "Ramipril 5 mg", rythme: Rythme = Rythme.TousLesJours, seuilMinimum: SeuilMinimum? = null) =
    LigneOrdonnance(
        LigneId(id), libelle, UniteLigne.COMPRIME,
        if (rythme is Rythme.SiBesoin) Posologie.de() else Posologie.de(Moment.SOIR to Quantite.unites(1)),
        rythme,
        seuilMinimum = seuilMinimum,
    )

private fun ordonnance(id: String, nature: Nature, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) =
    Ordonnance(OrdonnanceId(id), LocalDate(2026, 12, 14), "Dr Martin", nature, statut, lignes.toList())

private val A_RENOUVELER = Nature.ARenouveler(Duree(3, UniteDuree.MOIS))

private fun boite(id: String, ligne: LigneId, restantes: Int, initiales: Int = 30, entreeLe: LocalDate = LocalDate(2026, 12, 1)) =
    Boite(
        BoiteId(id), RAMIPRIL.cip13, ligne, Quantite.unites(initiales), Quantite.unites(restantes),
        if (restantes == 0) StatutBoite.VIDE else StatutBoite.ENTAMEE, entreeLe,
    )

private fun stock(vararg boites: Boite, ratio: Quantite = Quantite.unites(1)) = Stock(
    listOf(RAMIPRIL),
    boites.map { it.ligne }.distinct().map { Equivalence(RAMIPRIL.cip13, it, ratio) },
    boites.toList(),
)

private fun Stock.basDe(ordonnances: Ordonnances, seuil: SeuilCouverture = SEUIL) =
    situations(ordonnances, AUJOURDHUI, seuil).filter { it.enStockBas }.map { it.ligne.id.valeur }

class StockBasTest {
    @Test
    fun `une prescription est en stock bas quand sa couverture passe sous le seuil, pas quand elle l'atteint`() {
        val six = ligne("l1")
        val sept = ligne("l2")
        val ordonnances = Ordonnances(listOf(ordonnance("o1", A_RENOUVELER, StatutOrdonnance.ACTIVE, six, sept)))

        assertEquals(listOf("l1"), stock(boite("b1", six.id, 6), boite("b2", sept.id, 7)).basDe(ordonnances))
    }

    @Test
    fun `pour une ponctuelle avec durée, le seuil est plafonné aux jours de traitement restants, aujourd'hui compris`() {
        // du 14 au 21 décembre : le 19, il reste 3 jours (19, 20, 21)
        val juste = ligne("l1")
        val court = ligne("l2")
        val ponctuelle = Nature.Ponctuelle(Duree(8, UniteDuree.JOURS))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", ponctuelle, StatutOrdonnance.ACTIVE, juste, court)))

        val situations = stock(boite("b1", juste.id, 3), boite("b2", court.id, 2)).situations(ordonnances, AUJOURDHUI, SEUIL)

        assertEquals(listOf(false, true), situations.map { it.enStockBas })
        assertEquals(listOf(3, 3), situations.map { it.seuilJours })
    }

    @Test
    fun `une prescription sans boîte est en stock bas, et seules les prescriptions du traitement sont jugées`() {
        val sansBoite = ligne("l1")
        val retiree = ligne("l2").copy(retireeLe = LocalDate(2026, 12, 15))
        val enAttente = ligne("l3")
        val archivee = ligne("l4")
        val ordonnances = Ordonnances(
            listOf(
                ordonnance("o1", A_RENOUVELER, StatutOrdonnance.ACTIVE, sansBoite, retiree),
                ordonnance("o2", A_RENOUVELER, StatutOrdonnance.EN_ATTENTE, enAttente),
                ordonnance("o3", A_RENOUVELER, StatutOrdonnance.ARCHIVEE, archivee),
            ),
        )

        assertEquals(listOf("l1"), stock().situations(ordonnances, AUJOURDHUI, SEUIL).map { it.ligne.id.valeur })
        assertEquals(listOf("l1"), stock().basDe(ordonnances))
    }

    @Test
    fun `le seuil réglé remplace les 7 jours`() {
        val dix = ligne("l1")
        val ordonnances = Ordonnances(listOf(ordonnance("o1", A_RENOUVELER, StatutOrdonnance.ACTIVE, dix)))

        assertEquals(listOf("l1"), stock(boite("b1", dix.id, 10)).basDe(ordonnances, SeuilCouverture(14)))
        assertEquals(emptyList(), stock(boite("b1", dix.id, 10)).basDe(ordonnances))
    }

    private val parPrise = Rythme.SiBesoin(Quantite.unites(1))

    @Test
    fun `un « si besoin » est en stock bas quand son stock passe sous son seuil minimum, et jamais sans seuil`() {
        val sept = ligne("l1", rythme = parPrise, seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES))
        val huit = ligne("l2", rythme = parPrise, seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES))
        val sansSeuil = ligne("l3", rythme = parPrise)
        val ordonnances = Ordonnances(listOf(ordonnance("o1", A_RENOUVELER, StatutOrdonnance.ACTIVE, sept, huit, sansSeuil)))

        val stock = stock(boite("b1", sept.id, 7), boite("b2", huit.id, 8))
        assertEquals(listOf("l1"), stock.basDe(ordonnances))
        assertEquals(listOf(Quantite.unites(8), Quantite.unites(8), null), stock.situations(ordonnances, AUJOURDHUI, SEUIL).map { it.seuilMinimum })
    }

    @Test
    fun `un seuil en boîtes vaut les unités de la dernière boîte reçue, fois son ratio`() {
        val deuxBoites = ligne("l1", rythme = parPrise, seuilMinimum = SeuilMinimum(2, UniteSeuil.BOITES))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", A_RENOUVELER, StatutOrdonnance.ACTIVE, deuxBoites)))
        // dernière reçue : 8 comprimés de 10 mg, ratio 2 → 16 comprimés par boîte, seuil 32
        val boites = arrayOf(
            boite("b1", deuxBoites.id, 0, initiales = 30, entreeLe = LocalDate(2026, 10, 1)),
            boite("b2", deuxBoites.id, 15, initiales = 8, entreeLe = LocalDate(2026, 12, 1)),
        )

        val situation = stock(*boites, ratio = Quantite.unites(2)).situations(ordonnances, AUJOURDHUI, SEUIL).single()

        assertEquals(Quantite.unites(32), situation.seuilMinimum)
        assertEquals(true, situation.enStockBas)
    }

    @Test
    fun `un seuil en boîtes sans boîte jamais reçue laisse le « si besoin » en stock bas`() {
        val uneBoite = ligne("l1", rythme = parPrise, seuilMinimum = SeuilMinimum(1, UniteSeuil.BOITES))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", A_RENOUVELER, StatutOrdonnance.ACTIVE, uneBoite)))

        val situation = stock().situations(ordonnances, AUJOURDHUI, SEUIL).single()

        assertEquals(null, situation.seuilMinimum)
        assertEquals(true, situation.enStockBas)
    }
}
