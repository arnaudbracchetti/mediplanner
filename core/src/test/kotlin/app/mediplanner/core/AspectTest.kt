package app.mediplanner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private val RAMIPRIL_30 = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
private val RAMIPRIL_90 = Produit("3400930000045", "Ramipril Biogaran 5 mg", "plaquette(s) de 90 comprimé(s)", 90)
private val AUTRE_SPECIALITE = Produit("3400930000069", "Ramipril Zentiva 5 mg", "plaquette(s) de 30 comprimé(s)", 30)

/** CIS des produits de la base : les deux conditionnements de Ramipril Biogaran ont la même spécialité. */
private val CIS = mapOf(RAMIPRIL_30.id to "60001111", RAMIPRIL_90.id to "60001111", AUTRE_SPECIALITE.id to "60002222")
private val SPECIALITES = SpecialitesDesProduits(CIS)

private val ROSE_OVALE = Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.ROSE)

class AspectTest {
    @Test
    fun `un produit jamais corrigé n'a pas d'aspect`() {
        assertNull(Aspects().de(RAMIPRIL_30, SPECIALITES))
    }

    @Test
    fun `une correction vaut pour tous les conditionnements de la même spécialité, pas pour une autre`() {
        val aspects = Aspects().corriger(RAMIPRIL_30, ROSE_OVALE, SPECIALITES).aspects

        assertEquals(ROSE_OVALE, aspects.de(RAMIPRIL_90, SPECIALITES))
        assertNull(aspects.de(AUTRE_SPECIALITE, SPECIALITES))
    }

    @Test
    fun `une correction d'un produit hors base ne vaut que pour lui`() {
        val creme = Produit(ProduitId("hb-1"), null, "Crème au calendula", "tube", null)
        val sirop = Produit(ProduitId("hb-2"), null, "Sirop de la pharmacie", "flacon", null)
        val jaune = Aspect(Silhouette.DePictogramme(Pictogramme.TUBE), Teinte.JAUNE)

        val resultat = Aspects().corriger(creme, jaune, SPECIALITES)

        assertEquals(CorrectionAspect(CleAspect.DeProduit(creme.id), jaune), resultat.correction)
        assertEquals(jaune, resultat.aspects.de(creme, SPECIALITES))
        assertNull(resultat.aspects.de(sirop, SPECIALITES))
    }

    @Test
    fun `un produit corrigé hors base garde son aspect quand la base médicaments finit par le connaître`() {
        val pommade = Produit(ProduitId("hb-3"), "3400930000076", "Pommade cicatrisante", "tube de 30 g", null)
        val jaune = Aspect(Silhouette.DePictogramme(Pictogramme.TUBE), Teinte.JAUNE)
        val aspects = Aspects().corriger(pommade, jaune, SPECIALITES).aspects

        val apresMiseAJour = SpecialitesDesProduits(CIS + (pommade.id to "60005555"))

        assertEquals(jaune, aspects.de(pommade, apresMiseAJour))
    }

    @Test
    fun `une nouvelle correction remplace la précédente`() {
        val gelule = Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.JAUNE, Teinte.ROUGE)
        val aspects = Aspects().corriger(RAMIPRIL_30, ROSE_OVALE, SPECIALITES).aspects.corriger(RAMIPRIL_90, gelule, SPECIALITES).aspects

        assertEquals(gelule, aspects.de(RAMIPRIL_30, SPECIALITES))
    }

    @Test
    fun `seule la gélule a une deuxième couleur`() {
        assertFailsWith<IllegalArgumentException> { Aspect(Silhouette.DeForme(Forme.ROND), Teinte.BLANC, Teinte.BLEU) }
    }

    @Test
    fun `ml, goutte, pulvérisation, dose et application ont un pictogramme fixe, les autres unités une forme`() {
        val attendu = mapOf(
            UniteLigne.COMPRIME to Silhouette.DeForme(Forme.OVALE),
            UniteLigne.GELULE to Silhouette.DeForme(Forme.GELULE),
            UniteLigne.SACHET to Silhouette.DeForme(Forme.SACHET),
            UniteLigne.ML to Silhouette.DePictogramme(Pictogramme.FLACON),
            UniteLigne.GOUTTE to Silhouette.DePictogramme(Pictogramme.GOUTTE),
            UniteLigne.PULVERISATION to Silhouette.DePictogramme(Pictogramme.SPRAY),
            UniteLigne.DOSE to Silhouette.DePictogramme(Pictogramme.SPRAY),
            UniteLigne.APPLICATION to Silhouette.DePictogramme(Pictogramme.TUBE),
            UniteLigne.AUTRE to Silhouette.DeForme(Forme.ROND),
        )
        assertEquals(attendu, UniteLigne.entries.associateWith(::silhouetteDe))
    }

    @Test
    fun `les produits sans aspect d'une prescription sont ceux de ses boîtes en stock, une fois chacun`() {
        val ligne = LigneId("l1")
        fun boite(id: String, produit: Produit, statut: StatutBoite = StatutBoite.FERMEE) = Boite(
            BoiteId(id), produit.id, ligne, Quantite.unites(30), if (statut == StatutBoite.VIDE) Quantite.ZERO else Quantite.unites(30),
            statut, kotlinx.datetime.LocalDate(2026, 12, 1),
        )
        val stock = Stock(
            listOf(RAMIPRIL_30, RAMIPRIL_90, AUTRE_SPECIALITE),
            emptyList(),
            listOf(boite("b1", RAMIPRIL_30), boite("b2", AUTRE_SPECIALITE), boite("b3", AUTRE_SPECIALITE), boite("b4", RAMIPRIL_90, StatutBoite.VIDE)),
        )
        val aspects = Aspects().corriger(RAMIPRIL_90, ROSE_OVALE, SPECIALITES).aspects

        assertEquals(listOf(AUTRE_SPECIALITE), aspects.sansAspect(stock, ligne, SPECIALITES))
        assertEquals(emptyList(), aspects.corriger(AUTRE_SPECIALITE, ROSE_OVALE, SPECIALITES).aspects.sansAspect(stock, ligne, SPECIALITES))
    }

    @Test
    fun `choisir son aspect part de la silhouette de l'unité, sans couleur, et rien ne s'enregistre avant une teinte`() {
        val choix = ChoixAspect.pour(UniteLigne.COMPRIME, null)

        assertEquals(Forme.entries, choix.formes)
        assertEquals(Silhouette.DeForme(Forme.OVALE), choix.silhouette)
        assertNull(choix.aspect)
        assertEquals(Aspect(Silhouette.DeForme(Forme.ROND), Teinte.BLANC), choix.choisirForme(Forme.ROND).choisirCouleur(Teinte.BLANC).aspect)
    }

    @Test
    fun `la deuxième couleur n'est demandée que pour la gélule, et se perd en changeant de forme`() {
        val gelule = ChoixAspect.pour(UniteLigne.COMPRIME, null).choisirForme(Forme.GELULE).choisirCouleur(Teinte.JAUNE).choisirCouleurSecondaire(Teinte.ROUGE)

        assertEquals(true, gelule.deuxiemeCouleur)
        assertEquals(Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.JAUNE, Teinte.ROUGE), gelule.aspect)
        val rond = gelule.choisirForme(Forme.ROND)
        assertEquals(false, rond.deuxiemeCouleur)
        assertEquals(Aspect(Silhouette.DeForme(Forme.ROND), Teinte.JAUNE), rond.aspect)
    }

    @Test
    fun `un pictogramme fixe ne propose que la couleur`() {
        val choix = ChoixAspect.pour(UniteLigne.ML, null)

        assertEquals(emptyList(), choix.formes)
        assertEquals(Silhouette.DePictogramme(Pictogramme.FLACON), choix.choisirForme(Forme.ROND).silhouette)
        assertEquals(Aspect(Silhouette.DePictogramme(Pictogramme.FLACON), Teinte.BLEU), choix.choisirCouleur(Teinte.BLEU).aspect)
    }

    @Test
    fun `choisir son aspect repart de l'aspect déjà connu`() {
        val choix = ChoixAspect.pour(UniteLigne.COMPRIME, ROSE_OVALE)

        assertEquals(ROSE_OVALE, choix.aspect)
    }
}
