package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.DayOfWeek

private val LE_13 = LocalDate(2026, 12, 13)

private val LEVOTHYROX = LigneOrdonnance(LigneId("l1"), "Levothyrox 75", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.DEMI))
private val RAMIPRIL = LigneOrdonnance(LigneId("l2"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))

private val MARTIN = Ordonnance(
    id = OrdonnanceId("o1"),
    date = LE_13,
    prescripteur = "Dr Martin",
    nature = Nature.ARenouveler(Duree(12, UniteDuree.MOIS)),
    statut = StatutOrdonnance.ACTIVE,
    lignes = listOf(LEVOTHYROX, RAMIPRIL),
)

class OuvertureModificationTest {
    @Test
    fun `à l'ouverture, chaque ligne est inchangée et rien n'est à valider`() {
        val m = BrouillonModification.de(MARTIN)
        assertEquals(listOf(Mention.Inchangee, Mention.Inchangee), m.revue.lignes.map { it.mention })
        assertFalse(m.aChange)
        assertFalse(m.peutValider)
    }
}

class MentionsTest {
    private val ouverte = BrouillonModification.de(MARTIN)

    @Test
    fun `l'écran de posologie s'ouvre prérempli avec la ligne, unité de ligne figée`() {
        val b = BrouillonLigne.depuisLigne(LEVOTHYROX)
        assertEquals(LEVOTHYROX, b.ligne(LEVOTHYROX.id))
        assertEquals(b, b.avecUnite(UniteLigne.GELULE))
    }

    @Test
    fun `une ligne dont la posologie change est modifiée, avec l'ancien et le nouveau côte à côte`() {
        val m = ouverte.modifierLigne(0, BrouillonLigne.depuisLigne(LEVOTHYROX).plus(Moment.MATIN))
        assertEquals(
            Mention.Modifiee(listOf(Changement.Dose(Moment.MATIN, Quantite.DEMI, Quantite.unites(1)))),
            m.revue.lignes[0].mention,
        )
        assertEquals(Mention.Inchangee, m.revue.lignes[1].mention)
        assertTrue(m.aChange)
        assertTrue(m.peutValider)
    }

    @Test
    fun `revenir à la posologie d'origine rend la ligne inchangée`() {
        val m = ouverte.modifierLigne(0, BrouillonLigne.depuisLigne(LEVOTHYROX).plus(Moment.MATIN).moins(Moment.MATIN))
        assertEquals(Mention.Inchangee, m.revue.lignes[0].mention)
        assertFalse(m.aChange)
    }

    @Test
    fun `le libellé et le rythme se modifient`() {
        val b = BrouillonLigne.depuisLigne(LEVOTHYROX)
            .avecLibelle("Levothyrox 75 µg")
            .avecRythme(ChoixRythme.CERTAINS_JOURS).basculerJour(DayOfWeek.MONDAY)
        val m = ouverte.modifierLigne(0, b)
        assertEquals(
            Mention.Modifiee(
                listOf(
                    Changement.Libelle("Levothyrox 75", "Levothyrox 75 µg"),
                    Changement.RythmeChange(Rythme.TousLesJours, Rythme.CertainsJours(setOf(DayOfWeek.MONDAY))),
                ),
            ),
            m.revue.lignes[0].mention,
        )
    }

    @Test
    fun `une ligne retirée est barrée, et Remettre la rend inchangée`() {
        val retiree = ouverte.retirerLigne(1)
        assertEquals(Mention.Retiree, retiree.revue.lignes[1].mention)
        assertTrue(retiree.aChange)
        assertEquals(Mention.Inchangee, retiree.remettreLigne(1).revue.lignes[1].mention)
    }

    @Test
    fun `une ligne ajoutée est nouvelle, la retirer l'enlève de la revue`() {
        val m = ouverte.ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI))
        assertEquals(listOf(Mention.Inchangee, Mention.Inchangee, Mention.Nouvelle), m.revue.lignes.map { it.mention })
        assertEquals(ouverte, m.retirerLigne(2))
    }

    @Test
    fun `une ligne nouvelle se modifie et reste nouvelle`() {
        val m = ouverte.ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI))
            .modifierLigne(2, BrouillonLigne.libre("Kardégic 160 mg").plus(Moment.MIDI))
        assertEquals("Kardégic 160 mg", m.revue.lignes[2].actuelle.libelle)
        assertEquals(Mention.Nouvelle, m.revue.lignes[2].mention)
    }

    @Test
    fun `les lignes déjà retirées restent sur l'ordonnance, hors de la revue`() {
        val o = MARTIN.copy(lignes = listOf(LEVOTHYROX, RAMIPRIL.copy(retireeLe = LE_13)))
        assertEquals(listOf("Levothyrox 75"), BrouillonModification.de(o).revue.lignes.map { it.actuelle.libelle })
    }
}

class SeuilMinimumModificationTest {
    @Test
    fun `changer le seuil minimum d'un « si besoin » le modifie`() {
        val paracetamol = LigneOrdonnance(LigneId("l3"), "Paracétamol 1 g", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)))
        val m = BrouillonModification.de(MARTIN.copy(lignes = listOf(paracetamol)))
            .modifierLigne(0, BrouillonLigne.depuisLigne(paracetamol).avecSeuilMinimum(8))

        assertEquals(
            Mention.Modifiee(listOf(Changement.SeuilMinimumChange(null, SeuilMinimum(8, UniteSeuil.UNITES)))),
            m.revue.lignes[0].mention,
        )
        assertTrue(m.peutValider)
    }
}

class DelaiModificationTest {
    @Test
    fun `changer le délai d'un « si besoin » le modifie`() {
        val doliprane = LigneOrdonnance(
            LigneId("l3"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1), DelaiEntrePrises(6)),
        )
        val m = BrouillonModification.de(MARTIN.copy(lignes = listOf(doliprane)))
            .modifierLigne(0, BrouillonLigne.depuisLigne(doliprane).plusDelai().plusDelai())

        val huitHeures = Rythme.SiBesoin(Quantite.unites(1), DelaiEntrePrises(8))
        assertEquals(Mention.Modifiee(listOf(Changement.RythmeChange(doliprane.rythme, huitHeures))), m.revue.lignes[0].mention)
        assertEquals(huitHeures, m.revue.lignes[0].actuelle.rythme)
        assertTrue(m.peutValider)
    }
}

class EnTeteModificationTest {
    private val ouverte = BrouillonModification.de(MARTIN)

    @Test
    fun `l'en-tête s'ouvre prérempli avec celui de l'ordonnance`() {
        val e = ouverte.enTete
        assertEquals(LE_13, e.date)
        assertEquals("Dr Martin", e.prescripteur)
        assertFalse(e.estPonctuelle)
        assertEquals(Duree(12, UniteDuree.MOIS), e.duree)
    }

    @Test
    fun `date, prescripteur, nature et durée se modifient avec la même validation`() {
        val m = ouverte.avecEnTete { it.avecDate(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Durand ").avecDuree(6) }
        assertTrue(m.peutValider)
        assertEquals(
            listOf(
                ChangementEnTete.Date(LE_13, LocalDate(2026, 12, 1)),
                ChangementEnTete.Prescripteur("Dr Martin", "Dr Durand"),
                ChangementEnTete.NatureChange(MARTIN.nature, Nature.ARenouveler(Duree(6, UniteDuree.MOIS))),
            ),
            m.changementsEnTete,
        )
    }

    @Test
    fun `une ordonnance ponctuelle qui passe à renouveler doit recevoir une durée de validité`() {
        val ponctuelle = MARTIN.copy(nature = Nature.Ponctuelle(null))
        val m = BrouillonModification.de(ponctuelle).avecEnTete { it.aRenouveler() }
        assertTrue(m.aChange)
        assertFalse(m.peutValider)
        assertTrue(m.avecEnTete { it.avecDuree(3) }.peutValider)
    }

    @Test
    fun `sans prescripteur, la modification ne se valide pas`() {
        assertFalse(ouverte.retirerLigne(0).avecEnTete { it.avecPrescripteur(" ") }.peutValider)
    }
}

class RemettreLaLigneTest {
    private val sansRamipril = BrouillonModification.de(MARTIN).retirerLigne(1)

    @Test
    fun `une ligne ajoutée qui correspond à une ligne retirée propose de la remettre`() {
        assertEquals(1, sansRamipril.ligneARemettre(BrouillonLigne.libre("ramipril 5 MG").plus(Moment.MATIN)))
        assertEquals(null, sansRamipril.ligneARemettre(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MATIN)))
        assertEquals(null, BrouillonModification.de(MARTIN).ligneARemettre(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN)))
    }

    @Test
    fun `une ligne d'une autre unité de ligne ne correspond pas`() {
        assertEquals(null, sansRamipril.ligneARemettre(BrouillonLigne.libre("Ramipril 5 mg").avecUnite(UniteLigne.GELULE).plus(Moment.MATIN)))
    }

    @Test
    fun `deux lignes rattachées correspondent par leur rattachement, quel que soit le libellé`() {
        val triatec = RAMIPRIL.copy(rattachement = Rattachement.GroupeGenerique("9001"))
        val m = BrouillonModification.de(MARTIN.copy(lignes = listOf(LEVOTHYROX, triatec))).retirerLigne(1)
        val ajoutee = BrouillonLigne.depuis(GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")).plus(Moment.SOIR)
        assertEquals(1, m.ligneARemettre(ajoutee))
    }

    @Test
    fun `Remettre la ligne lui donne la posologie saisie, sans rien ajouter`() {
        val m = sansRamipril.remettreAvec(1, BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR))
        assertEquals(2, m.revue.lignes.size)
        assertEquals(
            Mention.Modifiee(listOf(Changement.Dose(Moment.SOIR, Quantite.unites(1), Quantite.DEMI))),
            m.revue.lignes[1].mention,
        )
    }
}

/** Identifiants prévisibles des lignes ajoutées : n1, n2... */
private fun nouveauxIds() = object : Identifiants {
    var n = 0
    override fun ordonnance() = error("Pas d'ordonnance créée par une modification")
    override fun ligne() = LigneId("n${++n}")
    override fun boite() = error("Pas de boîte ici")
    override fun mouvement() = error("Pas de mouvement ici")
    override fun produit() = ProduitId("hors-base")
}

private val LE_20 = LocalDate(2026, 12, 20)

class RecapitulatifTest {
    @Test
    fun `le récapitulatif liste seulement les changements, puis la modification`() {
        val m = BrouillonModification.de(MARTIN)
            .avecEnTete { it.avecPrescripteur("Dr Durand") }
            .retirerLigne(1)
            .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI))
        val r = m.recapitulatif(LE_20)
        assertEquals(listOf(ChangementEnTete.Prescripteur("Dr Martin", "Dr Durand")), r.enTete)
        assertEquals(listOf("Ramipril 5 mg", "Kardégic 75 mg"), r.lignes.map { it.actuelle.libelle })
        assertEquals(IssueValidation.MODIFICATION, r.issue)
    }

    @Test
    fun `si toutes les lignes sont retirées, le récapitulatif propose d'archiver l'ordonnance à la place`() {
        val m = BrouillonModification.de(MARTIN).retirerLigne(0).retirerLigne(1)
        assertEquals(IssueValidation.ARCHIVAGE, m.recapitulatif(LE_20).issue)
        assertEquals(IssueValidation.MODIFICATION, m.ajouterLigne(BrouillonLigne.libre("Kardégic").plus(Moment.MIDI)).recapitulatif(LE_20).issue)
    }

    @Test
    fun `l'archivage à la place ignore l'en-tête, même incomplet`() {
        val m = BrouillonModification.de(MARTIN).retirerLigne(0).retirerLigne(1).avecEnTete { it.avecPrescripteur("") }
        assertTrue(m.peutValider)
        assertEquals(emptyList(), m.recapitulatif(LE_20).enTete)
    }

    @Test
    fun `une durée raccourcie dont le dernier jour est passé archive l'ordonnance maintenant`() {
        val ponctuelle = MARTIN.copy(nature = Nature.Ponctuelle(Duree(14, UniteDuree.JOURS)))
        val raccourcie = BrouillonModification.de(ponctuelle).avecEnTete { it.avecDuree(7) }
        // dernier jour le 19 : archivée le 20, pas le 19
        assertEquals(IssueValidation.ARCHIVAGE_FIN_DE_DUREE, raccourcie.recapitulatif(LE_20).issue)
        assertEquals(IssueValidation.MODIFICATION, raccourcie.recapitulatif(LocalDate(2026, 12, 19)).issue)
    }

    @Test
    fun `une validité raccourcie et dépassée n'archive rien`() {
        val m = BrouillonModification.de(MARTIN).avecEnTete { it.avecDuree(7).avecUniteDuree(UniteDuree.JOURS) }
        assertEquals(IssueValidation.MODIFICATION, m.recapitulatif(LE_20).issue)
    }
}

class ValidationModificationTest {
    private val ordonnances = Ordonnances(listOf(MARTIN))

    @Test
    fun `la modification est faite en place et rend les prises à venir à recalculer`() {
        val m = BrouillonModification.de(MARTIN)
            .avecEnTete { it.avecPrescripteur("Dr Durand") }
            .modifierLigne(0, BrouillonLigne.depuisLigne(LEVOTHYROX).plus(Moment.MATIN))
            .retirerLigne(1)
            .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI))
        val resultat = ordonnances.modifier(m, LE_20, nouveauxIds())
        val o = resultat.ordonnances.liste.single()
        assertEquals("Dr Durand", o.prescripteur)
        assertEquals(StatutOrdonnance.ACTIVE, o.statut)
        assertEquals(listOf(LigneId("l1"), LigneId("l2"), LigneId("n1")), o.lignes.map { it.id })
        assertEquals(Quantite.unites(1), o.lignes[0].posologie.dose(Moment.MATIN))
        assertEquals(LE_20, o.lignes[1].retireeLe)
        assertEquals(listOf("Levothyrox 75", "Kardégic 75 mg"), resultat.ordonnances.traitement.map { it.libelle })
        assertEquals(listOf(Effet.OrdonnanceModifiee(o), Effet.PrisesARecalculer), resultat.effets)
    }

    @Test
    fun `une ligne retirée lors d'une modification précédente garde sa date de retrait`() {
        val avant = MARTIN.copy(lignes = listOf(LEVOTHYROX, RAMIPRIL.copy(retireeLe = LE_13)))
        val m = BrouillonModification.de(avant).ajouterLigne(BrouillonLigne.libre("Kardégic").plus(Moment.MIDI))
        val o = Ordonnances(listOf(avant)).modifier(m, LE_20, nouveauxIds()).ordonnances.liste.single()
        assertEquals(listOf(null, LE_13, null), o.lignes.map { it.retireeLe })
    }

    @Test
    fun `un produit scanné pour une ligne ajoutée crée son équivalence`() {
        val base = BaseMedicamentsEnMemoire.demo()
        val biogaran = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
        val m = BrouillonModification.de(MARTIN).ajouterLigne(BrouillonLigne.depuisProduit(biogaran).plus(Moment.SOIR))
        val effets = ordonnances.modifier(m, LE_20, nouveauxIds()).effets
        assertTrue(Effet.ProduitCree(biogaran.produit) in effets)
        assertTrue(Effet.EquivalenceCreee(Equivalence(biogaran.produit.id, LigneId("n1"), Quantite.unites(1))) in effets)
    }

    @Test
    fun `toutes les lignes retirées, l'ordonnance est archivée à la place`() {
        val m = BrouillonModification.de(MARTIN).retirerLigne(0).retirerLigne(1)
        val resultat = ordonnances.modifier(m, LE_20, nouveauxIds())
        assertEquals(MARTIN.copy(statut = StatutOrdonnance.ARCHIVEE, archiveeLe = LE_20), resultat.ordonnances.liste.single())
        assertEquals(listOf(Effet.OrdonnanceArchivee(MARTIN.id, LE_20), Effet.PrisesARecalculer), resultat.effets)
    }

    @Test
    fun `une durée raccourcie déjà écoulée enregistre la modification puis archive l'ordonnance`() {
        val ponctuelle = MARTIN.copy(nature = Nature.Ponctuelle(Duree(14, UniteDuree.JOURS)))
        val m = BrouillonModification.de(ponctuelle).avecEnTete { it.avecDuree(7) }
        val resultat = Ordonnances(listOf(ponctuelle)).modifier(m, LE_20, nouveauxIds())
        val modifiee = ponctuelle.copy(nature = Nature.Ponctuelle(Duree(7, UniteDuree.JOURS)))
        assertEquals(modifiee.copy(statut = StatutOrdonnance.ARCHIVEE, archiveeLe = LE_20), resultat.ordonnances.liste.single())
        assertEquals(
            listOf(Effet.OrdonnanceModifiee(modifiee), Effet.OrdonnanceArchivee(MARTIN.id, LE_20), Effet.PrisesARecalculer),
            resultat.effets,
        )
    }

    @Test
    fun `une ordonnance archivée ne se modifie pas`() {
        val archivee = MARTIN.copy(statut = StatutOrdonnance.ARCHIVEE, archiveeLe = LE_13)
        val m = BrouillonModification.de(archivee).retirerLigne(0)
        assertFailsWith<IllegalStateException> { Ordonnances(listOf(archivee)).modifier(m, LE_20, nouveauxIds()) }
    }

    @Test
    fun `une modification sans changement ne se valide pas`() {
        assertFailsWith<IllegalStateException> { ordonnances.modifier(BrouillonModification.de(MARTIN), LE_20, nouveauxIds()) }
    }
}
