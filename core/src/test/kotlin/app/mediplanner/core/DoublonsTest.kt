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

    @Test
    fun `une ligne rattachée à la même spécialité qu'une ligne d'une autre ordonnance active est un doublon, avec son prescripteur`() {
        val doublon = ordonnances.doublon(ajoutee("Kardégic 75", KARDEGIC))
        assertEquals("Dr Durand", doublon?.prescripteur)
        assertEquals(LigneId("l1"), doublon?.ligne?.id)
    }

    @Test
    fun `une ligne rattachée au même groupe générique est un doublon, même avec un autre libellé`() {
        assertEquals(LigneId("l2"), ordonnances.doublon(ajoutee("Triatec 5 mg", GROUPE_RAMIPRIL))?.ligne?.id)
    }

    @Test
    fun `une ligne rattachée ailleurs n'est pas un doublon, même avec le même libellé`() {
        assertNull(ordonnances.doublon(ajoutee("Ramipril 5 mg", Rattachement.GroupeGenerique("9999"))))
        assertNull(ordonnances.doublon(ajoutee("Kardégic 75 mg", Rattachement.GroupeGenerique("60234100"))))
    }

    @Test
    fun `une ligne libre est un doublon si son libellé est le même, casse et espaces ignorés`() {
        assertEquals(LigneId("l3"), ordonnances.doublon(ajoutee(" magnésium b6 "))?.ligne?.id)
        assertEquals(LigneId("l1"), ordonnances.doublon(ajoutee("KARDÉGIC 75 MG"))?.ligne?.id)
        assertNull(ordonnances.doublon(ajoutee("Magnésium")))
    }

    @Test
    fun `une ligne rattachée est un doublon d'une ligne libre de même libellé`() {
        assertEquals(LigneId("l3"), ordonnances.doublon(ajoutee("Magnésium B6", Rattachement.Specialite("61234567")))?.ligne?.id)
    }

    @Test
    fun `une ligne retirée ne compte pas`() {
        val retiree = DURAND.copy(lignes = DURAND.lignes.map { it.copy(retireeLe = LE_13) })
        assertNull(Ordonnances(listOf(retiree)).doublon(ajoutee("Kardégic 75", KARDEGIC)))
    }

    @Test
    fun `les ordonnances archivées et en attente ne comptent pas`() {
        listOf(StatutOrdonnance.ARCHIVEE, StatutOrdonnance.EN_ATTENTE).forEach { statut ->
            assertNull(Ordonnances(listOf(DURAND.copy(statut = statut))).doublon(ajoutee("Kardégic 75", KARDEGIC)))
        }
    }

    @Test
    fun `l'ordonnance qu'on modifie ne compte pas`() {
        assertNull(ordonnances.doublon(ajoutee("Kardégic 75", KARDEGIC), sauf = setOf(DURAND.id)))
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
        assertEquals("Dr Martin", Ordonnances(listOf(DURAND, martin)).doublon(ajoutee("Levothyrox 75"))?.prescripteur)
    }
}
