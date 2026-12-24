package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** La dose dessinée (#104) : un morceau pour ½ et ¼, autant de comprimés jusqu'à 3, « ×N » au-delà. */
class DessinDoseTest {
    private val ovale = Silhouette.DeForme(Forme.OVALE)

    private fun dose(q: String, silhouette: Silhouette = ovale) = dessinDose(Quantite.parse(q), silhouette)

    @Test
    fun `une fraction dessine un morceau de la forme`() {
        assertEquals(DessinDose(0, Morceau.DEMI), dose("0,5"))
        assertEquals(DessinDose(0, Morceau.QUART), dose("0,25"))
        assertEquals(DessinDose(0, Morceau.TROIS_QUARTS), dose("0,75"))
    }

    @Test
    fun `jusqu'à 3, autant de comprimés, le dernier coupé si besoin`() {
        assertEquals(DessinDose(1), dose("1"))
        assertEquals(DessinDose(2), dose("2"))
        assertEquals(DessinDose(3), dose("3"))
        assertEquals(DessinDose(1, Morceau.DEMI), dose("1,5"))
    }

    @Test
    fun `au-delà de 3, un comprimé et le nombre`() {
        assertEquals(DessinDose(1, fois = Quantite.unites(4)), dose("4"))
        assertEquals(DessinDose(1, fois = Quantite.parse("3,5")), dose("3,5"))
    }

    @Test
    fun `une fraction qui ne se compte pas en quarts s'écrit, faute de se dessiner`() {
        assertEquals(DessinDose(1, fois = Quantite.parse("0,333")), dose("0,333"))
        // un ratio énorme arrondit la dose à zéro : il reste une forme à dessiner
        assertEquals(DessinDose(1, fois = Quantite.ZERO), dose("0"))
    }

    @Test
    fun `un pictogramme reste entier et seul, quelle que soit la dose`() {
        assertEquals(DessinDose(1), dose("15", Silhouette.DePictogramme(Pictogramme.GOUTTE)))
        assertEquals(DessinDose(1), dose("2,5", Silhouette.DePictogramme(Pictogramme.FLACON)))
    }

    private fun enProduit(dose: String, ratio: String) = doseEnUnitesDeProduit(Quantite.parse(dose), Quantite.parse(ratio)).affichage()

    @Test
    fun `la dose se dit en unités de produit`() {
        assertEquals("½", enProduit("1", "2"))
        assertEquals("2", enProduit("1", "0,5"))
        assertEquals("0,333", enProduit("1", "3"))
        assertEquals("3,333", enProduit("1", "0,3"))
    }

    @Test
    fun `l'arrondi du ratio au millième ne se voit pas dans la dose`() {
        assertEquals("3", enProduit("1", "0,333")) // 5 mg pour 15 mg
        assertEquals("1½", enProduit("1", "0,667")) // 10 mg pour 15 mg
        assertEquals("6", enProduit("1", "0,167")) // 2,5 mg pour 15 mg
    }
}
