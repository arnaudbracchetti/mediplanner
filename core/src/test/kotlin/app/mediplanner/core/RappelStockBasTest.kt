package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val MATIN = HeuresReglees()

private val ORDONNANCE = Ordonnance(
    OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, emptyList(),
)

/** La situation de la ligne [id], en stock bas ou non, avec sa couverture en jours. */
private fun situation(id: String, couverture: Int = 3, bas: Boolean = true) = SituationStock(
    LigneOrdonnance(LigneId(id), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), Rythme.TousLesJours),
    ORDONNANCE, Quantite.unites(couverture), couverture, 7, null, Quantite.unites(30), sansBoite = false, enStockBas = bas,
)

/** Le 19 décembre 2026 à [heure]:[minute], ou [jour] décembre. */
private fun le(jour: Int, heure: Int, minute: Int = 0) = LocalDateTime(2026, 12, jour, heure, minute)

class RappelStockBasTest {
    @Test
    fun `une prescription qui passe en stock bas l'après-midi est signalée le lendemain à l'heure du matin`() {
        val rappel = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))

        assertEquals(le(20, 8), rappel.prochaine?.quand)
        assertEquals(listOf("l1"), rappel.prochaine?.prescriptions?.map { it.ligne.id.valeur })
    }

    @Test
    fun `sans prescription en stock bas, aucune notification n'est prévue`() {
        val rappel = rappelStockBas(listOf(situation("l1", couverture = 20, bas = false)), MemoireRappelStockBas(), MATIN, le(19, 15))

        assertNull(rappel.prochaine)
    }

    @Test
    fun `tant qu'une prescription reste en stock bas, la notification revient tous les deux jours`() {
        val basses = listOf(situation("l1"))
        val premiere = rappelStockBas(basses, MemoireRappelStockBas(), MATIN, le(19, 15))

        val apres = rappelStockBas(basses, premiere.memoire.apresNotification(le(20, 8)), MATIN, le(20, 8))

        assertEquals(le(22, 8), apres.prochaine?.quand)
    }

    @Test
    fun `une nouvelle prescription en stock bas relance le compteur de deux jours`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))
        val notifiee = premiere.memoire.apresNotification(le(20, 8))

        val relance = rappelStockBas(listOf(situation("l1"), situation("l2")), notifiee, MATIN, le(20, 10))
        val ensuite = rappelStockBas(listOf(situation("l1"), situation("l2")), relance.memoire.apresNotification(le(21, 8)), MATIN, le(21, 8))

        assertEquals(le(21, 8), relance.prochaine?.quand)
        assertEquals(listOf("l1", "l2"), relance.prochaine?.prescriptions?.map { it.ligne.id.valeur })
        assertEquals(le(23, 8), ensuite.prochaine?.quand)
    }

    @Test
    fun `jamais deux notifications le même jour, même quand l'heure du matin a changé`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))
        val notifiee = premiere.memoire.apresNotification(le(20, 8))

        val rappel = rappelStockBas(listOf(situation("l1"), situation("l2")), notifiee, HeuresReglees().avecHabituelle(Moment.MATIN, LocalTime(10, 0))!!, le(20, 9))

        assertEquals(le(21, 10), rappel.prochaine?.quand)
    }

    @Test
    fun `une notification du jour qui n'a pas pu partir à l'heure part dès la prochaine évaluation`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))

        // téléphone éteint le 20 au matin, rallumé à 10 h
        val rappel = rappelStockBas(listOf(situation("l1")), premiere.memoire, MATIN, le(20, 10))

        assertEquals(le(20, 10), rappel.prochaine?.quand)
    }

    @Test
    fun `une notification en retard depuis la veille ou plus attend le matin suivant, jamais le soir`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))

        // rappels coupés le 19, remis le 23 à 23 h
        val rappel = rappelStockBas(listOf(situation("l1")), premiere.memoire, MATIN, le(23, 23))

        assertEquals(le(24, 8), rappel.prochaine?.quand)
    }

    @Test
    fun `quand l'alarme sonne, la notification due est à montrer, et la suivante est prévue deux jours plus tard`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))

        val alarme = alarmeStockBas(listOf(situation("l1")), premiere.memoire, MATIN, le(20, 8))

        assertEquals(listOf("l1"), alarme.aMontrer?.prescriptions?.map { it.ligne.id.valeur })
        assertEquals(le(20, 8), alarme.rappel.memoire.derniereNotification)
        assertEquals(le(22, 8), alarme.rappel.prochaine?.quand)
    }

    @Test
    fun `l'alarme d'une notification reportée au matin suivant la montre bien`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))
        val reportee = rappelStockBas(listOf(situation("l1")), premiere.memoire, MATIN, le(23, 23))

        val alarme = alarmeStockBas(listOf(situation("l1")), reportee.memoire, MATIN, le(24, 8))

        assertEquals(listOf("l1"), alarme.aMontrer?.prescriptions?.map { it.ligne.id.valeur })
        assertEquals(le(26, 8), alarme.rappel.prochaine?.quand)
    }

    @Test
    fun `une alarme qui sonne avant l'heure, ou rappels coupés, ne montre rien`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))

        assertNull(alarmeStockBas(listOf(situation("l1")), premiere.memoire, MATIN, le(20, 7)).aMontrer)
        assertNull(alarmeStockBas(listOf(situation("l1")), premiere.memoire, MATIN, le(20, 8), actifs = false).aMontrer)
    }

    @Test
    fun `rappels coupés dans les réglages, aucune notification n'est prévue`() {
        val rappel = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15), actifs = false)

        assertNull(rappel.prochaine)
    }

    @Test
    fun `une prescription qui sort du stock bas puis y revient y passe à nouveau`() {
        val premiere = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), MATIN, le(19, 15))
        val notifiee = premiere.memoire.apresNotification(le(20, 8))
        // boîte entrée le 20 à 9 h, puis ajustement le 21 à 7 h qui la remet sous le seuil
        val sortie = rappelStockBas(listOf(situation("l1", couverture = 20, bas = false)), notifiee, MATIN, le(20, 9))

        val retour = rappelStockBas(listOf(situation("l1")), sortie.memoire, MATIN, le(21, 7))

        assertNull(sortie.prochaine)
        assertEquals(le(21, 8), retour.prochaine?.quand)
    }

    @Test
    fun `le matin d'un jour aux heures alternatives, la notification part à l'heure du matin de ce jour-là`() {
        // samedi et dimanche, le matin est à 10 h
        val weekEnd = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!

        val vendredi = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), weekEnd, le(18, 15))
        val samedi = rappelStockBas(listOf(situation("l1")), vendredi.memoire.apresNotification(le(19, 10)), weekEnd, le(19, 10))
        val lundi = rappelStockBas(listOf(situation("l1")), samedi.memoire.apresNotification(le(21, 8)), weekEnd, le(21, 8))

        assertEquals(le(19, 10), vendredi.prochaine?.quand)
        assertEquals(le(21, 8), samedi.prochaine?.quand)
        assertEquals(le(23, 8), lundi.prochaine?.quand)
    }

    @Test
    fun `à 9 h un samedi où le matin est à 10 h, une prescription qui passe en stock bas est signalée le jour même`() {
        val weekEnd = HeuresReglees().avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(10, 0))!!

        val rappel = rappelStockBas(listOf(situation("l1")), MemoireRappelStockBas(), weekEnd, le(19, 9))

        assertEquals(le(19, 10), rappel.prochaine?.quand)
    }
}
