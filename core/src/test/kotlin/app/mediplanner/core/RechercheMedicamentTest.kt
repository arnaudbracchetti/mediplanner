package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RechercheMedicamentTest {
    private val base = BaseMedicamentsEnMemoire.demo()

    @Test
    fun `une substance tapée propose ses groupes génériques, puis leurs princeps, sans les génériques de laboratoire`() {
        val r = base.rechercher("rami")
        assertEquals(listOf("Ramipril 2,5 mg", "Ramipril 5 mg", "Triatec 2,5 mg", "Triatec 5 mg"), r.map { it.libelleCourt })
        assertEquals(listOf(true, true, false, false), r.map { it is GroupeGenerique })
    }

    @Test
    fun `ramipril 5 propose le nom sans laboratoire, puis Triatec 5 mg, sans Ramipril Arrow ni Ramipril Biogaran`() {
        val r = base.rechercher("ramipril 5")
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), r.map { it.libelleCourt })
        assertEquals("Triatec", (r.first() as GroupeGenerique).princeps)
    }

    @Test
    fun `le nom du laboratoire tapé retrouve son générique, puisque le groupe ne correspond plus`() {
        assertEquals(listOf("Ramipril biogaran 5 mg"), base.rechercher("ramipril biogaran").map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 5 mg"), base.rechercher("ramipril bio 5").map { it.libelleCourt })
    }

    @Test
    fun `une marque hors groupe reste proposée après les groupes, et les génériques d'un groupe non proposé restent`() {
        val base = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("1", "TAHOR 10 mg, comprimé pelliculé", listOf("atorvastatine calcique trihydratée")),
                SpecialiteFaux("2", "ATORVASTATINE BIOGARAN 10 mg, comprimé pelliculé", listOf("atorvastatine calcique trihydratée")),
                SpecialiteFaux("3", "ATORVASTATINE ARROW 20 mg, comprimé pelliculé", listOf("atorvastatine calcique trihydratée")),
                SpecialiteFaux("4", "ATORVASTATINE MARQUE 40 mg, comprimé pelliculé", listOf("atorvastatine calcique trihydratée")),
            ),
            groupes = listOf(
                GroupeFaux("10", "ATORVASTATINE CALCIQUE TRIHYDRATEE équivalant à 10 mg ATORVASTATINE - TAHOR 10 mg, comprimé pelliculé", listOf("1", "2")),
                GroupeFaux("20", "ATORVASTATINE CALCIQUE TRIHYDRATEE équivalant à 20 mg ATORVASTATINE - TAHOR 20 mg, comprimé pelliculé", listOf("3"), princeps = emptySet()),
            ),
        )
        // le groupe 20 n'a pas de princeps commercialisé ici : son générique est masqué quand même
        assertEquals(
            listOf("Atorvastatine 10 mg", "Atorvastatine 20 mg", "Tahor 10 mg", "Atorvastatine marque 40 mg"),
            base.rechercher("atorvastatine").map { it.libelleCourt },
        )
    }

    @Test
    fun `le libellé court d'un groupe ne garde que la substance et son dosage, sans sel ni « équivalant à »`() {
        fun court(nom: String) = GroupeGenerique("1", "$nom - PRINCEPS 10 mg, comprimé").libelleCourt
        assertEquals("Atorvastatine 10 mg", court("ATORVASTATINE CALCIQUE TRIHYDRATEE équivalant à 10 mg ATORVASTATINE"))
        assertEquals("Pantoprazole 20 mg", court("PANTOPRAZOLE SODIQUE SESQUIHYDRATE équivalant à PANTOPRAZOLE 20 mg"))
        assertEquals("Quinapril 20 mg", court("QUINAPRIL (CHLOHRYDRATE DE) équivalant à QUINAPRIL 20 mg"))
        assertEquals("Levothyroxine 75 microgrammes", court("LEVOTHYROXINE SODIQUE 75 microgrammes"))
        assertEquals("Metformine 500 mg", court("METFORMINE (CHLORHYDRATE DE) 500 mg"))
        assertEquals("Amlodipine 10 mg + valsartan 160 mg", court("AMLODIPINE (BESILATE D') équivalant à AMLODIPINE 10 mg + VALSARTAN 160 mg"))
        assertEquals(
            "Ezetimibe 10 mg + atorvastatine 20 mg",
            court("EZETIMIBE 10 mg + ATORVASTATINE CALCIQUE TRIHYDRATEE équivalent à ATORVASTATINE 20 mg"),
        )
        assertEquals("Acide valproique 250 mg", court("DIVALPROATE DE SODIUM équivalant à ACIDE VALPROIQUE 250 mg"))
        assertEquals("Vardenafil 20 mg", court("VARDENAFIL (CHLORHYDRATE DE) TRIHYDRATE équivalant VARDENAFIL 20 mg"))
        assertEquals("Cisatracurium 2 mg/ml", court("BESILATE DE CISATRACURIUM équivalant à CISATRACURIUM 2 mg/ml"))
        assertEquals("Perindopril 4 mg", court("PERINDOPRIL TERT-BUTYLAMINE 4 mg"))
        assertEquals("Cabergoline 0,5 mg", court("CABERGOLINE 0,5 mg,"))
        assertEquals("Magnesium 470 mg + pyridoxine 5 mg", court("MAGNESIUM (LACTATE DE) DIHYDRATE 470 mg + PYRIDOXINE (CHLORHYDRATE DE) 5 mg"))
        assertEquals("Ramipril 5 mg", court("RAMIPRIL 5 mg"))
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
        val (kardegic, princeps) = base.rechercher("acetylsalicylate")
        assertIs<GroupeGenerique>(kardegic)
        assertEquals("Kardegic 75 mg", princeps.libelleCourt)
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
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), base.rechercher("ramipril 5 mg").map { it.libelleCourt })
        assertEquals(listOf("Levothyrox 75 microgrammes"), base.rechercher("lévothyroxine 75").map { it.libelleCourt })
    }

    @Test
    fun `une spécialité qui n'est plus commercialisée n'est pas proposée, mais se relit et se reconnaît au scan`() {
        val base = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("1", "TRIATEC 1,25 mg, comprimé", listOf("ramipril"), commercialisee = false),
                SpecialiteFaux("2", "RAMIPRIL BIOGARAN 1,25 mg, comprimé", listOf("ramipril")),
                SpecialiteFaux("3", "QUINAPRIL BIOGARAN 20 mg, comprimé", listOf("quinapril"), commercialisee = false),
                SpecialiteFaux("4", "PARACETAMOL TEVA 500 mg, gélule", listOf("paracétamol"), commercialisee = false),
            ),
            groupes = listOf(
                GroupeFaux("372", "RAMIPRIL 1,25 mg - TRIATEC 1,25 mg, comprimé", listOf("1", "2")),
                GroupeFaux("100", "QUINAPRIL 20 mg - ACUITEL 20 mg, comprimé", listOf("3")),
            ),
            presentations = listOf(PresentationFaux(CIP_TRIATEC, "1", "plaquette(s) de 30 comprimé(s)", 30)),
        )
        assertEquals(listOf("Ramipril 1,25 mg"), base.rechercher("ramipril").map { it.libelleCourt })
        assertEquals(listOf("Ramipril biogaran 1,25 mg"), base.rechercher("ramipril biogaran").map { it.libelleCourt })
        assertEquals(emptyList(), base.rechercher("triatec"))
        assertEquals(emptyList(), base.rechercher("quinapril"))
        assertEquals(emptyList(), base.rechercher("paracetamol"))
        assertEquals(listOf("Ramipril biogaran 1,25 mg"), base.membres("372").map { it.specialite.libelleCourt })
        assertEquals("Triatec 1,25 mg", base.lire(Rattachement.Specialite("1"))?.libelleCourt)
        assertEquals("Triatec 1,25 mg", base.reconnaitre(CIP_TRIATEC)?.specialite?.libelleCourt)
    }
}
