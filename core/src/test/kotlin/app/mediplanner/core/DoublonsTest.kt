package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val LE_13 = LocalDate(2026, 12, 13)

private val KARDEGIC = Rattachement.Specialite("60234100")
private val GROUPE_RAMIPRIL = Rattachement.GroupeGenerique("1047")

private fun ligne(id: String, libelle: String, rattachement: Rattachement? = null, retireeLe: LocalDate? = null) =
    LigneOrdonnance(LigneId(id), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)), rattachement = rattachement, retireeLe = retireeLe)

private fun ordonnance(id: String, prescripteur: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) =
    Ordonnance(OrdonnanceId(id), LE_13, prescripteur, Nature.ARenouveler(Duree(12, UniteDuree.MOIS)), statut, lignes.toList())

private val DURAND = ordonnance(
    "o1", "Dr Durand", StatutOrdonnance.ACTIVE,
    ligne("l1", "Kardégic 75 mg", KARDEGIC),
    ligne("l2", "Ramipril 5 mg", GROUPE_RAMIPRIL),
    ligne("l3", "Magnésium  B6"),
)

private fun ajoutee(libelle: String, rattachement: Rattachement? = null) =
    BrouillonLigne.libre(libelle).copy(rattachement = rattachement).plus(Moment.SOIR)

class DoublonsTest {
    private val ordonnances = Ordonnances(listOf(DURAND))
    private val base = BaseMedicamentsEnMemoire.demo()

    @Test
    fun `une ligne rattachée à la même spécialité qu'une ligne d'une autre ordonnance active est un doublon, avec son prescripteur`() {
        val doublon = ordonnances.doublon(base, ajoutee("Kardégic 75", KARDEGIC))
        assertEquals("Dr Durand", doublon?.prescripteur)
        assertEquals(LigneId("l1"), doublon?.ligne?.id)
    }

    @Test
    fun `une ligne rattachée au même groupe générique est un doublon, même avec un autre libellé`() {
        assertEquals(LigneId("l2"), ordonnances.doublon(base, ajoutee("Triatec 5 mg", GROUPE_RAMIPRIL))?.ligne?.id)
    }

    @Test
    fun `une spécialité et son groupe générique sont un doublon, dans les deux sens`() {
        val triatec = Rattachement.Specialite("60001")
        val groupe = Rattachement.GroupeGenerique("101")
        val avecTriatec = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Triatec 5 mg", triatec))))
        val doublon = avecTriatec.doublon(base, ajoutee("Ramipril 5 mg", groupe))
        assertEquals("Dr Roux", doublon?.prescripteur)
        assertEquals(LigneId("l5"), doublon?.ligne?.id)

        val avecGroupe = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Ramipril 5 mg", groupe))))
        assertEquals(LigneId("l5"), avecGroupe.doublon(base, ajoutee("Triatec 5 mg", triatec))?.ligne?.id)
    }

    @Test
    fun `deux spécialités du même groupe générique sont un doublon`() {
        val avecTriatec = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Triatec 5 mg", Rattachement.Specialite("60001")))))
        assertEquals(LigneId("l5"), avecTriatec.doublon(base, ajoutee("Ramipril Biogaran 5 mg", Rattachement.Specialite("60003")))?.ligne?.id)
    }

    @Test
    fun `une spécialité d'un autre groupe, ou sans groupe, n'est pas un doublon`() {
        val avecTriatec = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Triatec 5 mg", Rattachement.Specialite("60001")))))
        assertNull(avecTriatec.doublon(base, ajoutee("Triatec 2,5 mg", Rattachement.Specialite("60002"))))
        assertNull(avecTriatec.doublon(base, ajoutee("Triatec 2,5 mg", Rattachement.GroupeGenerique("102"))))
        assertNull(avecTriatec.doublon(base, ajoutee("Levothyrox 75", Rattachement.Specialite("60005"))))
        val avecLevothyrox = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Levothyrox 75", Rattachement.Specialite("60005")))))
        assertNull(avecLevothyrox.doublon(base, ajoutee("Triatec 5 mg", Rattachement.Specialite("60001"))))
    }

    @Test
    fun `une spécialité du même groupe ne compte pas sur une ordonnance en attente ou archivée, ni sur une ligne retirée`() {
        val triatec = ligne("l5", "Triatec 5 mg", Rattachement.Specialite("60001"))
        listOf(
            ordonnance("o2", "Dr Roux", StatutOrdonnance.EN_ATTENTE, triatec),
            ordonnance("o2", "Dr Roux", StatutOrdonnance.ARCHIVEE, triatec),
            ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, triatec.copy(retireeLe = LE_13)),
        ).forEach { o -> assertNull(Ordonnances(listOf(o)).doublon(base, ajoutee("Ramipril 5 mg", Rattachement.GroupeGenerique("101")))) }
    }

    @Test
    fun `une ligne rattachée ailleurs n'est pas un doublon, même avec le même libellé`() {
        assertNull(ordonnances.doublon(base, ajoutee("Ramipril 5 mg", Rattachement.GroupeGenerique("9999"))))
        assertNull(ordonnances.doublon(base, ajoutee("Kardégic 75 mg", Rattachement.GroupeGenerique("60234100"))))
        assertNull(ordonnances.doublon(base, ajoutee("Ramipril 5 mg", Rattachement.Specialite("60001"))))
    }

    @Test
    fun `une ligne libre est un doublon si son libellé est le même, casse et espaces ignorés`() {
        assertEquals(LigneId("l3"), ordonnances.doublon(base, ajoutee(" magnésium b6 "))?.ligne?.id)
        assertEquals(LigneId("l1"), ordonnances.doublon(base, ajoutee("KARDÉGIC 75 MG"))?.ligne?.id)
        assertNull(ordonnances.doublon(base, ajoutee("Magnésium")))
    }

    @Test
    fun `une ligne rattachée est un doublon d'une ligne libre de même libellé`() {
        assertEquals(LigneId("l3"), ordonnances.doublon(base, ajoutee("Magnésium B6", Rattachement.Specialite("61234567")))?.ligne?.id)
    }

    @Test
    fun `une ligne retirée ne compte pas`() {
        val retiree = DURAND.copy(lignes = DURAND.lignes.map { it.copy(retireeLe = LE_13) })
        assertNull(Ordonnances(listOf(retiree)).doublon(base, ajoutee("Kardégic 75", KARDEGIC)))
    }

    @Test
    fun `les ordonnances archivées et en attente ne comptent pas`() {
        listOf(StatutOrdonnance.ARCHIVEE, StatutOrdonnance.EN_ATTENTE).forEach { statut ->
            assertNull(Ordonnances(listOf(DURAND.copy(statut = statut))).doublon(base, ajoutee("Kardégic 75", KARDEGIC)))
        }
    }

    @Test
    fun `l'ordonnance qu'on modifie ne compte pas`() {
        assertNull(ordonnances.doublon(base, ajoutee("Kardégic 75", KARDEGIC), sauf = setOf(DURAND.id)))
    }

    @Test
    fun `un doublon ajouté quand même est une ligne indépendante, et les deux lignes comptent dans le traitement`() {
        var n = 0
        val ids = object : Identifiants {
            override fun ordonnance() = OrdonnanceId("o${++n + 10}")
            override fun ligne() = LigneId("l${++n + 10}")
            override fun boite() = error("Pas de boîte ici")
            override fun mouvement() = error("Pas de mouvement ici")
            override fun produit() = ProduitId("hors-base")
        }
        val brouillon = BrouillonOrdonnance.nouvelle(LE_13).avecPrescripteur("Dr Martin").avecDuree(12).ajouterLigne(ajoutee("Kardégic 75", KARDEGIC))
        val traitement = ordonnances.creer(brouillon, ids).ordonnances.traitement.filter { it.rattachement == KARDEGIC }
        assertEquals(2, traitement.map { it.id }.distinct().size)
    }

    @Test
    fun `parmi plusieurs ordonnances actives, le prescripteur nommé est celui de l'ordonnance où figure le médicament`() {
        val martin = ordonnance("o2", "Dr Martin", StatutOrdonnance.ACTIVE, ligne("l4", "Levothyrox 75"))
        assertEquals("Dr Martin", Ordonnances(listOf(DURAND, martin)).doublon(base, ajoutee("Levothyrox 75"))?.prescripteur)
    }

    @Test
    fun `une spécialité et sa dénomination commune sont un doublon, dans les deux sens`() {
        val base = BaseMedicamentsEnMemoire.paracetamol()
        val doliprane = Rattachement.Specialite("70001")
        val paracetamol = Rattachement.DenominationCommune("paracetamol 1000 mg / comprime")
        val avecDoliprane = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Doliprane 1000 mg", doliprane))))
        val doublon = avecDoliprane.doublon(base, ajoutee("Paracétamol 1 g", paracetamol))
        assertEquals("Dr Roux", doublon?.prescripteur)
        assertEquals(LigneId("l5"), doublon?.ligne?.id)

        val avecParacetamol = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Paracétamol 1 g", paracetamol))))
        assertEquals(LigneId("l5"), avecParacetamol.doublon(base, ajoutee("Doliprane 1000 mg", doliprane))?.ligne?.id)
    }

    @Test
    fun `deux spécialités de la même dénomination commune sont un doublon`() {
        val base = BaseMedicamentsEnMemoire.paracetamol()
        val avecDoliprane = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Doliprane 1000 mg", Rattachement.Specialite("70001")))))
        assertEquals(LigneId("l5"), avecDoliprane.doublon(base, ajoutee("Paracétamol Arrow 1 g", Rattachement.Specialite("70002")))?.ligne?.id)
    }

    @Test
    fun `une autre dénomination commune, ou une spécialité d'une autre dénomination commune, n'est pas un doublon`() {
        val base = BaseMedicamentsEnMemoire.paracetamol()
        val avecDoliprane = Ordonnances(listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Doliprane 1000 mg", Rattachement.Specialite("70001")))))
        assertNull(avecDoliprane.doublon(base, ajoutee("Paracétamol 1 g gélule", Rattachement.DenominationCommune("paracetamol 1000 mg / gelule"))))
        assertNull(avecDoliprane.doublon(base, ajoutee("Doliprane 500 mg", Rattachement.Specialite("70007"))))
        assertNull(avecDoliprane.doublon(base, ajoutee("Paracétamol Teva 500 mg", Rattachement.Specialite("70010"))))
        val avecParacetamol = Ordonnances(
            listOf(ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Paracétamol 1 g", Rattachement.DenominationCommune("paracetamol 1000 mg / comprime")))),
        )
        assertNull(avecParacetamol.doublon(base, ajoutee("Paracétamol 500 mg", Rattachement.DenominationCommune("paracetamol 500 mg / comprime"))))
        assertNull(avecParacetamol.doublon(base, ajoutee("Dafalgan 1000 mg", Rattachement.Specialite("70005"))))
    }

    @Test
    fun `une spécialité de la même dénomination commune ne compte pas sur une ordonnance en attente ou archivée, ni sur une ligne retirée`() {
        val base = BaseMedicamentsEnMemoire.paracetamol()
        val doliprane = ligne("l5", "Doliprane 1000 mg", Rattachement.Specialite("70001"))
        listOf(
            ordonnance("o2", "Dr Roux", StatutOrdonnance.EN_ATTENTE, doliprane),
            ordonnance("o2", "Dr Roux", StatutOrdonnance.ARCHIVEE, doliprane),
            ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, doliprane.copy(retireeLe = LE_13)),
        ).forEach { o ->
            assertNull(Ordonnances(listOf(o)).doublon(base, ajoutee("Paracétamol 1 g", Rattachement.DenominationCommune("paracetamol 1000 mg / comprime"))))
        }
    }

    @Test
    fun `sans base médicaments lisible, seuls le même rattachement et le même libellé d'une ligne libre font un doublon`() {
        val avecTriatec = Ordonnances(listOf(DURAND, ordonnance("o2", "Dr Roux", StatutOrdonnance.ACTIVE, ligne("l5", "Triatec 5 mg", Rattachement.Specialite("60001")))))

        assertEquals(LigneId("l1"), ordonnances.doublon(null, ajoutee("Kardégic", KARDEGIC))?.ligne?.id)
        assertEquals(LigneId("l3"), ordonnances.doublon(null, ajoutee("magnésium b6"))?.ligne?.id)
        assertNull(avecTriatec.doublon(null, ajoutee("Ramipril Biogaran 5 mg", Rattachement.Specialite("60003"))))
    }
}
