package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Demarrage
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.ProduitId
import app.mediplanner.core.StatutOrdonnance
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * « Renouveler » sur la fiche d'une ordonnance à renouveler active : la revue de ses lignes s'ouvre déjà remplie,
 * sans « Elle remplace laquelle ? », avec la date de la nouvelle ordonnance à saisir.
 */
class RenouvelerDepuisFicheTest {
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private val levothyrox = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)
    private val ramipril = BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR)

    /** Dr Martin du 13 janvier 2026, valable 12 mois : dernier jour le 12 janvier 2027. */
    private val ordonnances = Ordonnances(emptyList()).creer(
        BrouillonOrdonnance.nouvelle(LocalDate(2026, 1, 13)).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(levothyrox).ajouterLigne(ramipril),
        ids,
    ).ordonnances
    private val martin = ordonnances.liste.single()

    /** 14 jours avant la fin de validité : l'alerte est là. */
    private val aujourdhui = LocalDate(2026, 12, 29)

    private fun renouveler() = SaisieOrdonnance.renouveler(martin, aujourdhui, ordonnances)

    @Test
    fun `Renouveler ouvre la revue des lignes reprises, sans question, avec l'en-tête de l'ancienne ordonnance`() {
        val s = renouveler()
        assertNull(s.question)
        assertEquals(martin, s.renouvellement?.remplacee)
        assertEquals(listOf("Levothyrox 75", "Ramipril 5 mg"), s.renouvellement?.revue?.lignes?.map { it.brouillon.libelle })
        assertEquals("Dr Martin", s.brouillon.prescripteur)
        assertEquals(12, s.brouillon.dureeNombre)
        assertFalse(s.brouillon.estPonctuelle)
    }

    @Test
    fun `la date est à saisir, vide et sans échéance, et le bouton dit ce qui manque`() {
        val s = renouveler()
        assertTrue(s.dateASaisir)
        assertFalse(s.peutValider)
        val etat = saisieEtat(s)
        assertEquals("", etat.date)
        assertNull(etat.echeance)
        assertFalse(etat.peutValider)
        assertEquals("Indique la date de l'ordonnance.", etat.aide)
        assertEquals(Etape.EnTete, s.ouvrirRecapitulatif().etape)
    }

    @Test
    fun `une fois la date choisie, l'échéance s'affiche et le récapitulatif s'ouvre`() {
        val s = renouveler().avecDate(LocalDate(2026, 12, 28))
        assertFalse(s.dateASaisir)
        assertTrue(s.peutValider)
        val etat = saisieEtat(s)
        assertEquals("28 déc. 2026", etat.date)
        assertEquals("valable jusqu'au 27 déc. 2027", etat.echeance)
        assertNull(etat.aide)
        assertEquals(Etape.Recapitulatif, s.ouvrirRecapitulatif().etape)
    }

    @Test
    fun `l'écran s'appelle Renouveler et nomme l'ordonnance remplacée, sans choix de nature ni Changer`() {
        val etat = saisieEtat(renouveler())
        assertEquals("Renouveler", etat.titre)
        assertEquals("l'ordonnance du Dr Martin du 13 janv. 2026", etat.sousTitre)
        assertFalse(etat.natureModifiable)
        assertFalse(etat.remplacementModifiable)
        val nouvelle = saisieEtat(SaisieOrdonnance.nouvelle(aujourdhui, ordonnances))
        assertEquals("Nouvelle ordonnance", nouvelle.titre)
        assertTrue(nouvelle.natureModifiable)
    }

    @Test
    fun `depuis la fiche, ni ponctuelle ni Changer ne défont le renouvellement`() {
        val s = renouveler()
        assertEquals(s, s.ponctuelle())
        assertEquals(s, s.changerRemplacement())
    }

    @Test
    fun `le renouvellement s'enregistre en attente et remplace l'ancienne ordonnance`() {
        val s = renouveler().avecDate(LocalDate(2026, 12, 28))
        val apres = s.valider(ordonnances, aujourdhui, ids, Demarrage.PLUS_TARD).ordonnances
        val nouvelle = apres.liste.last()
        assertEquals(StatutOrdonnance.EN_ATTENTE, nouvelle.statut)
        assertEquals(martin.id, nouvelle.remplace)
        assertEquals(LocalDate(2026, 12, 28), nouvelle.date)
    }

    @Test
    fun `la fiche conseille de renouveler quand l'alerte est là, et le bandeau y mène`() {
        val fiche = ficheOrdonnance(martin, aujourdhui, existantes = ordonnances)
        assertEquals(Renouveler.CONSEILLE, fiche.renouveler)
        assertEquals(AlerteEtat("Expire dans 14 jours", "Touche pour la renouveler"), fiche.bandeauRenouveler)
    }

    @Test
    fun `le bandeau dit aussi expire demain, aujourd'hui, ou expirée depuis`() {
        fun titre(le: LocalDate) = ficheOrdonnance(martin, le, existantes = ordonnances).bandeauRenouveler?.titre
        assertEquals("Expire demain", titre(LocalDate(2027, 1, 11)))
        assertEquals("Expire aujourd'hui", titre(LocalDate(2027, 1, 12)))
        assertEquals("Expirée depuis le 13 janv. 2027", titre(LocalDate(2027, 2, 1)))
    }

    @Test
    fun `sans alerte, Renouveler reste possible, sans bandeau`() {
        val fiche = ficheOrdonnance(martin, LocalDate(2026, 6, 1), existantes = ordonnances)
        assertEquals(Renouveler.POSSIBLE, fiche.renouveler)
        assertNull(fiche.bandeauRenouveler)
    }

    @Test
    fun `déjà remplacée par une ordonnance en attente, la fiche mène à la nouvelle`() {
        val apres = renouveler().avecDate(LocalDate(2026, 12, 28)).valider(ordonnances, aujourdhui, ids, Demarrage.PLUS_TARD).ordonnances
        val nouvelle = apres.liste.last()
        val fiche = ficheOrdonnance(apres.ordonnance(martin.id)!!, aujourdhui, existantes = apres)
        assertEquals(Renouveler.DEJA_FAIT, fiche.renouveler)
        assertEquals(nouvelle.id, fiche.nouvelle)
        assertEquals("Renouvelée par celle du 28 déc. 2026", fiche.renouvelee?.titre)
        assertNull(fiche.bandeauRenouveler)
    }

    @Test
    fun `une ordonnance ponctuelle, en attente ou archivée ne se renouvelle pas`() {
        val apres = renouveler().avecDate(LocalDate(2026, 12, 28)).valider(ordonnances, aujourdhui, ids, Demarrage.PLUS_TARD).ordonnances
        assertEquals(Renouveler.AUCUN, ficheOrdonnance(apres.liste.last(), aujourdhui, existantes = apres).renouveler)
        val archivee = ordonnances.archiver(martin.id, aujourdhui).ordonnances
        assertEquals(Renouveler.AUCUN, ficheOrdonnance(archivee.liste.single(), aujourdhui, existantes = archivee).renouveler)
        val ponctuelle = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(aujourdhui).avecPrescripteur("Dr Durand").ponctuelle().ajouterLigne(levothyrox),
            ids,
        ).ordonnances
        assertEquals(Renouveler.AUCUN, ficheOrdonnance(ponctuelle.liste.single(), aujourdhui, existantes = ponctuelle).renouveler)
    }
}
