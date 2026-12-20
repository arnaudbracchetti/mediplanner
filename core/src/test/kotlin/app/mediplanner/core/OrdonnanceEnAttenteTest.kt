package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val LEVOTHYROX_75 = LigneOrdonnance(LigneId("l1"), "Levothyrox 75", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.DEMI))
private val RAMIPRIL_5 = LigneOrdonnance(
    LigneId("l2"),
    "Ramipril 5 mg",
    UniteLigne.COMPRIME,
    Posologie.de(Moment.SOIR to Quantite.unites(1)),
    rattachement = Rattachement.GroupeGenerique("1234"),
)

private val ANCIENNE = Ordonnance(
    OrdonnanceId("o1"),
    LocalDate(2026, 9, 13),
    "Dr Martin",
    Nature.ARenouveler(Duree(3, UniteDuree.MOIS)),
    StatutOrdonnance.ACTIVE,
    listOf(LEVOTHYROX_75, RAMIPRIL_5),
)

private class IdsEnAttente : Identifiants {
    private var n = 0
    override fun ordonnance() = OrdonnanceId("n${++n}")
    override fun ligne() = LigneId("n${++n}")
    override fun boite() = error("Pas de boîte ici")
    override fun mouvement() = error("Pas de mouvement ici")
    override fun produit() = ProduitId("hors-base")
}

private val LE_13_DECEMBRE = LocalDate(2026, 12, 13)

private fun renouvellement() =
    BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(LE_13_DECEMBRE).avecPrescripteur("Dr Martin").avecDuree(3), ANCIENNE)

class RenouvellementEnAttenteTest {
    private val aujourdhui = LocalDate(2026, 12, 14)

    @Test
    fun `quand j'aurai les médicaments, la nouvelle ordonnance est en attente et l'ancienne reste active avec ses prises`() {
        val r = Ordonnances(listOf(ANCIENNE)).renouveler(renouvellement(), Demarrage.PLUS_TARD, aujourdhui, IdsEnAttente())

        val nouvelle = r.ordonnances.liste.last()
        assertEquals(StatutOrdonnance.EN_ATTENTE, nouvelle.statut)
        assertEquals(ANCIENNE.id, nouvelle.remplace)
        assertEquals(listOf(LEVOTHYROX_75.id, RAMIPRIL_5.id), nouvelle.lignes.map { it.reprend })
        assertEquals(ANCIENNE, r.ordonnances.ordonnance(ANCIENNE.id))
        assertEquals(ANCIENNE.lignes, r.ordonnances.traitement)
        // ni archivage, ni recopie, ni prises à recalculer
        assertEquals(listOf<Effet>(Effet.OrdonnanceCreee(nouvelle)), r.effets)
    }
}

/** L'ancienne ordonnance active, et sa remplaçante en attente enregistrée le 14 décembre. */
private fun avecEnAttente(): Pair<Ordonnances, Ordonnance> {
    val r = Ordonnances(listOf(ANCIENNE)).renouveler(renouvellement(), Demarrage.PLUS_TARD, LocalDate(2026, 12, 14), IdsEnAttente())
    return r.ordonnances to r.ordonnances.liste.last()
}

class CommencerTest {
    private val ordonnances = avecEnAttente().first
    private val enAttente = avecEnAttente().second
    private val jourDePharmacie = LocalDate(2026, 12, 18)

    @Test
    fun `commencer a les mêmes effets qu'un démarrage immédiat`() {
        val r = ordonnances.demarrer(enAttente.id, jourDePharmacie)

        assertEquals(StatutOrdonnance.ACTIVE, r.ordonnances.ordonnance(enAttente.id)!!.statut)
        val ancienne = r.ordonnances.ordonnance(ANCIENNE.id)!!
        assertEquals(StatutOrdonnance.ARCHIVEE, ancienne.statut)
        assertEquals(jourDePharmacie, ancienne.archiveeLe)
        assertEquals(enAttente.lignes, r.ordonnances.traitement)
        val (levothyrox, ramipril) = enAttente.lignes.map { it.id }
        assertEquals(
            listOf(
                Effet.OrdonnanceDemarree(enAttente.id),
                Effet.OrdonnanceArchivee(ANCIENNE.id, jourDePharmacie),
                Effet.EquivalencesRecopiees(LEVOTHYROX_75.id, levothyrox),
                Effet.CiblesAReporter(LEVOTHYROX_75.id, levothyrox),
                Effet.EquivalencesRecopiees(RAMIPRIL_5.id, ramipril),
                Effet.CiblesAReporter(RAMIPRIL_5.id, ramipril),
                Effet.PrisesARecalculer,
            ),
            r.effets,
        )
    }

    @Test
    fun `les équivalences sont recopiées aussi depuis une ligne retirée de l'ancienne ordonnance entre-temps`() {
        val retrait = BrouillonModification.de(ANCIENNE).retirerLigne(1)
        val modifiees = ordonnances.modifier(retrait, LocalDate(2026, 12, 15), IdsEnAttente()).ordonnances
        assertEquals(LocalDate(2026, 12, 15), modifiees.ordonnance(ANCIENNE.id)!!.lignes[1].retireeLe)

        val r = modifiees.demarrer(enAttente.id, jourDePharmacie)
        assertTrue(Effet.EquivalencesRecopiees(RAMIPRIL_5.id, enAttente.lignes[1].id) in r.effets)
    }

    @Test
    fun `modifier l'ancienne ordonnance active ne change pas l'ordonnance en attente`() {
        val m = BrouillonModification.de(ANCIENNE)
            .modifierLigne(0, BrouillonLigne.depuisLigne(LEVOTHYROX_75).plus(Moment.MATIN))
            .ajouterLigne(BrouillonLigne.libre("Doliprane").plus(Moment.SOIR))
        val modifiees = ordonnances.modifier(m, LocalDate(2026, 12, 15), IdsEnAttente()).ordonnances
        assertEquals(enAttente, modifiees.ordonnance(enAttente.id))
    }

    @Test
    fun `une ordonnance remplacée archivée entre-temps n'est pas archivée une seconde fois`() {
        val archivees = ordonnances.archiver(ANCIENNE.id, LocalDate(2026, 12, 15)).ordonnances
        val r = archivees.demarrer(enAttente.id, jourDePharmacie)
        assertEquals(LocalDate(2026, 12, 15), r.ordonnances.ordonnance(ANCIENNE.id)!!.archiveeLe)
        assertTrue(r.effets.none { it is Effet.OrdonnanceArchivee })
    }

    @Test
    fun `pas d'annulation, une ordonnance déjà active ne redémarre pas`() {
        val demarree = ordonnances.demarrer(enAttente.id, jourDePharmacie).ordonnances
        assertFailsWith<IllegalStateException> { demarree.demarrer(enAttente.id, jourDePharmacie) }
    }
}

class SupprimerEnAttenteTest {
    private val ordonnances = avecEnAttente().first
    private val enAttente = avecEnAttente().second

    @Test
    fun `supprimer une ordonnance en attente ne change rien à l'ancienne ordonnance`() {
        val r = ordonnances.supprimer(enAttente.id)
        assertEquals(Ordonnances(listOf(ANCIENNE)), r.ordonnances)
        assertEquals(listOf<Effet>(Effet.OrdonnanceSupprimee(enAttente.id)), r.effets)
    }

    @Test
    fun `une ordonnance active ne se supprime pas`() {
        assertFailsWith<IllegalStateException> { ordonnances.supprimer(ANCIENNE.id) }
    }
}

class AlerteEtRemplacementAvecEnAttenteTest {
    // l'ancienne ordonnance est valable jusqu'au 12 décembre : expirée le 14
    private val aujourdhui = LocalDate(2026, 12, 14)
    private val ordonnances = avecEnAttente().first
    private val enAttente = avecEnAttente().second

    @Test
    fun `l'alerte de l'ancienne ordonnance disparaît dès qu'une ordonnance en attente la remplace`() {
        assertEquals(listOf(ANCIENNE.id), Ordonnances(listOf(ANCIENNE)).alertesFinDeValidite(aujourdhui, DelaiAlerteValidite.PAR_DEFAUT).map { it.ordonnance })
        assertEquals(emptyList(), ordonnances.alertesFinDeValidite(aujourdhui, DelaiAlerteValidite.PAR_DEFAUT))
        assertNull(ordonnances.alerteFinDeValidite(ANCIENNE.id, aujourdhui, DelaiAlerteValidite.PAR_DEFAUT))
    }

    @Test
    fun `elle revient si l'ordonnance en attente est supprimée`() {
        val apres = ordonnances.supprimer(enAttente.id).ordonnances
        assertEquals(listOf(ANCIENNE.id), apres.alertesFinDeValidite(aujourdhui, DelaiAlerteValidite.PAR_DEFAUT).map { it.ordonnance })
        assertEquals(ANCIENNE.id, apres.alerteFinDeValidite(ANCIENNE.id, aujourdhui, DelaiAlerteValidite.PAR_DEFAUT)?.ordonnance)
    }

    @Test
    fun `une ordonnance déjà remplacée par une ordonnance en attente n'est plus proposée`() {
        assertEquals(emptyList(), ordonnances.remplacables("Dr Martin"))
        assertEquals(listOf(ANCIENNE), ordonnances.supprimer(enAttente.id).ordonnances.remplacables("Dr Martin"))
    }

    @Test
    fun `elle ne se remplace pas une seconde fois`() {
        assertFailsWith<IllegalStateException> {
            ordonnances.renouveler(renouvellement(), Demarrage.DES_MAINTENANT, aujourdhui, IdsEnAttente())
        }
    }
}

class ModifierAvecEnAttenteTest {
    private val aujourdhui = LocalDate(2026, 12, 15)
    private val jourDePharmacie = LocalDate(2026, 12, 18)
    private val ordonnances = avecEnAttente().first
    private val enAttente = avecEnAttente().second

    @Test
    fun `une ordonnance en attente se modifie en place, sans démarrer ni toucher aux prises`() {
        val m = BrouillonModification.de(enAttente, ordonnances)
            .modifierLigne(0, BrouillonLigne.depuisLigne(enAttente.lignes[0]).plus(Moment.MATIN))
        val r = ordonnances.modifier(m, aujourdhui, IdsEnAttente())

        val modifiee = r.ordonnances.ordonnance(enAttente.id)!!
        assertEquals(StatutOrdonnance.EN_ATTENTE, modifiee.statut)
        assertEquals(Quantite.unites(1), modifiee.lignes[0].posologie.dose(Moment.MATIN))
        assertEquals(LEVOTHYROX_75.id, modifiee.lignes[0].reprend)
        assertEquals(ANCIENNE, r.ordonnances.ordonnance(ANCIENNE.id))
        assertEquals(listOf<Effet>(Effet.OrdonnanceModifiee(modifiee)), r.effets)
    }

    @Test
    fun `une ligne retirée de l'ordonnance en attente n'hérite de rien au démarrage`() {
        val m = BrouillonModification.de(enAttente, ordonnances).retirerLigne(0)
        val modifiees = ordonnances.modifier(m, aujourdhui, IdsEnAttente()).ordonnances
        val effets = modifiees.demarrer(enAttente.id, aujourdhui).effets
        assertEquals(listOf(RAMIPRIL_5.id), effets.filterIsInstance<Effet.EquivalencesRecopiees>().map { it.de })
    }

    @Test
    fun `retirer toutes les lignes d'une ordonnance en attente l'archive à la place, et l'ancienne retrouve son alerte`() {
        val m = BrouillonModification.de(enAttente, ordonnances).retirerLigne(0).retirerLigne(1)
        assertTrue(m.peutValider)
        assertEquals(IssueValidation.ARCHIVAGE, m.recapitulatif(aujourdhui).issue)
        val r = ordonnances.modifier(m, aujourdhui, IdsEnAttente())

        assertEquals(StatutOrdonnance.ARCHIVEE, r.ordonnances.ordonnance(enAttente.id)!!.statut)
        assertEquals(ANCIENNE, r.ordonnances.ordonnance(ANCIENNE.id))
        // elle n'a jamais compté dans le traitement : pas de prises à recalculer
        assertEquals(listOf<Effet>(Effet.OrdonnanceArchivee(enAttente.id, aujourdhui)), r.effets)
        assertEquals(listOf(ANCIENNE), r.ordonnances.remplacables("Dr Martin"))
        assertEquals(ANCIENNE.id, r.ordonnances.alerteFinDeValidite(ANCIENNE.id, aujourdhui, DelaiAlerteValidite.PAR_DEFAUT)?.ordonnance)
    }

    @Test
    fun `le passage à ponctuelle est refusé quand une ordonnance en attente remplace celle-ci`() {
        val m = BrouillonModification.de(ANCIENNE, ordonnances).avecEnTete { it.ponctuelle() }
        assertEquals(RefusPonctuelle.REMPLACEE_PAR_UNE_EN_ATTENTE, m.refusPonctuelle)
        assertFalse(m.peutValider)
        assertFailsWith<IllegalStateException> { ordonnances.modifier(BrouillonModification.de(ANCIENNE).avecEnTete { it.ponctuelle() }, aujourdhui, IdsEnAttente()) }
    }

    @Test
    fun `une ordonnance en attente peut passer à ponctuelle, et reste en attente`() {
        val m = BrouillonModification.de(enAttente, ordonnances).avecEnTete { it.ponctuelle() }
        assertNull(m.refusPonctuelle)
        assertTrue(m.peutValider)
        val modifiee = ordonnances.modifier(m, aujourdhui, IdsEnAttente()).ordonnances.ordonnance(enAttente.id)!!
        assertTrue(modifiee.nature is Nature.Ponctuelle)
        assertEquals(StatutOrdonnance.EN_ATTENTE, modifiee.statut)
        // le lien est gardé, pour le cas où elle repasse à renouveler
        assertEquals(ANCIENNE.id, modifiee.remplace)
        assertEquals(listOf(LEVOTHYROX_75.id, RAMIPRIL_5.id), modifiee.lignes.map { it.reprend })
    }

    /** L'ordonnance en attente passée à ponctuelle, enregistrée. */
    private fun ponctuelleEnAttente(): Ordonnances =
        ordonnances.modifier(BrouillonModification.de(enAttente, ordonnances).avecEnTete { it.ponctuelle() }, aujourdhui, IdsEnAttente()).ordonnances

    @Test
    fun `démarrée alors qu'elle est ponctuelle, elle perd son lien et l'ancienne ordonnance reste active`() {
        val ponctuelle = ponctuelleEnAttente()
        val r = ponctuelle.demarrer(enAttente.id, jourDePharmacie)

        val demarree = r.ordonnances.ordonnance(enAttente.id)!!
        assertEquals(StatutOrdonnance.ACTIVE, demarree.statut)
        assertNull(demarree.remplace)
        assertEquals(listOf<LigneId?>(null, null), demarree.lignes.map { it.reprend })
        assertEquals(ANCIENNE, r.ordonnances.ordonnance(ANCIENNE.id))
        // ni archivage, ni héritage des équivalences ou des cibles : l'ancienne garde son stock
        val sansLien = ponctuelle.ordonnance(enAttente.id)!!.copy(remplace = null, lignes = demarree.lignes)
        assertEquals(listOf(Effet.OrdonnanceModifiee(sansLien), Effet.OrdonnanceDemarree(enAttente.id), Effet.PrisesARecalculer), r.effets)
    }

    @Test
    fun `repassée à renouveler avant de démarrer, elle remplace de nouveau l'ancienne ordonnance`() {
        val ponctuelle = ponctuelleEnAttente()
        val o = ponctuelle.ordonnance(enAttente.id)!!
        val retour = ponctuelle.modifier(BrouillonModification.de(o, ponctuelle).avecEnTete { it.aRenouveler().avecDuree(3) }, aujourdhui, IdsEnAttente()).ordonnances
        val r = retour.demarrer(enAttente.id, jourDePharmacie)
        assertEquals(ANCIENNE.id, r.ordonnances.ordonnance(enAttente.id)!!.remplace)
        assertEquals(StatutOrdonnance.ARCHIVEE, r.ordonnances.ordonnance(ANCIENNE.id)!!.statut)
        assertTrue(Effet.EquivalencesRecopiees(RAMIPRIL_5.id, enAttente.lignes[1].id) in r.effets)
    }

    @Test
    fun `sans ordonnance en attente, le passage à ponctuelle reste permis`() {
        val m = BrouillonModification.de(ANCIENNE, Ordonnances(listOf(ANCIENNE))).avecEnTete { it.ponctuelle() }
        assertNull(m.refusPonctuelle)
        assertTrue(m.peutValider)
    }
}

class ScanPourCommencerTest {
    private val base = BaseMedicamentsEnMemoire.demo()
    private val biogaran = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
    private val triatec = Rattachement.Specialite("60001")

    /** L'ancienne ordonnance et une ordonnance en attente qui porte [ligne] à la place du ramipril. */
    private fun enAttenteAvec(ligne: LigneOrdonnance): Ordonnances {
        val (ordonnances, enAttente) = avecEnAttente()
        val autre = enAttente.copy(lignes = listOf(enAttente.lignes[0], ligne))
        return Ordonnances(ordonnances.liste.map { if (it.id == enAttente.id) autre else it })
    }

    @Test
    fun `une boîte du groupe générique d'une ligne en attente propose de la commencer`() {
        val ordonnances = enAttenteAvec(RAMIPRIL_5.copy(id = LigneId("n9"), rattachement = Rattachement.GroupeGenerique("101")))
        assertEquals(avecEnAttente().second.id, ordonnances.aCommencerAuScan(biogaran)?.id)
    }

    @Test
    fun `une boîte générique d'une ligne rattachée au princeps propose aussi de la commencer`() {
        val ordonnances = enAttenteAvec(RAMIPRIL_5.copy(id = LigneId("n9"), rattachement = triatec))
        assertEquals(avecEnAttente().second.id, ordonnances.aCommencerAuScan(biogaran)?.id)
    }

    @Test
    fun `une boîte sans ligne en attente correspondante, ou d'une ligne retirée, ne propose rien`() {
        assertNull(avecEnAttente().first.aCommencerAuScan(biogaran))
        val retiree = RAMIPRIL_5.copy(id = LigneId("n9"), rattachement = triatec, retireeLe = LocalDate(2026, 12, 15))
        assertNull(enAttenteAvec(retiree).aCommencerAuScan(biogaran))
    }

    @Test
    fun `une ordonnance active ne se propose pas`() {
        val active = ANCIENNE.copy(lignes = listOf(RAMIPRIL_5.copy(rattachement = triatec)))
        assertNull(Ordonnances(listOf(active)).aCommencerAuScan(biogaran))
    }
}
