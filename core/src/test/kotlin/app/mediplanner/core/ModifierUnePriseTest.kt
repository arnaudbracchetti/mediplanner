package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MARDI = LocalDate(2026, 12, 22)
private fun mardi(h: Int, m: Int = 0) = LocalDateTime(MARDI, LocalTime(h, m))
private val RAMIPRIL = LigneId("ramipril")
private val KARDEGIC = LigneId("kardegic")
private val PRODUIT_RAMIPRIL = ProduitId("3400930000038")
private val PRODUIT_KARDEGIC = ProduitId("3400930000045")

private val MIDI = Prise(
    PriseId("midi"), MARDI, Moment.MIDI, LocalTime(12, 30),
    listOf(PrescriptionDePrise(RAMIPRIL, Quantite.unites(1)), PrescriptionDePrise(KARDEGIC, Quantite.unites(1))),
)
private val TOUT = setOf(RAMIPRIL, KARDEGIC)

private fun boite(id: String, ligne: LigneId, produit: ProduitId, restantes: Int) =
    Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

private val STOCK = Stock(
    emptyList(),
    listOf(Equivalence(PRODUIT_RAMIPRIL, RAMIPRIL, Quantite.unites(1)), Equivalence(PRODUIT_KARDEGIC, KARDEGIC, Quantite.unites(1))),
    listOf(boite("r", RAMIPRIL, PRODUIT_RAMIPRIL, 10), boite("k", KARDEGIC, PRODUIT_KARDEGIC, 10)),
)

/** Enchaîne les commandes sur le midi, en tenant le stock et le journal comme le fait la base. */
private class Banc(var prises: Prises = Prises(listOf(MIDI)), var stock: Stock = STOCK) : Identifiants {
    val journal = mutableListOf<Mouvement>()
    private var m = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = error("inutile")

    val midi get() = prises.prise(MIDI.id)!!
    val unites get() = stock.stockLigne(RAMIPRIL) to stock.stockLigne(KARDEGIC)

    private fun appliquer(r: ResultatPrises): List<Effet> {
        prises = r.prises
        stock = r.stock!!
        journal += r.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
        return r.effets
    }

    fun noter(nonPrises: Set<LigneId>, a: LocalDateTime) = appliquer(prises.noter(MIDI.id, nonPrises, stock, a, this))
    fun modifier(nonPrises: Set<LigneId>, heure: LocalDateTime, a: LocalDateTime, ordonnances: Ordonnances = Ordonnances(emptyList())) =
        appliquer(prises.modifier(MIDI.id, nonPrises, heure, ordonnances, journal, stock, a, this))
    fun annuler(a: LocalDateTime) = appliquer(prises.annuler(MIDI.id, journal, stock, a, this))
}

private fun unites(r: Int, k: Int) = Quantite.unites(r) to Quantite.unites(k)

class ModifierUnePriseTest {
    @Test
    fun `décocher une prescription rend ses unités, la recocher les reprend, et seul le dernier état est gardé`() {
        val b = Banc()
        b.noter(emptySet(), mardi(13))
        assertEquals(unites(9, 9), b.unites)

        b.modifier(setOf(KARDEGIC), mardi(12, 50), mardi(14))
        assertEquals(unites(9, 10), b.unites)
        assertEquals(StatutPrise.EFFECTUEE_EN_PARTIE, b.midi.statut(mardi(14)))
        assertEquals(mardi(12, 50), b.midi.heureReelle)

        b.modifier(emptySet(), mardi(12, 50), mardi(14))
        assertEquals(unites(9, 9), b.unites)
        assertEquals(StatutPrise.EFFECTUEE, b.midi.statut(mardi(14)))
        assertEquals(1, b.prises.liste.size)
    }

    @Test
    fun `changer seulement l'heure ne touche pas au stock, et ne rien changer n'écrit rien`() {
        val b = Banc()
        b.noter(emptySet(), mardi(13))
        assertEquals(listOf<Effet>(Effet.PriseModifiee(b.midi.copy(heureReelle = mardi(12, 40)))), b.modifier(emptySet(), mardi(12, 40), mardi(14)))
        assertEquals(emptyList(), b.modifier(emptySet(), mardi(12, 40), mardi(14)))
        assertEquals(unites(9, 9), b.unites)
    }

    @Test
    fun `tout décocher sur une prise effectuée la rend sautée`() {
        val b = Banc()
        b.noter(emptySet(), mardi(13))
        b.modifier(TOUT, mardi(13), mardi(14))
        assertEquals(StatutPrise.SAUTEE, b.midi.statut(mardi(14)))
        assertEquals(unites(10, 10), b.unites)
    }

    @Test
    fun `une prise manquée se note après coup, et reste manquée si rien n'est coché`() {
        val b = Banc()
        assertEquals(emptyList(), b.modifier(TOUT, mardi(12, 30), mardi(15)))
        assertEquals(StatutPrise.MANQUEE, b.midi.statut(mardi(15)))

        b.modifier(setOf(RAMIPRIL), mardi(12, 30), mardi(15))
        assertEquals(StatutPrise.EFFECTUEE_EN_PARTIE, b.midi.statut(mardi(15)))
        assertEquals(unites(10, 9), b.unites)
    }

    @Test
    fun `après un renouvellement, corriger la prise décompte les boîtes passées aux lignes reprises`() {
        fun ligne(id: LigneId, reprend: LigneId? = null) =
            LigneOrdonnance(id, id.valeur, UniteLigne.COMPRIME, Posologie.de(Moment.MIDI to Quantite.unites(1)), reprend = reprend)
        fun ordonnance(id: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) =
            Ordonnance(OrdonnanceId(id), LocalDate(2026, 12, 1), "Dr Martin", Nature.Ponctuelle(null), statut, lignes.toList())
        val reprises = mapOf(RAMIPRIL to LigneId("ramipril2"), KARDEGIC to LigneId("kardegic2"))
        val renouvelees = Ordonnances(
            listOf(
                ordonnance("o1", StatutOrdonnance.ARCHIVEE, ligne(RAMIPRIL), ligne(KARDEGIC)),
                ordonnance("o2", StatutOrdonnance.ACTIVE, *reprises.map { (avant, apres) -> ligne(apres, reprend = avant) }.toTypedArray()),
            ),
        )
        val b = Banc()
        b.noter(emptySet(), mardi(13))
        b.stock = b.stock.copy(
            equivalences = b.stock.equivalences + b.stock.equivalences.map { it.copy(ligne = reprises.getValue(it.ligne)) },
            boites = b.stock.boites.map { it.copy(ligne = reprises.getValue(it.ligne!!)) },
        )

        b.modifier(setOf(KARDEGIC), mardi(13), mardi(14), renouvelees)
        assertEquals(listOf(9, 10).map { Quantite.unites(it) }, reprises.values.map { b.stock.stockLigne(it) })
        // l'historique reste sur les lignes de l'ordonnance archivée
        assertEquals(listOf(RAMIPRIL, KARDEGIC), b.midi.prescriptions.map { it.ligne })
    }

    @Test
    fun `une prise sautée reste telle quelle si rien n'est coché`() {
        val b = Banc()
        b.noter(TOUT, mardi(13))
        assertEquals(emptyList(), b.modifier(TOUT, mardi(12, 30), mardi(14)))
        assertEquals(mardi(13), b.midi.heureReelle)
    }

    @Test
    fun `l'heure réelle va du début du jour de la prise à maintenant`() {
        val b = Banc()
        b.noter(emptySet(), mardi(13))
        assertFailsWith<IllegalStateException> { b.modifier(emptySet(), mardi(14, 1), mardi(14)) }
        assertFailsWith<IllegalStateException> { b.modifier(emptySet(), LocalDateTime(2026, 12, 21, 23, 59), mardi(14)) }
        b.modifier(emptySet(), mardi(14), mardi(14))
        b.modifier(emptySet(), mardi(0), mardi(14))
        assertEquals(mardi(0), b.midi.heureReelle)
    }

    @Test
    fun `24 h après l'heure prévue, la prise ne se modifie ni ne s'annule plus`() {
        val mercredi = LocalDateTime(2026, 12, 23, 12, 30)
        val b = Banc()
        b.noter(emptySet(), mardi(13))
        assertFailsWith<IllegalStateException> { b.modifier(TOUT, mardi(13), mercredi) }
        assertFailsWith<IllegalStateException> { b.annuler(mercredi) }
        b.annuler(LocalDateTime(2026, 12, 23, 12, 29))
    }

    @Test
    fun `une prise créée après coup se modifie 24 h après sa création, bien après son heure prévue`() {
        val vendredi = LocalDateTime(2026, 12, 25, 9, 0)
        val b = Banc(Prises(listOf(MIDI.copy(creeeApresCoupLe = vendredi))))
        b.modifier(emptySet(), mardi(12, 30), LocalDateTime(2026, 12, 26, 8, 59))
        assertEquals(StatutPrise.EFFECTUEE, b.midi.statut(vendredi))
        b.annuler(LocalDateTime(2026, 12, 26, 8, 59))
        assertEquals(StatutPrise.MANQUEE, b.midi.statut(vendredi))
        assertFailsWith<IllegalStateException> { b.modifier(emptySet(), mardi(12, 30), LocalDateTime(2026, 12, 26, 9, 0)) }
    }

    @Test
    fun `annuler rend les unités et la prise redevient à venir, en retard ou manquée selon l'heure`() {
        for ((h, statut) in listOf(mardi(12) to StatutPrise.A_VENIR, mardi(13) to StatutPrise.EN_RETARD, mardi(15) to StatutPrise.MANQUEE)) {
            val b = Banc()
            b.noter(setOf(KARDEGIC), mardi(12))
            b.annuler(h)
            assertEquals(MIDI, b.midi)
            assertEquals(statut, b.midi.statut(h))
            assertEquals(unites(10, 10), b.unites)
        }
    }

    @Test
    fun `une prise en attente ne se modifie pas, une prise pas réglée ne s'annule pas`() {
        assertFailsWith<IllegalStateException> { Banc().modifier(emptySet(), mardi(12, 30), mardi(13)) }
        assertFailsWith<IllegalStateException> { Banc().annuler(mardi(15)) }
    }
}

class BrouillonPriseTest {
    private val effectuee = MIDI.copy(
        heureReelle = LocalDateTime(2026, 12, 22, 13, 3, 27),
        prescriptions = listOf(MIDI.prescriptions[0].copy(etat = EtatPrescription.PRISE), MIDI.prescriptions[1].copy(etat = EtatPrescription.NON_PRISE)),
    )

    @Test
    fun `une prise effectuée s'ouvre avec son heure et ce qui a été pris`() {
        val b = BrouillonPrise.de(effectuee, mardi(14))
        assertEquals(effectuee.heureReelle, b.heure)
        assertEquals(setOf(KARDEGIC), b.nonPrises)
        assertEquals(TOUT, b.basculer(RAMIPRIL).nonPrises)
        assertEquals(emptySet(), b.basculer(KARDEGIC).nonPrises)
    }

    @Test
    fun `une prise manquée ou sautée s'ouvre tout décoché, à l'heure prévue`() {
        val sautee = MIDI.copy(heureReelle = mardi(13), prescriptions = MIDI.prescriptions.map { it.copy(etat = EtatPrescription.NON_PRISE) })
        for (p in listOf(MIDI, sautee)) {
            val b = BrouillonPrise.de(p, mardi(15))
            assertEquals(mardi(12, 30), b.heure)
            assertEquals(TOUT, b.nonPrises)
        }
        // sautée avant son heure : jamais dans le futur
        assertEquals(mardi(11), BrouillonPrise.de(sautee.copy(heureReelle = mardi(10)), mardi(11)).heure)
    }

    @Test
    fun `l'heure se règle par pas de 5 min, jusqu'à maintenant et pas après`() {
        val b = BrouillonPrise.de(effectuee, mardi(13, 10))
        assertEquals(mardi(12, 58), b.plusTot().heure)
        assertEquals(mardi(13, 8), b.plusTard(mardi(13, 10)).heure)
        val dernier = b.plusTard(mardi(13, 10)).plusTard(mardi(13, 10))
        assertEquals(mardi(13, 10), dernier.heure)
        assertTrue(b.peutPlusTard(mardi(13, 10)))
        assertFalse(dernier.peutPlusTard(mardi(13, 10)))
        // la même minute, quelques secondes plus tard : c'est déjà maintenant
        assertFalse(b.peutPlusTard(LocalDateTime(2026, 12, 22, 13, 3, 50)))
    }

    @Test
    fun `l'heure ne descend pas sous le début du jour de la prise, et passe minuit vers l'avant`() {
        val b = BrouillonPrise(MIDI, mardi(0, 3), emptySet())
        assertEquals(mardi(0), b.plusTot().heure)
        assertFalse(b.plusTot().peutPlusTot)
        val mercredi = LocalDateTime(2026, 12, 23, 0, 40)
        assertEquals(LocalDateTime(2026, 12, 23, 0, 3), BrouillonPrise(MIDI, mardi(23, 58), emptySet()).plusTard(mercredi).heure)
    }
}
