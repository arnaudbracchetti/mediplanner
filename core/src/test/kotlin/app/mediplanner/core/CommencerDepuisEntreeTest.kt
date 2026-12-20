package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 20)
private val MAINTENANT = LocalDateTime(2026, 12, 20, 9, 15)
private val BASE = BaseMedicamentsEnMemoire.demo()

private class IdsCommencer : Identifiants {
    var b = 0
    var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = BoiteId("b${++b}")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = error("inutile")
}

private fun ligne(id: String, libelle: String, rattachement: Rattachement? = null, reprend: LigneId? = null) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), rattachement = rattachement, reprend = reprend)

private val GROUPE_RAMIPRIL = Rattachement.GroupeGenerique("101")

/** Le Dr Martin, actif : Ramipril 5 mg (l1) et Kardégic 75 mg (l2), à renouveler. */
private val L_RAMIPRIL = ligne("l1", "Ramipril 5 mg", GROUPE_RAMIPRIL)
private val L_KARDEGIC = ligne("l2", "Kardégic 75 mg")
private val MARTIN = Ordonnance(
    OrdonnanceId("o1"), LocalDate(2026, 9, 20), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(L_RAMIPRIL, L_KARDEGIC),
)

/** Son renouvellement, en attente : il reprend le Ramipril (n1), pas le Kardégic. */
private val N_RAMIPRIL = ligne("n1", "Ramipril 5 mg", GROUPE_RAMIPRIL, reprend = L_RAMIPRIL.id)
private val RENOUVELLEMENT = Ordonnance(
    OrdonnanceId("o2"), LocalDate(2026, 12, 18), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.EN_ATTENTE,
    listOf(N_RAMIPRIL), remplace = MARTIN.id,
)

/** Une ordonnance du Dr Roux, en attente, qui prescrit du Kardégic, rattaché à sa spécialité. */
private val R_KARDEGIC = ligne("r1", "Kardégic 75 mg", Rattachement.Specialite("60004"))
private val ROUX = Ordonnance(OrdonnanceId("o3"), LocalDate(2026, 12, 19), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.EN_ATTENTE, listOf(R_KARDEGIC))

private val ORDONNANCES = Ordonnances(listOf(MARTIN, RENOUVELLEMENT, ROUX))

private val P_BIOGARAN = BASE.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!.produit
private val P_KARDEGIC = BASE.reconnaitre(CIP_KARDEGIC)!!.produit

/** Une boîte de Ramipril Biogaran déjà sur la prescription du Dr Martin, avec son équivalence (ratio 1). */
private val B_MAISON = Boite(BoiteId("maison"), P_BIOGARAN.id, L_RAMIPRIL.id, Quantite.unites(90), Quantite.unites(40), StatutBoite.ENTAMEE, LocalDate(2026, 11, 2))
private val STOCK = Stock(listOf(P_BIOGARAN), listOf(Equivalence(P_BIOGARAN.id, L_RAMIPRIL.id, Quantite.unites(1))), listOf(B_MAISON))

private fun BrouillonEntree.lu(cip13: String, stock: Stock = STOCK, ordonnances: Ordonnances = ORDONNANCES) =
    (boiteLue(cip13, stock, ordonnances, BASE) as LectureBoite.Ajoutee).brouillon

class ProposerUneOrdonnanceEnAttenteTest {
    @Test
    fun `une boîte que reconnaît une ordonnance en attente la propose, une seule fois`() {
        val brouillon = BrouillonEntree().lu(CIP_KARDEGIC).lu(CIP_KARDEGIC)

        assertEquals(listOf(ROUX.id), brouillon.aProposer)
        // rien ne change avant la réponse : aucune prescription active ne convient
        assertEquals(Affectation.Aucune(prescriptionProbable = true), brouillon.rangees.single().affectation)
    }

    @Test
    fun `une boîte d'une prescription que reprend un renouvellement en attente le propose, et reste sur l'ancienne en attendant`() {
        val brouillon = BrouillonEntree().lu(CIP_RAMIPRIL_BIOGARAN)

        assertEquals(listOf(RENOUVELLEMENT.id), brouillon.aProposer)
        assertEquals(Affectation.Memorisee(L_RAMIPRIL.id), brouillon.rangees.single().affectation)
    }

    @Test
    fun `une boîte sans rapport avec une ordonnance en attente ne propose rien`() {
        assertEquals(emptyList(), BrouillonEntree().lu(CIP_LEVOTHYROX).aProposer)
    }
}

class CommencerDepuisLEntreeTest {
    private fun BrouillonEntree.commencer(o: Ordonnance) = commencer(o.id, STOCK, ORDONNANCES, BASE, AUJOURDHUI)

    @Test
    fun `« Commencer », les boîtes reçues vont à la prescription reprise, sans rien démarrer encore`() {
        val brouillon = BrouillonEntree().lu(CIP_RAMIPRIL_BIOGARAN).lu(CIP_RAMIPRIL_BIOGARAN).commencer(RENOUVELLEMENT)

        assertEquals(emptyList(), brouillon.aProposer)
        assertEquals(listOf(RENOUVELLEMENT.id), brouillon.commencees)
        // l'équivalence de l'ancienne prescription sera recopiée au démarrage : elle vaut déjà pour la reprise
        assertEquals(Affectation.Memorisee(N_RAMIPRIL.id), brouillon.rangees.single().affectation)
        assertEquals(2, brouillon.rangees.single().nombre)
        assertTrue(brouillon.peutValider)
    }

    @Test
    fun `« Commencer », une boîte sans prescription active va à celle de l'ordonnance commencée`() {
        val brouillon = BrouillonEntree().lu(CIP_KARDEGIC).commencer(ROUX)

        assertEquals(Affectation.Generique(R_KARDEGIC.id), brouillon.rangees.single().affectation)
        assertTrue(brouillon.peutValider)
    }

    @Test
    fun `une fois commencée, ses prescriptions reçoivent aussi les boîtes lues ensuite`() {
        val commencee = BrouillonEntree().lu(CIP_KARDEGIC).commencer(ROUX)
        val monde = commencee.monde(ORDONNANCES, STOCK, AUJOURDHUI)

        val brouillon = commencee.lu(CIP_RAMIPRIL_BIOGARAN, monde.stock, monde.ordonnances)

        assertEquals(Affectation.Memorisee(L_RAMIPRIL.id), brouillon.rangees[1].affectation)
        assertEquals(listOf(RENOUVELLEMENT.id), brouillon.aProposer)
        assertEquals(listOf(ROUX.id), brouillon.commencees)
    }

    @Test
    fun `« Pas maintenant », le bandeau disparaît et les boîtes restent sur les prescriptions actives, ou sans prescription`() {
        val brouillon = BrouillonEntree().lu(CIP_RAMIPRIL_BIOGARAN).lu(CIP_KARDEGIC).pasMaintenant(RENOUVELLEMENT.id).pasMaintenant(ROUX.id)

        assertEquals(emptyList(), brouillon.aProposer)
        assertEquals(emptyList(), brouillon.commencees)
        assertEquals(Affectation.Memorisee(L_RAMIPRIL.id), brouillon.rangees[0].affectation)
        assertEquals(Affectation.Aucune(prescriptionProbable = true), brouillon.rangees[1].affectation)
        // refusée, elle n'est plus proposée par les boîtes suivantes
        assertEquals(emptyList(), brouillon.lu(CIP_KARDEGIC).aProposer)
    }
}

class EntrerEnCommencantTest {
    private fun commence(stock: Stock = STOCK) =
        BrouillonEntree().lu(CIP_RAMIPRIL_BIOGARAN, stock).commencer(RENOUVELLEMENT.id, stock, ORDONNANCES, BASE, AUJOURDHUI)

    @Test
    fun `à « Entrer en stock », l'ordonnance démarre datée du jour, les boîtes de l'ancienne prescription passent à la reprise et les reçues à la nouvelle`() {
        val brouillon = commence()
        val monde = brouillon.monde(ORDONNANCES, STOCK, AUJOURDHUI)
        val devenir = STOCK.queDeviennentCesBoites(monde.avant, monde.geste)

        assertFalse(devenir.aDemander)
        val resultat = STOCK.entrer(brouillon, monde, devenir, MAINTENANT, IdsCommencer())

        assertTrue(Effet.OrdonnanceDemarree(RENOUVELLEMENT.id) in resultat.effets)
        assertTrue(Effet.OrdonnanceArchivee(MARTIN.id, AUJOURDHUI) in resultat.effets)
        assertEquals(N_RAMIPRIL.id, resultat.stock.boites.single { it.id == B_MAISON.id }.ligne)
        assertEquals(listOf(N_RAMIPRIL.id), resultat.stock.boites.filter { it.id != B_MAISON.id }.map { it.ligne })
        assertEquals(Quantite.unites(130), resultat.stock.stockLigne(N_RAMIPRIL.id))
        // le démarrage s'écrit avant les boîtes qu'il rend possibles
        assertTrue(resultat.effets.indexOf(Effet.OrdonnanceDemarree(RENOUVELLEMENT.id)) < resultat.effets.indexOfFirst { it is Effet.BoiteEntree })
    }

    @Test
    fun `une boîte d'une prescription non reprise reste à décider dans la feuille, ouverte au bouton`() {
        val kardegic = Boite(BoiteId("k"), P_KARDEGIC.id, L_KARDEGIC.id, Quantite.unites(30), Quantite.unites(30), StatutBoite.FERMEE, LocalDate(2026, 11, 2))
        val stock = STOCK.copy(produits = STOCK.produits + P_KARDEGIC, equivalences = STOCK.equivalences + Equivalence(P_KARDEGIC.id, L_KARDEGIC.id, Quantite.unites(1)), boites = STOCK.boites + kardegic)
        val brouillon = commence(stock)
        val monde = brouillon.monde(ORDONNANCES, stock, AUJOURDHUI)

        val devenir = stock.queDeviennentCesBoites(monde.avant, monde.geste)

        assertTrue(devenir.aDemander)
        assertEquals(listOf(kardegic.id), devenir.rangees.single().boites.map { it.boite.id })
        val resultat = stock.entrer(brouillon, monde, devenir, MAINTENANT, IdsCommencer())
        assertEquals(L_KARDEGIC.id, resultat.stock.boites.single { it.id == kardegic.id }.ligne)
        assertEquals(listOf(kardegic), resultat.stock.horsTraitement(monde.ordonnances))
    }

    @Test
    fun `sans ordonnance commencée, rien ne démarre`() {
        val brouillon = BrouillonEntree().lu(CIP_RAMIPRIL_BIOGARAN).pasMaintenant(RENOUVELLEMENT.id)
        val monde = brouillon.monde(ORDONNANCES, STOCK, AUJOURDHUI)

        val resultat = STOCK.entrer(brouillon, monde, STOCK.queDeviennentCesBoites(monde.avant, monde.geste), MAINTENANT, IdsCommencer())

        assertTrue(resultat.effets.none { it is Effet.OrdonnanceDemarree || it is Effet.OrdonnanceArchivee })
        assertEquals(L_RAMIPRIL.id, resultat.stock.boites.last().ligne)
    }
}

class CommencerCasLimitesTest {
    @Test
    fun `une boîte rattachée à la main à la prescription remplacée passe à la reprise, avec son ratio`() {
        val manuelle = BrouillonEntree().ajouter(P_KARDEGIC, Affectation.Manuelle(L_RAMIPRIL.id, Quantite.unites(2)))
            .copy(propositions = listOf(Proposition(RENOUVELLEMENT.id)))

        val commencee = manuelle.commencer(RENOUVELLEMENT.id, STOCK, ORDONNANCES, BASE, AUJOURDHUI)

        assertEquals(Affectation.Manuelle(N_RAMIPRIL.id, Quantite.unites(2)), commencee.rangees.single().affectation)
    }

    @Test
    fun `un rattachement à la main à une prescription qui reste active n'est pas changé`() {
        val autre = Ordonnances(ORDONNANCES.liste + Ordonnance(OrdonnanceId("o4"), LocalDate(2026, 12, 1), "Dr Nguyen", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ligne("y1", "Aspirine"))))
        val brouillon = BrouillonEntree().lu(CIP_KARDEGIC, ordonnances = autre).rattacher(0, ligne("y1", "Aspirine"), STOCK, BASE)

        val commencee = brouillon.commencer(ROUX.id, STOCK, autre, BASE, AUJOURDHUI)

        assertEquals(LigneId("y1"), commencee.rangees.single().ligne)
    }

    @Test
    fun `une ponctuelle qui remplace ne reprend rien au démarrage, donc ne se propose pas par la prescription remplacée`() {
        val ponctuelle = RENOUVELLEMENT.copy(nature = Nature.Ponctuelle(null), lignes = listOf(N_RAMIPRIL.copy(rattachement = null)))

        assertEquals(emptyList(), BrouillonEntree().lu(CIP_RAMIPRIL_BIOGARAN, ordonnances = Ordonnances(listOf(MARTIN, ponctuelle, ROUX))).aProposer)
    }

    @Test
    fun `deux ordonnances commencées qui prescrivent le même médicament laissent le choix entre elles`() {
        val autre = ROUX.copy(id = OrdonnanceId("o5"), prescripteur = "Dr Petit", lignes = listOf(R_KARDEGIC.copy(id = LigneId("p1"))))
        val ordonnances = Ordonnances(ORDONNANCES.liste + autre)
        val lu = BrouillonEntree().lu(CIP_KARDEGIC, ordonnances = ordonnances)
        assertEquals(listOf(ROUX.id, autre.id), lu.aProposer)

        val deux = lu.commencer(ROUX.id, STOCK, ordonnances, BASE, AUJOURDHUI).commencer(autre.id, STOCK, ordonnances, BASE, AUJOURDHUI)

        assertEquals(Affectation.AChoisir(listOf(R_KARDEGIC.id, LigneId("p1"))), deux.rangees.single().affectation)
    }
}
