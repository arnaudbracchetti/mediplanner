package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LectureBoiteTest {
    private val base = BaseMedicamentsEnMemoire.demo()

    @Test
    fun `une boîte d'un groupe générique propose la boîte scannée, puis le princeps, puis les autres membres`() {
        val boite = base.lireBoite(CIP_RAMIPRIL_BIOGARAN)!!
        assertEquals("Ramipril biogaran 5 mg", boite.specialite.libelleCourt)
        assertEquals("Ramipril 5 mg", boite.groupe?.libelleCourt)
        assertEquals(
            listOf("Ramipril biogaran 5 mg", "Triatec 5 mg", "Ramipril arrow 5 mg"),
            boite.substituables.map { it.libelleCourt },
        )
        assertEquals("Triatec 5 mg", boite.princeps?.libelleCourt)
    }

    @Test
    fun `le princeps scanné n'apparaît qu'une fois, en premier`() {
        val boite = base.lireBoite(CIP_TRIATEC)!!
        assertEquals(listOf("Triatec 5 mg", "Ramipril arrow 5 mg", "Ramipril biogaran 5 mg"), boite.substituables.map { it.libelleCourt })
    }

    @Test
    fun `le champ filtre les substituables par le début des mots, sans casse ni accents`() {
        val boite = base.lireBoite(CIP_RAMIPRIL_BIOGARAN)!!
        assertEquals(listOf("Triatec 5 mg"), boite.substituables("TRI").map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 5 mg", "Ramipril arrow 5 mg"), boite.substituables("ramipril").map { it.libelleCourt })
        assertEquals(boite.substituables, boite.substituables("  "))
        assertEquals(emptyList(), boite.substituables("5 m kardegic"))
    }

    @Test
    fun `une boîte sans groupe générique n'a pas de substituables`() {
        val boite = base.lireBoite(CIP_LEVOTHYROX)!!
        assertNull(boite.groupe)
        assertNull(boite.princeps)
        assertEquals(listOf("Levothyrox 75 microgrammes"), boite.substituables.map { it.libelleCourt })
    }

    @Test
    fun `le produit copie le nom, le conditionnement et les unités par boîte lus dans la base`() {
        assertEquals(
            Produit("3400930000038", "Ramipril biogaran 5 mg", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90),
            base.lireBoite(CIP_RAMIPRIL_BIOGARAN)!!.produit,
        )
        assertNull(base.lireBoite(CIP_LEVOTHYROX)!!.produit.unitesParBoite)
    }

    @Test
    fun `un CIP13 absent de la base, ou dont la spécialité a disparu, n'est pas reconnu`() {
        assertNull(base.lireBoite(CIP_INCONNU))
        assertNull(base.lireBoite(CIP_SPECIALITE_DISPARUE))
    }
}
