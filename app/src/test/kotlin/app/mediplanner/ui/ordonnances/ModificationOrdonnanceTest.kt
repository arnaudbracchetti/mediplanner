package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Effet
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Mention
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ModificationOrdonnanceTest {
    private val aujourdhui = LocalDate(2026, 12, 20)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private val ordonnances = Ordonnances(emptyList()).creer(
        BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13))
            .avecPrescripteur("Dr Martin")
            .avecDuree(12)
            .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
            .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR).plus(Moment.SOIR)),
        ids,
    ).ordonnances
    private val martin = ordonnances.liste.single()
    private val ouverte = ModificationOrdonnance.de(martin)

    @Test
    fun `Modifier une ligne ouvre l'écran de posologie prérempli, et le valider la rend modifiée`() {
        val posologie = ouverte.modifierLigne(0)
        val etape = assertIs<Etape.Posologie>(posologie.etape)
        assertEquals(Quantite.DEMI, etape.ligne.dose(Moment.MATIN))
        assertEquals(0, etape.cible)
        val s = posologie.plus(Moment.MATIN).ajouterLigne()
        assertEquals(Etape.EnTete, s.etape)
        assertIs<Mention.Modifiee>(s.brouillon.revue.lignes[0].mention)
    }

    @Test
    fun `revenir de l'écran de posologie d'une ligne modifiée ne change rien`() {
        val s = ouverte.modifierLigne(0).plus(Moment.MATIN).retour()!!
        assertEquals(Etape.EnTete, s.etape)
        assertEquals(ouverte.brouillon, s.brouillon)
    }

    @Test
    fun `l'unité de ligne d'une ligne existante ne se change pas`() {
        val s = ouverte.modifierLigne(0).avecUnite(UniteLigne.SACHET)
        assertEquals(UniteLigne.COMPRIME, assertIs<Etape.Posologie>(s.etape).ligne.unite)
    }

    @Test
    fun `une ligne ajoutée passe par la recherche, puis est nouvelle`() {
        val s = ouverte.ouvrirRecherche().taper("Kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne()
        assertEquals(Etape.EnTete, s.etape)
        assertEquals(Mention.Nouvelle, s.brouillon.revue.lignes[2].mention)
    }

    @Test
    fun `une ligne ajoutée qui correspond à une ligne retirée propose Remettre la ligne`() {
        val posologie = ouverte.retirerLigne(1).ouvrirRecherche().taper("Ramipril 5 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).ajouterLigne()
        assertEquals(1, assertIs<Etape.Posologie>(posologie.etape).proposition)

        val remise = posologie.remettreLaLigne()
        assertEquals(Etape.EnTete, remise.etape)
        assertEquals(2, remise.brouillon.revue.lignes.size)
        assertIs<Mention.Modifiee>(remise.brouillon.revue.lignes[1].mention)

        val nouvelle = posologie.ajouterNouvelleLigne()
        assertEquals(listOf(Mention.Inchangee, Mention.Retiree, Mention.Nouvelle), nouvelle.brouillon.revue.lignes.map { it.mention })

        assertNull(assertIs<Etape.Posologie>(posologie.fermerProposition().etape).proposition)
    }

    private val avecDurand = Ordonnances(
        ordonnances.liste + Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Durand").avecDuree(12)
                .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI)),
            ids,
        ).ordonnances.liste,
    )

    @Test
    fun `une ligne ajoutée déjà sur une autre ordonnance active avertit, et L'ajouter quand même la rend nouvelle`() {
        val posologie = ModificationOrdonnance.de(martin, avecDurand).ouvrirRecherche().taper("Kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne()
        assertEquals("Dr Durand", assertIs<Etape.Posologie>(posologie.etape).doublon?.prescripteur)
        assertEquals(2, posologie.brouillon.revue.lignes.size)

        assertEquals(2, posologie.nePasAjouter().brouillon.revue.lignes.size)
        assertEquals(Mention.Nouvelle, posologie.ajouterQuandMeme().brouillon.revue.lignes[2].mention)
    }

    @Test
    fun `l'ordonnance qu'on modifie ne déclenche pas l'avertissement, ni une ligne qu'on modifie`() {
        val ouverte = ModificationOrdonnance.de(martin, avecDurand)
        val ajout = ouverte.ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).ajouterLigne()
        assertEquals(Mention.Nouvelle, ajout.brouillon.revue.lignes[2].mention)
        val modifiee = ouverte.modifierLigne(0).avecLibelle("Kardégic 75 mg").ajouterLigne()
        assertEquals(Etape.EnTete, modifiee.etape)
    }

    @Test
    fun `Ajouter une nouvelle ligne au lieu de la remettre avertit encore d'un doublon`() {
        val durandAvecRamipril = Ordonnances(
            ordonnances.liste + Ordonnances(emptyList()).creer(
                BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Durand").avecDuree(12)
                    .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR)),
                ids,
            ).ordonnances.liste,
        )
        val posologie = ModificationOrdonnance.de(martin, durandAvecRamipril).retirerLigne(1)
            .ouvrirRecherche().taper("Ramipril 5 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.SOIR).ajouterLigne()
        val etape = assertIs<Etape.Posologie>(posologie.ajouterNouvelleLigne().etape)
        assertNull(etape.proposition)
        assertEquals("Dr Durand", etape.doublon?.prescripteur)
    }

    @Test
    fun `le récapitulatif s'ouvre seulement s'il y a un changement valide, et le retour y ramène à la revue`() {
        assertEquals(Etape.EnTete, ouverte.ouvrirRecapitulatif().etape)
        val recap = ouverte.avecPrescripteur("Dr Durand").ouvrirRecapitulatif()
        assertEquals(Etape.Recapitulatif, recap.etape)
        assertEquals(Etape.EnTete, recap.retour()!!.etape)
    }

    @Test
    fun `quitter la revue annule tout`() {
        assertNull(ouverte.retirerLigne(0).retour())
    }

    @Test
    fun `seule la validation produit des effets à enregistrer`() {
        val s = ouverte.avecDuree("6").ouvrirRecapitulatif()
        val resultat = s.valider(ordonnances, aujourdhui, ids)
        assertEquals(listOf(Effet.OrdonnanceModifiee(resultat.ordonnances.liste.single()), Effet.PrisesARecalculer), resultat.effets)
    }
}
