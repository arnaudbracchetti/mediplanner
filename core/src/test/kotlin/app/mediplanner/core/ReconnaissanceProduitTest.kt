package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReconnaissanceProduitTest {
    private val base = BaseMedicamentsEnMemoire.demo()

    @Test
    fun `un produit d'un groupe générique propose le produit scanné, puis le princeps, puis les autres membres`() {
        val reconnu = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
        assertEquals("Ramipril biogaran 5 mg", reconnu.specialite.libelleCourt)
        assertEquals("Ramipril 5 mg", reconnu.groupe?.libelleCourt)
        assertEquals(
            listOf("Ramipril biogaran 5 mg", "Triatec 5 mg", "Ramipril arrow 5 mg"),
            reconnu.substituables.map { it.libelleCourt },
        )
        assertEquals(listOf("Triatec 5 mg"), reconnu.princeps.map { it.libelleCourt })
    }

    @Test
    fun `le princeps scanné n'apparaît qu'une fois, en premier`() {
        val reconnu = base.reconnaitre(CIP_TRIATEC)!!
        assertEquals(listOf("Triatec 5 mg", "Ramipril arrow 5 mg", "Ramipril biogaran 5 mg"), reconnu.substituables.map { it.libelleCourt })
    }

    @Test
    fun `le champ filtre les substituables par le début des mots, sans casse ni accents`() {
        val reconnu = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
        assertEquals(listOf("Triatec 5 mg"), reconnu.substituables("TRI").map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 5 mg", "Ramipril arrow 5 mg"), reconnu.substituables("ramipril").map { it.libelleCourt })
        assertEquals(reconnu.substituables, reconnu.substituables("  "))
        assertEquals(emptyList(), reconnu.substituables("5 m kardegic"))
    }

    @Test
    fun `un produit sans groupe générique n'a pas de substituables`() {
        val reconnu = base.reconnaitre(CIP_LEVOTHYROX)!!
        assertNull(reconnu.groupe)
        assertEquals(emptyList(), reconnu.princeps)
        assertEquals(listOf("Levothyrox 75 microgrammes"), reconnu.substituables.map { it.libelleCourt })
    }

    @Test
    fun `pour la saisie, une boîte de générique propose d'abord le groupe, présélectionné, puis le princeps`() {
        val reconnu = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), reconnu.choix("").map { it.libelleCourt })
        assertEquals<EntreeMedicament?>(base.groupe("101"), reconnu.preselection)
    }

    @Test
    fun `pour la saisie, une boîte de marque propose aussi le groupe en tête, mais la marque scannée est présélectionnée`() {
        val reconnu = base.reconnaitre(CIP_TRIATEC)!!
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), reconnu.choix("").map { it.libelleCourt })
        assertEquals<EntreeMedicament?>(base.specialite("60001"), reconnu.preselection)
    }

    @Test
    fun `les génériques de laboratoire n'apparaissent que si le filtre contient le nom du laboratoire`() {
        val reconnu = base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!
        assertEquals(listOf("Ramipril 5 mg"), reconnu.choix("ramipril 5").map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 5 mg"), reconnu.choix("ramipril bio").map { it.libelleCourt })
        assertEquals(listOf("Ramipril arrow 5 mg"), reconnu.choix("ARROW").map { it.libelleCourt })
        assertEquals(listOf("Triatec 5 mg"), reconnu.choix("tri").map { it.libelleCourt })
        assertEquals(emptyList(), reconnu.choix("kardegic"))
    }

    @Test
    fun `une boîte sans groupe générique ne propose qu'elle-même, présélectionnée`() {
        val reconnu = base.reconnaitre(CIP_LEVOTHYROX)!!
        assertEquals(listOf("Levothyrox 75 microgrammes"), reconnu.choix("").map { it.libelleCourt })
        assertEquals<EntreeMedicament>(reconnu.specialite, reconnu.preselection)
    }

    @Test
    fun `le produit copie le nom, le conditionnement et les unités par boîte lus dans la base`() {
        assertEquals(
            Produit("3400930000038", "Ramipril biogaran 5 mg", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90),
            base.reconnaitre(CIP_RAMIPRIL_BIOGARAN)!!.produit,
        )
        assertNull(base.reconnaitre(CIP_LEVOTHYROX)!!.produit.unitesParBoite)
    }

    @Test
    fun `un CIP13 absent de la base, ou dont la spécialité a disparu, n'est pas reconnu`() {
        assertNull(base.reconnaitre(CIP_INCONNU))
        assertNull(base.reconnaitre(CIP_SPECIALITE_DISPARUE))
    }

    @Test
    fun `quand un groupe a plusieurs princeps, ils viennent tous avant les autres génériques`() {
        val base = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("1", "PANTOPRAZOLE EG 20 mg, comprimé gastro-résistant", listOf("pantoprazole")),
                SpecialiteFaux("2", "INIPOMP 20 mg, comprimé gastro-résistant", listOf("pantoprazole")),
                SpecialiteFaux("3", "EUPANTOL 20 mg, comprimé gastro-résistant", listOf("pantoprazole")),
                SpecialiteFaux("4", "PANTOPRAZOLE BIOGARAN 20 mg, comprimé gastro-résistant", listOf("pantoprazole")),
            ),
            groupes = listOf(
                GroupeFaux("711", "PANTOPRAZOLE 20 mg - EUPANTOL 20 mg, comprimé gastro-résistant", listOf("1", "2", "3", "4"), princeps = setOf("2", "3")),
            ),
            presentations = listOf(PresentationFaux(CIP_TRIATEC, "4", "plaquette(s) de 28 comprimé(s)", 28)),
        )
        val reconnu = base.reconnaitre(CIP_TRIATEC)!!
        assertEquals(
            listOf("Pantoprazole biogaran 20 mg", "Eupantol 20 mg", "Inipomp 20 mg", "Pantoprazole eg 20 mg"),
            reconnu.substituables.map { it.libelleCourt },
        )
        assertEquals(listOf("Eupantol 20 mg", "Inipomp 20 mg"), reconnu.princeps.map { it.libelleCourt })
    }
}
