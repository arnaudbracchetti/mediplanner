package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val BASE = BaseMedicamentsEnMemoire.demo()

private fun ligne(libelle: String, rattachement: Rattachement? = null) =
    LigneOrdonnance(LigneId("l1"), libelle, UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)), rattachement = rattachement)

private fun produit(cip13: String, nom: String) = Produit(cip13, nom, "30 comprimé(s)", 30)

class MedicamentPrescritTest {
    @Test
    fun `un produit de la spécialité à laquelle la prescription est rattachée est le médicament prescrit, pas un équivalent`() {
        val triatec = ligne("Triatec 5 mg", Rattachement.Specialite("60001"))

        assertTrue(BASE.estLeMedicamentPrescrit(produit(CIP_TRIATEC, "TRIATEC 5 mg, comprimé sécable"), triatec))
        assertFalse(BASE.estLeMedicamentPrescrit(produit(CIP_RAMIPRIL_BIOGARAN, "Ramipril Biogaran 5 mg"), triatec))
    }

    @Test
    fun `pour une prescription libre ou rattachée à un groupe, seul un produit de même libellé est le médicament prescrit`() {
        val libre = ligne("Cosimprel 5 mg/10 mg comprimé pelliculé sécable")
        val groupe = ligne("Ramipril 5 mg", Rattachement.GroupeGenerique("101"))

        assertTrue(BASE.estLeMedicamentPrescrit(produit(CIP_INCONNU, "COSIMPREL 5 mg/10 mg, comprimé pelliculé sécable"), libre))
        assertFalse(BASE.estLeMedicamentPrescrit(produit(CIP_INCONNU, "Cosimprel 10 mg/10 mg comprimé"), libre))
        assertFalse(BASE.estLeMedicamentPrescrit(produit(CIP_RAMIPRIL_BIOGARAN, "Ramipril Biogaran 5 mg"), groupe))
    }
}
