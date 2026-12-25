package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val LE_13 = LocalDate(2026, 12, 13)

private val LEVOTHYROX = LigneOrdonnance(LigneId("l1"), "Levothyrox 75", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.DEMI))
private val RAMIPRIL = LigneOrdonnance(
    LigneId("l2"),
    "Ramipril 5 mg",
    UniteLigne.COMPRIME,
    Posologie.de(Moment.SOIR to Quantite.unites(1)),
    rattachement = Rattachement.GroupeGenerique("1234"),
)

private fun aRenouveler(id: String, prescripteur: String, date: LocalDate, vararg lignes: LigneOrdonnance, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE) =
    Ordonnance(OrdonnanceId(id), date, prescripteur, Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList())

private val MARTIN = aRenouveler("o1", "Dr Martin", LocalDate(2026, 9, 13), LEVOTHYROX, RAMIPRIL)

class RemplacablesTest {
    @Test
    fun `seules les ordonnances à renouveler actives sont proposées, celles du même prescripteur en premier`() {
        val durand = aRenouveler("o2", "Dr Durand", LocalDate(2026, 10, 1), LigneOrdonnance(LigneId("l3"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1))))
        val ancienneMartin = aRenouveler("o3", "Dr Martin", LocalDate(2026, 3, 1), statut = StatutOrdonnance.ARCHIVEE)
        val ponctuelle = Ordonnance(OrdonnanceId("o4"), LE_13, "Dr Martin", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, emptyList())
        val ordonnances = Ordonnances(listOf(MARTIN, durand, ancienneMartin, ponctuelle))

        assertEquals(listOf(MARTIN, durand), ordonnances.remplacables(" dr  martin"))
        assertEquals(listOf(durand, MARTIN), ordonnances.remplacables("Dr Durand"))
    }

    @Test
    fun `dans chaque groupe, la plus récente d'abord`() {
        val autreMartin = aRenouveler("o2", "Dr Martin", LocalDate(2026, 11, 2))
        assertEquals(listOf(autreMartin, MARTIN), Ordonnances(listOf(MARTIN, autreMartin)).remplacables("Dr Martin"))
    }

    @Test
    fun `sans ordonnance à renouveler active, rien n'est proposé`() {
        assertEquals(emptyList(), Ordonnances(listOf(MARTIN.copy(statut = StatutOrdonnance.ARCHIVEE))).remplacables("Dr Martin"))
    }
}

private fun nouvelle() = BrouillonOrdonnance.nouvelle(LE_13).avecPrescripteur("Dr Martin").avecDuree(3)

class RevueRenouvellementTest {
    private val ouvert = BrouillonRenouvellement.de(nouvelle(), MARTIN)

    @Test
    fun `les lignes reprises sont toutes gardées par défaut, et l'ordonnance se valide sans changement`() {
        assertEquals(listOf(Mention.Inchangee, Mention.Inchangee), ouvert.revue.lignes.map { it.mention })
        assertTrue(ouvert.peutValider)
    }

    @Test
    fun `une ordonnance sans ligne restante, ou à l'en-tête incomplet, ne se valide pas`() {
        assertFalse(ouvert.retirerLigne(0).retirerLigne(1).peutValider)
        assertFalse(ouvert.avecEnTete { it.avecPrescripteur(" ") }.peutValider)
    }

    @Test
    fun `le récapitulatif liste les seuls changements et l'ordonnance qui sera archivée`() {
        val ajoutee = BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI)
        val b = ouvert
            .modifierLigne(0, BrouillonLigne.depuisLigne(LEVOTHYROX).plus(Moment.MATIN))
            .retirerLigne(1)
            .ajouterLigne(ajoutee)
        val r = b.recapitulatif()
        assertEquals(
            listOf(Mention.Modifiee(listOf(Changement.Dose(Moment.MATIN, Quantite.DEMI, Quantite.unites(1)))), Mention.Retiree, Mention.Nouvelle),
            r.lignes.map { it.mention },
        )
        assertEquals(MARTIN, r.remplacee)
    }

    @Test
    fun `une ligne ajoutée qui correspond à une ligne reprise retirée propose de la remettre`() {
        val b = ouvert.retirerLigne(1)
        val saisie = BrouillonLigne.libre("ramipril 5 MG").plus(Moment.SOIR).plus(Moment.SOIR).plus(Moment.SOIR)
        assertEquals(1, b.ligneARemettre(saisie))
        val remise = b.remettreAvec(1, saisie)
        assertEquals(2, remise.revue.lignes.size)
        val ligne = remise.revue.lignes[1].actuelle
        assertEquals(RAMIPRIL.rattachement, ligne.rattachement)
        assertEquals(Quantite.milliemes(1500), ligne.posologie.dose(Moment.SOIR))
    }
}

private class Compteur : Identifiants {
    private var n = 0
    override fun ordonnance() = OrdonnanceId("n${++n}")
    override fun ligne() = LigneId("n${++n}")
    override fun boite() = error("Pas de boîte ici")
    override fun mouvement() = error("Pas de mouvement ici")
    override fun produit() = ProduitId("hors-base")
}

class DemarrageImmediatTest {
    private val aujourdhui = LocalDate(2026, 12, 20)
    private val kardegic = LigneOrdonnance(LigneId("l9"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
    private val durand = aRenouveler("o2", "Dr Durand", LocalDate(2026, 10, 1), kardegic)
    private val ordonnances = Ordonnances(listOf(MARTIN, durand))

    @Test
    fun `au démarrage, l'ancienne ordonnance est archivée aujourd'hui et la nouvelle, active, garde le lien remplace`() {
        val r = ordonnances.renouveler(BrouillonRenouvellement.de(nouvelle(), MARTIN), Demarrage.DES_MAINTENANT, aujourdhui, Compteur())

        val nouvelle = r.ordonnances.liste.last()
        assertEquals(StatutOrdonnance.ACTIVE, nouvelle.statut)
        assertEquals(MARTIN.id, nouvelle.remplace)
        // la date de l'ordonnance sert à la validité, pas au démarrage
        assertEquals(LE_13, nouvelle.date)
        assertEquals(LocalDate(2027, 3, 12), nouvelle.finDeValidite)
        val ancienne = r.ordonnances.ordonnance(MARTIN.id)!!
        assertEquals(StatutOrdonnance.ARCHIVEE, ancienne.statut)
        assertEquals(aujourdhui, ancienne.archiveeLe)
        // l'historique des prises reste sur les anciennes lignes, qui ne changent pas
        assertEquals(MARTIN.lignes, ancienne.lignes)
        assertEquals(listOf("Kardégic 75 mg", "Levothyrox 75", "Ramipril 5 mg"), r.ordonnances.traitement.map { it.libelle }.sorted())
    }

    @Test
    fun `chaque ligne reprise est une nouvelle ligne reliée à la ligne qu'elle reprend, même modifiée`() {
        val b = BrouillonRenouvellement.de(nouvelle(), MARTIN)
            .modifierLigne(
                0,
                BrouillonLigne.depuisLigne(LEVOTHYROX).avecLibelle("Levothyrox 75 µg").plus(Moment.MATIN)
                    .avecRythme(ChoixRythme.CERTAINS_JOURS).basculerJour(DayOfWeek.MONDAY),
            )
        val r = ordonnances.renouveler(b, Demarrage.DES_MAINTENANT, aujourdhui, Compteur())

        val lignes = r.ordonnances.liste.last().lignes
        assertEquals(listOf(LEVOTHYROX.id, RAMIPRIL.id), lignes.map { it.reprend })
        assertTrue(lignes.none { it.id == LEVOTHYROX.id || it.id == RAMIPRIL.id })
        val levothyrox = lignes[0]
        assertEquals("Levothyrox 75 µg", levothyrox.libelle)
        assertEquals(Quantite.DEMI + Quantite.DEMI, levothyrox.posologie.dose(Moment.MATIN))
        assertEquals(Rythme.CertainsJours(setOf(DayOfWeek.MONDAY)), levothyrox.rythme)
    }

    @Test
    fun `une ligne « si besoin » reprise garde son délai entre deux prises`() {
        val siBesoin = Rythme.SiBesoin(Quantite.unites(1), DelaiEntrePrises(6))
        val doliprane = LigneOrdonnance(LigneId("l3"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), siBesoin)
        val martin = MARTIN.copy(lignes = listOf(doliprane))
        val r = Ordonnances(listOf(martin)).renouveler(BrouillonRenouvellement.de(nouvelle(), martin), Demarrage.DES_MAINTENANT, aujourdhui, Compteur())
        assertEquals(siBesoin, r.ordonnances.liste.last().lignes.single().rythme)
    }

    @Test
    fun `une ligne retirée n'est pas reprise, une ligne ajoutée ne reprend rien`() {
        val b = BrouillonRenouvellement.de(nouvelle(), MARTIN).retirerLigne(0).ajouterLigne(BrouillonLigne.libre("Doliprane").plus(Moment.SOIR))
        val lignes = ordonnances.renouveler(b, Demarrage.DES_MAINTENANT, aujourdhui, Compteur()).ordonnances.liste.last().lignes
        assertEquals(listOf("Ramipril 5 mg" to RAMIPRIL.id, "Doliprane" to null), lignes.map { it.libelle to it.reprend })
    }

    @Test
    fun `les effets archivent l'ancienne, recopient les équivalences et reportent les cibles de chaque ligne reprise`() {
        val b = BrouillonRenouvellement.de(nouvelle(), MARTIN).retirerLigne(0).ajouterLigne(BrouillonLigne.libre("Doliprane").plus(Moment.SOIR))
        val r = ordonnances.renouveler(b, Demarrage.DES_MAINTENANT, aujourdhui, Compteur())
        val nouvelle = r.ordonnances.liste.last()
        val ramipril = nouvelle.lignes[0].id
        assertEquals(
            listOf(
                Effet.OrdonnanceCreee(nouvelle),
                Effet.OrdonnanceArchivee(MARTIN.id, aujourdhui),
                Effet.EquivalencesRecopiees(RAMIPRIL.id, ramipril),
                Effet.CiblesAReporter(RAMIPRIL.id, ramipril),
                Effet.PrisesARecalculer,
            ),
            r.effets,
        )
    }

    @Test
    fun `une ordonnance qui n'est plus active ne se remplace pas`() {
        val archivee = Ordonnances(listOf(MARTIN.copy(statut = StatutOrdonnance.ARCHIVEE)))
        assertFailsWith<IllegalStateException> {
            archivee.renouveler(BrouillonRenouvellement.de(nouvelle(), MARTIN), Demarrage.DES_MAINTENANT, aujourdhui, Compteur())
        }
    }

    @Test
    fun `modifier ensuite une ligne reprise garde son lien`() {
        val renouvelees = ordonnances.renouveler(BrouillonRenouvellement.de(nouvelle(), MARTIN), Demarrage.DES_MAINTENANT, aujourdhui, Compteur()).ordonnances
        val nouvelle = renouvelees.liste.last()
        val m = BrouillonModification.de(nouvelle).modifierLigne(0, BrouillonLigne.depuisLigne(nouvelle.lignes[0]).plus(Moment.SOIR))
        val modifiee = renouvelees.modifier(m, aujourdhui, Compteur()).ordonnances.ordonnance(nouvelle.id)!!
        assertEquals(LEVOTHYROX.id, modifiee.lignes[0].reprend)
    }
}

class RenouvellementAvecScanTest {
    private val base = BaseMedicamentsEnMemoire.demo()
    private val biogaran = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
    private val aujourdhui = LocalDate(2026, 12, 20)

    @Test
    fun `de la création au démarrage, l'équivalence créée au scan est recopiée sur la ligne reprise`() {
        val ids = Compteur()
        val creee = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.depuisProduit(biogaran).plus(Moment.SOIR)),
            ids,
        )
        val martin = creee.ordonnances.liste.single()
        val ancienne = martin.lignes.single().id
        assertTrue(Effet.EquivalenceCreee(Equivalence(ProduitId(CIP_RAMIPRIL_BIOGARAN), ancienne, Quantite.unites(1))) in creee.effets)

        assertEquals(listOf(martin), creee.ordonnances.remplacables("Dr Martin"))
        val r = creee.ordonnances.renouveler(BrouillonRenouvellement.de(nouvelle(), martin), Demarrage.DES_MAINTENANT, aujourdhui, ids)

        val reprise = r.ordonnances.liste.last().lignes.single()
        assertEquals(ancienne, reprise.reprend)
        assertTrue(Effet.EquivalencesRecopiees(ancienne, reprise.id) in r.effets)
    }

    @Test
    fun `un produit scanné pendant la revue est créé, avec son équivalence sur la nouvelle ligne`() {
        val b = BrouillonRenouvellement.de(nouvelle(), MARTIN).retirerLigne(1)
        val scannee = BrouillonLigne.depuisProduit(biogaran).avecLibelle("Ramipril 5 mg").plus(Moment.SOIR)
        val remise = b.remettreAvec(b.ligneARemettre(scannee)!!, scannee)
        val r = Ordonnances(listOf(MARTIN)).renouveler(remise, Demarrage.DES_MAINTENANT, aujourdhui, Compteur())
        val ramipril = r.ordonnances.liste.last().lignes[1]
        assertEquals(RAMIPRIL.id, ramipril.reprend)
        assertEquals(
            listOf(Effet.ProduitCree(biogaran.produit), Effet.EquivalenceCreee(Equivalence(ProduitId(CIP_RAMIPRIL_BIOGARAN), ramipril.id, Quantite.unites(1)))),
            r.effets.filter { it is Effet.ProduitCree || it is Effet.EquivalenceCreee },
        )
    }
}

class DoublonPendantLeRenouvellementTest {
    private val kardegic = LigneOrdonnance(LigneId("l9"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
    private val durand = aRenouveler("o2", "Dr Durand", LocalDate(2026, 10, 1), kardegic)
    private val ordonnances = Ordonnances(listOf(MARTIN, durand))

    @Test
    fun `la vérification de doublon ne porte jamais sur l'ordonnance qu'on remplace`() {
        assertNull(ordonnances.doublon(BaseMedicamentsEnMemoire.demo(), BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN), sauf = setOf(MARTIN.id)))
    }

    @Test
    fun `elle porte sur les autres ordonnances actives`() {
        assertEquals(Doublon(durand, kardegic), ordonnances.doublon(BaseMedicamentsEnMemoire.demo(), BrouillonLigne.libre("kardégic 75 mg").plus(Moment.MIDI), sauf = setOf(MARTIN.id)))
    }
}
