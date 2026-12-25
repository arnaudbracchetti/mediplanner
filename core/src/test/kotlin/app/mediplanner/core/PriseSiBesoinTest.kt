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
private val PRODUIT_SPASFON = ProduitId("3400930000045")

private fun ordonnance(id: String, vararg lignes: LigneOrdonnance, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE) =
    Ordonnance(OrdonnanceId(id), LocalDate(2026, 12, 1), "Dr Martin", Nature.Ponctuelle(null), statut, lignes.toList())

private val ORDONNANCES = Ordonnances(listOf(ordonnance("o1", DOLIPRANE, SPASFON, RAMIPRIL)))

private fun stock(restantes: Int) = Stock(
    emptyList(),
    listOf(Equivalence(PRODUIT, DOLIPRANE.id, Quantite.unites(1)), Equivalence(PRODUIT_SPASFON, SPASFON.id, Quantite.unites(1))),
    listOf(
        Boite(BoiteId("s"), PRODUIT_SPASFON, SPASFON.id, Quantite.unites(30), Quantite.unites(30), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1)),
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
    val restantesSpasfon get() = stock.stockLigne(SPASFON.id)

    private fun appliquer(r: ResultatPrises): List<Effet> {
        prises = r.prises
        stock = r.stock!!
        journal += r.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
        return r.effets
    }

    /** Coche ces médicaments et maintient : les prises créées. */
    fun declarer(a: LocalDateTime, vararg doses: Pair<LigneId, Quantite>, ordonnances: Ordonnances = ORDONNANCES): List<PriseDeclaree> =
        appliquer(prises.declarer(doses.toMap(), ordonnances, stock, a, this, this)).filterIsInstance<Effet.PriseDeclareeCreee>().map { it.prise }

    /** Une prise du seul Doliprane. */
    fun doliprane(a: LocalDateTime, dose: Quantite = Quantite.unites(1)) = declarer(a, DOLIPRANE.id to dose).single()

    /** « Enregistrer » dans « Dernières prises », sur ces cartes. */
    fun enregistrer(a: LocalDateTime, vararg cartes: BrouillonPriseDeclaree, ordonnances: Ordonnances = ORDONNANCES) =
        appliquer(prises.enregistrer(BrouillonDernieresPrises(cartes.toList()), ordonnances, journal, stock, a, this))

    fun modifier(id: PriseId, heure: LocalDateTime, a: LocalDateTime, dose: Quantite, ordonnances: Ordonnances = ORDONNANCES) =
        enregistrer(a, carte(id).copy(heure = heure, dose = dose), ordonnances = ordonnances)

    fun annuler(id: PriseId, a: LocalDateTime) = enregistrer(a, carte(id).copy(annulee = true))

    fun carte(id: PriseId) = BrouillonPriseDeclaree.de(prises.declaree(id)!!)
}

class PriseSiBesoinTest {
    private val un = Quantite.unites(1)
    private val deux = Quantite.unites(2)

    @Test
    fun `« Enregistrer » applique tout d'un coup, heures, doses et annulations, sans toucher aux autres prises`() {
        val b = BancSiBesoin()
        val autre = b.doliprane(mardi(8))
        val (doliprane, spasfon) = b.declarer(mardi(14), DOLIPRANE.id to un, SPASFON.id to deux)

        b.enregistrer(mardi(15), b.carte(doliprane.id).plusTot().plus(DOLIPRANE), b.carte(spasfon.id).basculerAnnulation())

        assertEquals(listOf(autre, doliprane.copy(heureReelle = mardi(13, 55), dose = Quantite.parse("1,5"))), b.prises.declarees)
        assertEquals(Quantite.parse("5,5"), b.restantes)
        assertEquals(Quantite.unites(30), b.restantesSpasfon)
    }

    @Test
    fun `une prise qui se fige pendant que la feuille est ouverte n'est pas modifiée, les autres sont enregistrées`() {
        val b = BancSiBesoin()
        val figee = b.doliprane(mardi(9))
        val spasfon = b.declarer(mardi(14), SPASFON.id to deux).single()
        val cartes = arrayOf(b.carte(figee.id).basculerAnnulation(), b.carte(spasfon.id).copy(heure = mardi(13)))

        b.enregistrer(mercredi(9), *cartes)

        assertEquals(listOf(figee, spasfon.copy(heureReelle = mardi(13))), b.prises.declarees)
        assertEquals(Quantite.unites(7), b.restantes)
    }

    @Test
    fun `des cartes laissées telles quelles, ou dont la prise a disparu, n'écrivent rien`() {
        val b = BancSiBesoin()
        val id = b.doliprane(mardi(14)).id
        val carte = b.carte(id)
        // même si l'horloge du téléphone a reculé avant l'heure de la prise
        assertEquals(emptyList(), b.enregistrer(mardi(13), carte))
        assertEquals(emptyList(), b.enregistrer(mardi(15), carte.basculerAnnulation().basculerAnnulation()))
        b.annuler(id, mardi(15))
        assertEquals(emptyList(), b.enregistrer(mardi(15), carte.plus(DOLIPRANE)))
    }

    @Test
    fun `si l'horloge du téléphone a reculé, une heure réglée s'arrête à maintenant, et avant la veille de la prise rien ne change`() {
        val b = BancSiBesoin()
        val prise = b.doliprane(mardi(14))
        val carte = b.carte(prise.id).plus(DOLIPRANE)
        assertEquals(emptyList(), b.enregistrer(LocalDateTime(2026, 12, 20, 12, 0), carte))
        b.enregistrer(mardi(13), carte)
        assertEquals(mardi(13), b.prises.declaree(prise.id)!!.heureReelle)
    }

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
    fun `plusieurs médicaments cochés font une prise chacun, à la même heure, et chacune décompte sa boîte avec le lien vers elle`() {
        val b = BancSiBesoin()
        val prises = b.declarer(mardi(14, 10), DOLIPRANE.id to Quantite.parse("1,5"), SPASFON.id to deux)

        assertEquals(listOf(mardi(14, 10), mardi(14, 10)), prises.map { it.heureReelle })
        assertEquals(listOf(DOLIPRANE.id to Quantite.parse("1,5"), SPASFON.id to deux), prises.map { it.ligne to it.dose })
        assertEquals(2, prises.map { it.id }.toSet().size)
        assertEquals(prises, b.prises.declarees)
        assertEquals(Quantite.parse("6,5"), b.restantes)
        assertEquals(Quantite.unites(28), b.restantesSpasfon)
        assertEquals(prises.map { it.id to it.ligne }, b.journal.map { it.prise to it.ligne })
    }

    @Test
    fun `des boîtes vides ou absentes ne bloquent pas la prise, et le stock reste à zéro`() {
        val b = BancSiBesoin(stock(0))
        b.doliprane(mardi(14))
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
        b.doliprane(mardi(14))
        assertNull(b.prises.aAfficher(mardi(14, 45)))
        assertEquals(emptyList(), b.prises.liste.enAlarme(mardi(14, 45)))
    }

    @Test
    fun `la génération et les commandes sur les prises planifiées gardent les prises « si besoin »`() {
        val b = BancSiBesoin()
        val prise = b.doliprane(mardi(7))
        val generees = b.prises.generer(ORDONNANCES, HeuresReglees(), mardi(7, 30), b).prises
        assertEquals(listOf(prise), generees.declarees)
        val matin = generees.du(MARDI).single()
        assertEquals(listOf(prise), generees.noter(matin.id, emptySet(), b.stock, mardi(8), b).prises.declarees)
    }

    @Test
    fun `modifier la dose rend les unités puis décompte la nouvelle dose, modifier l'heure seule ne touche pas au stock`() {
        val b = BancSiBesoin()
        val id = b.doliprane(mardi(14), deux).id
        assertEquals(Quantite.unites(6), b.restantes)

        val effets = b.modifier(id, mardi(13, 30), mardi(15), deux)
        assertEquals(listOf(Effet.PriseDeclareeModifiee(b.prises.declaree(id)!!)), effets)
        assertEquals(mardi(13, 30), b.prises.declaree(id)!!.heureReelle)

        b.modifier(id, mardi(13, 30), mardi(15), un)
        assertEquals(Quantite.unites(7), b.restantes)
        assertEquals(un, b.prises.declaree(id)!!.dose)

        assertEquals(emptyList(), b.modifier(id, mardi(13, 30), mardi(15), un))
    }

    @Test
    fun `l'heure va du début de la veille de la prise à maintenant, et la dose n'est jamais nulle`() {
        val b = BancSiBesoin()
        val id = b.doliprane(mardi(14)).id
        assertFailsWith<IllegalStateException> { b.modifier(id, LocalDateTime(2026, 12, 20, 23, 59), mardi(15), un) }
        assertFailsWith<IllegalStateException> { b.modifier(id, mardi(14), mardi(15), Quantite.ZERO) }
        b.modifier(id, mardi(0), mardi(15), un)
        assertEquals(mardi(0), b.prises.declaree(id)!!.heureReelle)
    }

    @Test
    fun `prise à 23h50 et notée à 0h10, elle se remet à la veille au soir`() {
        val b = BancSiBesoin()
        val id = b.doliprane(mercredi(0, 10)).id
        val quatrePas = (1..4).fold(BrouillonPriseDeclaree.de(b.prises.declaree(id)!!)) { brouillon, _ -> brouillon.plusTot() }
        assertEquals(mardi(23, 50), quatrePas.heure)
        b.modifier(id, quatrePas.heure, mercredi(0, 12), un)
        assertEquals(listOf(id), b.prises.declareesLe(MARDI).map { it.id })
        assertEquals(Quantite.unites(7), b.restantes)
        assertTrue(b.prises.declaree(id)!!.estModifiable(mercredi(23, 49)))
    }

    @Test
    fun `annuler supprime la prise et rend ses unités`() {
        val b = BancSiBesoin()
        val id = b.doliprane(mardi(14), deux).id
        val effets = b.annuler(id, mardi(15))
        assertNull(b.prises.declaree(id))
        assertEquals(Quantite.unites(8), b.restantes)
        assertTrue(Effet.PriseSupprimee(id) in effets)
        assertEquals(TypeMouvement.PRISE_ANNULEE, b.journal.last().type)
    }

    @Test
    fun `elle se modifie et s'annule 24 h après son heure réelle, puis elle est figée`() {
        val b = BancSiBesoin()
        val prise = b.doliprane(mardi(14))
        assertTrue(prise.estModifiable(mercredi(13, 59)))
        assertFalse(prise.estModifiable(mercredi(14)))
        assertTrue(b.prises.aUnePriseModifiableLe(MARDI, mercredi(13, 59)))
        assertFalse(b.prises.aUnePriseModifiableLe(MARDI, mercredi(14)))
        assertEquals(emptyList(), b.modifier(prise.id, mardi(13), mercredi(14), deux))
        assertEquals(emptyList(), b.annuler(prise.id, mercredi(14)))
        assertEquals(listOf(prise), b.prises.declarees)
    }

    @Test
    fun `la dernière prise d'une prescription est la plus récente, quel que soit l'ordre où on les a notées`() {
        val b = BancSiBesoin()
        assertNull(b.prises.derniereDeclaree(DOLIPRANE.id, ORDONNANCES))
        val premiere = b.doliprane(mardi(9))
        b.declarer(mardi(14, 10), DOLIPRANE.id to un, SPASFON.id to deux)
        b.modifier(premiere.id, mardi(9, 30), mardi(15), un)
        assertEquals(mardi(14, 10), b.prises.derniereDeclaree(DOLIPRANE.id, ORDONNANCES)?.heureReelle)
        assertNull(b.prises.derniereDeclaree(RAMIPRIL.id, ORDONNANCES))
    }

    @Test
    fun `après un renouvellement, la dernière prise se retrouve sur la ligne reprise`() {
        val b = BancSiBesoin()
        b.doliprane(mardi(9))
        val reprise = DOLIPRANE.copy(id = LigneId("doliprane2"), reprend = DOLIPRANE.id)
        val renouvelees = Ordonnances(listOf(ordonnance("o1", DOLIPRANE, statut = StatutOrdonnance.ARCHIVEE), ordonnance("o2", reprise)))
        assertEquals(mardi(9), b.prises.derniereDeclaree(reprise.id, renouvelees)?.heureReelle)
    }

    @Test
    fun `après un renouvellement, corriger la dose décompte les boîtes passées à la ligne reprise`() {
        val b = BancSiBesoin()
        val id = b.doliprane(mardi(9)).id
        val reprise = DOLIPRANE.copy(id = LigneId("doliprane2"), reprend = DOLIPRANE.id)
        val renouvelees = Ordonnances(listOf(ordonnance("o1", DOLIPRANE, statut = StatutOrdonnance.ARCHIVEE), ordonnance("o2", reprise)))
        b.stock = b.stock.copy(
            equivalences = b.stock.equivalences + Equivalence(PRODUIT, reprise.id, un),
            boites = b.stock.boites.map { if (it.ligne == DOLIPRANE.id) it.copy(ligne = reprise.id) else it },
        )
        b.modifier(id, mardi(9), mardi(15), deux, ordonnances = renouvelees)
        assertEquals(Quantite.unites(6), b.stock.stockLigne(reprise.id))
        assertEquals(DOLIPRANE.id to deux, b.prises.declaree(id)!!.let { it.ligne to it.dose })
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
    fun `une carte de « Dernières prises » s'ouvre sur l'heure et la dose notées, et règle les deux`() {
        val b = BrouillonPriseDeclaree.de(PriseDeclaree(PriseId("p"), mardi(14, 8), DOLIPRANE.id, Quantite.unites(1)))
        assertEquals(mardi(14, 8), b.heure)
        assertFalse(b.annulee)
        assertFalse(b.peutPlusTard(mardi(14, 8)))
        assertEquals(mardi(14, 3), b.plusTot().heure)
        assertEquals(mardi(14, 10), b.plusTard(mardi(14, 10)).heure)
        assertEquals(Quantite.parse("1,5"), b.plus(DOLIPRANE).dose)
        assertEquals(Quantite.DEMI, b.moins(DOLIPRANE).moins(DOLIPRANE).dose)
        assertTrue(b.copy(heure = mardi(0)).peutPlusTot)
        assertFalse(b.copy(heure = LocalDateTime(2026, 12, 21, 0, 0)).peutPlusTot)
    }

    @Test
    fun `régler une carte ne change pas les autres`() {
        val cartes = listOf("a", "b").map { BrouillonPriseDeclaree.de(PriseDeclaree(PriseId(it), mardi(14), DOLIPRANE.id, Quantite.unites(1))) }
        val b = BrouillonDernieresPrises(cartes).surCarte(PriseId("b")) { it.basculerAnnulation() }
        assertEquals(listOf(false, true), b.cartes.map { it.annulee })
    }
}

class DelaiEntrePrisesTest {
    @Test
    fun `le délai finit ses heures après la prise, à la minute, minuit passé compris`() {
        assertEquals(mardi(17, 40), DelaiEntrePrises(6).finApres(mardi(11, 40)))
        assertEquals(mercredi(4, 10), DelaiEntrePrises(6).finApres(LocalDateTime(2026, 12, 22, 22, 10, 45)))
        assertEquals(mercredi(14), DelaiEntrePrises(24).finApres(mardi(14)))
    }
}
