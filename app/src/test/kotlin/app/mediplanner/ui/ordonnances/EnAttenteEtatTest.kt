package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Demarrage
import app.mediplanner.core.Effet
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnAttenteEtatTest {
    // l'ordonnance du Dr Martin est valable jusqu'au 12 décembre : expirée le 14
    private val aujourdhui = LocalDate(2026, 12, 14)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }
    private val existantes = Ordonnances(emptyList()).creer(
        BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
            .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
            .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR)),
        ids,
    ).ordonnances
    private val martin = existantes.liste.single()
    private val saisie = SaisieOrdonnance.nouvelle(LocalDate(2026, 12, 13), SANS_GROUPE, existantes).avecPrescripteur("Dr Martin").avecDuree("3")
        .choisirRemplacee(martin.id)
    private val ordonnances = saisie.valider(existantes, aujourdhui, ids, Demarrage.PLUS_TARD).ordonnances
    private val enAttente = ordonnances.liste.last()

    @Test
    fun `quand j'aurai les médicaments, l'ordonnance est enregistrée en attente et l'ancienne reste active`() {
        assertEquals(StatutOrdonnance.EN_ATTENTE, enAttente.statut)
        assertEquals(martin, ordonnances.ordonnance(martin.id))
        // par défaut, dès maintenant
        assertEquals(StatutOrdonnance.ACTIVE, saisie.valider(existantes, aujourdhui, ids).ordonnances.liste.last().statut)
    }

    @Test
    fun `la fiche d'une ordonnance en attente propose Commencer, Modifier et Supprimer, pas Archiver`() {
        val fiche = ficheOrdonnance(enAttente, aujourdhui, existantes = ordonnances)
        assertEquals("en attente", fiche.statut)
        assertEquals("Remplace l'ordonnance du Dr Martin du 13 sept. 2026", fiche.remplace)
        assertTrue(fiche.peutCommencer)
        assertTrue(fiche.peutModifier)
        assertTrue(fiche.peutSupprimer)
        assertFalse(fiche.peutArchiver)
        assertEquals("Commencer l'ordonnance du Dr Martin du 13 déc. 2026 ?", fiche.confirmationDemarrage)
        assertEquals(
            "L'ordonnance du Dr Martin du 13 sept. 2026 sera archivée et les prises suivront la nouvelle. Ce n'est pas annulable.",
            fiche.consequenceDemarrage,
        )
        assertEquals("Supprimer l'ordonnance en attente du Dr Martin du 13 déc. 2026 ?", fiche.confirmationSuppression)
        assertEquals("L'ordonnance du Dr Martin du 13 sept. 2026 reste active, sans changement.", fiche.consequenceSuppression)
    }

    @Test
    fun `une ordonnance active ne propose ni Commencer ni Supprimer`() {
        val fiche = ficheOrdonnance(martin, aujourdhui, existantes = ordonnances)
        assertFalse(fiche.peutCommencer)
        assertFalse(fiche.peutSupprimer)
        assertNull(fiche.remplace)
    }

    @Test
    fun `l'alerte de l'ancienne ordonnance disparaît de la fiche et de la liste, et revient après la suppression`() {
        assertNull(ficheOrdonnance(martin, aujourdhui, existantes = ordonnances).alerte)
        assertEquals(Tampon.RENOUVELEE, listeOrdonnances(ordonnances, aujourdhui).cartes.single().tampon)
        val apres = ordonnances.supprimer(enAttente.id).ordonnances
        assertNotNull(ficheOrdonnance(martin, aujourdhui, existantes = apres).alerte)
        assertEquals(Tampon.EXPIREE, listeOrdonnances(apres, aujourdhui).cartes.single().tampon)
    }

    @Test
    fun `l'ancienne ordonnance n'est plus proposée dans Elle remplace laquelle`() {
        val autre = SaisieOrdonnance.nouvelle(aujourdhui, SANS_GROUPE, ordonnances).avecPrescripteur("Dr Martin").avecDuree("3")
        assertNull(saisieEtat(autre).question)
    }

    @Test
    fun `passer l'ancienne ordonnance à ponctuelle est refusé tant que l'ordonnance en attente la remplace`() {
        val m = ModificationOrdonnance.de(martin, SANS_GROUPE, ordonnances).ponctuelle()
        val e = revueEtat(m.brouillon)
        assertFalse(e.peutContinuer)
        assertEquals("Supprime ou démarre d'abord l'ordonnance en attente.", e.aide)
    }

    @Test
    fun `une ordonnance en attente se modifie sur l'écran de revue et reste en attente`() {
        val m = ModificationOrdonnance.de(enAttente, SANS_GROUPE, ordonnances).modifierLigne(0).plus(Moment.SOIR).ajouterLigne()
        assertTrue(revueEtat(m.brouillon).peutContinuer)
        val recap = recapitulatifEtat(m.brouillon, aujourdhui)
        assertEquals("Valider les modifications", recap.bouton)
        assertNull(recap.avertissement)
        val r = m.ouvrirRecapitulatif().valider(ordonnances, aujourdhui, ids)
        assertEquals(StatutOrdonnance.EN_ATTENTE, r.ordonnances.ordonnance(enAttente.id)!!.statut)
        assertTrue(r.effets.none { it == Effet.PrisesARecalculer })
    }

    @Test
    fun `une ligne ajoutée à l'ordonnance en attente n'est pas un doublon de l'ordonnance qu'elle remplace`() {
        val m = ModificationOrdonnance.de(enAttente, SANS_GROUPE, ordonnances)
            .ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel().plus(Moment.MATIN).ajouterLigne()
        assertEquals(Etape.EnTete, m.etape)
        assertEquals(3, m.brouillon.revue.lignes.size)
    }

    @Test
    fun `retirer toutes les lignes d'une ordonnance en attente propose de l'archiver, comme pour une ordonnance active`() {
        val vide = ModificationOrdonnance.de(enAttente, SANS_GROUPE, ordonnances).retirerLigne(0).retirerLigne(1)
        assertTrue(revueEtat(vide.brouillon).peutContinuer)
        val recap = recapitulatifEtat(vide.brouillon, aujourdhui)
        assertEquals("Archiver l'ordonnance", recap.bouton)
        assertEquals("Toutes les lignes sont retirées. L'ordonnance en attente sera archivée sans avoir commencé.", recap.avertissement)
    }

    @Test
    fun `une ordonnance en attente peut passer à ponctuelle`() {
        val ponctuelle = ModificationOrdonnance.de(enAttente, SANS_GROUPE, ordonnances).ponctuelle()
        assertTrue(revueEtat(ponctuelle.brouillon).peutContinuer)
        assertNull(revueEtat(ponctuelle.brouillon).aide)
    }

    @Test
    fun `la fiche d'une ponctuelle en attente annonce que l'ancienne ordonnance reste active au démarrage`() {
        val m = ModificationOrdonnance.de(enAttente, SANS_GROUPE, ordonnances).ponctuelle().ouvrirRecapitulatif()
        val apres = m.valider(ordonnances, aujourdhui, ids).ordonnances
        val fiche = ficheOrdonnance(apres.ordonnance(enAttente.id)!!, aujourdhui, existantes = apres)
        assertNull(fiche.remplace)
        assertEquals("Ses lignes entrent dans le traitement. L'ordonnance du Dr Martin du 13 sept. 2026 reste active. Ce n'est pas annulable.", fiche.consequenceDemarrage)
    }
}
