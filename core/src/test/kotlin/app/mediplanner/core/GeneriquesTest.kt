package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MAINTENANT = LocalDateTime(2026, 12, 19, 10, 30)
private val BASE = BaseMedicamentsEnMemoire.demo()

private class Ids : Identifiants {
    var n = 0
    var b = 0
    var m = 0
    override fun ordonnance() = OrdonnanceId("o${++n}")
    override fun ligne() = LigneId("l${++n}")
    override fun boite() = BoiteId("b${++b}")
    override fun mouvement() = MouvementId("m${++m}")
    override fun produit() = ProduitId("hors-base")
}

private fun ligne(id: String, libelle: String, rattachement: Rattachement? = null) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), rattachement = rattachement)

private fun ordonnance(id: String, medecin: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) = Ordonnance(
    OrdonnanceId(id), LocalDate(2026, 12, 1), medecin, Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList(),
)

/** Ramipril 5 mg rattaché au groupe générique 101 (Triatec 5 mg, Ramipril Biogaran 5 mg, Ramipril Arrow 5 mg). */
private val L_GROUPE = ligne("l1", "Ramipril 5 mg", Rattachement.GroupeGenerique("101"))
private val L_KARDEGIC = ligne("l2", "Kardégic 75 mg", Rattachement.Specialite("60004"))
private val VIDE = Stock(emptyList(), emptyList(), emptyList())

private fun traitement(vararg lignes: LigneOrdonnance) = Ordonnances(listOf(ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, *lignes)))

private fun lire(cip13: String, ordonnances: Ordonnances, stock: Stock = VIDE, brouillon: BrouillonEntree = BrouillonEntree()) =
    brouillon.boiteLue(cip13, stock, ordonnances, BASE) as LectureBoite.Ajoutee

class PropositionParGroupeTest {
    private val biogaran = BASE.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!.produit

    @Test
    fun `un générique du groupe de la prescription se range d'office sur elle, ratio 1, sans question`() {
        val lecture = lire(CIP_RAMIPRIL_BIOGARAN, traitement(L_GROUPE, L_KARDEGIC))

        val rangee = lecture.brouillon.rangees.single()
        assertEquals(biogaran, rangee.produit)
        assertEquals(Affectation.Generique(L_GROUPE.id), rangee.affectation)
        assertEquals(90, rangee.unitesParBoite)
        assertTrue(lecture.brouillon.peutValider)
    }

    @Test
    fun `« Entrer en stock » vaut confirmation, le produit et son équivalence de ratio 1 sont mémorisés`() {
        val ordonnances = traitement(L_GROUPE)
        val brouillon = lire(CIP_RAMIPRIL_BIOGARAN, ordonnances).brouillon

        val resultat = VIDE.entrer(brouillon, ordonnances, MAINTENANT, Ids())

        val equivalence = Equivalence(ProduitId(CIP_RAMIPRIL_BIOGARAN), L_GROUPE.id, Quantite.unites(1))
        assertEquals(listOf(Effet.ProduitCree(biogaran), Effet.EquivalenceCreee(equivalence)), resultat.effets.take(2))
        assertEquals(listOf(biogaran), resultat.stock.produits)
        assertEquals(listOf(equivalence), resultat.stock.equivalences)
        assertEquals(L_GROUPE.id, resultat.stock.boites.single().ligne)
    }

    @Test
    fun `la boîte suivante de ce produit se range seule, sur l'équivalence mémorisée`() {
        val ordonnances = traitement(L_GROUPE)
        val stock = VIDE.entrer(lire(CIP_RAMIPRIL_BIOGARAN, ordonnances).brouillon, ordonnances, MAINTENANT, Ids()).stock

        assertEquals(Affectation.Memorisee(L_GROUPE.id), lire(CIP_RAMIPRIL_BIOGARAN, ordonnances, stock).brouillon.rangees.single().affectation)
    }

    @Test
    fun `une autre boîte du même produit rejoint sa rangée`() {
        val ordonnances = traitement(L_GROUPE)
        val une = lire(CIP_RAMIPRIL_BIOGARAN, ordonnances).brouillon

        assertEquals(2, lire(CIP_RAMIPRIL_BIOGARAN, ordonnances, brouillon = une).brouillon.rangees.single().nombre)
    }

    @Test
    fun `un autre conditionnement de la spécialité rattachée se range aussi d'office`() {
        val triatec = ligne("l3", "Triatec 5 mg", Rattachement.Specialite("60001"))

        val rangee = lire(CIP_TRIATEC, traitement(triatec)).brouillon.rangees.single()

        assertEquals(Affectation.Generique(triatec.id), rangee.affectation)
    }
}

class PlusieursParGroupeTest {
    private val martin = L_GROUPE
    private val leroy = ligne("l7", "Triatec 5 mg", Rattachement.Specialite("60001"))
    private val ordonnances = Ordonnances(
        listOf(
            ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, martin),
            ordonnance("o2", "Dr Leroy", StatutOrdonnance.ACTIVE, leroy),
        ),
    )
    private val brouillon = lire(CIP_RAMIPRIL_BIOGARAN, ordonnances).brouillon

    @Test
    fun `quand le groupe reconnaît deux prescriptions, la rangée reste « à choisir », sans présélection, et bloque le bouton final`() {
        assertEquals(Affectation.AChoisir(listOf(martin.id, leroy.id)), brouillon.rangees.single().affectation)
        assertEquals(null, brouillon.rangees.single().ligne)
        assertFalse(brouillon.peutValider)
    }

    @Test
    fun `choisir l'une d'elles la range comme un générique, ratio 1, et débloque le bouton final`() {
        val choisi = brouillon.choisir(0, leroy.id, VIDE)

        assertEquals(Affectation.Generique(leroy.id), choisi.rangees.single().affectation)
        assertTrue(choisi.peutValider)
    }

    @Test
    fun `deux prescriptions qui ont déjà une équivalence avec le produit se choisissent de même, sans rien recréer`() {
        val stock = VIDE.copy(
            produits = listOf(BASE.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!.produit),
            equivalences = listOf(martin, leroy).map { Equivalence(ProduitId(CIP_RAMIPRIL_BIOGARAN), it.id, Quantite.unites(1)) },
        )
        val aChoisir = lire(CIP_RAMIPRIL_BIOGARAN, ordonnances, stock).brouillon

        assertEquals(Affectation.AChoisir(listOf(martin.id, leroy.id)), aChoisir.rangees.single().affectation)
        assertEquals(Affectation.Memorisee(martin.id), aChoisir.choisir(0, martin.id, stock).rangees.single().affectation)
    }
}

class AucunePrescriptionTest {
    @Test
    fun `une boîte qu'aucune prescription ne reconnaît s'ajoute sur une rangée sans prescription, qui bloque le bouton final`() {
        val brouillon = lire(CIP_LEVOTHYROX, traitement(L_GROUPE)).brouillon

        assertEquals(Affectation.Aucune(prescriptionProbable = false), brouillon.rangees.single().affectation)
        assertFalse(brouillon.peutValider)
    }

    @Test
    fun `« Retirer » enlève la rangée et débloque le bouton final`() {
        val brouillon = lire(CIP_LEVOTHYROX, traitement(L_GROUPE, L_KARDEGIC)).brouillon
        val avecKardegic = lire(CIP_KARDEGIC, traitement(L_GROUPE, L_KARDEGIC), brouillon = brouillon).brouillon

        val retire = avecKardegic.retirerRangee(0)

        assertEquals(listOf(CIP_KARDEGIC), retire.rangees.map { it.produit.cip13 })
        assertTrue(retire.peutValider)
    }
}

class RattachementManuelTest {
    private val cipZentiva10 = "3400930000069"
    private val base = BaseMedicamentsEnMemoire(
        specialites = listOf(
            SpecialiteFaux("60001", "TRIATEC 5 mg, comprimé sécable", listOf("ramipril")),
            SpecialiteFaux("60003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable", listOf("ramipril")),
            SpecialiteFaux("60010", "RAMIPRIL ZENTIVA 10 mg, comprimé sécable", listOf("ramipril")),
            SpecialiteFaux("60004", "KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose", listOf("acide acétylsalicylique")),
            SpecialiteFaux("60005", "LEVOTHYROX 75 microgrammes, comprimé sécable", listOf("lévothyroxine sodique")),
        ),
        groupes = listOf(
            GroupeFaux("101", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable", listOf("60001", "60003")),
            GroupeFaux("110", "RAMIPRIL 10 mg - TRIATEC 10 mg, comprimé sécable", listOf("60010")),
        ),
        presentations = listOf(
            PresentationFaux(cipZentiva10, "60010", "plaquette(s) de 30 comprimé(s)", 30),
            PresentationFaux(CIP_LEVOTHYROX, "60005", "plaquette(s) de 30 comprimé(s)", 30),
        ),
    )
    private val zentiva10 = base.reconnaitre(cipZentiva10)!!.produit
    private val levothyrox = base.reconnaitre(CIP_LEVOTHYROX)!!.produit

    private val doliprane = ligne("l3", "Doliprane 1000 mg")
    private val levoLibre = ligne("l4", "Lévothyrox 75 µg")
    private val retiree = ligne("l5", "Ramipril 5 mg", Rattachement.GroupeGenerique("101")).copy(retireeLe = LocalDate(2026, 12, 2))
    private val martin = ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, L_KARDEGIC, doliprane, L_GROUPE, retiree)
    private val leroy = ordonnance("o2", "Dr Leroy", StatutOrdonnance.ACTIVE, levoLibre).copy(date = LocalDate(2026, 10, 5))
    private val ordonnances = Ordonnances(
        listOf(
            martin,
            leroy,
            ordonnance("o3", "Dr Leroy", StatutOrdonnance.EN_ATTENTE, ligne("l8", "Ramipril 10 mg")),
            ordonnance("o4", "Dr Leroy", StatutOrdonnance.ARCHIVEE, ligne("l9", "Ramipril 10 mg")),
        ),
    )

    @Test
    fun `la liste donne les prescriptions du traitement avec leur ordonnance, les probables par la substance en tête`() {
        val liste = ordonnances.prescriptionsARattacher(zentiva10, base)

        assertEquals(
            listOf(
                PrescriptionARattacher(L_GROUPE, martin, probable = true),
                PrescriptionARattacher(L_KARDEGIC, martin, probable = false),
                PrescriptionARattacher(doliprane, martin, probable = false),
                PrescriptionARattacher(levoLibre, leroy, probable = false),
            ),
            liste,
        )
    }

    @Test
    fun `une prescription libre dont le libellé partage un mot avec le nom du produit est probable, accents et dosage ignorés`() {
        val liste = ordonnances.prescriptionsARattacher(levothyrox, base)

        assertEquals(listOf(levoLibre.id), liste.filter { it.probable }.map { it.ligne.id })
    }

    @Test
    fun `une rangée sans prescription sait si une prescription est probable`() {
        val brouillon = BrouillonEntree().boiteLue(cipZentiva10, VIDE, ordonnances, base) as LectureBoite.Ajoutee

        assertEquals(Affectation.Aucune(prescriptionProbable = true), brouillon.brouillon.rangees.single().affectation)
    }

    private val aucune = (BrouillonEntree().boiteLue(cipZentiva10, VIDE, ordonnances, base) as LectureBoite.Ajoutee).brouillon

    @Test
    fun `rattacher à la main pose le ratio, prérempli avec le rapport des dosages, et débloque le bouton final`() {
        val rattache = aucune.rattacher(0, L_GROUPE, VIDE, base)

        assertEquals(Affectation.Manuelle(L_GROUPE.id, Quantite.unites(2)), rattache.rangees.single().affectation)
        assertTrue(rattache.peutValider)
    }

    @Test
    fun `le ratio se corrige, décimales permises, et un ratio vide ou nul bloque le bouton final`() {
        val rattache = aucune.rattacher(0, L_GROUPE, VIDE, base)

        assertEquals(Affectation.Manuelle(L_GROUPE.id, Quantite.parse("1,5")), rattache.avecRatio(0, Quantite.parse("1,5")).rangees.single().affectation)
        assertFalse(rattache.avecRatio(0, null).peutValider)
        assertFalse(rattache.avecRatio(0, Quantite.ZERO).peutValider)
    }

    @Test
    fun `« Entrer en stock » mémorise l'équivalence avec le ratio saisi`() {
        val brouillon = aucune.rattacher(0, L_GROUPE, VIDE, base).avecRatio(0, Quantite.parse("1,5"))

        val resultat = VIDE.entrer(brouillon, ordonnances, MAINTENANT, Ids())

        assertEquals(listOf(Equivalence(ProduitId(cipZentiva10), L_GROUPE.id, Quantite.parse("1,5"))), resultat.stock.equivalences)
        assertEquals(Quantite.unites(45), resultat.stock.stockLigne(L_GROUPE.id))
    }

    @Test
    fun `rattacher à une prescription que le groupe reconnaît, ou déjà équivalente, ne pose pas de ratio`() {
        val groupe10 = ligne("l6", "Ramipril 10 mg", Rattachement.GroupeGenerique("110"))
        val stock = VIDE.copy(produits = listOf(zentiva10), equivalences = listOf(Equivalence(ProduitId(cipZentiva10), doliprane.id, Quantite.unites(1))))

        assertEquals(Affectation.Generique(groupe10.id), aucune.rattacher(0, groupe10, VIDE, base).rangees.single().affectation)
        assertEquals(Affectation.Memorisee(doliprane.id), aucune.rattacher(0, doliprane, stock, base).rangees.single().affectation)
    }
}

class RatioPrerempliTest {
    private fun ratio(produit: String, ligne: String) = ratioPrerempli(produit, ligne).affichage()

    @Test
    fun `le ratio est le rapport des dosages des deux libellés quand ils sont dans la même unité`() {
        assertEquals("2", ratio("Ramipril Zentiva 10 mg", "Ramipril 5 mg"))
        assertEquals("½", ratio("Atorvastatine Biogaran 40 mg", "Tahor 80 mg"))
        assertEquals("2", ratio("Bisoprolol Teva 5 mg", "Bisoprolol 2,5 mg"))
        assertEquals("1", ratio("Levothyrox 75 microgrammes", "Lévothyrox 75 µg"))
        assertEquals("0,667", ratio("Ramipril 2 mg", "Ramipril 3 mg"))
    }

    @Test
    fun `sans dosage lisible dans la même unité, le ratio vaut 1`() {
        assertEquals("1", ratio("Kardégic 75 mg", "Aspirine 1 g"))
        assertEquals("1", ratio("Doliprane 1000 mg", "Paracétamol"))
        assertEquals("1", ratio("Vitamine D", "Uvedose 100 000 UI"))
    }
}
