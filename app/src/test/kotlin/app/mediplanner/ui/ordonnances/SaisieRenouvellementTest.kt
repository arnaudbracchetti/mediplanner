package app.mediplanner.ui.ordonnances

import app.mediplanner.core.UniteLigne
import app.mediplanner.core.ProduitId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Effet
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Mention
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaisieRenouvellementTest {
    private val aujourdhui = LocalDate(2026, 12, 20)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private fun creer(ordonnances: Ordonnances, prescripteur: String, date: LocalDate, vararg lignes: BrouillonLigne) = ordonnances.creer(
        lignes.fold(BrouillonOrdonnance.nouvelle(date).avecPrescripteur(prescripteur).avecDuree(3)) { b, l -> b.ajouterLigne(l) },
        ids,
    ).ordonnances

    private val levothyrox = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)
    private val ramipril = BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR)
    private val kardegic = BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI)

    private val existantes = creer(
        creer(Ordonnances(emptyList()), "Dr Martin", LocalDate(2026, 9, 13), levothyrox, ramipril),
        "Dr Durand",
        LocalDate(2026, 10, 1),
        kardegic,
    )
    private val martin = existantes.liste[0]
    private val durand = existantes.liste[1]

    private fun nouvelle(prescripteur: String = "Dr Martin") =
        SaisieOrdonnance.nouvelle(LocalDate(2026, 12, 13), existantes).avecPrescripteur(prescripteur).avecDuree("3")

    @Test
    fun `une ordonnance à renouveler pose la question, avec le même prescripteur en premier`() {
        val s = nouvelle("Dr Durand")
        assertEquals(listOf(durand, martin), s.question)
        assertFalse(s.peutValider)
    }

    @Test
    fun `une ordonnance ponctuelle, ou sans ordonnance à renouveler active, ne pose pas la question`() {
        assertNull(nouvelle().ponctuelle().question)
        assertNull(SaisieOrdonnance.nouvelle(aujourdhui).avecPrescripteur("Dr Martin").avecDuree("3").question)
    }

    @Test
    fun `avec Aucune, elle s'ajoute, la saisie continue comme une première ordonnance`() {
        val s = nouvelle().aucuneRemplacee().ouvrirRecherche().taper("Doliprane").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).ajouterLigne()
        assertNull(s.question)
        assertNull(s.renouvellement)
        assertTrue(s.peutValider)
        val r = s.valider(existantes, aujourdhui, ids)
        assertEquals(listOf(martin, durand), r.ordonnances.liste.take(2))
    }

    @Test
    fun `choisir l'ordonnance remplacée ouvre la revue de ses lignes, toutes gardées, et se valide sans changement`() {
        val s = nouvelle().choisirRemplacee(martin.id)
        val r = s.renouvellement!!
        assertEquals(martin, r.remplacee)
        assertEquals(listOf(Mention.Inchangee, Mention.Inchangee), r.revue.lignes.map { it.mention })
        assertTrue(s.peutValider)
    }

    @Test
    fun `l'en-tête se modifie pendant la revue, et repasser en ponctuelle annule le remplacement`() {
        val s = nouvelle().choisirRemplacee(martin.id).avecDuree("6")
        assertEquals(6, s.renouvellement!!.enTete.dureeNombre)
        val ponctuelle = s.ponctuelle()
        assertNull(ponctuelle.renouvellement)
        assertNull(ponctuelle.question)
        assertEquals(listOf(durand, martin).size, ponctuelle.aRenouveler().question!!.size)
    }

    @Test
    fun `Changer revient à la question et oublie la revue, lignes ajoutées comprises`() {
        val s = nouvelle().choisirRemplacee(martin.id)
            .ouvrirRecherche().taper("Doliprane").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).ajouterLigne()
            .changerRemplacement()
        assertEquals(listOf(martin, durand), s.question)
        assertEquals(emptyList(), s.brouillon.lignes)
        assertEquals(listOf("Kardégic 75 mg"), s.choisirRemplacee(durand.id).renouvellement!!.revue.lignes.map { it.actuelle.libelle })
    }

    @Test
    fun `les lignes saisies avant de passer à renouveler suivent les lignes reprises`() {
        val s = nouvelle().ponctuelle().ouvrirRecherche().taper("Doliprane").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).ajouterLigne()
            .aRenouveler().choisirRemplacee(martin.id)
        assertEquals(listOf("Levothyrox 75", "Ramipril 5 mg", "Doliprane"), s.renouvellement!!.revue.lignes.map { it.actuelle.libelle })
        assertEquals(emptyList(), s.brouillon.lignes)
    }

    @Test
    fun `une ligne reprise se modifie, se retire et se remet`() {
        val s = nouvelle().choisirRemplacee(martin.id)
        val modifiee = s.modifierLigne(0).plus(Moment.MATIN).ajouterLigne()
        assertEquals(Etape.EnTete, modifiee.etape)
        assertIs<Mention.Modifiee>(modifiee.renouvellement!!.revue.lignes[0].mention)
        val retiree = modifiee.retirerLigne(1)
        assertEquals(Mention.Retiree, retiree.renouvellement!!.revue.lignes[1].mention)
        assertEquals(Mention.Inchangee, retiree.remettreLigne(1).renouvellement!!.revue.lignes[1].mention)
    }

    @Test
    fun `une ligne ajoutée qui correspond à une ligne reprise retirée propose Remettre la ligne reprise`() {
        val s = nouvelle().choisirRemplacee(martin.id).retirerLigne(1)
            .ouvrirRecherche().taper("Ramipril 5 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).plus(Moment.SOIR).ajouterLigne()
        assertEquals(1, (s.etape as Etape.Posologie).proposition)
        val remise = s.remettreLaLigne()
        assertEquals(2, remise.renouvellement!!.revue.lignes.size)
        assertIs<Mention.Modifiee>(remise.renouvellement!!.revue.lignes[1].mention)
    }

    @Test
    fun `la vérification de doublon porte sur les autres ordonnances actives, jamais sur celle qu'on remplace`() {
        val s = nouvelle().choisirRemplacee(martin.id)
        val levothyroxEnDouble = s.retirerLigne(0).ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MATIN).ajouterLigne()
            .ajouterNouvelleLigne()
        assertEquals(Etape.EnTete, levothyroxEnDouble.etape)
        val kardegicEnDouble = s.ouvrirRecherche().taper("Kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne()
        assertEquals("Dr Durand", (kardegicEnDouble.etape as Etape.Posologie).doublon?.prescripteur)
    }

    @Test
    fun `le récapitulatif s'ouvre depuis la revue, puis la validation démarre la nouvelle et archive l'ancienne`() {
        val s = nouvelle().choisirRemplacee(martin.id).ouvrirRecapitulatif()
        assertEquals(Etape.Recapitulatif, s.etape)
        val r = s.valider(existantes, aujourdhui, ids)
        val nouvelle = r.ordonnances.liste.last()
        assertEquals(martin.id, nouvelle.remplace)
        assertEquals(StatutOrdonnance.ARCHIVEE, r.ordonnances.ordonnance(martin.id)!!.statut)
        assertTrue(Effet.OrdonnanceArchivee(martin.id, aujourdhui) in r.effets)
    }
}
