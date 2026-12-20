package app.mediplanner.ui.ordonnances

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Devenir
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.queDeviennentCesBoites
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueDeviennentEtatTest {
    private val aujourdhui = LocalDate(2026, 12, 20)

    private fun ligne(id: String, libelle: String, unite: UniteLigne = UniteLigne.COMPRIME) =
        LigneOrdonnance(LigneId(id), libelle, unite, Posologie.de(Moment.SOIR to Quantite.unites(1)))

    private val ramipril = ligne("l1", "Ramipril 5 mg")
    private val kardegic = ligne("l2", "Kardégic 75 mg", UniteLigne.SACHET)
    private val ramiprilRoux = ligne("l3", "Ramipril 5 mg")
    private val ramiprilDupont = ligne("l4", "Ramipril 5 mg")
    private val martin = Ordonnance(OrdonnanceId("o1"), LocalDate(2026, 10, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(ramipril, kardegic))
    private val roux = Ordonnance(OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Roux", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ramiprilRoux))
    private val dupont = Ordonnance(OrdonnanceId("o3"), LocalDate(2026, 12, 5), "Dr Dupont", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE, listOf(ramiprilDupont))

    private val pRamipril = Produit("3400930000069", "Ramipril Arrow 10 mg", "30 comprimé(s)", 30)
    private val pKardegic = Produit("3400930000076", "Kardégic 75 mg", "30 sachet(s)", 30)

    private fun boite(id: String, ligne: LigneOrdonnance, produit: Produit = pRamipril, restantes: Int = 30) =
        Boite(BoiteId(id), produit.id, ligne.id, Quantite.unites(30), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

    private fun eq(produit: Produit, ligne: LigneOrdonnance, ratio: Int = 1) = Equivalence(produit.id, ligne.id, Quantite.unites(ratio))

    @Test
    fun `une rangée par prescription, chaque boîte avec ses choix, « Compter pour » présélectionné`() {
        val biogaran = Produit("3400930000083", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
        val stock = Stock(
            listOf(pRamipril, pKardegic, biogaran),
            listOf(eq(pRamipril, ramipril, 2), eq(pRamipril, ramiprilRoux, 2), eq(biogaran, ramipril), eq(pKardegic, kardegic)),
            listOf(boite("b1", ramipril, restantes = 12), boite("b2", ramipril, biogaran), boite("b3", kardegic, pKardegic, 1)),
        )
        val avant = Ordonnances(listOf(martin, roux))
        val geste = avant.archiver(martin.id, aujourdhui)

        val feuille = feuilleDevenir(stock.queDeviennentCesBoites(avant, geste), stock, geste.ordonnances, "Archiver l'ordonnance")

        assertEquals("Que deviennent ces boîtes ?", feuille.titre)
        assertEquals(
            listOf(
                RangeeDevenirEtat(
                    ramipril.id, "Ramipril 5 mg", "2 boîtes · 54 comprimés",
                    listOf(
                        BoiteDevenirEtat(
                            BoiteId("b1"), "Ramipril Arrow 10 mg · entamée · 12 comprimés",
                            listOf(
                                OptionDevenir("Compter pour Ramipril 5 mg (Dr Roux)", Devenir.CompterPour(ramiprilRoux.id), choisie = true),
                                OptionDevenir("Hors traitement", Devenir.HorsTraitement, choisie = false),
                            ),
                            sansCompatible = null,
                        ),
                        BoiteDevenirEtat(BoiteId("b2"), "Ramipril Biogaran 5 mg · entamée · 30 comprimés", emptyList(), "Passe hors traitement, à rapporter en pharmacie"),
                    ),
                ),
                RangeeDevenirEtat(
                    kardegic.id, "Kardégic 75 mg", "1 boîte · 1 sachet",
                    listOf(BoiteDevenirEtat(BoiteId("b3"), "Kardégic 75 mg · entamée · 1 sachet", emptyList(), "Passe hors traitement, à rapporter en pharmacie")),
                ),
            ),
            feuille.rangees,
        )
        assertNull(feuille.avertissement)
        assertEquals("Archiver l'ordonnance", feuille.bouton)
        assertTrue(feuille.peutValider)
    }

    @Test
    fun `plusieurs prescriptions compatibles, aucune présélection et le bouton bloqué`() {
        val stock = Stock(listOf(pRamipril), listOf(eq(pRamipril, ramipril), eq(pRamipril, ramiprilRoux), eq(pRamipril, ramiprilDupont)), listOf(boite("b1", ramipril)))
        val avant = Ordonnances(listOf(martin, roux, dupont))
        val geste = avant.archiver(martin.id, aujourdhui)

        val feuille = feuilleDevenir(stock.queDeviennentCesBoites(avant, geste), stock, geste.ordonnances, "Archiver l'ordonnance")

        assertEquals(
            listOf("Compter pour Ramipril 5 mg (Dr Roux)", "Compter pour Ramipril 5 mg (Dr Dupont)", "Hors traitement"),
            feuille.rangees.single().boites.single().options.map { it.texte },
        )
        assertTrue(feuille.rangees.single().boites.single().options.none { it.choisie })
        assertFalse(feuille.peutValider)
    }

    @Test
    fun `quand aucune prescription n'est compatible, un simple avertissement`() {
        val stock = Stock(listOf(pKardegic), listOf(eq(pKardegic, kardegic)), listOf(boite("b1", kardegic, pKardegic)))
        val avant = Ordonnances(listOf(martin, roux))
        val geste = avant.archiver(martin.id, aujourdhui)

        val feuille = feuilleDevenir(stock.queDeviennentCesBoites(avant, geste), stock, geste.ordonnances, "Archiver l'ordonnance")

        assertEquals("Ces boîtes passent hors traitement, à rapporter en pharmacie.", feuille.avertissement)
        assertNull(feuille.rangees.single().boites.single().sansCompatible)
        assertTrue(feuille.peutValider)
    }

    @Test
    fun `les boîtes passées sans question sur la nouvelle ordonnance sont mentionnées, pas celles des prescriptions reprises`() {
        val reprise = ramipril.copy(id = LigneId("l5"), reprend = ramipril.id)
        val kardegic160 = ligne("l6", "Kardégic 160 mg", UniteLigne.SACHET)
        val nouvelle = Ordonnance(
            OrdonnanceId("o4"), aujourdhui, "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.EN_ATTENTE,
            listOf(reprise, kardegic160), remplace = martin.id,
        )
        val stock = Stock(
            listOf(pRamipril, pKardegic),
            listOf(eq(pRamipril, ramipril), eq(pKardegic, kardegic), eq(pKardegic, kardegic160)),
            listOf(boite("b1", ramipril), boite("b2", kardegic, pKardegic), boite("b3", kardegic, pKardegic)),
        )
        val avant = Ordonnances(listOf(martin, nouvelle))
        val geste = avant.demarrer(nouvelle.id, aujourdhui)

        assertEquals(
            "Les 2 boîtes de Kardégic 75 mg comptent maintenant pour Kardégic 160 mg.",
            mentionTransferts(stock.queDeviennentCesBoites(avant, geste)),
        )
    }
}
