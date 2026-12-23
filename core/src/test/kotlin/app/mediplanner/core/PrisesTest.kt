package app.mediplanner.core

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** Mardi 22 décembre 2026. */
private val MARDI = LocalDate(2026, 12, 22)
private val MERCREDI = LocalDate(2026, 12, 23)
private fun le(date: LocalDate, h: Int, m: Int = 0) = LocalDateTime(date, LocalTime(h, m))
private fun mardi(h: Int, m: Int = 0) = le(MARDI, h, m)

/** Identifiants prévisibles : p1, p2... */
private fun identifiants(): IdentifiantsDePrises {
    var p = 0
    return IdentifiantsDePrises { PriseId("p${++p}") }
}

private fun ligne(id: String, vararg doses: Pair<Moment, Quantite>, rythme: Rythme = Rythme.TousLesJours) =
    LigneOrdonnance(LigneId(id), id, UniteLigne.COMPRIME, Posologie.de(*doses), rythme)

private fun ordonnance(vararg lignes: LigneOrdonnance, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE, id: String = "o1") =
    Ordonnance(OrdonnanceId(id), MARDI, "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList())

private val UN = Quantite.unites(1)

/** Noter sans boîte en stock : rien à décompter, seul l'état de la prise compte ici (le décompte : [DecompteDesPrisesTest]). */
private fun Prises.noter(id: PriseId, nonPrises: Set<LigneId>, maintenant: LocalDateTime) =
    noter(id, nonPrises, Stock(emptyList(), emptyList(), emptyList()), maintenant, object : Identifiants {
        override fun ordonnance() = error("inutile")
        override fun ligne() = error("inutile")
        override fun boite() = error("inutile")
        override fun mouvement() = error("aucune boîte à décompter")
        override fun produit() = error("inutile")
    })

/** Les prises par jour et par moment, avec leur heure et leurs lignes et doses, pour comparer d'un coup d'œil. */
private fun Prises.resume() = liste.sortedWith(compareBy({ it.date }, { it.moment })).map { p ->
    "${p.date.dayOfMonth} ${p.moment.libelle} ${p.heurePrevue} " + p.prescriptions.joinToString(",") { "${it.ligne.valeur}×${it.dose.affichage()}" }
}

class GenerationTest {
    private val heures = HeuresReglees()

    @Test
    fun `la première génération crée une prise par moment qui a une prescription, aujourd'hui et demain, à l'heure du moment`() {
        val o = Ordonnances(listOf(ordonnance(ligne("levothyrox", Moment.MATIN to UN), ligne("ramipril", Moment.MATIN to UN, Moment.SOIR to Quantite.DEMI))))
        val r = Prises().generer(o, heures, mardi(7), identifiants())
        assertEquals(
            listOf(
                "22 Matin 08:00 levothyrox×1,ramipril×1",
                "22 Soir 19:30 ramipril×½",
                "23 Matin 08:00 levothyrox×1,ramipril×1",
                "23 Soir 19:30 ramipril×½",
            ),
            r.prises.resume(),
        )
        assertEquals(MARDI, r.prises.derniereGeneration)
    }
}

class GenerationSelonLeTraitementTest {
    private val heures = HeuresReglees()

    @Test
    fun `une prescription de certains jours n'est que dans les prises de ces jours, et un moment qui n'a qu'elle n'a pas de prise les autres jours`() {
        val o = Ordonnances(
            listOf(ordonnance(ligne("levothyrox", Moment.MATIN to UN), ligne("vitamine", Moment.MATIN to UN, Moment.SOIR to UN, rythme = Rythme.CertainsJours(setOf(DayOfWeek.WEDNESDAY))))),
        )
        val r = Prises().generer(o, heures, mardi(7), identifiants())
        assertEquals(
            listOf("22 Matin 08:00 levothyrox×1", "23 Matin 08:00 levothyrox×1,vitamine×1", "23 Soir 19:30 vitamine×1"),
            r.prises.resume(),
        )
    }

    @Test
    fun `les si besoin, les prescriptions retirées et les ordonnances en attente ou archivées ne font partie d'aucune prise`() {
        val retiree = ligne("retiree", Moment.MIDI to UN).copy(retireeLe = MARDI)
        val siBesoin = LigneOrdonnance(LigneId("doliprane"), "Doliprane", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(UN))
        val o = Ordonnances(
            listOf(
                ordonnance(ligne("ramipril", Moment.SOIR to UN), retiree, siBesoin),
                ordonnance(ligne("attente", Moment.MATIN to UN), statut = StatutOrdonnance.EN_ATTENTE, id = "o2"),
                ordonnance(ligne("archivee", Moment.MATIN to UN), statut = StatutOrdonnance.ARCHIVEE, id = "o3"),
            ),
        )
        val r = Prises().generer(o, heures, mardi(7), identifiants())
        assertEquals(listOf("22 Soir 19:30 ramipril×1", "23 Soir 19:30 ramipril×1"), r.prises.resume())
    }

    @Test
    fun `les heures alternatives valent les jours cochés`() {
        val o = Ordonnances(listOf(ordonnance(ligne("levothyrox", Moment.MATIN to UN))))
        val mercrediTard = HeuresReglees().avecAlternatives(true).avecJour(DayOfWeek.WEDNESDAY, true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!
        val r = Prises().generer(o, mercrediTard, mardi(7), identifiants())
        assertEquals(listOf("22 Matin 08:00 levothyrox×1", "23 Matin 10:00 levothyrox×1"), r.prises.resume())
    }

    @Test
    fun `à la première génération, une prise dont l'heure est déjà passée n'est pas créée`() {
        val o = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to UN, Moment.SOIR to UN))))
        val r = Prises().generer(o, heures, mardi(9), identifiants())
        assertEquals(listOf("22 Soir 19:30 ramipril×1", "23 Matin 08:00 ramipril×1", "23 Soir 19:30 ramipril×1"), r.prises.resume())
    }

    @Test
    fun `chaque prise créée et la génération elle-même sont des effets, et une seconde génération sans changement n'en rend aucun`() {
        val o = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.SOIR to UN))))
        val r = Prises().generer(o, heures, mardi(9), identifiants())
        assertEquals(
            listOf(
                Effet.PriseCreee(Prise(PriseId("p1"), MARDI, Moment.SOIR, LocalTime(19, 30), listOf(PrescriptionDePrise(LigneId("ramipril"), UN)))),
                Effet.PriseCreee(Prise(PriseId("p2"), MERCREDI, Moment.SOIR, LocalTime(19, 30), listOf(PrescriptionDePrise(LigneId("ramipril"), UN)))),
                Effet.PrisesGenerees(MARDI),
            ),
            r.effets,
        )
        val encore = r.prises.generer(o, heures, mardi(10), identifiants())
        assertEquals(r.prises, encore.prises)
        assertEquals(emptyList(), encore.effets)
    }
}

class RecalculTest {
    private val heures = HeuresReglees()
    private val ramiprilMatinEtSoir = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to UN, Moment.SOIR to UN))))

    /** Prises générées lundi soir : mardi et mercredi, matin et soir. */
    private fun generees() = Prises().generer(ramiprilMatinEtSoir, heures, le(LocalDate(2026, 12, 21), 22), identifiants()).prises
        .generer(ramiprilMatinEtSoir, heures, mardi(0, 1), identifiants()).prises

    @Test
    fun `un changement d'heure déplace les prises à venir, et une prise dont l'heure ancienne ou nouvelle est passée garde la sienne`() {
        val avancees = heures.avecHabituelle(Moment.SOIR, LocalTime(18, 0))!!.avecHabituelle(Moment.MATIN, LocalTime(7, 0))!!
        // mardi 7h30 : le matin (8h00) passerait à 7h00, déjà passée ; il garde 8h00
        val r = generees().generer(ramiprilMatinEtSoir, avancees, mardi(7, 30), identifiants())
        assertEquals(
            listOf("22 Matin 08:00 ramipril×1", "22 Soir 18:00 ramipril×1", "23 Matin 07:00 ramipril×1", "23 Soir 18:00 ramipril×1"),
            r.prises.resume(),
        )
        // mardi 9h00 : le matin (8h00) est en retard, il garde son heure même reculée à 10h00
        val reculees = heures.avecHabituelle(Moment.MATIN, LocalTime(10, 0))!!
        assertEquals("22 Matin 08:00 ramipril×1", generees().generer(ramiprilMatinEtSoir, reculees, mardi(9), identifiants()).prises.resume().first())
    }

    @Test
    fun `une prise en retard garde ses prescriptions, les prises à venir prennent la nouvelle posologie, une prise vide disparaît`() {
        val modifiee = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to Quantite.DEMI))))
        val r = generees().generer(modifiee, heures, mardi(8, 20), identifiants())
        assertEquals(listOf("22 Matin 08:00 ramipril×1", "23 Matin 08:00 ramipril×½"), r.prises.resume())
        val soirMardi = generees().du(MARDI).single { it.moment == Moment.SOIR }
        assertEquals(true, Effet.PriseSupprimee(soirMardi.id) in r.effets)
    }

    @Test
    fun `une nouvelle prescription commence à la prochaine prise dont l'heure n'est pas passée`() {
        val ajout = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to UN, Moment.SOIR to UN), ligne("kardegic", Moment.MATIN to UN, Moment.MIDI to UN))))
        val r = generees().generer(ajout, heures, mardi(13), identifiants())
        assertEquals(
            listOf(
                "22 Matin 08:00 ramipril×1",
                "22 Soir 19:30 ramipril×1",
                "23 Matin 08:00 ramipril×1,kardegic×1",
                "23 Midi 12:30 kardegic×1",
                "23 Soir 19:30 ramipril×1",
            ),
            r.prises.resume(),
        )
    }

    @Test
    fun `une prise réglée n'est jamais touchée, même notée avant l'heure`() {
        val prises = generees()
        val soir = prises.du(MARDI).single { it.moment == Moment.SOIR }
        val notee = prises.noter(soir.id, emptySet(), mardi(15)).prises
        val sansSoir = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to UN))))
        val r = notee.generer(sansSoir, heures.avecHabituelle(Moment.SOIR, LocalTime(20, 0))!!, mardi(16), identifiants())
        assertEquals(notee.prise(soir.id), r.prises.prise(soir.id))
        assertEquals(false, r.effets.any { it is Effet.PriseSupprimee && it.prise == soir.id })
    }

    @Test
    fun `les jours que la génération précédente n'a pas couverts sont rattrapés en prises manquées, créées après coup`() {
        // générées lundi 21 pour lundi et mardi ; l'appli revient jeudi 24 à 9h
        val jeudi = LocalDate(2026, 12, 24)
        val lundi = Prises().generer(ramiprilMatinEtSoir, heures, le(LocalDate(2026, 12, 21), 7), identifiants()).prises
        val r = lundi.generer(ramiprilMatinEtSoir, heures, le(jeudi, 9), identifiants())
        assertEquals(
            listOf(
                "21 Matin 08:00 ramipril×1", "21 Soir 19:30 ramipril×1",
                "22 Matin 08:00 ramipril×1", "22 Soir 19:30 ramipril×1",
                "23 Matin 08:00 ramipril×1", "23 Soir 19:30 ramipril×1",
                "24 Matin 08:00 ramipril×1", "24 Soir 19:30 ramipril×1",
                "25 Matin 08:00 ramipril×1", "25 Soir 19:30 ramipril×1",
            ),
            r.prises.resume(),
        )
        val creeesApresCoup = r.prises.liste.filter { it.creeeApresCoupLe != null }.map { "${it.date.dayOfMonth} ${it.moment.libelle}" }
        assertEquals(listOf("23 Matin", "23 Soir", "24 Matin"), creeesApresCoup)
        assertEquals(true, r.prises.liste.filter { it.creeeApresCoupLe != null }.all { it.statut(le(jeudi, 9)) == StatutPrise.MANQUEE })
        assertEquals(le(jeudi, 9), r.prises.liste.first { it.creeeApresCoupLe != null }.creeeApresCoupLe)
        assertEquals(jeudi, r.prises.derniereGeneration)
    }
}

private fun prise(id: String, moment: Moment, h: Int, m: Int = 0, date: LocalDate = MARDI, lignes: List<String> = listOf("ramipril", "kardegic")) =
    Prise(PriseId(id), date, moment, LocalTime(h, m), lignes.map { PrescriptionDePrise(LigneId(it), UN) })

class StatutTest {
    private val midi = prise("midi", Moment.MIDI, 12, 30)

    @Test
    fun `sans heure réelle, à venir jusqu'à 15 min après l'heure prévue, en retard jusqu'à 2 h, manquée ensuite`() {
        assertEquals(StatutPrise.A_VENIR, midi.statut(mardi(10)))
        assertEquals(StatutPrise.A_VENIR, midi.statut(mardi(12, 44)))
        assertEquals(StatutPrise.EN_RETARD, midi.statut(mardi(12, 45)))
        assertEquals(StatutPrise.EN_RETARD, midi.statut(mardi(14, 29)))
        assertEquals(StatutPrise.MANQUEE, midi.statut(mardi(14, 30)))
    }

    @Test
    fun `les minutes avant l'heure prévue se comptent par-dessus minuit`() {
        assertEquals(150, midi.minutesAvant(mardi(10)))
        assertEquals(510, prise("matin", Moment.MATIN, 8, date = MERCREDI).minutesAvant(mardi(23, 30)))
    }

    @Test
    fun `une prise créée après coup est manquée d'office`() {
        assertEquals(StatutPrise.MANQUEE, midi.copy(creeeApresCoupLe = mardi(9)).statut(mardi(10)))
    }

    @Test
    fun `notée, effectuée si tout est pris, en partie si une prescription manque, sautée si rien n'est pris`() {
        val prises = Prises(listOf(midi))
        val maintenant = mardi(13)
        assertEquals(StatutPrise.EFFECTUEE, prises.noter(midi.id, emptySet(), maintenant).prises.prise(midi.id)!!.statut(maintenant))
        assertEquals(StatutPrise.EFFECTUEE_EN_PARTIE, prises.noter(midi.id, setOf(LigneId("kardegic")), maintenant).prises.prise(midi.id)!!.statut(maintenant))
        assertEquals(StatutPrise.SAUTEE, prises.noter(midi.id, setOf(LigneId("kardegic"), LigneId("ramipril")), maintenant).prises.prise(midi.id)!!.statut(maintenant))
    }
}

class NoterTest {
    @Test
    fun `noter garde l'heure actuelle et l'état de chaque prescription, et rend la prise modifiée`() {
        val midi = prise("midi", Moment.MIDI, 12, 30)
        val r = Prises(listOf(midi)).noter(midi.id, setOf(LigneId("kardegic")), mardi(13))
        val notee = midi.copy(
            heureReelle = mardi(13),
            prescriptions = listOf(
                PrescriptionDePrise(LigneId("ramipril"), UN, EtatPrescription.PRISE),
                PrescriptionDePrise(LigneId("kardegic"), UN, EtatPrescription.NON_PRISE),
            ),
        )
        assertEquals(listOf(notee), r.prises.liste)
        assertEquals(listOf<Effet>(Effet.PriseModifiee(notee)), r.effets)
    }

    @Test
    fun `une prise à venir se note avant l'heure, une prise manquée ou déjà réglée ne se note pas depuis l'accueil`() {
        val soir = prise("soir", Moment.SOIR, 19, 30)
        val notee = Prises(listOf(soir)).noter(soir.id, emptySet(), mardi(15)).prises
        assertEquals(StatutPrise.EFFECTUEE, notee.prise(soir.id)!!.statut(mardi(15)))
        kotlin.test.assertFailsWith<IllegalStateException> { notee.noter(soir.id, emptySet(), mardi(16)) }
        kotlin.test.assertFailsWith<IllegalStateException> { Prises(listOf(soir)).noter(soir.id, emptySet(), mardi(21, 30)) }
    }
}

class PriseAAfficherTest {
    private val matin = prise("matin", Moment.MATIN, 8)
    private val midi = prise("midi", Moment.MIDI, 12, 30)
    private val soir = prise("soir", Moment.SOIR, 19, 30)
    private val jour = Prises(listOf(matin, midi, soir))

    private fun Prises.affichee(maintenant: LocalDateTime) = aAfficher(maintenant)?.id?.valeur

    @Test
    fun `avant la première heure, la première prise du jour`() {
        assertEquals("matin", jour.affichee(mardi(6)))
    }

    @Test
    fun `la plus ancienne prise arrivée ni réglée ni manquée passe avant une plus récente`() {
        val rapprochees = Prises(listOf(matin, prise("midi-tot", Moment.MIDI, 9)))
        assertEquals("matin", rapprochees.affichee(mardi(9, 30)))
    }

    @Test
    fun `une prise manquée quitte l'accueil, qui passe à la suivante`() {
        assertEquals("midi", jour.affichee(mardi(14, 0)))
        assertEquals("soir", jour.affichee(mardi(15, 0)))
    }

    @Test
    fun `quand toutes les prises du jour sont manquées, l'accueil n'en affiche aucune`() {
        assertEquals(null, jour.affichee(mardi(22)))
        assertEquals(null, Prises(listOf(matin)).affichee(mardi(11)))
    }

    @Test
    fun `une prise réglée reste affichée jusqu'à l'heure de la suivante`() {
        val notee = jour.noter(matin.id, emptySet(), mardi(8, 4)).prises
        assertEquals("matin", notee.affichee(mardi(10)))
        assertEquals("midi", notee.affichee(mardi(12, 30)))
    }

    @Test
    fun `une prise notée avant l'heure reste affichée, jusqu'à l'heure de la suivante`() {
        val r = jour.noter(matin.id, emptySet(), mardi(8)).prises.noter(midi.id, emptySet(), mardi(12, 30)).prises
            .noter(soir.id, emptySet(), mardi(15)).prises
        assertEquals("soir", r.affichee(mardi(16)))
        assertEquals("soir", r.affichee(mardi(23)))
    }

    @Test
    fun `la prise en retard de la veille passe avant celles du jour, et les prises de demain ne s'affichent pas`() {
        val coucherHier = prise("coucher-hier", Moment.COUCHER, 23, 30, date = LocalDate(2026, 12, 21))
        val demain = prise("demain", Moment.MATIN, 8, date = MERCREDI)
        assertEquals("coucher-hier", Prises(listOf(coucherHier, matin, demain)).affichee(mardi(0, 20)))
        assertEquals(null, Prises(listOf(demain)).affichee(mardi(9)))
    }

    @Test
    fun `une prise choisie dans la frise s'affiche tant qu'elle attend, même avant l'heure, sinon l'accueil reprend son ordre`() {
        assertEquals("soir", jour.aAfficher(mardi(13), choisie = soir.id)?.id?.valeur)
        assertEquals("matin", jour.aAfficher(mardi(9), choisie = matin.id)?.id?.valeur)
        val soirNote = jour.noter(soir.id, emptySet(), mardi(13)).prises
        assertEquals("midi", soirNote.aAfficher(mardi(13), choisie = soir.id)?.id?.valeur)
        assertEquals("midi", jour.aAfficher(mardi(14), choisie = matin.id)?.id?.valeur)
    }

    @Test
    fun `la suivante en attente est la plus ancienne autre prise arrivée ni réglée ni manquée, jamais une prise à venir`() {
        val rapprochees = Prises(listOf(matin, prise("midi-tot", Moment.MIDI, 9), soir))
        assertEquals("midi-tot", rapprochees.suivanteEnAttente(matin.id, mardi(9, 30))?.id?.valeur)
        assertEquals("matin", rapprochees.suivanteEnAttente(soir.id, mardi(9, 30))?.id?.valeur)
        assertEquals(null, jour.suivanteEnAttente(matin.id, mardi(8, 10)))
        assertEquals(null, jour.suivanteEnAttente(midi.id, mardi(10, 30)))
    }
}

class FenetreDeModificationTest {
    private val midi = prise("midi", Moment.MIDI, 12, 30)

    @Test
    fun `une prise planifiée reste modifiable jusqu'à 24 h après son heure prévue, puis elle est figée`() {
        assertEquals(le(MERCREDI, 12, 30), midi.modifiableJusqua)
        assertEquals(true, midi.estModifiable(le(MERCREDI, 12, 29)))
        assertEquals(false, midi.estModifiable(le(MERCREDI, 12, 30)))
    }

    @Test
    fun `une prise créée après coup reste modifiable 24 h après sa création, et non après son heure prévue`() {
        val rattrapee = midi.copy(creeeApresCoupLe = le(MERCREDI, 9))
        assertEquals(le(LocalDate(2026, 12, 24), 9), rattrapee.modifiableJusqua)
        assertEquals(true, rattrapee.estModifiable(le(LocalDate(2026, 12, 24), 8, 59)))
        assertEquals(false, rattrapee.estModifiable(le(LocalDate(2026, 12, 24), 9)))
    }
}

class RattrapageTest {
    private val heures = HeuresReglees()
    private val ramiprilMatinEtSoir = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to UN, Moment.SOIR to UN))))
    private val lundi = LocalDate(2026, 12, 21)

    /** Générées lundi à 7h, pour lundi et mardi ; puis le téléphone s'éteint. */
    private fun genereesLundi() = Prises().generer(ramiprilMatinEtSoir, heures, le(lundi, 7), identifiants()).prises

    @Test
    fun `un jour sans génération est rattrapé, ses prises passées sont créées après coup, manquées et à annoncer`() {
        val r = genereesLundi().generer(ramiprilMatinEtSoir, heures, le(MERCREDI, 9), identifiants())
        val rattrapees = r.prises.liste.filter { it.creeeApresCoupLe != null }
        assertEquals(listOf("23 Matin"), rattrapees.map { "${it.date.dayOfMonth} ${it.moment.libelle}" })
        assertEquals(StatutPrise.MANQUEE, rattrapees.single().statut(le(MERCREDI, 9)))
        assertEquals(1, r.prises.aAnnoncer)
        assertEquals(true, Effet.PrisesAAnnoncer(1) in r.effets)
    }

    @Test
    fun `une prise créée à temps dont l'heure passe pendant que le téléphone est éteint n'est pas créée après coup`() {
        val r = genereesLundi().generer(ramiprilMatinEtSoir, heures, le(MARDI, 21), identifiants())
        val matinMardi = r.prises.du(MARDI).single { it.moment == Moment.MATIN }
        assertEquals(null, matinMardi.creeeApresCoupLe)
        assertEquals(StatutPrise.MANQUEE, matinMardi.statut(le(MARDI, 21)))
        assertEquals(0, r.prises.aAnnoncer)
        assertEquals(false, r.effets.any { it is Effet.PrisesAAnnoncer })
    }

    @Test
    fun `les prises rattrapées s'ajoutent à celles pas encore annoncées, et l'annonce faite les remet à zéro`() {
        val mercredi = genereesLundi().generer(ramiprilMatinEtSoir, heures, le(MERCREDI, 9), identifiants()).prises
        // l'accueil n'a pas annoncé mercredi ; le téléphone se rallume vendredi à 9h : jeudi était couvert, vendredi matin est rattrapé
        val vendredi = mercredi.generer(ramiprilMatinEtSoir, heures, le(LocalDate(2026, 12, 25), 9), identifiants())
        assertEquals(2, vendredi.prises.aAnnoncer)
        assertEquals(true, Effet.PrisesAAnnoncer(2) in vendredi.effets)
        val annoncee = vendredi.prises.annonceFaite()
        assertEquals(0, annoncee.prises.aAnnoncer)
        assertEquals(listOf<Effet>(Effet.PrisesAAnnoncer(0)), annoncee.effets)
        assertEquals(emptyList(), annoncee.prises.annonceFaite().effets)
    }
}

class JourModifiableTest {
    private val heures = HeuresReglees()
    private val ramiprilMatinEtSoir = Ordonnances(listOf(ordonnance(ligne("ramipril", Moment.MATIN to UN, Moment.SOIR to UN))))
    private val lundi = LocalDate(2026, 12, 21)
    private val vendredi = LocalDate(2026, 12, 25)

    @Test
    fun `la veille a une prise modifiable tant que sa dernière prise n'a pas 24 h, puis elle est figée`() {
        val prises = Prises().generer(ramiprilMatinEtSoir, heures, le(lundi, 7), identifiants()).prises
        // lundi soir 19h30 : modifiable jusqu'à mardi 19h30
        assertEquals(true, prises.aUnePriseModifiableLe(lundi, mardi(19, 29)))
        assertEquals(false, prises.aUnePriseModifiableLe(lundi, mardi(19, 30)))
    }

    @Test
    fun `un jour sans prise n'a pas de prise modifiable`() {
        val prises = Prises().generer(ramiprilMatinEtSoir, heures, mardi(7), identifiants()).prises
        assertEquals(false, prises.aUnePriseModifiableLe(lundi, mardi(7)))
    }

    @Test
    fun `après un rattrapage sur plusieurs jours, les jours rattrapés restent modifiables, pas ceux d'avant`() {
        // générées lundi pour lundi et mardi, téléphone éteint jusqu'à vendredi 9h : mercredi et jeudi sont rattrapés
        val prises = Prises().generer(ramiprilMatinEtSoir, heures, le(lundi, 7), identifiants()).prises
            .generer(ramiprilMatinEtSoir, heures, le(vendredi, 9), identifiants()).prises
        val maintenant = le(vendredi, 9, 5)
        assertEquals(true, prises.aUnePriseModifiableLe(LocalDate(2026, 12, 24), maintenant))
        assertEquals(true, prises.aUnePriseModifiableLe(MERCREDI, maintenant))
        assertEquals(false, prises.aUnePriseModifiableLe(MARDI, maintenant))
    }
}
