package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 20)
private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 15)

private class IdsDevenir : Identifiants {
    var l = 0
    var m = 0
    override fun ordonnance() = OrdonnanceId("nouvelle")
    override fun ligne() = LigneId("n${++l}")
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

private const val CIP_RAMIPRIL_ARROW = "3400930000069"
private const val CIP_KARDEGIC_75 = "3400930000076"
private val P_RAMIPRIL = Produit(CIP_RAMIPRIL_ARROW, "Ramipril Arrow 5 mg", "30 comprimé(s)", 30)
private val P_KARDEGIC = Produit(CIP_KARDEGIC_75, "Kardégic 75 mg", "30 sachet(s)", 30)

private fun boite(id: String, ligne: LigneOrdonnance, produit: Produit = P_RAMIPRIL, restantes: Int = 30, statut: StatutBoite = StatutBoite.FERMEE) =
    Boite(BoiteId(id), produit.id, ligne.id, Quantite.unites(30), Quantite.unites(restantes), statut, LocalDate(2026, 12, 1))

private fun eq(produit: Produit, ligne: LigneOrdonnance) = Equivalence(produit.id, ligne.id, Quantite.unites(1))

class HorsTraitementTest {
    @Test
    fun `une boîte non vide dont la prescription a quitté le traitement est hors traitement, sans changer de statut`() {
        val ouverte = boite("b1", RAMIPRIL, restantes = 12, statut = StatutBoite.ENTAMEE)
        val vide = boite("b2", RAMIPRIL, restantes = 0, statut = StatutBoite.VIDE)
        val roux = boite("b3", RAMIPRIL_ROUX)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(ouverte, vide, roux))
        val archivee = Ordonnances(listOf(MARTIN, ROUX)).archiver(MARTIN.id, AUJOURDHUI).ordonnances

        assertEquals(emptyList(), stock.horsTraitement(Ordonnances(listOf(MARTIN, ROUX))))
        assertEquals(listOf(ouverte), stock.horsTraitement(archivee))
    }

    @Test
    fun `une boîte hors traitement ne compte ni dans le stock bas ni dans la liste pharmacie`() {
        val b1 = boite("b1", RAMIPRIL)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(b1))
        val archivee = Ordonnances(listOf(MARTIN, ROUX)).archiver(MARTIN.id, AUJOURDHUI).ordonnances

        assertEquals(listOf(RAMIPRIL_ROUX.id), stock.situations(archivee, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).map { it.ligne.id })
        assertEquals(Quantite.ZERO, stock.situations(archivee, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).single().stock)
        assertEquals(listOf(RAMIPRIL_ROUX.id), stock.listePharmacie(archivee, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, HorizonPharmacie.PAR_DEFAUT).map { it.situation.ligne.id })
    }

    @Test
    fun `en fin de durée d'une ponctuelle, ses boîtes passent hors traitement d'office, sans rien écrire`() {
        val ponctuelle = ROUX.copy(nature = Nature.Ponctuelle(Duree(7, UniteDuree.JOURS)))
        val b1 = boite("b1", RAMIPRIL_ROUX)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(b1))

        val fin = Ordonnances(listOf(ponctuelle)).archiverEnFinDeDuree(AUJOURDHUI)

        assertTrue(fin.effets.none { it is Effet.BoiteModifiee || it is Effet.MouvementAjoute })
        assertEquals(listOf(b1), stock.horsTraitement(fin.ordonnances))
    }
}

class QueDeviennentCesBoitesTest {
    private val ordonnances = Ordonnances(listOf(MARTIN, ROUX))

    @Test
    fun `à l'archivage, la seule prescription compatible d'une autre ordonnance active est présélectionnée`() {
        val b1 = boite("b1", RAMIPRIL, restantes = 12, statut = StatutBoite.ENTAMEE)
        val b2 = boite("b2", RAMIPRIL)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(b1, b2))

        val devenir = stock.queDeviennentCesBoites(ordonnances, ordonnances.archiver(MARTIN.id, AUJOURDHUI))

        val roux = Devenir.CompterPour(RAMIPRIL_ROUX.id)
        assertEquals(
            listOf(RangeeDevenir(RAMIPRIL, listOf(BoiteDevenir(b1, listOf(RAMIPRIL_ROUX), roux), BoiteDevenir(b2, listOf(RAMIPRIL_ROUX), roux)))),
            devenir.rangees,
        )
        assertTrue(devenir.peutValider)
    }

    @Test
    fun `chaque boîte a son choix, d'après les prescriptions compatibles avec son produit`() {
        val biogaran = Produit("3400930000083", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
        val arrow = boite("b1", RAMIPRIL)
        val autre = boite("b2", RAMIPRIL, biogaran)
        val stock = Stock(listOf(P_RAMIPRIL, biogaran), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(biogaran, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(arrow, autre))

        val devenir = stock.queDeviennentCesBoites(ordonnances, ordonnances.archiver(MARTIN.id, AUJOURDHUI))

        assertEquals(
            listOf(
                RangeeDevenir(
                    RAMIPRIL,
                    listOf(
                        BoiteDevenir(arrow, listOf(RAMIPRIL_ROUX), Devenir.CompterPour(RAMIPRIL_ROUX.id)),
                        BoiteDevenir(autre, emptyList(), Devenir.HorsTraitement),
                    ),
                ),
            ),
            devenir.rangees,
        )
    }

    @Test
    fun `plusieurs prescriptions compatibles, rien n'est présélectionné et la feuille bloque jusqu'au choix de chaque boîte`() {
        val dupont = Ordonnance(OrdonnanceId("o3"), LocalDate(2026, 12, 5), "Dr Dupont", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ligne("l4", "Ramipril 5 mg")))
        val trois = Ordonnances(listOf(MARTIN, ROUX, dupont))
        val b1 = boite("b1", RAMIPRIL)
        val b2 = boite("b2", RAMIPRIL)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX), eq(P_RAMIPRIL, dupont.lignes[0])), listOf(b1, b2))

        val devenir = stock.queDeviennentCesBoites(trois, trois.archiver(MARTIN.id, AUJOURDHUI))

        assertEquals(listOf(Devenir.AChoisir, Devenir.AChoisir), devenir.rangees.single().boites.map { it.devenir })
        assertEquals(listOf(RAMIPRIL_ROUX, dupont.lignes[0]), devenir.rangees.single().boites[0].compatibles)
        assertFalse(devenir.peutValider)
        val uneChoisie = devenir.choisir(b1.id, Devenir.CompterPour(dupont.lignes[0].id))
        assertEquals(listOf(Devenir.CompterPour(dupont.lignes[0].id), Devenir.AChoisir), uneChoisie.rangees.single().boites.map { it.devenir })
        assertFalse(uneChoisie.peutValider)
        assertTrue(uneChoisie.choisir(b2.id, Devenir.HorsTraitement).peutValider)
    }

    @Test
    fun `sans prescription compatible, les boîtes passent hors traitement, et une prescription sans boîte non vide ne demande rien`() {
        val kardegic = boite("b1", KARDEGIC, P_KARDEGIC)
        val videRamipril = boite("b2", RAMIPRIL, restantes = 0, statut = StatutBoite.VIDE)
        val stock = Stock(listOf(P_RAMIPRIL, P_KARDEGIC), listOf(eq(P_KARDEGIC, KARDEGIC), eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(kardegic, videRamipril))

        val devenir = stock.queDeviennentCesBoites(ordonnances, ordonnances.archiver(MARTIN.id, AUJOURDHUI))

        assertEquals(listOf(RangeeDevenir(KARDEGIC, listOf(BoiteDevenir(kardegic, emptyList(), Devenir.HorsTraitement)))), devenir.rangees)
        assertTrue(devenir.peutValider)
    }

    @Test
    fun `sans boîte concernée, rien n'est à demander`() {
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(boite("b1", RAMIPRIL_ROUX)))

        assertFalse(stock.queDeviennentCesBoites(ordonnances, ordonnances.archiver(MARTIN.id, AUJOURDHUI)).aDemander)
    }

    @Test
    fun `au retrait d'une prescription, seule sa rangée est demandée`() {
        val b1 = boite("b1", RAMIPRIL)
        val b2 = boite("b2", KARDEGIC, P_KARDEGIC)
        val stock = Stock(listOf(P_RAMIPRIL, P_KARDEGIC), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_KARDEGIC, KARDEGIC), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(b1, b2))
        val retrait = BrouillonModification.de(MARTIN).retirerLigne(0)

        val devenir = stock.queDeviennentCesBoites(ordonnances, ordonnances.modifier(retrait, AUJOURDHUI, IdsDevenir()))

        assertEquals(listOf(RAMIPRIL), devenir.rangees.map { it.ligne })
    }

    @Test
    fun `« Compter pour » écrit une réaffectation par boîte, « Hors traitement » n'écrit rien`() {
        val b1 = boite("b1", RAMIPRIL, restantes = 12, statut = StatutBoite.ENTAMEE)
        val b2 = boite("b2", RAMIPRIL)
        val b3 = boite("b3", KARDEGIC, P_KARDEGIC)
        val stock = Stock(listOf(P_RAMIPRIL, P_KARDEGIC), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_KARDEGIC, KARDEGIC), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(b1, b2, b3))
        val geste = ordonnances.archiver(MARTIN.id, AUJOURDHUI)
        val devenir = stock.queDeviennentCesBoites(ordonnances, geste)

        val resultat = stock.apresGeste(geste, devenir, MAINTENANT, IdsDevenir())

        fun reaffectation(id: String, boite: Boite) =
            Mouvement(MouvementId(id), boite.id, RAMIPRIL.id, MAINTENANT, TypeMouvement.REAFFECTATION, Quantite.ZERO, vers = RAMIPRIL_ROUX.id)
        assertEquals(
            listOf(
                Effet.BoiteModifiee(b1.copy(ligne = RAMIPRIL_ROUX.id)), Effet.MouvementAjoute(reaffectation("m1", b1)),
                Effet.BoiteModifiee(b2.copy(ligne = RAMIPRIL_ROUX.id)), Effet.MouvementAjoute(reaffectation("m2", b2)),
            ),
            resultat.effets,
        )
        assertEquals(Quantite.unites(42), resultat.stock.stockLigne(RAMIPRIL_ROUX.id))
        assertEquals(listOf(b3), resultat.stock.horsTraitement(geste.ordonnances))
    }

    @Test
    fun `une feuille qui attend un choix ne s'applique pas`() {
        val dupont = Ordonnance(OrdonnanceId("o3"), LocalDate(2026, 12, 5), "Dr Dupont", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ligne("l4", "Ramipril 5 mg")))
        val trois = Ordonnances(listOf(MARTIN, ROUX, dupont))
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX), eq(P_RAMIPRIL, dupont.lignes[0])), listOf(boite("b1", RAMIPRIL)))
        val geste = trois.archiver(MARTIN.id, AUJOURDHUI)

        assertFailsWith<IllegalStateException> { stock.apresGeste(geste, stock.queDeviennentCesBoites(trois, geste), MAINTENANT, IdsDevenir()) }
    }
}

class RenouvellementBoitesTest {
    private val repriseRamipril = RAMIPRIL.copy(id = LigneId("l5"), reprend = RAMIPRIL.id)
    private val kardegic160 = ligne("l6", "Kardégic 160 mg")
    private val enAttente = Ordonnance(
        OrdonnanceId("o4"), LocalDate(2026, 12, 18), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.EN_ATTENTE,
        listOf(repriseRamipril, kardegic160), remplace = MARTIN.id,
    )
    private val ordonnances = Ordonnances(listOf(MARTIN, ROUX, enAttente))

    @Test
    fun `au démarrage, la prescription reprise garde ses boîtes, sans question`() {
        val b1 = boite("b1", RAMIPRIL, restantes = 12, statut = StatutBoite.ENTAMEE)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_RAMIPRIL, RAMIPRIL_ROUX)), listOf(b1))
        val geste = ordonnances.demarrer(enAttente.id, AUJOURDHUI)

        val devenir = stock.queDeviennentCesBoites(ordonnances, geste)

        assertFalse(devenir.aDemander)
        assertEquals(listOf(Transfert(RAMIPRIL, repriseRamipril, listOf(b1), reprise = true)), devenir.automatiques)
        val resultat = stock.apresGeste(geste, devenir, MAINTENANT, IdsDevenir())
        assertEquals(
            listOf(
                Effet.BoiteModifiee(b1.copy(ligne = repriseRamipril.id)),
                Effet.MouvementAjoute(Mouvement(MouvementId("m1"), b1.id, RAMIPRIL.id, MAINTENANT, TypeMouvement.REAFFECTATION, Quantite.ZERO, vers = repriseRamipril.id)),
            ),
            resultat.effets,
        )
        assertEquals(Quantite.unites(12), resultat.stock.stockLigne(repriseRamipril.id))
    }

    @Test
    fun `les boîtes d'une prescription non reprise passent sans question sur la seule compatible de la nouvelle ordonnance`() {
        val b1 = boite("b1", KARDEGIC, P_KARDEGIC)
        val stock = Stock(listOf(P_KARDEGIC), listOf(eq(P_KARDEGIC, KARDEGIC), eq(P_KARDEGIC, kardegic160)), listOf(b1))
        val geste = ordonnances.demarrer(enAttente.id, AUJOURDHUI)

        val devenir = stock.queDeviennentCesBoites(ordonnances, geste)

        assertFalse(devenir.aDemander)
        assertEquals(listOf(Transfert(KARDEGIC, kardegic160, listOf(b1), reprise = false)), devenir.automatiques)
        assertEquals(Quantite.unites(30), stock.apresGeste(geste, devenir, MAINTENANT, IdsDevenir()).stock.stockLigne(kardegic160.id))
    }

    @Test
    fun `d'une même prescription non reprise, seule la boîte compatible avec la nouvelle ordonnance passe sans question`() {
        val autre = Produit("3400930000090", "Aspirine Upsa 100 mg", "30 comprimé(s)", 30)
        val kardegic = boite("b1", KARDEGIC, P_KARDEGIC)
        val aspirine = boite("b2", KARDEGIC, autre)
        val stock = Stock(listOf(P_KARDEGIC, autre), listOf(eq(P_KARDEGIC, KARDEGIC), eq(autre, KARDEGIC), eq(P_KARDEGIC, kardegic160)), listOf(kardegic, aspirine))

        val devenir = stock.queDeviennentCesBoites(ordonnances, ordonnances.demarrer(enAttente.id, AUJOURDHUI))

        assertEquals(listOf(Transfert(KARDEGIC, kardegic160, listOf(kardegic), reprise = false)), devenir.automatiques)
        assertEquals(listOf(RangeeDevenir(KARDEGIC, listOf(BoiteDevenir(aspirine, emptyList(), Devenir.HorsTraitement)))), devenir.rangees)
    }

    @Test
    fun `la feuille ne s'ouvre que pour les boîtes restantes, avec les compatibles d'une autre ordonnance active`() {
        val ramipril = boite("b1", RAMIPRIL)
        val kardegic = boite("b2", KARDEGIC, P_KARDEGIC)
        val stock = Stock(listOf(P_RAMIPRIL, P_KARDEGIC), listOf(eq(P_RAMIPRIL, RAMIPRIL), eq(P_KARDEGIC, KARDEGIC)), listOf(ramipril, kardegic))
        val geste = ordonnances.demarrer(enAttente.id, AUJOURDHUI)

        val devenir = stock.queDeviennentCesBoites(ordonnances, geste)

        assertEquals(listOf(RangeeDevenir(KARDEGIC, listOf(BoiteDevenir(kardegic, emptyList(), Devenir.HorsTraitement)))), devenir.rangees)
        assertEquals(listOf(RAMIPRIL), devenir.automatiques.map { it.de })
    }

    @Test
    fun `un renouvellement qui commence dès maintenant hérite des équivalences et des boîtes de la ligne reprise`() {
        val b1 = boite("b1", RAMIPRIL)
        val stock = Stock(listOf(P_RAMIPRIL), listOf(eq(P_RAMIPRIL, RAMIPRIL)), listOf(b1))
        val avant = Ordonnances(listOf(MARTIN))
        val brouillon = BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Martin").avecDuree(3), MARTIN).retirerLigne(1)
        val geste = avant.renouveler(brouillon, Demarrage.DES_MAINTENANT, AUJOURDHUI, IdsDevenir())

        val devenir = stock.queDeviennentCesBoites(avant, geste)
        val resultat = stock.apresGeste(geste, devenir, MAINTENANT, IdsDevenir())

        val reprise = geste.ordonnances.traitement.single()
        assertEquals(listOf(Transfert(RAMIPRIL, reprise, listOf(b1), reprise = true)), devenir.automatiques)
        assertEquals(Quantite.unites(30), resultat.stock.stockLigne(reprise.id))
        assertEquals(emptyList(), resultat.stock.horsTraitement(geste.ordonnances))
    }
}
