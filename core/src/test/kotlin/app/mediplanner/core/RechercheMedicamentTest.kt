package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RechercheMedicamentTest {
    private val base = BaseMedicamentsEnMemoire.demo()

    @Test
    fun `une substance tapée propose d'abord ses groupes génériques, puis les spécialités dont le nom correspond`() {
        val r = base.rechercher("rami")
        assertEquals(
            listOf("Ramipril 2,5 mg", "Ramipril 5 mg", "Ramipril arrow 5 mg", "Ramipril biogaran 5 mg"),
            r.map { it.libelleCourt },
        )
        assertEquals(listOf(true, true, false, false), r.map { it is GroupeGenerique })
    }

    @Test
    fun `un nom commercial tapé propose les spécialités, par nom et dosage`() {
        val r = base.rechercher("Triatec")
        assertEquals(listOf("Triatec 2,5 mg", "Triatec 5 mg"), r.map { it.libelleCourt })
        assertTrue(r.all { it is Specialite })
    }

    @Test
    fun `une substance sans groupe propose les spécialités qui la contiennent, sans casse ni accents`() {
        assertEquals(listOf(Specialite("60005", "LEVOTHYROX 75 microgrammes, comprimé sécable")), base.rechercher("LÉVOTHYROX"))
        assertEquals(listOf("Levothyrox 75 microgrammes"), base.rechercher("levothyroxine").map { it.libelleCourt })
    }

    @Test
    fun `moins de deux lettres ne cherche rien`() {
        assertEquals(emptyList(), base.rechercher(" r "))
    }

    @Test
    fun `le libellé d'un groupe vient du libellé du groupe, pas de la composition`() {
        val kardegic = base.rechercher("acetylsalicylate").single()
        assertIs<GroupeGenerique>(kardegic)
        assertEquals("Acide acetylsalicylique 75 mg", kardegic.libelleCourt)
        assertEquals("Kardegic", kardegic.princeps)
    }

    @Test
    fun `l'unité de ligne est déduite de la forme quand la base le permet`() {
        assertEquals(UniteLigne.COMPRIME, base.groupe("101")!!.unite)
        assertEquals(UniteLigne.SACHET, base.groupe("103")!!.unite)
        assertEquals(UniteLigne.GELULE, uniteDepuisForme("gélule"))
        assertEquals(UniteLigne.GOUTTE, uniteDepuisForme("collyre en solution"))
        assertEquals(UniteLigne.ML, uniteDepuisForme("solution buvable"))
        assertEquals(UniteLigne.PULVERISATION, uniteDepuisForme("suspension pour pulvérisation nasale"))
        assertEquals(UniteLigne.APPLICATION, uniteDepuisForme("gel"))
        assertNull(uniteDepuisForme("solution injectable"))
    }

    @Test
    fun `un rattachement est relu dans la base du moment, et une entrée disparue se lit comme une ligne libre`() {
        assertEquals("Ramipril 5 mg", base.lire(Rattachement.GroupeGenerique("101"))?.libelleCourt)
        assertEquals("Triatec 5 mg", base.lire(Rattachement.Specialite("60001"))?.libelleCourt)
        assertNull(base.lire(Rattachement.GroupeGenerique("999")))
        assertNull(base.lire(Rattachement.Specialite("999")))
        assertNull(base.lire(null))
    }

    @Test
    fun `les mots suivants affinent la recherche, par exemple le dosage`() {
        assertEquals(listOf("Ramipril 5 mg", "Ramipril arrow 5 mg", "Ramipril biogaran 5 mg"), base.rechercher("ramipril 5 mg").map { it.libelleCourt })
        assertEquals(listOf("Levothyrox 75 microgrammes"), base.rechercher("lévothyroxine 75").map { it.libelleCourt })
    }
}
