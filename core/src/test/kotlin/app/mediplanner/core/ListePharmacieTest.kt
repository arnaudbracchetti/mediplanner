package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private val AUJOURDHUI = LocalDate(2026, 12, 19)
private val SEUIL = SeuilCouverture.PAR_DEFAUT
private val HORIZON = HorizonPharmacie.PAR_DEFAUT

private val RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)

private fun ligne(id: String, matin: Quantite = Quantite.unites(1), rythme: Rythme = Rythme.TousLesJours, seuilMinimum: SeuilMinimum? = null) =
    LigneOrdonnance(
        LigneId(id), "Ramipril 5 mg", UniteLigne.COMPRIME,
        if (rythme is Rythme.SiBesoin) Posologie.de() else Posologie.de(Moment.MATIN to matin),
        rythme,
        seuilMinimum = seuilMinimum,
    )

private fun ordonnance(id: String, vararg lignes: LigneOrdonnance, nature: Nature = Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut: StatutOrdonnance = StatutOrdonnance.ACTIVE) =
    Ordonnance(OrdonnanceId(id), LocalDate(2026, 12, 14), "Dr Martin", nature, statut, lignes.toList())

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

private fun Stock.aDemander(ordonnances: Ordonnances, horizon: HorizonPharmacie = HORIZON) =
    listePharmacie(ordonnances, AUJOURDHUI, SEUIL, horizon).map { it.aDemander }

class ListePharmacieTest {
    @Test
    fun `une prescription planifiée demande assez de boîtes, comptées comme la dernière reçue, pour couvrir 30 jours`() {
        // 1 par jour : 30 pour 30 jours, 9 en stock, il en manque 21, soit 1 boîte de 30
        val l = ligne("l1")
        val ordonnances = Ordonnances(listOf(ordonnance("o1", l)))

        assertEquals(listOf(ADemander.Boites(1)), stock(boite("b1", l.id, 9)).aDemander(ordonnances))
    }

    @Test
    fun `sans boîte jamais reçue, la prescription demande environ les unités qui manquent, arrondies à l'unité supérieure`() {
        // ½ par jour : 15 pour 30 jours ; 1½ par jour pour 30 jours : 45
        val demi = ligne("l1", matin = Quantite.DEMI)
        val unEtDemi = ligne("l2", matin = Quantite.milliemes(1_500))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", demi, unEtDemi)))

        assertEquals(listOf(ADemander.Environ(15), ADemander.Environ(45)), stock().aDemander(ordonnances))
        // 15 jours d'horizon à ½ par jour : 7½, soit environ 8
        assertEquals(ADemander.Environ(8), stock().aDemander(ordonnances, HorizonPharmacie(15)).first())
    }

    @Test
    fun `les boîtes se comptent comme la dernière reçue, même vide, fois son ratio`() {
        // 2 par jour : 60 pour 30 jours, 4 en stock (2 comprimés de 10 mg) ; dernière reçue : 8 comprimés de 10 mg, ratio 2,
        // soit 16 comprimés de 5 mg par boîte : 56 manquent, 4 boîtes
        val l = ligne("l1", matin = Quantite.unites(2))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", l)))
        val boites = arrayOf(
            boite("b1", l.id, 2, initiales = 30, entreeLe = LocalDate(2026, 10, 1)),
            boite("b2", l.id, 0, initiales = 8, entreeLe = LocalDate(2026, 12, 1)),
        )

        assertEquals(listOf(ADemander.Boites(4)), stock(*boites, ratio = Quantite.unites(2)).aDemander(ordonnances))
    }

    @Test
    fun `la liste dit quel produit est la dernière boîte reçue, aucun sans boîte reçue`() {
        val recue = ligne("l1")
        val jamais = ligne("l2")
        val ordonnances = Ordonnances(listOf(ordonnance("o1", recue, jamais)))

        val liste = stock(boite("b1", recue.id, 0)).listePharmacie(ordonnances, AUJOURDHUI, SEUIL, HORIZON)

        assertEquals(listOf(RAMIPRIL, null), liste.map { it.derniereRecue })
    }

    @Test
    fun `la liste dit ce que contient la dernière boîte reçue, en unités de son produit, sans le ratio`() {
        val l = ligne("l1")
        val ordonnances = Ordonnances(listOf(ordonnance("o1", l)))

        val besoin = stock(boite("b1", l.id, 4, initiales = 30), ratio = Quantite.unites(2)).listePharmacie(ordonnances, AUJOURDHUI, SEUIL, HORIZON).single()

        assertEquals(Quantite.unites(30), besoin.unitesDeLaDerniere)
    }

    @Test
    fun `une ponctuelle dont la durée est passée mais pas encore archivée ne demande rien`() {
        val l = ligne("l1")
        val finie = Ordonnances(listOf(ordonnance("o1", l, nature = Nature.Ponctuelle(Duree(3, UniteDuree.JOURS)))))

        assertEquals(listOf(ADemander.Rien), stock().aDemander(finie))
    }

    @Test
    fun `pas besoin quand le stock couvre l'horizon, et une délivrance partielle laisse le reste à demander`() {
        val l = ligne("l1", matin = Quantite.unites(2))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", l)))

        assertEquals(listOf(ADemander.Rien), stock(boite("b1", l.id, 30), boite("b2", l.id, 30)).aDemander(ordonnances))
        // 60 à couvrir, une seule boîte de 30 reçue sur deux : il en reste une à demander
        assertEquals(listOf(ADemander.Boites(1)), stock(boite("b1", l.id, 30)).aDemander(ordonnances))
    }

    @Test
    fun `l'horizon est réglable, plafonné aux jours restants d'une ponctuelle avec durée, jamais par la fin de validité`() {
        val l = ligne("l1")
        // du 14 au 21 décembre : le 19, il reste 3 jours, et 1 comprimé en stock : il en manque 2
        val ponctuelle = Ordonnances(listOf(ordonnance("o1", l, nature = Nature.Ponctuelle(Duree(8, UniteDuree.JOURS)))))
        // valable jusqu'au 20 décembre : l'horizon reste de 30 jours, ou de 60 si réglé ainsi
        val bientotExpiree = Ordonnances(listOf(ordonnance("o1", l, nature = Nature.ARenouveler(Duree(7, UniteDuree.JOURS)))))
        val stock = stock(boite("b1", l.id, 1, initiales = 2))

        assertEquals(listOf(ADemander.Boites(1)), stock.aDemander(ponctuelle))
        assertEquals(listOf(ADemander.Boites(15)), stock.aDemander(bientotExpiree))
        assertEquals(listOf(ADemander.Boites(30)), stock.aDemander(bientotExpiree, HorizonPharmacie(60)))
    }

    private val parPrise = Rythme.SiBesoin(Quantite.unites(1))

    @Test
    fun `un « si besoin » sous son seuil demande de quoi revenir au seuil, au moins une boîte, et rien sans seuil`() {
        val seuilVingt = ligne("l1", rythme = parPrise, seuilMinimum = SeuilMinimum(20, UniteSeuil.UNITES))
        val seuilHuit = ligne("l2", rythme = parPrise, seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES))
        val auSeuil = ligne("l3", rythme = parPrise, seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES))
        val sansSeuil = ligne("l4", rythme = parPrise)
        val ordonnances = Ordonnances(listOf(ordonnance("o1", seuilVingt, seuilHuit, auSeuil, sansSeuil)))
        val stock = stock(
            // 20 − 3 = 17 manquent, boîtes de 8 : 3 boîtes
            boite("b1", seuilVingt.id, 3, initiales = 8),
            // 8 − 7 = 1 manque : au moins une boîte
            boite("b2", seuilHuit.id, 7, initiales = 8),
            boite("b3", auSeuil.id, 8, initiales = 8),
            boite("b4", sansSeuil.id, 0, initiales = 8),
        )

        assertEquals(listOf(ADemander.Boites(3), ADemander.Boites(1), ADemander.Rien, ADemander.Rien), stock.aDemander(ordonnances))
    }

    @Test
    fun `un « si besoin » jamais reçu demande environ son seuil en unités, ou son seuil en boîtes`() {
        val enUnites = ligne("l1", rythme = parPrise, seuilMinimum = SeuilMinimum(8, UniteSeuil.UNITES))
        val enBoites = ligne("l2", rythme = parPrise, seuilMinimum = SeuilMinimum(2, UniteSeuil.BOITES))
        val ordonnances = Ordonnances(listOf(ordonnance("o1", enUnites, enBoites)))

        assertEquals(listOf(ADemander.Environ(8), ADemander.Boites(2)), stock().aDemander(ordonnances))
    }

    @Test
    fun `seules les prescriptions du traitement y figurent, pas celles des ordonnances en attente ni les retirées`() {
        val active = ligne("l1")
        val retiree = ligne("l2").copy(retireeLe = LocalDate(2026, 12, 15))
        val enAttente = ligne("l3")
        val ordonnances = Ordonnances(
            listOf(ordonnance("o1", active, retiree), ordonnance("o2", enAttente, statut = StatutOrdonnance.EN_ATTENTE)),
        )

        assertEquals(listOf("l1"), stock().listePharmacie(ordonnances, AUJOURDHUI, SEUIL, HORIZON).map { it.situation.ligne.id.valeur })
    }
}
