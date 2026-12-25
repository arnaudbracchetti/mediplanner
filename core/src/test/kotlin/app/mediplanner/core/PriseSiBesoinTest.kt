package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val MARDI = LocalDate(2026, 12, 22)
private fun mardi(h: Int, m: Int = 0) = LocalDateTime(MARDI, LocalTime(h, m))
private fun mercredi(h: Int, m: Int = 0) = LocalDateTime(LocalDate(2026, 12, 23), LocalTime(h, m))

private val DOLIPRANE = LigneOrdonnance(LigneId("doliprane"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)))
private val SPASFON = LigneOrdonnance(LigneId("spasfon"), "Spasfon 80 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(2)))
private val RAMIPRIL = LigneOrdonnance(LigneId("ramipril"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))
private val PRODUIT = ProduitId("3400930000038")

private fun ordonnance(id: String, vararg lignes: LigneOrdonnance, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE) =
    Ordonnance(OrdonnanceId(id), LocalDate(2026, 12, 1), "Dr Martin", Nature.Ponctuelle(null), statut, lignes.toList())

private val ORDONNANCES = Ordonnances(listOf(ordonnance("o1", DOLIPRANE, SPASFON, RAMIPRIL)))

private fun stock(restantes: Int) = Stock(
    emptyList(),
    listOf(Equivalence(PRODUIT, DOLIPRANE.id, Quantite.unites(1))),
    listOf(
        Boite(BoiteId("d"), PRODUIT, DOLIPRANE.id, Quantite.unites(8), Quantite.unites(restantes), if (restantes == 0) StatutBoite.VIDE else StatutBoite.ENTAMEE, LocalDate(2026, 12, 1)),
    ),
)

/** Enchaîne les commandes sur les prises « si besoin », en tenant le stock et le journal comme le fait la base. */
private class BancSiBesoin(var stock: Stock = stock(8), var prises: Prises = Prises()) : Identifiants, IdentifiantsDePrises {
    val journal = mutableListOf<Mouvement>()
    private var n = 0
    override fun ordonnance() = error("inutile")
    override fun ligne() = error("inutile")
    override fun boite() = error("inutile")
    override fun mouvement() = MouvementId("m${++n}")
    override fun produit() = error("inutile")
    override fun prise() = PriseId("p${++n}")

    val restantes get() = stock.stockLigne(DOLIPRANE.id)

    private fun appliquer(r: ResultatPrises): List<Effet> {
        prises = r.prises
        stock = r.stock!!
        journal += r.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
        return r.effets
    }

    fun declarer(a: LocalDateTime, vararg doses: Pair<LigneId, Quantite>, ordonnances: Ordonnances = ORDONNANCES): PriseDeclaree {
        val avant = prises.declarees.map { it.id }.toSet()
        appliquer(prises.declarer(doses.toMap(), ordonnances, stock, a, this, this))
        return prises.declarees.single { it.id !in avant }
    }

    fun modifier(id: PriseId, heure: LocalDateTime, a: LocalDateTime, vararg doses: Pair<LigneId, Quantite>, ordonnances: Ordonnances = ORDONNANCES) =
        appliquer(prises.modifierDeclaree(id, doses.toMap(), heure, ordonnances, journal, stock, a, this))

    fun annuler(id: PriseId, a: LocalDateTime) = appliquer(prises.annulerDeclaree(id, journal, stock, a, this))
}

class PriseSiBesoinTest {
    private val un = Quantite.unites(1)
    private val deux = Quantite.unites(2)

    @Test
    fun `seules les prescriptions « si besoin » des ordonnances actives se proposent`() {
        val o = Ordonnances(
            listOf(
                ordonnance("active", DOLIPRANE, RAMIPRIL, SPASFON.copy(retireeLe = MARDI)),
                ordonnance("attente", SPASFON.copy(id = LigneId("s2")), statut = StatutOrdonnance.EN_ATTENTE),
                ordonnance("archivee", SPASFON.copy(id = LigneId("s3")), statut = StatutOrdonnance.ARCHIVEE),
            ),
        )
        assertEquals(listOf(DOLIPRANE), o.siBesoin)
    }

    @Test
    fun `déclarer garde l'heure réelle et la dose prise de chaque prescription, et décompte les boîtes avec le lien vers la prise`() {
        val b = BancSiBesoin()
        val prise = b.declarer(mardi(14, 10), DOLIPRANE.id to Quantite.parse("1,5"), SPASFON.id to deux)

        assertEquals(mardi(14, 10), prise.heureReelle)
        assertEquals(
            listOf(DOLIPRANE.id to Quantite.parse("1,5"), SPASFON.id to deux),
            prise.prescriptions.map { it.ligne to it.dose },
        )
        assertEquals(Quantite.parse("6,5"), b.restantes)
        assertEquals(listOf(prise.id), b.journal.map { it.prise })
    }

    @Test
    fun `des boîtes vides ou absentes ne bloquent pas la prise, et le stock reste à zéro`() {
        val b = BancSiBesoin(stock(0))
        b.declarer(mardi(14), DOLIPRANE.id to un, SPASFON.id to deux)
        assertEquals(1, b.prises.declarees.size)
        assertEquals(Quantite.ZERO, b.restantes)
        assertEquals(emptyList(), b.journal)
    }

    @Test
    fun `on peut en noter autant qu'on veut le même jour, même avant la fin du délai entre deux prises`() {
        val b = BancSiBesoin()
        val espacees = Ordonnances(listOf(ordonnance("o1", DOLIPRANE.copy(rythme = Rythme.SiBesoin(un, DelaiEntrePrises(6))))))
        repeat(6) { b.declarer(mardi(14, it), DOLIPRANE.id to un, ordonnances = espacees) }
        assertEquals(6, b.prises.declareesLe(MARDI).size)
        assertEquals(deux, b.restantes)
    }

    @Test
    fun `une prise sans prescription, une dose nulle ou une prescription planifiée se refusent`() {
        val b = BancSiBesoin()
        assertFailsWith<IllegalStateException> { b.declarer(mardi(14)) }
        assertFailsWith<IllegalStateException> { b.declarer(mardi(14), DOLIPRANE.id to Quantite.ZERO) }
        assertFailsWith<IllegalStateException> { b.declarer(mardi(14), RAMIPRIL.id to un) }
    }

    @Test
    fun `une prise « si besoin » ne passe jamais sur l'accueil et n'a ni rappel ni alarme`() {
        val b = BancSiBesoin()
        b.declarer(mardi(14), DOLIPRANE.id to un)
        assertNull(b.prises.aAfficher(mardi(14, 45)))
        assertEquals(emptyList(), b.prises.liste.enAlarme(mardi(14, 45)))
    }

    @Test
    fun `la génération et les commandes sur les prises planifiées gardent les prises « si besoin »`() {
        val b = BancSiBesoin()
        val prise = b.declarer(mardi(7), DOLIPRANE.id to un)
        val generees = b.prises.generer(ORDONNANCES, HeuresReglees(), mardi(7, 30), b).prises
        assertEquals(listOf(prise), generees.declarees)
        val matin = generees.du(MARDI).single()
        assertEquals(listOf(prise), generees.noter(matin.id, emptySet(), b.stock, mardi(8), b).prises.declarees)
    }

    @Test
    fun `modifier la dose rend les unités puis décompte la nouvelle dose, modifier l'heure seule ne touche pas au stock`() {
        val b = BancSiBesoin()
        val id = b.declarer(mardi(14), DOLIPRANE.id to deux).id
        assertEquals(Quantite.unites(6), b.restantes)

        val effets = b.modifier(id, mardi(13, 30), mardi(15), DOLIPRANE.id to deux)
        assertEquals(1, effets.size)
        assertEquals(mardi(13, 30), b.prises.declaree(id)!!.heureReelle)

        b.modifier(id, mardi(13, 30), mardi(15), DOLIPRANE.id to un)
        assertEquals(Quantite.unites(7), b.restantes)
        assertEquals(un, b.prises.declaree(id)!!.prescriptions.single().dose)

        assertEquals(emptyList(), b.modifier(id, mardi(13, 30), mardi(15), DOLIPRANE.id to un))
    }

    @Test
    fun `l'heure va du début de la veille de la prise à maintenant, et aucune prescription ne se retire`() {
        val b = BancSiBesoin()
        val id = b.declarer(mardi(14), DOLIPRANE.id to un, SPASFON.id to deux).id
        val doses = arrayOf(DOLIPRANE.id to un, SPASFON.id to deux)
        assertFailsWith<IllegalStateException> { b.modifier(id, mardi(15, 1), mardi(15), *doses) }
        assertFailsWith<IllegalStateException> { b.modifier(id, LocalDateTime(2026, 12, 20, 23, 59), mardi(15), *doses) }
        assertFailsWith<IllegalStateException> { b.modifier(id, mardi(14), mardi(15), DOLIPRANE.id to un) }
        assertFailsWith<IllegalStateException> { b.modifier(id, mardi(14), mardi(15), DOLIPRANE.id to un, SPASFON.id to Quantite.ZERO) }
        b.modifier(id, mardi(0), mardi(15), *doses)
        assertEquals(mardi(0), b.prises.declaree(id)!!.heureReelle)
    }

    @Test
    fun `prise à 23h50 et notée à 0h10, elle se remet à la veille au soir`() {
        val b = BancSiBesoin()
        val id = b.declarer(mercredi(0, 10), DOLIPRANE.id to un).id
        val quatrePas = (1..4).fold(BrouillonPriseDeclaree.de(b.prises.declaree(id)!!)) { brouillon, _ -> brouillon.plusTot() }
        assertEquals(mardi(23, 50), quatrePas.heure)
        b.modifier(id, quatrePas.heure, mercredi(0, 12), DOLIPRANE.id to un)
        assertEquals(listOf(id), b.prises.declareesLe(MARDI).map { it.id })
        assertEquals(Quantite.unites(7), b.restantes)
        assertTrue(b.prises.declaree(id)!!.estModifiable(mercredi(23, 49)))
    }

    @Test
    fun `annuler supprime la prise et rend ses unités`() {
        val b = BancSiBesoin()
        val id = b.declarer(mardi(14), DOLIPRANE.id to deux).id
        val effets = b.annuler(id, mardi(15))
        assertNull(b.prises.declaree(id))
        assertEquals(Quantite.unites(8), b.restantes)
        assertTrue(Effet.PriseSupprimee(id) in effets)
        assertEquals(TypeMouvement.PRISE_ANNULEE, b.journal.last().type)
    }

    @Test
    fun `elle se modifie et s'annule 24 h après son heure réelle, puis elle est figée`() {
        val b = BancSiBesoin()
        val prise = b.declarer(mardi(14), DOLIPRANE.id to un)
        assertTrue(prise.estModifiable(mercredi(13, 59)))
        assertFalse(prise.estModifiable(mercredi(14)))
        assertTrue(b.prises.aUnePriseModifiableLe(MARDI, mercredi(13, 59)))
        assertFalse(b.prises.aUnePriseModifiableLe(MARDI, mercredi(14)))
        assertFailsWith<IllegalStateException> { b.modifier(prise.id, mardi(13), mercredi(14), DOLIPRANE.id to un) }
        assertFailsWith<IllegalStateException> { b.annuler(prise.id, mercredi(14)) }
    }

    @Test
    fun `la dernière prise d'une prescription est la plus récente, quel que soit l'ordre où on les a notées`() {
        val b = BancSiBesoin()
        assertNull(b.prises.derniereDeclaree(DOLIPRANE.id, ORDONNANCES))
        val premiere = b.declarer(mardi(9), DOLIPRANE.id to un)
        b.declarer(mardi(14, 10), DOLIPRANE.id to un, SPASFON.id to deux)
        b.modifier(premiere.id, mardi(9, 30), mardi(15), DOLIPRANE.id to un)
        assertEquals(mardi(14, 10), b.prises.derniereDeclaree(DOLIPRANE.id, ORDONNANCES)?.heureReelle)
        assertNull(b.prises.derniereDeclaree(RAMIPRIL.id, ORDONNANCES))
    }

    @Test
    fun `après un renouvellement, la dernière prise se retrouve sur la ligne reprise`() {
        val b = BancSiBesoin()
        b.declarer(mardi(9), DOLIPRANE.id to un)
        val reprise = DOLIPRANE.copy(id = LigneId("doliprane2"), reprend = DOLIPRANE.id)
        val renouvelees = Ordonnances(listOf(ordonnance("o1", DOLIPRANE, statut = StatutOrdonnance.ARCHIVEE), ordonnance("o2", reprise)))
        assertEquals(mardi(9), b.prises.derniereDeclaree(reprise.id, renouvelees)?.heureReelle)
    }

    @Test
    fun `après un renouvellement, corriger la dose décompte les boîtes passées à la ligne reprise`() {
        val b = BancSiBesoin()
        val id = b.declarer(mardi(9), DOLIPRANE.id to un).id
        val reprise = DOLIPRANE.copy(id = LigneId("doliprane2"), reprend = DOLIPRANE.id)
        val renouvelees = Ordonnances(listOf(ordonnance("o1", DOLIPRANE, statut = StatutOrdonnance.ARCHIVEE), ordonnance("o2", reprise)))
        b.stock = b.stock.copy(
            equivalences = b.stock.equivalences + Equivalence(PRODUIT, reprise.id, un),
            boites = b.stock.boites.map { it.copy(ligne = reprise.id) },
        )
        b.modifier(id, mardi(9), mardi(15), DOLIPRANE.id to deux, ordonnances = renouvelees)
        assertEquals(Quantite.unites(6), b.stock.stockLigne(reprise.id))
        assertEquals(mapOf(DOLIPRANE.id to deux), b.prises.declaree(id)!!.doses)
    }
}

class BrouillonSiBesoinTest {
    @Test
    fun `rien n'est coché au départ, la dose prescrite est pré-remplie, et on coche ce qu'on prend`() {
        val b = BrouillonSiBesoin()
        assertEquals(emptyMap(), b.choisies(ORDONNANCES))
        assertEquals(Quantite.unites(2), b.dose(SPASFON))
        val coche = b.basculer(SPASFON.id)
        assertEquals(mapOf(SPASFON.id to Quantite.unites(2)), coche.choisies(ORDONNANCES))
        assertEquals(emptyMap(), coche.basculer(SPASFON.id).choisies(ORDONNANCES))
    }

    @Test
    fun `la dose s'ajuste par les pas de la saisie, jamais à zéro ni au-delà du maximum, et l'ajuster coche la prescription`() {
        val plus = BrouillonSiBesoin().plus(DOLIPRANE)
        assertEquals(mapOf(DOLIPRANE.id to Quantite.parse("1,5")), plus.choisies(ORDONNANCES))
        val moins = BrouillonSiBesoin().moins(DOLIPRANE).moins(DOLIPRANE)
        assertEquals(Quantite.DEMI, moins.dose(DOLIPRANE))
        var haut = BrouillonSiBesoin()
        repeat(20) { haut = haut.plus(DOLIPRANE) }
        assertEquals(Quantite.unites(4), haut.dose(DOLIPRANE))
    }

    @Test
    fun `une prescription sortie du traitement n'est plus prise, même cochée`() {
        val b = BrouillonSiBesoin().basculer(DOLIPRANE.id)
        assertEquals(emptyMap(), b.choisies(Ordonnances(listOf(ordonnance("o1", DOLIPRANE, statut = StatutOrdonnance.ARCHIVEE)))))
    }

    @Test
    fun `la feuille « Modifier » s'ouvre sur l'heure et la dose notées, et règle les deux`() {
        val prise = PriseDeclaree(PriseId("p"), mardi(14, 8), listOf(PrescriptionDePrise(DOLIPRANE.id, Quantite.unites(1), EtatPrescription.PRISE)))
        val b = BrouillonPriseDeclaree.de(prise)
        assertEquals(mardi(14, 8), b.heure)
        assertFalse(b.peutPlusTard(mardi(14, 8)))
        assertEquals(mardi(14, 3), b.plusTot().heure)
        assertEquals(mardi(14, 10), b.plusTard(mardi(14, 10)).heure)
        assertEquals(mapOf(DOLIPRANE.id to Quantite.parse("1,5")), b.plus(DOLIPRANE).doses)
        assertEquals(mapOf(DOLIPRANE.id to Quantite.DEMI), b.moins(DOLIPRANE).moins(DOLIPRANE).doses)
        assertTrue(b.copy(heure = mardi(0)).peutPlusTot)
        assertFalse(b.copy(heure = LocalDateTime(2026, 12, 21, 0, 0)).peutPlusTot)
    }
}
