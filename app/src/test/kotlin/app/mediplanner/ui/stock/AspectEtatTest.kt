package app.mediplanner.ui.stock

import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.ChoixAspect
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Forme
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Quantite
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.SpecialitesDesProduits
import app.mediplanner.core.Silhouette
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.Teinte
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 19)
private val RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val SIROP = LigneOrdonnance(LigneId("l2"), "Toplexil sirop", UniteLigne.ML, Posologie.de(Moment.SOIR to Quantite.unites(5)))
private val ORDONNANCES = Ordonnances(
    listOf(
        Ordonnance(
            OrdonnanceId("o1"), LocalDate(2026, 11, 2), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE,
            listOf(RAMIPRIL, SIROP),
        ),
    ),
)

private val BIOGARAN_30 = Produit("3400930000038", "Ramipril Biogaran 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
private val BIOGARAN_90 = Produit("3400930000045", "Ramipril Biogaran 5 mg", "plaquette(s) de 90 comprimé(s)", 90)
private val HORS_BASE = Produit(ProduitId("hb-1"), null, "Sirop de la pharmacie", "flacon de 150 ml", null)

private fun boite(id: String, ligne: LigneId, produit: Produit) =
    Boite(BoiteId(id), produit.id, ligne, Quantite.unites(30), Quantite.unites(30), StatutBoite.FERMEE, LocalDate(2026, 12, 1))

private val STOCK = Stock(
    listOf(BIOGARAN_30, BIOGARAN_90, HORS_BASE),
    listOf(
        Equivalence(BIOGARAN_30.id, RAMIPRIL.id, Quantite.unites(1)),
        Equivalence(BIOGARAN_90.id, RAMIPRIL.id, Quantite.unites(1)),
        Equivalence(HORS_BASE.id, SIROP.id, Quantite.unites(1)),
    ),
    listOf(boite("b1", RAMIPRIL.id, BIOGARAN_30), boite("b2", SIROP.id, HORS_BASE)),
)

/** Les deux conditionnements de Ramipril Biogaran ont la même spécialité ; le sirop hors base n'en a pas. */
private val SPECIALITES = SpecialitesDesProduits(mapOf(BIOGARAN_30.id to "60001111", BIOGARAN_90.id to "60001111"))
private val ROSE = Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ROSE)

class AspectEtatTest {
    private fun carte(aspects: Aspects, ligne: LigneId) =
        ongletStock(ORDONNANCES, STOCK, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, AspectsConnus(aspects, SPECIALITES))
            .let { it.reste + it.alerte?.cartes.orEmpty() }.single { it.ligne == ligne }

    @Test
    fun `la vignette porte la silhouette en pointillé tant qu'un produit en stock n'a pas d'aspect, puis le dessin de la boîte décomptée`() {
        assertEquals(DessinPrescription(Silhouette.DeForme(Forme.OVALE), null), carte(Aspects(), RAMIPRIL.id).dessin)
        assertEquals(DessinPrescription(Silhouette.DePictogramme(Pictogramme.FLACON), null), carte(Aspects(), SIROP.id).dessin)

        // réglé sur l'autre conditionnement de la même spécialité
        val regle = Aspects().corriger(BIOGARAN_90, ROSE, SPECIALITES).aspects
        assertEquals(DessinPrescription(Silhouette.DeForme(Forme.ROND), ROSE), carte(regle, RAMIPRIL.id).dessin)
    }

    @Test
    fun `quand tous les produits ont un aspect, la vignette dessine celui de la boîte qui sera décomptée`() {
        val triatec = Produit("3400930000052", "Triatec 5 mg", "plaquette(s) de 30 comprimé(s)", 30)
        val jaune = Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.JAUNE)
        // l'entamée passe avant la fermée entrée plus tôt (§8.5)
        val entamee = Boite(BoiteId("b3"), triatec.id, RAMIPRIL.id, Quantite.unites(30), Quantite.unites(12), StatutBoite.ENTAMEE, LocalDate(2026, 12, 10))
        val stock = STOCK.copy(
            produits = STOCK.produits + triatec,
            equivalences = STOCK.equivalences + Equivalence(triatec.id, RAMIPRIL.id, Quantite.unites(1)),
            boites = STOCK.boites + entamee,
        )
        val specialites = SpecialitesDesProduits(SPECIALITES.cis + (triatec.id to "60002222"))
        val aspects = Aspects().corriger(BIOGARAN_30, ROSE, specialites).aspects.corriger(triatec, jaune, specialites).aspects

        val carte = ongletStock(ORDONNANCES, stock, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, AspectsConnus(aspects, specialites))
            .let { it.reste + it.alerte?.cartes.orEmpty() }.single { it.ligne == RAMIPRIL.id }
        assertEquals(DessinPrescription(Silhouette.DeForme(Forme.OVALE), jaune), carte.dessin)
    }

    @Test
    fun `une prescription sans boîte n'a pas de dessin sur sa vignette`() {
        val vide = STOCK.copy(boites = emptyList())
        val carte = ongletStock(ORDONNANCES, vide, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, AspectsConnus(Aspects(), SPECIALITES))
            .let { it.reste + it.alerte?.cartes.orEmpty() }.single { it.ligne == RAMIPRIL.id }
        assertNull(carte.dessin)
    }

    @Test
    fun `dans le détail, chaque produit porte son dessin, ou sa silhouette en pointillé tant que son aspect n'est pas connu`() {
        val regle = AspectsConnus(Aspects().corriger(BIOGARAN_30, ROSE, SPECIALITES).aspects, SPECIALITES)
        val sirop = checkNotNull(detailPrescription(SIROP.id, ORDONNANCES, STOCK, emptyList(), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false, aspects = regle))
        val ramipril = checkNotNull(detailPrescription(RAMIPRIL.id, ORDONNANCES, STOCK, emptyList(), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, false, aspects = regle))

        assertEquals(DessinProduit(HORS_BASE.id, Silhouette.DePictogramme(Pictogramme.FLACON), null, "Choisir son aspect"), sirop.produits.single().dessin)
        assertEquals(DessinProduit(BIOGARAN_30.id, Silhouette.DeForme(Forme.ROND), ROSE, "Changer son aspect"), ramipril.produits.single().dessin)
    }

    @Test
    fun `choisir son aspect propose quatre formes et douze teintes nommées, et rien à enregistrer avant une teinte`() {
        val etat = choisirAspect(BIOGARAN_30, UniteLigne.COMPRIME, ChoixAspect.pour(UniteLigne.COMPRIME, null), horsBase = false)

        assertEquals("Choisir son aspect", etat.titre)
        assertEquals("Ramipril Biogaran 5 mg", etat.produit)
        assertEquals("Vaut pour toutes les boîtes de ce médicament, quel que soit le conditionnement.", etat.portee)
        assertEquals(listOf("ovale", "rond", "gélule", "sachet"), etat.formes.map { it.libelle })
        assertEquals(listOf(true, false, false, false), etat.formes.map { it.choisie })
        assertEquals(
            listOf("blanc", "jaune", "rose", "rouge", "orange", "bleu", "vert", "brun", "gris", "violet", "beige", "transparent"),
            etat.couleurs.teintes.map { it.libelle },
        )
        assertEquals("Couleur", etat.couleurs.titre)
        assertNull(etat.deuxiemeCouleur)
        assertNull(etat.apercu.aspect)
        assertFalse(etat.peutEnregistrer)
    }

    @Test
    fun `une gélule demande la couleur de la tête et celle du corps, et l'aperçu montre le vrai dessin`() {
        val choix = ChoixAspect.pour(UniteLigne.GELULE, null).choisirCouleur(Teinte.JAUNE).choisirCouleurSecondaire(Teinte.ROUGE)
        val etat = choisirAspect(BIOGARAN_30, UniteLigne.GELULE, choix, horsBase = false)

        assertEquals("Couleur de la tête", etat.couleurs.titre)
        assertEquals("Couleur du corps", etat.deuxiemeCouleur?.titre)
        assertEquals(listOf("rouge"), etat.deuxiemeCouleur?.teintes?.filter { it.choisie }?.map { it.libelle })
        assertEquals(Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.JAUNE, Teinte.ROUGE), etat.apercu.aspect)
        assertTrue(etat.peutEnregistrer)
    }

    @Test
    fun `un produit en ml n'a que sa couleur à régler, et un produit hors base ne vaut que pour lui`() {
        val etat = choisirAspect(HORS_BASE, UniteLigne.ML, ChoixAspect.pour(UniteLigne.ML, null).choisirCouleur(Teinte.BRUN), horsBase = true)

        assertEquals(emptyList(), etat.formes)
        assertEquals(Silhouette.DePictogramme(Pictogramme.FLACON), etat.apercu.silhouette)
        assertEquals("Vaut pour ce produit seulement.", etat.portee)
        assertTrue(etat.peutEnregistrer)
    }
}
