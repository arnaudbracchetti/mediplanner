package app.mediplanner.core

import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrouillonLigneTest {
    @Test
    fun `une ligne libre prend le texte tapé comme libellé et part de 0 à chaque moment`() {
        val b = BrouillonLigne.libre("  Préparation magistrale  ")
        assertEquals("Préparation magistrale", b.libelle)
        assertNull(b.rattachement)
        assertEquals(UniteLigne.COMPRIME, b.unite)
        assertTrue(Moment.entries.all { b.dose(it).estZero })
    }

    @Test
    fun `plus et moins avancent par demi pour le comprimé, moins s'arrête à 0`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR).plus(Moment.SOIR).plus(Moment.SOIR)
        assertEquals(Quantite.parse("1,5"), b.dose(Moment.SOIR))
        val ramene = b.moins(Moment.SOIR).moins(Moment.SOIR).moins(Moment.SOIR).moins(Moment.SOIR)
        assertEquals(Quantite.ZERO, ramene.dose(Moment.SOIR))
        assertEquals(Quantite.ZERO, ramene.dose(Moment.MATIN))
    }

    @Test
    fun `Ajouter la ligne reste impossible tant qu'aucune dose n'est saisie`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg")
        assertFalse(b.peutAjouter)
        assertTrue(b.plus(Moment.MATIN).peutAjouter)
        assertFalse(b.plus(Moment.MATIN).moins(Moment.MATIN).peutAjouter)
    }

    @Test
    fun `le cas courant, 1 le matin, donne une ligne libre prise tous les jours`() {
        val ligne = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.MATIN).ligne(LigneId("l1"))
        assertEquals("Levothyrox 75", ligne.libelle)
        assertTrue(ligne.estLibre)
        assertEquals(Rythme.TousLesJours, ligne.rythme)
        assertEquals(Quantite.unites(1), ligne.posologie.dose(Moment.MATIN))
        assertEquals(listOf(Moment.MATIN), ligne.posologie.moments)
    }

    @Test
    fun `une ligne choisie dans un groupe prend son libellé court, son unité et son rattachement`() {
        val b = BrouillonLigne.depuis(GroupeGenerique("103", "ACIDE ACETYLSALICYLIQUE 75 mg - KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose"))
        assertEquals("Acide acetylsalicylique 75 mg", b.libelle)
        assertEquals(UniteLigne.SACHET, b.unite)
        assertEquals(Rattachement.GroupeGenerique("103"), b.rattachement)
    }

    @Test
    fun `sans forme reconnue l'unité reste comprimé, et le libellé se corrige sans perdre le rattachement`() {
        val b = BrouillonLigne.depuis(Specialite("60009", "INSULINE TRUC 100 unités/ml, solution injectable"))
        assertEquals(UniteLigne.COMPRIME, b.unite)
        val corrige = b.avecLibelle("Insuline Truc").plus(Moment.MATIN)
        val ligne = corrige.ligne(LigneId("l1"))
        assertEquals("Insuline Truc", ligne.libelle)
        assertEquals(Rattachement.Specialite("60009"), ligne.rattachement)
        assertFalse(b.avecLibelle("  ").plus(Moment.MATIN).peutAjouter)
    }

    @Test
    fun `le pas de plus et moins dépend de l'unité de ligne choisie`() {
        val b = BrouillonLigne.libre("Kardégic 75 mg")
        assertEquals(Quantite.DEMI, b.avecUnite(UniteLigne.SACHET).plus(Moment.MIDI).dose(Moment.MIDI))
        assertEquals(Quantite.DEMI, b.avecUnite(UniteLigne.ML).plus(Moment.MIDI).dose(Moment.MIDI))
        assertEquals(Quantite.unites(1), b.avecUnite(UniteLigne.GELULE).plus(Moment.MIDI).dose(Moment.MIDI))
        assertEquals(Quantite.unites(2), b.avecUnite(UniteLigne.GOUTTE).plus(Moment.MIDI).plus(Moment.MIDI).dose(Moment.MIDI))
    }

    @Test
    fun `le choix fin propose les quarts pour le comprimé, jusqu'à 4`() {
        val valeurs = BrouillonLigne.libre("Ramipril 5 mg").valeursProposees
        assertEquals(listOf("0", "¼", "½", "¾", "1", "1¼"), valeurs.take(6).map { it.affichage() })
        assertEquals(Quantite.unites(4), valeurs.last())
        assertEquals(17, valeurs.size)
    }

    @Test
    fun `le choix fin avance par demi pour le sachet et les ml, par 1 pour le reste`() {
        val b = BrouillonLigne.libre("Doliprane")
        assertEquals(listOf("0", "½", "1", "1½"), b.avecUnite(UniteLigne.SACHET).valeursProposees.take(4).map { it.affichage() })
        assertEquals(Quantite.unites(4), b.avecUnite(UniteLigne.SACHET).valeursProposees.last())
        assertEquals(Quantite.unites(20), b.avecUnite(UniteLigne.ML).valeursProposees.last())
        assertEquals(41, b.avecUnite(UniteLigne.GOUTTE).valeursProposees.size)
        assertEquals(listOf("0", "1", "2"), b.avecUnite(UniteLigne.GELULE).valeursProposees.take(3).map { it.affichage() })
    }

    @Test
    fun `une valeur choisie fin devient la dose du moment, et plus et moins gardent leur pas`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.parse("0,75"))
        assertEquals(Quantite.parse("0,75"), b.dose(Moment.MATIN))
        assertEquals(Quantite.parse("1,25"), b.plus(Moment.MATIN).dose(Moment.MATIN))
        val quart = BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.SOIR, Quantite.QUART)
        assertEquals(Quantite.ZERO, quart.moins(Moment.SOIR).dose(Moment.SOIR))
    }

    @Test
    fun `plus s'arrête à la valeur maximale de l'unité`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.unites(4))
        assertEquals(Quantite.unites(4), b.plus(Moment.MATIN).dose(Moment.MATIN))
        assertFalse(b.peutPlus(Moment.MATIN))
        assertTrue(b.peutPlus(Moment.SOIR))
    }

    @Test
    fun `plus ne raccourcit jamais son pas pour atteindre le maximum`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.parse("3,75"))
        assertFalse(b.peutPlus(Moment.MATIN))
        assertEquals(Quantite.parse("3,75"), b.plus(Moment.MATIN).dose(Moment.MATIN))
    }

    @Test
    fun `changer d'unité ramène chaque dose sur les valeurs de la nouvelle unité`() {
        val comprime = BrouillonLigne.libre("Doliprane").choisir(Moment.MATIN, Quantite.parse("0,75")).choisir(Moment.SOIR, Quantite.QUART)
        val sachet = comprime.avecUnite(UniteLigne.SACHET)
        assertEquals(Quantite.DEMI, sachet.dose(Moment.MATIN))
        assertEquals(Quantite.ZERO, sachet.dose(Moment.SOIR))
        val ml = BrouillonLigne.libre("Sirop").avecUnite(UniteLigne.ML).choisir(Moment.MATIN, Quantite.unites(20))
        assertEquals(Quantite.unites(4), ml.avecUnite(UniteLigne.COMPRIME).dose(Moment.MATIN))
        assertEquals(Quantite.unites(20), ml.avecUnite(UniteLigne.GOUTTE).dose(Moment.MATIN))
    }

    private val heures = HeuresDesMoments.PAR_DEFAUT
    private val septHeures = LocalTime(7, 0)

    @Test
    fun `les moments ont leur heure par défaut tant qu'aucun réglage n'existe`() {
        assertEquals(LocalTime(8, 0), heures.heure(Moment.MATIN))
        assertEquals(LocalTime(12, 30), heures.heure(Moment.MIDI))
        assertEquals(LocalTime(19, 30), heures.heure(Moment.SOIR))
        assertEquals(LocalTime(22, 30), heures.heure(Moment.COUCHER))
    }

    @Test
    fun `changer l'heure d'un moment actif la force, pour ce moment seulement`() {
        val b = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.SOIR)
            .avecHeure(Moment.MATIN, septHeures, heures)
        assertEquals(septHeures, b.heureForcee(Moment.MATIN))
        assertNull(b.heureForcee(Moment.SOIR))
    }

    @Test
    fun `un moment sans dose n'a pas d'heure forcée`() {
        val b = BrouillonLigne.libre("Levothyrox 75").avecHeure(Moment.MATIN, septHeures, heures)
        assertNull(b.heureForcee(Moment.MATIN))
    }

    @Test
    fun `remettre l'heure du moment annule l'heure forcée`() {
        val b = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)
            .avecHeure(Moment.MATIN, septHeures, heures)
            .avecHeure(Moment.MATIN, LocalTime(8, 0), heures)
        assertNull(b.heureForcee(Moment.MATIN))
    }

    @Test
    fun `ramener la dose à 0 efface l'heure forcée, par moins comme par le choix fin`() {
        val force = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).avecHeure(Moment.MATIN, septHeures, heures)
        assertNull(force.moins(Moment.MATIN).plus(Moment.MATIN).heureForcee(Moment.MATIN))
        assertNull(force.choisir(Moment.MATIN, Quantite.ZERO).plus(Moment.MATIN).heureForcee(Moment.MATIN))
        assertEquals(septHeures, force.plus(Moment.MATIN).choisir(Moment.MATIN, Quantite.DEMI).heureForcee(Moment.MATIN))
    }

    @Test
    fun `la ligne enregistrée garde son unité et ses heures forcées`() {
        val ligne = BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET)
            .plus(Moment.MATIN).plus(Moment.SOIR)
            .avecHeure(Moment.MATIN, septHeures, heures)
            .ligne(LigneId("l1"))
        assertEquals(UniteLigne.SACHET, ligne.unite)
        assertEquals(mapOf(Moment.MATIN to septHeures), ligne.heuresForcees)
    }
}
