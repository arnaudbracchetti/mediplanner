package app.mediplanner.ui.accueil

import app.mediplanner.core.EtatFrise
import app.mediplanner.core.Journee
import app.mediplanner.core.LignePrise
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Prise
import app.mediplanner.core.Quantite
import app.mediplanner.core.Silhouette
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.Moment
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Exemple de la maquette docs/design/maquettes/accueil.html : samedi 12 décembre, 12h41. */
class AccueilEtatTest {
    private val jour = Demo.journee() // matin pris à 8h04, midi à faire
    private fun a(h: Int, m: Int) = LocalDateTime(jour.date, LocalTime(h, m))
    private fun etat(j: app.mediplanner.core.Journee, decochees: Set<String>, maintenant: LocalDateTime) =
        requireNotNull(accueilEtat(j, mapOf(Moment.MIDI to decochees), maintenant))

    @Test
    fun `à 12h41, l'écran montre le midi en retard de 11 minutes`() {
        val e = etat(jour, emptySet(), a(12, 41))
        assertEquals("Sam. 12 déc.", e.date)
        assertEquals("3 prises sur 4 à faire", e.resume)
        assertEquals("Midi", e.moment)
        assertEquals("12h30", e.heure)
        assertEquals(Etiquette.Retard("+11 min"), e.etiquette)
        assertEquals(EtatPastille.A_NOTER, e.pastille)
        assertEquals(Humeur.INQUIETE, e.humeur)
        assertEquals("Maintiens", e.libellePastille)
        assertEquals("Maintenir pour noter la prise du midi", e.descriptionPastille)
    }

    @Test
    fun `les tuiles reprennent le nom de la ligne, le dosage et la quantité manuscrite`() {
        val tuiles = etat(jour, emptySet(), a(12, 41)).tuiles
        assertEquals(listOf("Atorvastatine", "Metformine", "Ramipril", "Bisoprolol", "Kardégic"), tuiles.map { it.nom })
        assertEquals("2,5 mg", tuiles[3].dosage)
        assertEquals("×½", tuiles[3].quantite)
        assertEquals("1 sachet", tuiles[4].quantite)
        assert(tuiles.all { it.cochee })
    }

    @Test
    fun `sans aspect connu, la tuile porte la silhouette en pointillé de l'unité`() {
        val sansAspect = Journee(jour.date, listOf(Prise(Moment.MIDI, LocalTime(12, 30), listOf(LignePrise("l1", "Sirop", "", Quantite.unites(5), unite = UniteLigne.ML)))))

        val tuile = etat(sansAspect, emptySet(), a(12, 41)).tuiles.single()

        assertNull(tuile.aspect)
        assertEquals(Silhouette.DePictogramme(Pictogramme.FLACON), tuile.silhouette)
    }

    @Test
    fun `décocher une ligne la marque pas prise et passe la pastille en partiel`() {
        val e = etat(jour, setOf(Demo.RAMIPRIL), a(12, 41))
        assertEquals(false, e.tuiles.single { it.nom == "Ramipril" }.cochee)
        assertEquals(EtatPastille.PARTIELLE, e.pastille)
        assertEquals("Maintiens (4/5)", e.libellePastille)
    }

    @Test
    fun `une fois notée, la prise affiche l'heure réelle et la mascotte est contente`() {
        val notee = jour.valider(Moment.MIDI, setOf(Demo.RAMIPRIL), a(12, 41))
        val e = etat(notee, emptySet(), a(12, 42))
        assertEquals(Etiquette.Pris("pris à 12h41"), e.etiquette)
        assertEquals(EtatPastille.NOTEE_EN_PARTIE, e.pastille)
        assertEquals(Humeur.CONTENTE, e.humeur)
        assertEquals("Noté !", e.libellePastille)
        assertEquals("2 prises sur 4 à faire", e.resume)
        assertEquals(false, e.tuiles.single { it.nom == "Ramipril" }.cochee)
    }

    @Test
    fun `une ligne décochée au midi ne reste pas décochée au soir`() {
        val notee = jour.valider(Moment.MIDI, emptySet(), a(12, 41))
        val e = requireNotNull(accueilEtat(notee, mapOf(Moment.MIDI to setOf(Demo.METFORMINE)), a(19, 35)))
        assertEquals("Soir", e.moment)
        assert(e.tuiles.all { it.cochee })
    }

    @Test
    fun `le groupe de tuiles nomme le moment pour les lecteurs d'écran`() {
        assertEquals("Médicaments du midi", etat(jour, emptySet(), a(12, 41)).descriptionTuiles)
    }

    @Test
    fun `une prise notée complète a la pastille notée`() {
        val notee = jour.valider(Moment.MIDI, emptySet(), a(12, 41))
        assertEquals(EtatPastille.NOTEE, etat(notee, emptySet(), a(12, 42)).pastille)
    }

    @Test
    fun `la frise donne les 4 moments, avec l'heure réelle pour une prise notée`() {
        val frise = etat(jour, emptySet(), a(12, 41)).frise
        assertEquals(
            listOf(
                MomentFrise("Matin", "8h04", EtatFrise.PRIS),
                MomentFrise("Midi", "12h30", EtatFrise.MAINTENANT),
                MomentFrise("Soir", "19h30", EtatFrise.A_VENIR),
                MomentFrise("Coucher", "22h30", EtatFrise.A_VENIR),
            ),
            frise,
        )
    }

    @Test
    fun `avant l'heure, la mascotte attend et il n'y a pas d'étiquette`() {
        val e = etat(jour.annuler(Moment.MATIN), emptySet(), a(7, 50))
        assertEquals("Matin", e.moment)
        assertEquals(Etiquette.Aucune, e.etiquette)
        assertEquals(Humeur.ATTENTE, e.humeur)
    }

    @Test
    fun `le message de confirmation nomme ce qui manque`() {
        val complete = jour.valider(Moment.MIDI, emptySet(), a(12, 41)).prise(Moment.MIDI)!!
        assertEquals("Prise du midi notée à 12h41", messageConfirmation(complete))
        val partielle = jour.valider(Moment.MIDI, setOf(Demo.RAMIPRIL, Demo.KARDEGIC), a(12, 41)).prise(Moment.MIDI)!!
        assertEquals("Midi noté, sans Ramipril, Kardégic", messageConfirmation(partielle))
    }
}
