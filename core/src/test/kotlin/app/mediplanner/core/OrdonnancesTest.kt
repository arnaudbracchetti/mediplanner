package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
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
    override fun boite() = error("Pas de boîte ici")
    override fun mouvement() = error("Pas de mouvement ici")
    override fun produit() = ProduitId("hors-base")
}

private fun unLeMatin(libelle: String) = BrouillonLigne.libre(libelle).plus(Moment.MATIN).plus(Moment.MATIN)

private val UN_AN = Duree(12, UniteDuree.MOIS)

private fun brouillonComplet() = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
    .avecPrescripteur("Dr Martin")
    .avecDuree(12)
    .ajouterLigne(unLeMatin("Levothyrox 75"))
    .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR))

class BrouillonOrdonnanceTest {
    @Test
    fun `une nouvelle ordonnance est datée du jour, sans prescripteur, avec une durée de validité à saisir en mois`() {
        val b = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
        assertEquals(AUJOURDHUI, b.date)
        assertEquals("", b.prescripteur)
        assertEquals(null, b.dureeNombre)
        assertEquals(UniteDuree.MOIS, b.dureeUnite)
        assertFalse(b.peutValider)
    }

    @Test
    fun `une ordonnance à renouveler se valide avec prescripteur, durée de validité et au moins une ligne`() {
        assertTrue(brouillonComplet().peutValider)
        assertFalse(brouillonComplet().avecPrescripteur("  ").peutValider)
        assertFalse(brouillonComplet().avecDuree(null).peutValider)
        assertFalse(brouillonComplet().avecDuree(0).peutValider)
        assertFalse(BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Martin").avecDuree(12).peutValider)
    }

    @Test
    fun `la durée de validité se saisit en mois ou en jours`() {
        assertEquals(Duree(90, UniteDuree.JOURS), brouillonComplet().avecDuree(90).avecUniteDuree(UniteDuree.JOURS).duree)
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
    fun `valider le brouillon crée une ordonnance à renouveler active, valable jusqu'à la veille du même jour un an plus tard`() {
        val resultat = Ordonnances(emptyList()).creer(brouillonComplet(), identifiants())
        val o = resultat.ordonnances.liste.single()
        assertEquals(OrdonnanceId("o1"), o.id)
        assertEquals(AUJOURDHUI, o.date)
        assertEquals("Dr Martin", o.prescripteur)
        assertEquals(Nature.ARenouveler(UN_AN), o.nature)
        assertEquals(LocalDate(2027, 12, 12), o.finDeValidite)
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
        nature = Nature.ARenouveler(UN_AN),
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
    private val biogaran = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!

    private fun avecLigne(ligne: BrouillonLigne) = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
        .avecPrescripteur("Dr Martin")
        .avecDuree(12)
        .ajouterLigne(ligne.plus(Moment.SOIR))

    @Test
    fun `la ligne prend le nom choisi parmi les substituables et se rattache à sa spécialité`() {
        val triatec = biogaran.substituables[1]
        val ligne = BrouillonLigne.depuisProduit(biogaran, triatec)
        assertEquals("Triatec 5 mg", ligne.libelle)
        assertEquals(Rattachement.Specialite("60001"), ligne.rattachement)
        assertEquals(UniteLigne.COMPRIME, ligne.unite)
        assertEquals(biogaran.produit, ligne.produitScanne)
    }

    @Test
    fun `choisir le groupe rattache la ligne au groupe, avec son libellé court et son unité, et garde le produit scanné`() {
        val ligne = BrouillonLigne.depuisProduit(biogaran, biogaran.groupe!!)
        assertEquals("Ramipril 5 mg", ligne.libelle)
        assertEquals(Rattachement.GroupeGenerique("101"), ligne.rattachement)
        assertEquals(UniteLigne.COMPRIME, ligne.unite)
        assertEquals(biogaran.produit, ligne.produitScanne)
    }

    @Test
    fun `sans choix, la ligne prend la présélection, le groupe pour une boîte de générique`() {
        assertEquals(Rattachement.GroupeGenerique("101"), BrouillonLigne.depuisProduit(biogaran).rattachement)
    }

    @Test
    fun `on ne peut pas choisir une entrée étrangère au produit scanné`() {
        assertFailsWith<IllegalArgumentException> { BrouillonLigne.depuisProduit(biogaran, base.groupe("102")!!) }
    }

    @Test
    fun `à la validation, le produit scanné garde son équivalence de ratio 1 avec une ligne rattachée au groupe`() {
        val brouillon = avecLigne(BrouillonLigne.depuisProduit(biogaran, biogaran.groupe!!))
        val effets = Ordonnances(emptyList()).creer(brouillon, identifiants()).effets
        assertEquals(
            listOf(Effet.EquivalenceCreee(Equivalence(ProduitId(CIP_RAMIPRIL_BIOGARAN), LigneId("l1"), Quantite.unites(1)))),
            effets.filterIsInstance<Effet.EquivalenceCreee>(),
        )
    }

    @Test
    fun `un produit sans groupe préremplit la ligne, et le nom reste modifiable`() {
        val levothyrox = base.reconnaitre(CIP_LEVOTHYROX)!!
        val ligne = BrouillonLigne.depuisProduit(levothyrox).avecLibelle("Levothyrox 75")
        assertEquals("Levothyrox 75", ligne.libelle)
        assertEquals(Rattachement.Specialite("60005"), ligne.rattachement)
        assertEquals(levothyrox.produit, ligne.produitScanne)
    }

    @Test
    fun `à la validation, le produit scanné et son équivalence avec la ligne, de ratio 1, sont créés`() {
        val brouillon = avecLigne(BrouillonLigne.depuisProduit(biogaran, biogaran.substituables[1]))
        val resultat = Ordonnances(emptyList()).creer(brouillon, identifiants())
        val o = resultat.ordonnances.liste.single()
        assertEquals(
            listOf(
                Effet.OrdonnanceCreee(o),
                Effet.ProduitCree(biogaran.produit),
                Effet.EquivalenceCreee(Equivalence(ProduitId(CIP_RAMIPRIL_BIOGARAN), LigneId("l1"), Quantite.unites(1))),
                Effet.PrisesARecalculer,
            ),
            resultat.effets,
        )
    }

    @Test
    fun `un même produit scanné pour deux lignes n'est créé qu'une fois, et une équivalence par ligne`() {
        val brouillon = avecLigne(BrouillonLigne.depuisProduit(biogaran))
            .ajouterLigne(BrouillonLigne.depuisProduit(biogaran, biogaran.substituables[1]).plus(Moment.MATIN))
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

private fun brouillonPonctuel(duree: Int? = null) = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
    .avecPrescripteur("Dr Durand")
    .ponctuelle()
    .avecDuree(duree)
    .ajouterLigne(unLeMatin("Amoxicilline 1 g"))

private fun jours(n: Int) = Duree(n, UniteDuree.JOURS)

class OrdonnancePonctuelleTest {
    @Test
    fun `une nouvelle ordonnance est à renouveler par défaut`() {
        assertFalse(BrouillonOrdonnance.nouvelle(AUJOURDHUI).estPonctuelle)
    }

    @Test
    fun `la durée d'une ordonnance ponctuelle se saisit en jours par défaut, ou en mois`() {
        assertEquals(UniteDuree.JOURS, brouillonPonctuel(7).dureeUnite)
        assertEquals(Duree(1, UniteDuree.MOIS), brouillonPonctuel(1).avecUniteDuree(UniteDuree.MOIS).duree)
    }

    @Test
    fun `une ordonnance ponctuelle se valide sans durée`() {
        assertTrue(brouillonPonctuel().peutValider)
        assertTrue(brouillonPonctuel(7).peutValider)
        assertFalse(brouillonPonctuel(0).peutValider)
    }

    @Test
    fun `valider un brouillon ponctuel crée une ordonnance ponctuelle active, avec sa durée`() {
        val o = Ordonnances(emptyList()).creer(brouillonPonctuel(7), identifiants()).ordonnances.liste.single()
        assertEquals(Nature.Ponctuelle(jours(7)), o.nature)
        assertEquals(StatutOrdonnance.ACTIVE, o.statut)
        assertEquals(null, o.archiveeLe)
    }

    @Test
    fun `revenir à « à renouveler » redemande une durée de validité`() {
        assertFalse(brouillonPonctuel(null).aRenouveler().peutValider)
    }
}

class ArchivageTest {
    private val ids = identifiants()
    private val deux = Ordonnances(emptyList()).creer(brouillonComplet(), ids).ordonnances.creer(brouillonPonctuel(), ids).ordonnances

    @Test
    fun `archiver une ordonnance active la fait sortir du traitement, datée du jour`() {
        val resultat = deux.archiver(OrdonnanceId("o1"), LocalDate(2027, 2, 1))
        val o = resultat.ordonnances.ordonnance(OrdonnanceId("o1"))!!
        assertEquals(StatutOrdonnance.ARCHIVEE, o.statut)
        assertEquals(LocalDate(2027, 2, 1), o.archiveeLe)
        assertEquals(listOf("Amoxicilline 1 g"), resultat.ordonnances.traitement.map { it.libelle })
    }

    @Test
    fun `l'archivage rend l'ordonnance archivée et les prises à venir à recalculer`() {
        val effets = deux.archiver(OrdonnanceId("o2"), LocalDate(2027, 2, 1)).effets
        assertEquals(listOf(Effet.OrdonnanceArchivee(OrdonnanceId("o2"), LocalDate(2027, 2, 1)), Effet.PrisesARecalculer), effets)
    }

    @Test
    fun `une ordonnance archivée ne s'archive pas une seconde fois`() {
        val archivee = deux.archiver(OrdonnanceId("o1"), LocalDate(2027, 2, 1)).ordonnances
        assertFailsWith<IllegalStateException> { archivee.archiver(OrdonnanceId("o1"), LocalDate(2027, 3, 1)) }
    }
}

/** Ordonnance du 13 décembre 2026 : avec 7 jours, son dernier jour est le 19, elle s'archive le 20. */
class ArchivageEnFinDeDureeTest {
    private val ids = identifiants()
    private val ordonnances = Ordonnances(emptyList())
        .creer(brouillonComplet(), ids).ordonnances
        .creer(brouillonPonctuel(7), ids).ordonnances
        .creer(brouillonPonctuel(), ids).ordonnances

    @Test
    fun `le dernier jour, l'ordonnance ponctuelle reste active`() {
        val resultat = ordonnances.archiverEnFinDeDuree(LocalDate(2026, 12, 19))
        assertEquals(ordonnances, resultat.ordonnances)
        assertEquals(emptyList<Effet>(), resultat.effets)
    }

    @Test
    fun `le lendemain du dernier jour, l'ordonnance ponctuelle est archivée et ses lignes sortent du traitement`() {
        val resultat = ordonnances.archiverEnFinDeDuree(LocalDate(2026, 12, 20))
        val o = resultat.ordonnances.ordonnance(OrdonnanceId("o2"))!!
        assertEquals(StatutOrdonnance.ARCHIVEE, o.statut)
        assertEquals(LocalDate(2026, 12, 20), o.archiveeLe)
        assertEquals(
            listOf(
                Effet.OrdonnanceArchivee(OrdonnanceId("o2"), LocalDate(2026, 12, 20)),
                // un geste que « Prolonger » défait pendant 24 h (ADR 0019)
                Effet.GesteEnregistre(GesteOrdonnance(TypeGeste.FIN_DE_DUREE, OrdonnanceId("o2"), LocalDateTime(2026, 12, 20, 0, 0))),
                Effet.PrisesARecalculer,
            ),
            resultat.effets,
        )
        assertEquals(listOf("Levothyrox 75", "Ramipril 5 mg", "Amoxicilline 1 g"), resultat.ordonnances.traitement.map { it.libelle })
    }

    @Test
    fun `vérifiée plusieurs jours après, l'ordonnance est archivée au lendemain de son dernier jour`() {
        val o = ordonnances.archiverEnFinDeDuree(LocalDate(2027, 1, 5)).ordonnances.ordonnance(OrdonnanceId("o2"))!!
        assertEquals(LocalDate(2026, 12, 20), o.archiveeLe)
    }

    @Test
    fun `une ordonnance ponctuelle sans durée et une ordonnance à renouveler expirée restent actives`() {
        val apres = ordonnances.archiverEnFinDeDuree(LocalDate(2030, 1, 1)).ordonnances
        assertEquals(StatutOrdonnance.ACTIVE, apres.ordonnance(OrdonnanceId("o1"))!!.statut)
        assertEquals(StatutOrdonnance.ACTIVE, apres.ordonnance(OrdonnanceId("o3"))!!.statut)
    }

    @Test
    fun `une ordonnance déjà archivée à la main n'est pas archivée de nouveau`() {
        val archivee = ordonnances.archiver(OrdonnanceId("o2"), LocalDate(2026, 12, 15)).ordonnances
        val resultat = archivee.archiverEnFinDeDuree(LocalDate(2026, 12, 25))
        assertEquals(archivee, resultat.ordonnances)
        assertEquals(emptyList<Effet>(), resultat.effets)
    }
}

/** Ordonnance à renouveler du Dr Martin, du 13 décembre 2026, valable 12 mois : dernier jour le 12 décembre 2027. */
class AlerteFinDeValiditeTest {
    private val ids = identifiants()
    private val martin = Ordonnances(emptyList()).creer(brouillonComplet(), ids).ordonnances
    private val delai = DelaiAlerteValidite.PAR_DEFAUT

    @Test
    fun `aucune alerte avant les 30 jours qui précèdent la fin de validité`() {
        assertEquals(emptyList(), martin.alertesFinDeValidite(LocalDate(2027, 11, 11), delai))
    }

    @Test
    fun `l'alerte apparaît 30 jours avant le dernier jour de validité, avec le prescripteur`() {
        assertEquals(
            listOf(AlerteFinDeValidite(OrdonnanceId("o1"), "Dr Martin", LocalDate(2027, 12, 12), expiree = false)),
            martin.alertesFinDeValidite(LocalDate(2027, 11, 12), delai),
        )
    }

    @Test
    fun `le dernier jour de validité, l'alerte n'est pas encore expirée`() {
        assertEquals(listOf(false), martin.alertesFinDeValidite(LocalDate(2027, 12, 12), delai).map { it.expiree })
    }

    @Test
    fun `après le dernier jour, l'alerte est expirée et reste affichée, l'ordonnance restant active`() {
        assertEquals(listOf(true), martin.alertesFinDeValidite(LocalDate(2027, 12, 13), delai).map { it.expiree })
        assertEquals(listOf(true), martin.alertesFinDeValidite(LocalDate(2028, 6, 1), delai).map { it.expiree })
        assertEquals(StatutOrdonnance.ACTIVE, martin.archiverEnFinDeDuree(LocalDate(2028, 6, 1)).ordonnances.liste.single().statut)
    }

    @Test
    fun `un délai réglé à 10 jours fait apparaître l'alerte plus tard`() {
        val dixJours = DelaiAlerteValidite(10)
        assertEquals(emptyList(), martin.alertesFinDeValidite(LocalDate(2027, 12, 1), dixJours))
        assertEquals(1, martin.alertesFinDeValidite(LocalDate(2027, 12, 2), dixJours).size)
    }

    @Test
    fun `une ordonnance ponctuelle n'a jamais d'alerte, avec ou sans durée`() {
        val ponctuelles = Ordonnances(emptyList())
            .creer(brouillonPonctuel(7), ids).ordonnances
            .creer(brouillonPonctuel(), ids).ordonnances
        assertEquals(emptyList(), ponctuelles.alertesFinDeValidite(LocalDate(2026, 12, 19), delai))
        assertEquals(emptyList(), ponctuelles.alertesFinDeValidite(LocalDate(2030, 1, 1), delai))
    }

    @Test
    fun `une ordonnance archivée n'a plus d'alerte, même expirée`() {
        val archivee = martin.archiver(OrdonnanceId("o1"), LocalDate(2027, 12, 20)).ordonnances
        assertEquals(emptyList(), archivee.alertesFinDeValidite(LocalDate(2027, 12, 20), delai))
    }

    @Test
    fun `plusieurs ordonnances de prescripteurs différents ont chacune leur alerte, la plus proche d'abord`() {
        val cardiologue = BrouillonOrdonnance.nouvelle(LocalDate(2027, 1, 10))
            .avecPrescripteur("Dr Benali")
            .avecUniteDuree(UniteDuree.JOURS)
            .avecDuree(365)
            .ajouterLigne(unLeMatin("Bisoprolol 2,5 mg"))
        val generaliste = BrouillonOrdonnance.nouvelle(LocalDate(2027, 9, 1))
            .avecPrescripteur("Dr Leroy")
            .avecDuree(3)
            .ajouterLigne(unLeMatin("Metformine 500 mg"))
        val trois = martin.creer(cardiologue, ids).ordonnances.creer(generaliste, ids).ordonnances
        // le 1er décembre 2027 : Dr Leroy (fin le 30 nov.) expirée, Dr Martin (12 déc.) dans le délai,
        // Dr Benali (fin le 9 janv. 2028) pas encore
        assertEquals(
            listOf(
                AlerteFinDeValidite(OrdonnanceId("o3"), "Dr Leroy", LocalDate(2027, 11, 30), expiree = true),
                AlerteFinDeValidite(OrdonnanceId("o1"), "Dr Martin", LocalDate(2027, 12, 12), expiree = false),
            ),
            trois.alertesFinDeValidite(LocalDate(2027, 12, 1), delai),
        )
        assertEquals(
            listOf("Dr Leroy", "Dr Martin", "Dr Benali"),
            trois.alertesFinDeValidite(LocalDate(2027, 12, 10), delai).map { it.prescripteur },
        )
    }
}
