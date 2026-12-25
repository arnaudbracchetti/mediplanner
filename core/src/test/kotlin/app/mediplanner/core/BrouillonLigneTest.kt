package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

    @Test
    fun `les moments ont leur heure par défaut tant qu'aucun réglage n'existe`() {
        assertEquals(LocalTime(8, 0), heures.heure(Moment.MATIN))
        assertEquals(LocalTime(12, 30), heures.heure(Moment.MIDI))
        assertEquals(LocalTime(19, 30), heures.heure(Moment.SOIR))
        assertEquals(LocalTime(22, 30), heures.heure(Moment.COUCHER))
    }

    @Test
    fun `la ligne enregistrée garde son unité`() {
        val ligne = BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET)
            .plus(Moment.MATIN).plus(Moment.SOIR)
            .ligne(LigneId("l1"))
        assertEquals(UniteLigne.SACHET, ligne.unite)
    }

    @Test
    fun `en certains jours, Ajouter la ligne reste impossible tant qu'aucun jour n'est coché`() {
        val b = BrouillonLigne.libre("Méthotrexate 2,5 mg").plus(Moment.MATIN).avecRythme(ChoixRythme.CERTAINS_JOURS)
        assertFalse(b.peutAjouter)
        assertTrue(b.basculerJour(DayOfWeek.MONDAY).peutAjouter)
        assertFalse(b.basculerJour(DayOfWeek.MONDAY).basculerJour(DayOfWeek.MONDAY).peutAjouter)
    }

    @Test
    fun `la ligne enregistrée en certains jours garde les jours cochés`() {
        val ligne = BrouillonLigne.libre("Méthotrexate 2,5 mg").plus(Moment.MATIN).avecRythme(ChoixRythme.CERTAINS_JOURS)
            .basculerJour(DayOfWeek.THURSDAY).basculerJour(DayOfWeek.MONDAY)
            .ligne(LigneId("l1"))
        assertEquals(Rythme.CertainsJours(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)), ligne.rythme)
    }

    @Test
    fun `les 7 jours cochés donnent une ligne prise tous les jours`() {
        val ligne = DayOfWeek.entries.fold(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN).avecRythme(ChoixRythme.CERTAINS_JOURS)) { b, j -> b.basculerJour(j) }
            .ligne(LigneId("l1"))
        assertEquals(Rythme.TousLesJours, ligne.rythme)
    }

    @Test
    fun `un rythme certains jours sans jour n'existe pas`() {
        assertFailsWith<IllegalArgumentException> { Rythme.CertainsJours(emptySet()) }
    }

    @Test
    fun `en si besoin, seule la dose par prise compte pour Ajouter la ligne`() {
        val b = BrouillonLigne.libre("Doliprane 1000 mg").plus(Moment.MATIN).avecRythme(ChoixRythme.SI_BESOIN)
        assertFalse(b.peutAjouter)
        assertTrue(b.plusParPrise().peutAjouter)
        assertFalse(b.plusParPrise().moinsParPrise().peutAjouter)
    }

    @Test
    fun `la ligne si besoin garde sa dose par prise, sans dose par moment`() {
        val ligne = BrouillonLigne.libre("Doliprane 1000 mg").plus(Moment.MATIN)
            .avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()
            .ligne(LigneId("l1"))
        assertEquals(Rythme.SiBesoin(Quantite.unites(1)), ligne.rythme)
        assertTrue(ligne.posologie.estVide)
    }

    @Test
    fun `le compteur par prise garde le pas, le maximum et l'arrondi de l'unité`() {
        val b = BrouillonLigne.libre("Doliprane").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.parse("0,75"))
        assertEquals(Quantite.parse("1,25"), b.plusParPrise().parPrise)
        assertEquals(Quantite.ZERO, b.choisirParPrise(Quantite.QUART).moinsParPrise().parPrise)
        val max = b.choisirParPrise(Quantite.unites(4))
        assertFalse(max.peutPlusParPrise)
        assertEquals(Quantite.unites(4), max.plusParPrise().parPrise)
        assertEquals(Quantite.DEMI, b.avecUnite(UniteLigne.SACHET).parPrise)
        assertEquals(Quantite.unites(1), BrouillonLigne.libre("Spray").avecUnite(UniteLigne.PULVERISATION).avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().parPrise)
    }

    @Test
    fun `changer de rythme garde les doses, les jours et la dose par prise déjà saisis`() {
        val b = BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR).avecRythme(ChoixRythme.CERTAINS_JOURS).basculerJour(DayOfWeek.MONDAY)
            .avecRythme(ChoixRythme.SI_BESOIN).plusParPrise()
            .avecRythme(ChoixRythme.CERTAINS_JOURS)
        assertEquals(Quantite.DEMI, b.dose(Moment.SOIR))
        assertEquals(setOf(DayOfWeek.MONDAY), b.jours)
        assertEquals(Quantite.DEMI, b.avecRythme(ChoixRythme.SI_BESOIN).parPrise)
    }

    @Test
    fun `une ligne si besoin n'a pas de moment`() {
        assertFailsWith<IllegalArgumentException> {
            LigneOrdonnance(LigneId("l1"), "Doliprane", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)), Rythme.SiBesoin(Quantite.unites(1)))
        }
        assertFailsWith<IllegalArgumentException> { Rythme.SiBesoin(Quantite.ZERO) }
    }

    @Test
    fun `un « si besoin » garde son seuil minimum facultatif, en unités ou en boîtes`() {
        val siBesoin = BrouillonLigne.libre("Paracétamol 1 g").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()

        assertNull(siBesoin.ligne(LigneId("l1")).seuilMinimum)
        assertEquals(SeuilMinimum(8, UniteSeuil.UNITES), siBesoin.avecSeuilMinimum(8).ligne(LigneId("l1")).seuilMinimum)
        assertEquals(
            SeuilMinimum(2, UniteSeuil.BOITES),
            siBesoin.avecSeuilMinimum(2).avecUniteSeuil(UniteSeuil.BOITES).ligne(LigneId("l1")).seuilMinimum,
        )
        assertNull(siBesoin.avecSeuilMinimum(8).avecSeuilMinimum(null).ligne(LigneId("l1")).seuilMinimum)
        assertNull(siBesoin.avecSeuilMinimum(0).ligne(LigneId("l1")).seuilMinimum)
    }

    @Test
    fun `le seuil minimum reste dans le brouillon mais ne s'applique qu'en « si besoin »`() {
        val b = BrouillonLigne.libre("Paracétamol 1 g").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().avecSeuilMinimum(8)
            .avecRythme(ChoixRythme.TOUS_LES_JOURS).plus(Moment.MATIN)

        assertNull(b.ligne(LigneId("l1")).seuilMinimum)
        assertEquals(8, b.avecRythme(ChoixRythme.SI_BESOIN).seuilValeur)
    }

    @Test
    fun `l'écran de posologie d'un « si besoin » s'ouvre avec son seuil minimum`() {
        val ligne = LigneOrdonnance(
            LigneId("l1"), "Paracétamol 1 g", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)),
            seuilMinimum = SeuilMinimum(2, UniteSeuil.BOITES),
        )
        assertEquals(ligne, BrouillonLigne.depuisLigne(ligne).ligne(ligne.id))
    }

    private val siBesoin = BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.unites(1))

    private fun BrouillonLigne.delaiDeLaLigne() = (ligne(LigneId("l1")).rythme as Rythme.SiBesoin).delai

    @Test
    fun `un « si besoin » n'a pas de délai au départ, puis le compteur va d'heure en heure`() {
        assertNull(siBesoin.delaiDeLaLigne())
        assertEquals(DelaiEntrePrises(1), siBesoin.plusDelai().delaiDeLaLigne())
        assertEquals(DelaiEntrePrises(6), (1..6).fold(siBesoin) { b, _ -> b.plusDelai() }.delaiDeLaLigne())
    }

    @Test
    fun `un pas sous 1 h revient à pas de délai, et le compteur s'arrête à 24 h`() {
        assertNull(siBesoin.plusDelai().moinsDelai().delaiDeLaLigne())
        assertNull(siBesoin.moinsDelai().delaiDeLaLigne())
        val max = (1..24).fold(siBesoin) { b, _ -> b.plusDelai() }
        assertEquals(DelaiEntrePrises(24), max.delaiDeLaLigne())
        assertFalse(max.peutPlusDelai)
        assertEquals(DelaiEntrePrises(24), max.plusDelai().delaiDeLaLigne())
        assertTrue(max.moinsDelai().peutPlusDelai)
    }

    @Test
    fun `un délai se compte en heures entières de 1 h à 24 h`() {
        assertFailsWith<IllegalArgumentException> { DelaiEntrePrises(0) }
        assertFailsWith<IllegalArgumentException> { DelaiEntrePrises(25) }
    }

    @Test
    fun `passer à un rythme planifié retire le délai de la ligne, y compris en revenant à « si besoin »`() {
        val planifie = siBesoin.plusDelai().plus(Moment.MATIN).avecRythme(ChoixRythme.TOUS_LES_JOURS)
        assertEquals(Rythme.TousLesJours, planifie.ligne(LigneId("l1")).rythme)
        assertNull(planifie.avecRythme(ChoixRythme.SI_BESOIN).delaiDeLaLigne())
        assertEquals(DelaiEntrePrises(1), siBesoin.plusDelai().avecRythme(ChoixRythme.SI_BESOIN).delaiDeLaLigne())
    }

    @Test
    fun `l'écran de posologie d'un « si besoin » s'ouvre avec son délai`() {
        val ligne = LigneOrdonnance(
            LigneId("l1"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1), DelaiEntrePrises(6)),
        )
        assertEquals(ligne, BrouillonLigne.depuisLigne(ligne).ligne(ligne.id))
    }
}
