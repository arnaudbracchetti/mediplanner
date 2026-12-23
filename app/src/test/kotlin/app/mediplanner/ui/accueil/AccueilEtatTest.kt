package app.mediplanner.ui.accueil

import app.mediplanner.core.Forme
import app.mediplanner.core.Moment
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.accueil.ExemplePrises.BISOPROLOL
import app.mediplanner.ui.accueil.ExemplePrises.KARDEGIC
import app.mediplanner.ui.accueil.ExemplePrises.METFORMINE
import app.mediplanner.ui.accueil.ExemplePrises.RAMIPRIL
import app.mediplanner.ui.accueil.ExemplePrises.a
import app.mediplanner.ui.accueil.ExemplePrises.journee
import app.mediplanner.ui.accueil.ExemplePrises.matinNote
import app.mediplanner.ui.accueil.ExemplePrises.ordonnances
import app.mediplanner.ui.accueil.ExemplePrises.prise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Exemple du prototype de l'écran de prise : mardi 22 décembre, matin noté à 8h04, midi (12h30) à faire. */
class AccueilEtatTest {
    private val midi = prise(Moment.MIDI)

    private fun etat(prises: app.mediplanner.core.Prises = matinNote, maintenant: kotlinx.datetime.LocalDateTime = a(13), decochees: Set<app.mediplanner.core.LigneId> = emptySet()) =
        requireNotNull(ExemplePrises.etat(prises, maintenant, mapOf(midi to decochees)))

    @Test
    fun `à 13h00, l'écran montre le midi en retard de 30 minutes`() {
        val e = etat()
        assertEquals(midi, e.prise)
        assertEquals("Mar. 22 déc.", e.date)
        assertEquals("3 prises sur 4 à faire", e.resume)
        assertEquals("Midi", e.moment)
        assertEquals("12h30", e.heure)
        assertEquals(Etiquette.Retard("+30 min"), e.etiquette)
        assertEquals(EtatPastille.A_NOTER, e.pastille)
        assertEquals(Humeur.INQUIETE, e.humeur)
        assertEquals("Maintiens", e.libellePastille)
        assertEquals("Maintenir pour noter la prise du midi", e.descriptionPastille)
    }

    @Test
    fun `les tuiles reprennent le libellé de la prescription, la dose en mots et le dessin du produit`() {
        val tuiles = etat().tuiles
        assertEquals(
            listOf(
                "Atorvastatine 20 mg · 1 comprimé",
                "Metformine 1000 mg · 2 comprimés",
                "Ramipril 5 mg · ½ comprimé",
                "Oméprazole 20 mg · 1 gélule",
                "Bisoprolol 2,5 mg · 1 comprimé",
                "Kardégic 75 mg · 1 sachet",
            ),
            tuiles.map { "${it.nom} · ${it.quantite}" },
        )
        assertEquals(Silhouette.DeForme(Forme.GELULE), tuiles[3].silhouette)
        assert(tuiles.all { it.cochee })
    }

    @Test
    fun `sans aspect connu, la tuile porte la silhouette en pointillé du produit, et sans boîte celle de l'unité`() {
        val tuiles = etat().tuiles
        assertNull(tuiles.single { it.id == BISOPROLOL }.aspect)
        assertEquals(Silhouette.DeForme(Forme.ROND), tuiles.single { it.id == BISOPROLOL }.silhouette)

        val sansDessin = requireNotNull(accueilEtat(matinNote, ordonnances, { null }, emptyMap(), a(13))).tuiles
        assertEquals(Silhouette.DeForme(Forme.SACHET), sansDessin.single { it.id == KARDEGIC }.silhouette)
        assertNull(sansDessin.single { it.id == KARDEGIC }.aspect)
        assertEquals(Silhouette.DePictogramme(Pictogramme.FLACON), app.mediplanner.core.silhouetteDe(UniteLigne.ML))
    }

    @Test
    fun `décocher une prescription la marque non prise et passe la pastille en partiel`() {
        val e = etat(decochees = setOf(RAMIPRIL))
        assertEquals(false, e.tuiles.single { it.id == RAMIPRIL }.cochee)
        assertEquals(EtatPastille.PARTIELLE, e.pastille)
        assertEquals("Maintiens (5/6)", e.libellePastille)
    }

    @Test
    fun `tout décoché, la pastille propose de sauter la prise`() {
        val tout = etat().tuiles.map { it.id }.toSet()
        val e = etat(decochees = tout)
        assertEquals("Maintiens pour sauter (0/6)", e.libellePastille)
        assertEquals("Maintenir pour sauter la prise du midi", e.descriptionPastille)
    }

    @Test
    fun `une fois notée, la prise affiche l'heure réelle, la mascotte est contente et la pastille ne se note plus`() {
        val notee = matinNote.noter(midi, setOf(RAMIPRIL), a(13)).prises
        val e = etat(notee, a(13, 1))
        assertEquals(Etiquette.Pris("pris à 13h00"), e.etiquette)
        assertEquals(EtatPastille.NOTEE_EN_PARTIE, e.pastille)
        assertEquals(false, e.pastille.active)
        assertEquals(Humeur.CONTENTE, e.humeur)
        assertEquals("Pris !", e.libellePastille)
        assertEquals("2 prises sur 4 à faire", e.resume)
        assertEquals(false, e.tuiles.single { it.id == RAMIPRIL }.cochee)
    }

    @Test
    fun `une prise sautée le dit, sur l'étiquette et sous la pastille`() {
        val toutes = journee.du(ExemplePrises.MARDI).single { it.id == midi }.prescriptions.map { it.ligne }.toSet()
        val e = etat(matinNote.noter(midi, toutes, a(13)).prises, a(13, 1))
        assertEquals(Etiquette.Neutre("sautée"), e.etiquette)
        assertEquals("Sautée", e.libellePastille)
    }

    @Test
    fun `une prescription décochée au midi ne reste pas décochée au soir`() {
        val notee = matinNote.noter(midi, emptySet(), a(13)).prises
        val e = etat(notee, a(19, 35), setOf(METFORMINE))
        assertEquals("Soir", e.moment)
        assert(e.tuiles.all { it.cochee })
    }

    @Test
    fun `le groupe de tuiles nomme le moment pour les lecteurs d'écran`() {
        assertEquals("Médicaments du midi", etat().descriptionTuiles)
    }

    @Test
    fun `la frise donne un rond par prise du jour, ce qui s'est passé, et entoure la prise affichée`() {
        assertEquals(
            listOf(
                MomentFrise("Matin", "8h00", "à 8h04", RondFrise.EFFECTUEE, affichee = false),
                MomentFrise("Midi", "12h30", "+30 min", RondFrise.MAINTENANT, affichee = true),
                MomentFrise("Soir", "19h30", "à venir", RondFrise.A_VENIR, affichee = false),
                MomentFrise("Coucher", "22h30", "à venir", RondFrise.A_VENIR, affichee = false),
            ),
            etat().frise,
        )
    }

    @Test
    fun `dans la frise, une prise en partie nomme ce qui manque, une prise sautée ou manquée le dit`() {
        val r = journee.noter(midi, setOf(RAMIPRIL), a(13)).prises
        val frise = etat(r, a(13, 1)).frise
        assertEquals(MomentFrise("Matin", "8h00", "manquée", RondFrise.MANQUEE, affichee = false), frise[0])
        assertEquals(MomentFrise("Midi", "12h30", "à 13h00, sans Ramipril 5 mg", RondFrise.EN_PARTIE, affichee = true), frise[1])
        val soirSaute = r.noter(prise(Moment.SOIR), setOf(METFORMINE), a(15)).prises
        assertEquals(RondFrise.SAUTEE, etat(soirSaute, a(15, 1)).frise[2].rond)
    }

    @Test
    fun `à l'heure prévue, le rond passe au corail avant même le retard`() {
        assertEquals(MomentFrise("Matin", "8h00", "à l'heure", RondFrise.MAINTENANT, affichee = true), etat(journee, a(8, 5)).frise[0])
    }

    @Test
    fun `un moment sans prise ce jour-là n'a pas de rond`() {
        val sansCoucher = app.mediplanner.core.Prises(journee.liste.filter { it.moment != Moment.COUCHER })
        assertEquals(listOf("Matin", "Midi", "Soir"), etat(sansCoucher, a(7)).frise.map { it.nom })
    }

    @Test
    fun `avant l'heure, la mascotte attend et il n'y a pas d'étiquette`() {
        val e = etat(journee, a(7, 50))
        assertEquals("Matin", e.moment)
        assertEquals(Etiquette.Aucune, e.etiquette)
        assertEquals(Humeur.ATTENTE, e.humeur)
    }

    @Test
    fun `les prises créées après coup s'annoncent, au singulier comme au pluriel, et rien quand il n'y en a pas`() {
        assertNull(etat().annonce)
        assertEquals("3 prises manquées pendant que le téléphone était éteint", etat(matinNote.copy(aAnnoncer = 3)).annonce)
        assertEquals("1 prise manquée pendant que le téléphone était éteint", etat(matinNote.copy(aAnnoncer = 1)).annonce)
    }

    @Test
    fun `sans prise aujourd'hui, il n'y a rien à afficher`() {
        assertNull(accueilEtat(app.mediplanner.core.Prises(), ordonnances, { null }, emptyMap(), a(9)))
    }

    @Test
    fun `le message de confirmation dit l'heure, ce qui manque, ou que la prise est sautée`() {
        val complete = matinNote.noter(midi, emptySet(), a(13)).prises.prise(midi)!!
        assertEquals("Midi pris à 13h00", messageConfirmation(complete, ordonnances))
        val partielle = matinNote.noter(midi, setOf(RAMIPRIL), a(13)).prises.prise(midi)!!
        assertEquals("Midi pris à 13h00, sans Ramipril 5 mg", messageConfirmation(partielle, ordonnances))
        val toutes = complete.prescriptions.map { it.ligne }.toSet()
        assertEquals("Midi sauté", messageConfirmation(matinNote.noter(midi, toutes, a(13)).prises.prise(midi)!!, ordonnances))
    }
}
