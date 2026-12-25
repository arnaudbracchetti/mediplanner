package app.mediplanner.ui.accueil

import app.mediplanner.core.DessinDose
import app.mediplanner.core.Forme
import app.mediplanner.core.Moment
import app.mediplanner.core.Morceau
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Quantite
import app.mediplanner.core.Silhouette
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.accueil.ExemplePrises.BISOPROLOL
import app.mediplanner.ui.accueil.ExemplePrises.KARDEGIC
import app.mediplanner.ui.accueil.ExemplePrises.METFORMINE
import app.mediplanner.ui.accueil.ExemplePrises.OMEPRAZOLE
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

    /** « Midi 12h30 +30 min MAINTENANT affichée » : un rond de la frise d'un coup d'œil. */
    private fun resume(m: MomentFrise) = "${m.nom} ${m.heure} ${m.detail} ${m.rond}" + if (m.affichee) " affichée" else ""

    private fun ecran(prises: app.mediplanner.core.Prises = matinNote, maintenant: kotlinx.datetime.LocalDateTime = a(13), decochees: Set<app.mediplanner.core.LigneId> = emptySet()) =
        requireNotNull(ExemplePrises.etat(prises, maintenant, mapOf(midi to decochees)))

    /** La prise affichée sur l'écran. */
    private fun etat(prises: app.mediplanner.core.Prises = matinNote, maintenant: kotlinx.datetime.LocalDateTime = a(13), decochees: Set<app.mediplanner.core.LigneId> = emptySet()) =
        requireNotNull(ecran(prises, maintenant, decochees).prise)

    @Test
    fun `à 13h00, l'écran montre le midi en retard de 30 minutes`() {
        assertEquals("Mar. 22 déc.", ecran().date)
        assertEquals("3 prises sur 4 à faire", ecran().resume)
        val e = etat()
        assertEquals(midi, e.id)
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
    fun `sans aspect connu ou sans boîte, la tuile porte la silhouette de l'unité de la prescription, sans couleur`() {
        val bisoprolol = etat().tuiles.single { it.id == BISOPROLOL }
        assertNull(bisoprolol.aspect)
        assertEquals(Silhouette.DeForme(Forme.OVALE), bisoprolol.silhouette)

        val sansBoite = requireNotNull(ExemplePrises.etat(matinNote, a(13), produits = emptyMap())?.prise).tuiles
        assertEquals(Silhouette.DeForme(Forme.SACHET), sansBoite.single { it.id == KARDEGIC }.silhouette)
        assertNull(sansBoite.single { it.id == KARDEGIC }.aspect)
        assertEquals("½ comprimé", sansBoite.single { it.id == RAMIPRIL }.quantite)
        assertEquals(Silhouette.DePictogramme(Pictogramme.FLACON), app.mediplanner.core.silhouetteDe(UniteLigne.ML))
    }

    @Test
    fun `chaque tuile dessine sa dose`() {
        val prises = ExemplePrises.avecDosesDuMidi(BISOPROLOL to Quantite.QUART, OMEPRAZOLE to Quantite.unites(4))
        val doses = etat(prises).tuiles.associate { it.id to it.dessin }
        assertEquals(DessinDose(2), doses[METFORMINE])
        assertEquals(DessinDose(0, Morceau.DEMI), doses[RAMIPRIL])
        assertEquals(DessinDose(0, Morceau.QUART), doses[BISOPROLOL])
        assertEquals(DessinDose(1, fois = Quantite.unites(4)), doses[OMEPRAZOLE])
    }

    @Test
    fun `quand la boîte est d'un autre dosage, la tuile garde le nom de la prescription et compte en unités de produit`() {
        val prises = ExemplePrises.avecDosesDuMidi(RAMIPRIL to Quantite.unites(1))
        val ramipril = requireNotNull(ExemplePrises.etat(prises, a(13), produits = ExemplePrises.produitsRamipril10)?.prise).tuiles.single { it.id == RAMIPRIL }
        assertEquals("Ramipril 5 mg", ramipril.nom)
        assertEquals("½ comprimé de Ramipril 10 mg", ramipril.quantite)
        assertEquals(DessinDose(0, Morceau.DEMI), ramipril.dessin)
    }

    @Test
    fun `devant une voyelle, « de » s'élide`() {
        val omeprazole = ProduitDecompte("Oméprazole 40 mg", UniteLigne.GELULE, Quantite.unites(2), null)
        val tuiles = requireNotNull(ExemplePrises.etat(matinNote, a(13), produits = mapOf(OMEPRAZOLE to omeprazole))?.prise).tuiles
        assertEquals("½ gélule d'Oméprazole 40 mg", tuiles.single { it.id == OMEPRAZOLE }.quantite)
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
        assertEquals("2 prises sur 4 à faire", ecran(notee, a(13, 1)).resume)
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
                "Matin 8h00 à 8h04 EFFECTUEE",
                "Midi 12h30 +30 min MAINTENANT affichée",
                "Soir 19h30 à venir A_VENIR",
                "Coucher 22h30 à venir A_VENIR",
            ),
            ecran().frise.moments.map(::resume),
        )
    }

    @Test
    fun `dans la frise, une prise en partie nomme ce qui manque, une prise sautée ou manquée le dit`() {
        val r = journee.noter(midi, setOf(RAMIPRIL), a(13)).prises
        val frise = ecran(r, a(13, 1)).frise.moments
        assertEquals("Matin 8h00 manquée MANQUEE", resume(frise[0]))
        assertEquals("Midi 12h30 à 13h00, sans Ramipril 5 mg EN_PARTIE affichée", resume(frise[1]))
        val soirSaute = r.noter(prise(Moment.SOIR), setOf(METFORMINE), a(15)).prises
        assertEquals(RondFrise.SAUTEE, ecran(soirSaute, a(15, 1)).frise.moments[2].rond)
    }

    @Test
    fun `à l'heure prévue, le rond passe au corail avant même le retard`() {
        assertEquals("Matin 8h00 à l'heure MAINTENANT affichée", resume(ecran(journee, a(8, 5)).frise.moments[0]))
    }

    @Test
    fun `un moment sans prise ce jour-là n'a pas de rond`() {
        val sansCoucher = app.mediplanner.core.Prises(journee.liste.filter { it.moment != Moment.COUCHER })
        assertEquals(listOf("Matin", "Midi", "Soir"), ecran(sansCoucher, a(7)).frise.moments.map { it.nom })
    }

    @Test
    fun `avant l'heure, la mascotte attend et l'étiquette dit le temps qui reste`() {
        val e = etat(journee, a(7, 50))
        assertEquals("Matin", e.moment)
        assertEquals(Etiquette.Avance("dans 10 min"), e.etiquette)
        assertEquals(Humeur.ATTENTE, e.humeur)
    }

    @Test
    fun `les prises créées après coup s'annoncent, au singulier comme au pluriel, et rien quand il n'y en a pas`() {
        assertNull(ecran().annonce)
        assertEquals("3 prises manquées pendant que le téléphone était éteint", ecran(matinNote.copy(aAnnoncer = 3)).annonce)
        assertEquals("1 prise manquée pendant que le téléphone était éteint", ecran(matinNote.copy(aAnnoncer = 1)).annonce)
    }

    @Test
    fun `sans prise aujourd'hui, il n'y a rien à afficher`() {
        assertNull(accueilEtat(app.mediplanner.core.Prises(), ordonnances, { _, _ -> null }, emptyMap(), a(9)))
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

    @Test
    fun `toucher une prise à venir l'affiche, avec le temps qui reste et l'avertissement avant l'heure`() {
        val e = requireNotNull(ExemplePrises.etat(matinNote, a(13), choisie = prise(Moment.COUCHER))?.prise)
        assertEquals("Coucher", e.moment)
        assertEquals(Etiquette.Avance("dans 9 h 30"), e.etiquette)
        assertEquals(true, e.avantLHeure)
        assertEquals(EtatPastille.A_NOTER, e.pastille)
        val soir = requireNotNull(ExemplePrises.etat(matinNote, a(19, 15), choisie = prise(Moment.SOIR))?.prise)
        assertEquals(Etiquette.Avance("dans 15 min"), soir.etiquette)
    }

    @Test
    fun `affichée d'office avant l'heure, la prise dit le temps qui reste, sans avertissement`() {
        val e = etat(journee, a(4, 55))
        assertEquals(Etiquette.Avance("dans 3 h 05"), e.etiquette)
        assertEquals(false, e.avantLHeure)
    }

    @Test
    fun `deux prises en attente, l'accueil montre la plus ancienne et propose l'autre`() {
        val e = etat(ExemplePrises.soireeRapprochee, a(21, 40))
        assertEquals("Soir", e.moment)
        assertEquals(Puis(prise(Moment.COUCHER), "Coucher 21h30"), e.puis)
        val coucher = requireNotNull(ExemplePrises.etat(ExemplePrises.soireeRapprochee, a(21, 40), choisie = prise(Moment.COUCHER))?.prise)
        assertEquals("Coucher", coucher.moment)
        assertEquals(Puis(prise(Moment.SOIR), "Soir 20h00"), coucher.puis)
    }

    @Test
    fun `une seule prise en attente, ou une prise à venir derrière, ne donne pas de « puis »`() {
        assertNull(etat().puis)
        assertNull(etat(ExemplePrises.soireeRapprochee, a(21)).puis)
    }

    @Test
    fun `une prise à venir choisie propose de revenir à celle qui attend`() {
        val e = requireNotNull(ExemplePrises.etat(matinNote, a(13), choisie = prise(Moment.COUCHER))?.prise)
        assertEquals(Puis(midi, "Midi 12h30"), e.puis)
    }

    @Test
    fun `dans la frise, seule une prise qui attend se touche pour l'afficher`() {
        val frise = ecran().frise.moments
        assertEquals(listOf(false, true, true, true), frise.map { it.choisissable })
        assertEquals(prise(Moment.SOIR), frise[2].prise)
    }

    @Test
    fun `une prise manquée quitte l'accueil et reste dans la frise`() {
        val e = ecran(journee, a(14, 40))
        assertEquals("Soir", e.prise?.moment)
        assertEquals(listOf(RondFrise.MANQUEE, RondFrise.MANQUEE), e.frise.moments.take(2).map { it.rond })
        assertEquals(false, e.frise.moments[0].choisissable)
    }

    @Test
    fun `quand il ne reste que des prises manquées, l'écran n'affiche aucune prise mais garde la frise`() {
        val sansCoucher = app.mediplanner.core.Prises(journee.liste.filter { it.moment != Moment.COUCHER })
        val e = ecran(sansCoucher, a(22))
        assertNull(e.prise)
        assertEquals("Plus rien à faire aujourd'hui", e.resume)
        assertEquals(List(3) { RondFrise.MANQUEE }, e.frise.moments.map { it.rond })
        assert(e.frise.moments.none { it.affichee })
    }

    @Test
    fun `sans prescription « si besoin » active, la frise n'a ni piste ni heure actuelle`() {
        val sans = listOf(
            ordonnances,
            ExemplePrises.avecSiBesoin(StatutOrdonnance.ARCHIVEE),
            ExemplePrises.avecSiBesoin(StatutOrdonnance.EN_ATTENTE),
            ExemplePrises.avecSiBesoin(retireeLe = ExemplePrises.LUNDI),
        )
        sans.forEach { o ->
            val f = requireNotNull(ExemplePrises.etat(ExemplePrises.avecHier, a(13), ordonnances = o)).frise
            assertEquals(false, f.piste)
            assertNull(f.maintenant)
            assertEquals("Hier", f.precedent, "le lien reste sans la piste")
        }
    }

    @Test
    fun `avec une seule prescription « si besoin », la frise d'aujourd'hui place l'heure actuelle sur la piste de 6h à minuit, sans lien quand la veille n'a rien de modifiable`() {
        val f = requireNotNull(ExemplePrises.etat(matinNote, a(13), ordonnances = ExemplePrises.avecSiBesoin(seulement = setOf(ExemplePrises.DOLIPRANE)))).frise
        assertEquals(true, f.piste)
        assertEquals(false, f.passe)
        assertNull(f.titre)
        assertNull(f.precedent)
        assertNull(f.aujourdhui)
        assertEquals(7f / 18f, f.maintenant!!, 0.001f)
    }

    @Test
    fun `la frise d'aujourd'hui propose « Hier » quand la veille a encore une prise modifiable`() {
        val f = requireNotNull(ExemplePrises.etat(ExemplePrises.avecHier, a(12, 20))).frise
        assertEquals("Hier", f.precedent)
        assertNull(f.aujourdhui)
    }

    @Test
    fun `hier, la frise montre les prises de la veille, figées après 24 h, et propose « Aujourd'hui »`() {
        val e = requireNotNull(ExemplePrises.etat(ExemplePrises.avecHier, a(12, 20), jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)))
        assertEquals("Matin", e.prise?.moment)
        val f = e.frise
        assertEquals(true, f.passe)
        assertEquals("hier, lundi 21", f.titre)
        assertEquals("Aujourd'hui", f.aujourdhui)
        assertNull(f.precedent, "dimanche n'a aucune prise")
        assertNull(f.maintenant)
        assertEquals(
            listOf("Matin 8h00 figée", "Midi 12h30 à 12h45, sans Ramipril 5 mg", "Soir 19h30 manquée", "Coucher 22h30 manquée"),
            f.moments.map { "${it.nom} ${it.heure} ${it.detail}" },
        )
        assertEquals(listOf(true, false, false, false), f.moments.map { it.figee })
        assertEquals(RondFrise.EFFECTUEE, f.moments[0].rond)
        assert(f.moments.none { it.choisissable || it.affichee })
    }

    @Test
    fun `après minuit, la frise basculée sur la veille revient à aujourd'hui au lieu de glisser d'un jour`() {
        val mercredi = kotlinx.datetime.LocalDateTime(2026, 12, 23, 0, 10)
        val f = requireNotNull(ExemplePrises.etat(ExemplePrises.avecHier, mercredi, jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI))).frise
        assertEquals(false, f.passe)
        assertEquals(mercredi.date, f.jour)
        assertEquals("Hier", f.precedent)
    }

    @Test
    fun `après un rattrapage, « Jour précédent » remonte jour après jour tant que le jour d'avant a une prise modifiable`() {
        val prises = ExemplePrises.apresRattrapage
        val maintenant = ExemplePrises.a(9, 5)
        val jours = generateSequence(jourPrecedent(prises, null, maintenant)) { jourPrecedent(prises, it, maintenant).takeIf { s -> s != it } }
            .map { it.jour.day }.toList()
        assertEquals(listOf(21, 20, 19), jours, "vendredi 18, généré à temps, est figé")

        fun frise(jour: Int) = requireNotNull(ExemplePrises.etat(prises, maintenant, jourFrise = JourFrise(kotlinx.datetime.LocalDate(2026, 12, jour), ExemplePrises.MARDI))).frise
        assertEquals(listOf("hier, lundi 21", "dimanche 20", "samedi 19"), listOf(21, 20, 19).map { frise(it).titre })
        assertEquals(listOf("Jour précédent", "Jour précédent", null), listOf(21, 20, 19).map { frise(it).precedent })
        assert(listOf(21, 20, 19).all { frise(it).passe && frise(it).aujourdhui == "Aujourd'hui" })
    }

    @Test
    fun `sans prise modifiable le jour d'avant, « Jour précédent » ne bouge pas`() {
        assertNull(jourPrecedent(ExemplePrises.matinNote, null, a(13)))
        val lundi = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        assertEquals(lundi, jourPrecedent(ExemplePrises.avecHier, lundi, a(12, 20)))
    }
}
