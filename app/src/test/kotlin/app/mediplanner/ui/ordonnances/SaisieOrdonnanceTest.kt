package app.mediplanner.ui.ordonnances

import app.mediplanner.core.Effet
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class SaisieOrdonnanceTest {
    private val aujourdhui = LocalDate(2026, 12, 13)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
    }

    private fun enTeteRemplie() = SaisieOrdonnance.nouvelle(aujourdhui)
        .avecPrescripteur("Dr Martin")
        .avecFinDeValidite(LocalDate(2027, 12, 13))

    @Test
    fun `Ajouter une ligne ouvre la recherche vide`() {
        val s = enTeteRemplie().ouvrirRecherche()
        assertEquals(Etape.Recherche(""), s.etape)
    }

    @Test
    fun `au pas de ½, 1 le matin demande deux plus du matin puis Ajouter la ligne`() {
        val apresRecherche = enTeteRemplie().ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel()
        val s = apresRecherche.plus(Moment.MATIN).plus(Moment.MATIN).ajouterLigne()
        assertEquals(Etape.EnTete, s.etape)
        assertEquals(Quantite.unites(1), s.brouillon.lignes.single().dose(Moment.MATIN))
        val unSeulToucher = apresRecherche.plus(Moment.MATIN).ajouterLigne()
        assertEquals(Quantite.DEMI, unSeulToucher.brouillon.lignes.single().dose(Moment.MATIN))
    }

    @Test
    fun `Utiliser le texte tel quel ouvre la posologie d'une ligne libre`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("Préparation magistrale ").utiliserTelQuel()
        val etape = assertIs<Etape.Posologie>(s.etape)
        assertEquals("Préparation magistrale", etape.ligne.libelle)
        assertNull(etape.ligne.rattachement)
    }

    @Test
    fun `revenir en arrière remonte les étapes, puis quitte la saisie depuis l'en-tête`() {
        val posologie = enTeteRemplie().ouvrirRecherche().taper("Ramipril").utiliserTelQuel()
        val recherche = posologie.retour()!!
        assertEquals(Etape.Recherche("Ramipril"), recherche.etape)
        val enTete = recherche.retour()!!
        assertEquals(Etape.EnTete, enTete.etape)
        assertNull(enTete.retour())
    }

    @Test
    fun `seule la validation produit des effets à enregistrer`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel().plus(Moment.MATIN).ajouterLigne()
        val resultat = s.valider(Ordonnances(emptyList()), ids)
        val creee = resultat.ordonnances.liste.single()
        assertEquals(listOf(Effet.OrdonnanceCreee(creee), Effet.PrisesARecalculer), resultat.effets)
    }

    private val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")

    @Test
    fun `les résultats arrivés pour un texte déjà remplacé sont ignorés`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("ram").taper("rami")
        assertEquals(emptyList(), (s.avecResultats("ram", listOf(ramipril)).etape as Etape.Recherche).resultats)
        assertEquals(listOf(ramipril), (s.avecResultats("rami", listOf(ramipril)).etape as Etape.Recherche).resultats)
    }

    @Test
    fun `choisir un résultat ouvre la posologie préremplie, avec un libellé qu'on peut corriger`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("rami").avecResultats("rami", listOf(ramipril)).choisir(ramipril)
        val etape = assertIs<Etape.Posologie>(s.etape)
        assertEquals("Ramipril 5 mg", etape.ligne.libelle)
        assertEquals(Rattachement.GroupeGenerique("9001"), etape.ligne.rattachement)
        assertEquals(ramipril, etape.entree)
        val corrige = s.avecLibelle("Ramipril 5mg Biogaran").plus(Moment.SOIR).ajouterLigne()
        assertEquals("Ramipril 5mg Biogaran", corrige.brouillon.lignes.single().libelle)
        assertEquals(Rattachement.GroupeGenerique("9001"), corrige.brouillon.lignes.single().rattachement)
    }
}
