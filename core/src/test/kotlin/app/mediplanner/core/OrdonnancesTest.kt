package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 13)

/** Identifiants prévisibles : o1, l1, l2... */
private fun identifiants() = object : Identifiants {
    var o = 0
    var l = 0
    override fun ordonnance() = OrdonnanceId("o${++o}")
    override fun ligne() = LigneId("l${++l}")
}

private fun unLeMatin(libelle: String) = BrouillonLigne.libre(libelle).plus(Moment.MATIN).plus(Moment.MATIN)

private fun brouillonComplet() = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
    .avecPrescripteur("Dr Martin")
    .avecFinDeValidite(LocalDate(2027, 12, 13))
    .ajouterLigne(unLeMatin("Levothyrox 75"))
    .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR))

class BrouillonOrdonnanceTest {
    @Test
    fun `une nouvelle ordonnance est datée du jour, sans prescripteur ni fin de validité`() {
        val b = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
        assertEquals(AUJOURDHUI, b.date)
        assertEquals("", b.prescripteur)
        assertEquals(null, b.finDeValidite)
        assertFalse(b.peutValider)
    }

    @Test
    fun `une ordonnance à renouveler se valide avec prescripteur, fin de validité et au moins une ligne`() {
        assertTrue(brouillonComplet().peutValider)
        assertFalse(brouillonComplet().avecPrescripteur("  ").peutValider)
        assertFalse(brouillonComplet().avecFinDeValidite(null).peutValider)
        assertFalse(BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Martin")
            .avecFinDeValidite(LocalDate(2027, 12, 13)).peutValider)
    }

    @Test
    fun `la fin de validité ne peut pas précéder la date de l'ordonnance`() {
        assertFalse(brouillonComplet().avecFinDeValidite(LocalDate(2026, 12, 12)).peutValider)
    }

    @Test
    fun `une ligne sans dose n'entre pas dans le brouillon`() {
        assertFailsWith<IllegalStateException> {
            BrouillonOrdonnance.nouvelle(AUJOURDHUI).ajouterLigne(BrouillonLigne.libre("Ramipril"))
        }
    }
}

class CreationOrdonnanceTest {
    @Test
    fun `valider le brouillon crée une ordonnance à renouveler active avec ses lignes`() {
        val resultat = Ordonnances(emptyList()).creer(brouillonComplet(), identifiants())
        val o = resultat.ordonnances.liste.single()
        assertEquals(OrdonnanceId("o1"), o.id)
        assertEquals(AUJOURDHUI, o.date)
        assertEquals("Dr Martin", o.prescripteur)
        assertEquals(Nature.ARenouveler(LocalDate(2027, 12, 13)), o.nature)
        assertEquals(StatutOrdonnance.ACTIVE, o.statut)
        assertEquals(listOf("Levothyrox 75", "Ramipril 5 mg"), o.lignes.map { it.libelle })
        assertEquals(listOf(LigneId("l1"), LigneId("l2")), o.lignes.map { it.id })
        assertEquals(Quantite.DEMI, o.lignes[1].posologie.dose(Moment.SOIR))
    }

    @Test
    fun `la validation rend l'ordonnance à enregistrer et les prises à venir à recalculer`() {
        val resultat = Ordonnances(emptyList()).creer(brouillonComplet(), identifiants())
        val o = resultat.ordonnances.liste.single()
        assertEquals(listOf(Effet.OrdonnanceCreee(o), Effet.PrisesARecalculer), resultat.effets)
    }

    @Test
    fun `un brouillon incomplet ne se valide pas`() {
        assertFailsWith<IllegalStateException> {
            Ordonnances(emptyList()).creer(brouillonComplet().avecPrescripteur(""), identifiants())
        }
    }

    @Test
    fun `une nouvelle ordonnance s'ajoute aux ordonnances actives sans les toucher`() {
        val ids = identifiants()
        val premiere = Ordonnances(emptyList()).creer(brouillonComplet(), ids).ordonnances
        val deux = premiere.creer(brouillonComplet().avecPrescripteur("Dr Durand"), ids).ordonnances
        assertEquals(listOf("Dr Martin", "Dr Durand"), deux.liste.map { it.prescripteur })
        assertEquals(premiere.liste.single(), deux.liste.first())
    }
}

class TraitementTest {
    private fun ligne(id: String, retiree: LocalDate? = null) =
        LigneOrdonnance(LigneId(id), id, UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)), retireeLe = retiree)

    private fun ordonnance(id: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) = Ordonnance(
        id = OrdonnanceId(id),
        date = AUJOURDHUI,
        prescripteur = "Dr $id",
        nature = Nature.ARenouveler(LocalDate(2027, 12, 13)),
        statut = statut,
        lignes = lignes.toList(),
    )

    @Test
    fun `le traitement réunit les lignes non retirées de toutes les ordonnances actives`() {
        val ordonnances = Ordonnances(
            listOf(
                ordonnance("cardio", StatutOrdonnance.ACTIVE, ligne("Kardégic"), ligne("Bisoprolol", retiree = AUJOURDHUI)),
                ordonnance("generaliste", StatutOrdonnance.ACTIVE, ligne("Levothyrox")),
                ordonnance("attente", StatutOrdonnance.EN_ATTENTE, ligne("Ramipril")),
                ordonnance("ancienne", StatutOrdonnance.ARCHIVEE, ligne("Atorvastatine")),
            ),
        )
        assertEquals(listOf("Kardégic", "Levothyrox"), ordonnances.traitement.map { it.libelle })
    }
}

class ScanPendantLaSaisieTest {
    private val base = BaseMedicamentsEnMemoire.demo()
    private val biogaran = base.lireBoite(CIP_RAMIPRIL_BIOGARAN)!!

    private fun avecLigne(ligne: BrouillonLigne) = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
        .avecPrescripteur("Dr Martin")
        .avecFinDeValidite(LocalDate(2027, 12, 13))
        .ajouterLigne(ligne.plus(Moment.SOIR))

    @Test
    fun `la ligne prend le nom choisi parmi les substituables et se rattache à sa spécialité`() {
        val triatec = biogaran.substituables[1]
        val ligne = BrouillonLigne.depuisBoite(biogaran, triatec)
        assertEquals("Triatec 5 mg", ligne.libelle)
        assertEquals(Rattachement.Specialite("60001"), ligne.rattachement)
        assertEquals(UniteLigne.COMPRIME, ligne.unite)
        assertEquals(biogaran.produit, ligne.produitScanne)
    }

    @Test
    fun `une boîte sans groupe préremplit la ligne avec son produit, et le nom reste modifiable`() {
        val levothyrox = base.lireBoite(CIP_LEVOTHYROX)!!
        val ligne = BrouillonLigne.depuisBoite(levothyrox).avecLibelle("Levothyrox 75")
        assertEquals("Levothyrox 75", ligne.libelle)
        assertEquals(Rattachement.Specialite("60005"), ligne.rattachement)
        assertEquals(levothyrox.produit, ligne.produitScanne)
    }

    @Test
    fun `à la validation, le produit scanné et son équivalence avec la ligne, de ratio 1, sont créés`() {
        val brouillon = avecLigne(BrouillonLigne.depuisBoite(biogaran, biogaran.substituables[1]))
        val resultat = Ordonnances(emptyList()).creer(brouillon, identifiants())
        val o = resultat.ordonnances.liste.single()
        assertEquals(
            listOf(
                Effet.OrdonnanceCreee(o),
                Effet.ProduitCree(biogaran.produit),
                Effet.EquivalenceCreee(Equivalence(CIP_RAMIPRIL_BIOGARAN, LigneId("l1"), Quantite.unites(1))),
                Effet.PrisesARecalculer,
            ),
            resultat.effets,
        )
    }

    @Test
    fun `une même boîte scannée pour deux lignes ne crée qu'un produit, et une équivalence par ligne`() {
        val brouillon = avecLigne(BrouillonLigne.depuisBoite(biogaran))
            .ajouterLigne(BrouillonLigne.depuisBoite(biogaran, biogaran.substituables[1]).plus(Moment.MATIN))
        val effets = Ordonnances(emptyList()).creer(brouillon, identifiants()).effets
        assertEquals(1, effets.count { it is Effet.ProduitCree })
        assertEquals(listOf(LigneId("l1"), LigneId("l2")), effets.filterIsInstance<Effet.EquivalenceCreee>().map { it.equivalence.ligne })
    }

    @Test
    fun `une ligne trouvée par la recherche ne crée ni produit ni équivalence`() {
        val brouillon = avecLigne(BrouillonLigne.depuis(base.groupe("101")!!))
        val effets = Ordonnances(emptyList()).creer(brouillon, identifiants()).effets
        assertTrue(effets.none { it is Effet.ProduitCree || it is Effet.EquivalenceCreee })
    }
}
