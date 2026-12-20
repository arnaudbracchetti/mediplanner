package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Saisir « Paracétamol 1 g » : la dénomination commune d'une composition sans groupe générique (ADR 0018). */
class DenominationCommuneTest {
    private val base = BaseMedicamentsEnMemoire.paracetamol()

    @Test
    fun `paracétamol 1 propose Paracétamol 1 g en comprimé, gélule et sachet, puis les marques, sans les génériques de laboratoire`() {
        val r = base.rechercher("paracétamol 1")
        assertEquals(
            listOf("Paracétamol 1 g", "Paracétamol 1 g", "Paracétamol 1 g", "Dafalgan 1000 mg", "Doliprane 1000 mg", "Doliprane 1000 mg", "Doliprane 1000 mg"),
            r.map { it.libelleCourt },
        )
        assertEquals(listOf(UniteLigne.COMPRIME, UniteLigne.GELULE, UniteLigne.SACHET), r.take(3).map { it.unite })
        assertEquals(List(3) { true } + List(4) { false }, r.map { it is DenominationCommune })
    }

    @Test
    fun `le nom du laboratoire tapé retrouve son générique, puisque la dénomination commune ne correspond plus`() {
        assertEquals(listOf("Paracetamol arrow 1 g"), base.rechercher("paracetamol arrow").map { it.libelleCourt })
        assertEquals(listOf("Paracetamol accord 500 mg"), base.rechercher("paracétamol acc 500").map { it.libelleCourt })
    }

    @Test
    fun `une association se trouve par chacune de ses substances, et sa marque reste`() {
        assertEquals(listOf("Codéine 30 mg + paracétamol 500 mg", "Dafalgan codeine"), base.rechercher("codéine").map { it.libelleCourt })
        assertEquals(
            listOf("Codéine 30 mg + paracétamol 500 mg", "Paracétamol 500 mg", "Doliprane 500 mg"),
            base.rechercher("paracetamol 500").map { it.libelleCourt },
        )
    }

    @Test
    fun `les groupes génériques et les dénominations communes d'une même substance sont en tête, groupes d'abord`() {
        val base = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("1", "LEVOTHYROX 75 microgrammes, comprimé sécable", listOf("lévothyroxine sodique")),
                SpecialiteFaux("2", "LEVOTHYROX 88 microgrammes, comprimé sécable", listOf("lévothyroxine sodique")),
                SpecialiteFaux("3", "LEVOTHYROXINE SODIQUE BIOGARAN 88 microgrammes, comprimé", listOf("lévothyroxine sodique")),
            ),
            groupes = listOf(GroupeFaux("10", "LEVOTHYROXINE SODIQUE 75 microgrammes - LEVOTHYROX 75 microgrammes, comprimé sécable", listOf("1"))),
            denominations = listOf(DenominationCommuneFaux("levothyroxine 88", "Lévothyroxine 88 µg", UniteLigne.COMPRIME, listOf("2", "3"))),
        )
        assertEquals(
            listOf("Levothyroxine 75 microgrammes", "Lévothyroxine 88 µg", "Levothyrox 75 microgrammes", "Levothyrox 88 microgrammes"),
            base.rechercher("levothyrox").map { it.libelleCourt },
        )
    }

    @Test
    fun `choisir une dénomination commune crée une ligne rattachée à elle, avec son unité`() {
        val gelule = base.rechercher("paracetamol 1").filterIsInstance<DenominationCommune>().single { it.unite == UniteLigne.GELULE }
        val ligne = BrouillonLigne.depuis(gelule)
        assertEquals("Paracétamol 1 g", ligne.libelle)
        assertEquals(UniteLigne.GELULE, ligne.unite)
        assertEquals(Rattachement.DenominationCommune("paracetamol 1000 mg / gelule"), ligne.rattachement)
    }

    @Test
    fun `une dénomination commune se relit par sa clé, et disparue elle se lit comme une ligne libre`() {
        assertEquals("Paracétamol 500 mg", base.lire(Rattachement.DenominationCommune("paracetamol 500 mg / comprime"))?.libelleCourt)
        assertNull(base.lire(Rattachement.DenominationCommune("paracetamol 1000 mg / suppositoire")))
    }

    @Test
    fun `une spécialité connaît sa dénomination commune, qui connaît ses spécialités commercialisées`() {
        assertEquals("paracetamol 1000 mg / gelule", base.denominationCommuneDeLaSpecialite("70005")?.cle)
        assertNull(base.denominationCommuneDeLaSpecialite("70010"))
        assertEquals(
            listOf("Doliprane 500 mg", "Paracetamol accord 500 mg"),
            base.specialitesDeLaDenominationCommune("paracetamol 500 mg / comprime").map { it.libelleCourt }.sorted(),
        )
    }

    @Test
    fun `« Saisir à la main » ouvre les dénominations communes en spécialités, de chaque laboratoire`() {
        assertEquals(
            listOf("Doliprane 1000 mg", "Paracetamol arrow 1 g", "Paracetamol biogaran 1 g", "Dafalgan 1000 mg", "Doliprane 1000 mg", "Doliprane 1000 mg"),
            base.rechercherSpecialites("paracetamol 1").specialites.map { it.libelleCourt },
        )
    }

    @Test
    fun `une dénomination commune dosée en sel garde le sel dans son libellé, et masque quand même le générique de laboratoire`() {
        val base = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("1", "ACTISKENAN 10 mg, gélule", listOf("sulfate de morphine")),
                SpecialiteFaux("2", "MORPHINE ARROW 10 mg, gélule", listOf("sulfate de morphine")),
            ),
            groupes = emptyList(),
            denominations = listOf(DenominationCommuneFaux("morphine sulfate 10 mg / gelule", "Morphine (sulfate) 10 mg", UniteLigne.GELULE, listOf("1", "2"))),
        )
        assertEquals(listOf("Morphine (sulfate) 10 mg", "Actiskenan 10 mg"), base.rechercher("morphine").map { it.libelleCourt })
    }

    @Test
    fun `les substances se lisent dans le libellé sans sel ni dosage, même un libellé mal formé`() {
        assertEquals(
            listOf("morphine", "paracetamol"),
            DenominationCommune("k", "Morphine (sulfate) 10 mg + paracétamol 500 mg", UniteLigne.COMPRIME).substances,
        )
        assertEquals(listOf("codeine"), DenominationCommune("k", "Codéine 30 mg +  + ", UniteLigne.COMPRIME).substances)
        assertEquals(emptyList(), DenominationCommune("k", "", UniteLigne.COMPRIME).substances)
    }
}
