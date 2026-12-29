package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import app.mediplanner.core.ProduitReconnu
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Effet
import app.mediplanner.core.DelaiEntrePrises
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.Rythme
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class SaisieOrdonnanceTest {
    private val aujourdhui = LocalDate(2026, 12, 13)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private fun enTeteRemplie() = SaisieOrdonnance.nouvelle(aujourdhui)
        .avecPrescripteur("Dr Martin")
        .avecDuree("12")

    @Test
    fun `Ajouter une ligne ouvre la recherche vide`() {
        val s = enTeteRemplie().ouvrirRecherche()
        assertEquals(Etape.Recherche(""), s.etape)
    }

    @Test
    fun `au pas de ½, 1 le matin demande deux plus du matin puis Ajouter la ligne`() {
        val apresRecherche = enTeteRemplie().ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME)
        val s = apresRecherche.plus(Moment.MATIN).plus(Moment.MATIN).ajouterLigne()
        assertEquals(Etape.EnTete, s.etape)
        assertEquals(Quantite.unites(1), s.brouillon.lignes.single().dose(Moment.MATIN))
        val unSeulToucher = apresRecherche.plus(Moment.MATIN).ajouterLigne()
        assertEquals(Quantite.DEMI, unSeulToucher.brouillon.lignes.single().dose(Moment.MATIN))
    }

    private val durand = Ordonnances(emptyList()).creer(
        SaisieOrdonnance.nouvelle(aujourdhui).avecPrescripteur("Dr Durand").avecDuree("12")
            .ouvrirRecherche().taper("Kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne().brouillon,
        ids,
    ).ordonnances

    private fun kardegicChezMartin() = SaisieOrdonnance.nouvelle(aujourdhui, durand).avecPrescripteur("Dr Martin").avecDuree("12")
        .ouvrirRecherche().taper("kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MIDI).ajouterLigne()

    @Test
    fun `un médicament déjà sur une autre ordonnance active avertit avec son prescripteur, sans ajouter la ligne`() {
        val s = kardegicChezMartin()
        assertEquals("Dr Durand", assertIs<Etape.Posologie>(s.etape).doublon?.prescripteur)
        assertEquals(emptyList(), s.brouillon.lignes)
    }

    @Test
    fun `C'est le même, la ligne n'est pas ajoutée et on revient à l'en-tête`() {
        val s = kardegicChezMartin().nePasAjouter()
        assertEquals(Etape.EnTete, s.etape)
        assertEquals(emptyList(), s.brouillon.lignes)
    }

    @Test
    fun `L'ajouter quand même crée une ligne indépendante, et les deux lignes comptent dans le traitement`() {
        val s = kardegicChezMartin().ajouterQuandMeme()
        assertEquals(Etape.EnTete, s.etape)
        val traitement = s.valider(durand, aujourdhui, ids).ordonnances.traitement
        assertEquals(listOf("Kardégic 75 mg", "kardégic 75 mg"), traitement.map { it.libelle })
        assertEquals(2, traitement.map { it.id }.distinct().size)
    }

    @Test
    fun `une marque et son générique comptent ensemble, Ramipril 5 mg avertit de Triatec 5 mg chez un autre prescripteur`() {
        val triatec = Specialite("60001", "TRIATEC 5 mg, comprimé sécable")
        val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")
        val base = BaseMedicamentsDeTest(groupes = mapOf("60001" to "9001"))
        val roux = Ordonnances(emptyList()).creer(
            SaisieOrdonnance.nouvelle(aujourdhui).avecPrescripteur("Dr Roux").avecDuree("12")
                .ouvrirRecherche().taper("triatec").avecResultats("triatec", listOf(triatec)).choisir(triatec).plus(Moment.SOIR).ajouterLigne(base).brouillon,
            ids,
        ).ordonnances
        val s = SaisieOrdonnance.nouvelle(aujourdhui, roux).avecPrescripteur("Dr Martin").avecDuree("12")
            .ouvrirRecherche().taper("rami").avecResultats("rami", listOf(ramipril)).choisir(ramipril).plus(Moment.SOIR).ajouterLigne(base)
        val doublon = assertIs<Etape.Posologie>(s.etape).doublon
        assertEquals("Dr Roux", doublon?.prescripteur)
        assertEquals("Triatec 5 mg", doublon?.ligne?.libelle)
    }

    @Test
    fun `fermer l'avertissement laisse sur l'écran de posologie`() {
        val etape = assertIs<Etape.Posologie>(kardegicChezMartin().fermerDoublon().etape)
        assertNull(etape.doublon)
        assertEquals("kardégic 75 mg", etape.ligne.libelle)
    }

    @Test
    fun `Utiliser le texte tel quel ouvre la posologie d'une ligne libre`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("Préparation magistrale ").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME)
        val etape = assertIs<Etape.Posologie>(s.etape)
        assertEquals("Préparation magistrale", etape.ligne.libelle)
        assertNull(etape.ligne.rattachement)
    }

    @Test
    fun `revenir en arrière remonte les étapes, puis quitte la saisie depuis l'en-tête`() {
        val posologie = enTeteRemplie().ouvrirRecherche().taper("Ramipril").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME)
        val recherche = posologie.retour()!!
        assertEquals(Etape.Recherche("Ramipril"), recherche.etape)
        val enTete = recherche.retour()!!
        assertEquals(Etape.EnTete, enTete.etape)
        assertNull(enTete.retour())
    }

    @Test
    fun `seule la validation produit des effets à enregistrer`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("Levothyrox 75").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).plus(Moment.MATIN).ajouterLigne()
        val resultat = s.valider(Ordonnances(emptyList()), aujourdhui, ids)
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

    @Test
    fun `unité et choix fin passent de l'écran de posologie à la ligne ajoutée`() {
        val s = enTeteRemplie().ouvrirRecherche().taper("Kardégic 75 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME)
            .avecUnite(UniteLigne.SACHET)
            .choisir(Moment.MIDI, Quantite.unites(2))
            .ajouterLigne()
        val ligne = s.brouillon.lignes.single()
        assertEquals(UniteLigne.SACHET, ligne.unite)
        assertEquals(Quantite.unites(2), ligne.dose(Moment.MIDI))
    }

    private val triatec = Specialite("69000001", "TRIATEC 5 mg, comprimé sécable")
    private val biogaran = Specialite("69000003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable")
    private val arrow = Specialite("69000009", "RAMIPRIL ARROW 5 mg, comprimé sécable")
    private val biogaranReconnu = ProduitReconnu(
        Presentation("3400930000038", biogaran.cis, "plaquette(s) PVC aluminium de 90 comprimé(s)", 90),
        biogaran,
        ramipril,
        listOf(biogaran, triatec, arrow),
        listOf(triatec),
    )
    private val levothyrox = Specialite("69000007", "LEVOTHYROX 75 microgrammes, comprimé sécable")
    private val levothyroxReconnu = ProduitReconnu(
        Presentation("3400930000021", levothyrox.cis, "plaquette(s) de 30 comprimé(s)", 30),
        levothyrox,
        null,
        listOf(levothyrox),
        emptyList(),
    )

    private fun scan() = enTeteRemplie().ouvrirRecherche().taper("rami").ouvrirScan()

    @Test
    fun `Scanner une boîte ouvre le scan depuis la recherche, et le retour y ramène sans perdre le texte`() {
        val s = scan()
        assertEquals(Etape.Scan("rami"), s.etape)
        assertEquals(Etape.Recherche("rami"), s.retour()!!.etape)
    }

    @Test
    fun `un CIP13 inconnu affiche Boîte non reconnue et revient à la recherche, d'où l'on peut rescanner`() {
        val s = scan().produitLu(null)
        val recherche = assertIs<Etape.Recherche>(s.etape)
        assertEquals("rami", recherche.texte)
        assertEquals(BOITE_NON_RECONNUE, recherche.message)
        assertEquals(Etape.Scan("rami"), s.ouvrirScan().etape)
        assertNull((s.taper("ramip").etape as Etape.Recherche).message)
    }

    @Test
    fun `un produit d'un groupe générique ouvre les substituables, le groupe présélectionné pour une boîte de générique`() {
        val etape = assertIs<Etape.Substituables>(scan().produitLu(biogaranReconnu).etape)
        assertEquals(biogaranReconnu, etape.reconnu)
        assertEquals<EntreeMedicament>(ramipril, etape.choisie)
        assertEquals("", etape.filtre)
    }

    @Test
    fun `choisir le groupe ouvre la posologie de la ligne, rattachée au groupe, avec le produit scanné`() {
        val etape = assertIs<Etape.Posologie>(scan().produitLu(biogaranReconnu).choisirSubstituable().etape)
        assertEquals("Ramipril 5 mg", etape.ligne.libelle)
        assertEquals(Rattachement.GroupeGenerique(ramipril.code), etape.ligne.rattachement)
        assertEquals<EntreeMedicament?>(ramipril, etape.entree)
        assertEquals(biogaranReconnu.produit, etape.ligne.produitScanne)
    }

    @Test
    fun `choisir le princeps dans les substituables ouvre la posologie de la ligne, rattachée au princeps`() {
        val s = scan().produitLu(biogaranReconnu).selectionner(triatec).choisirSubstituable()
        val etape = assertIs<Etape.Posologie>(s.etape)
        assertEquals("Triatec 5 mg", etape.ligne.libelle)
        assertEquals(Rattachement.Specialite("69000001"), etape.ligne.rattachement)
        assertEquals<EntreeMedicament?>(triatec, etape.entree)
        assertEquals(biogaranReconnu.produit, etape.ligne.produitScanne)
    }

    @Test
    fun `le filtre garde la sélection tant qu'elle reste visible, sinon sélectionne le premier visible`() {
        val s = scan().produitLu(biogaranReconnu).filtrerSubstituables("tri")
        assertEquals<EntreeMedicament?>(triatec, (s.etape as Etape.Substituables).selection)
        val aucun = s.filtrerSubstituables("kardegic")
        assertNull((aucun.etape as Etape.Substituables).selection)
        assertIs<Etape.Substituables>(aucun.choisirSubstituable().etape)
        assertEquals<EntreeMedicament?>(ramipril, (s.filtrerSubstituables("").etape as Etape.Substituables).selection)
        assertEquals<EntreeMedicament?>(biogaran, (s.filtrerSubstituables("biogaran").etape as Etape.Substituables).selection)
    }

    @Test
    fun `un produit sans groupe préremplit directement la ligne avec ce produit`() {
        val etape = assertIs<Etape.Posologie>(scan().produitLu(levothyroxReconnu).etape)
        assertEquals("Levothyrox 75 microgrammes", etape.ligne.libelle)
        assertEquals(levothyroxReconnu.produit, etape.ligne.produitScanne)
    }

    private val paracetamol1g = DenominationCommune("paracetamol 1000 mg / comprime", "Paracétamol 1 g", UniteLigne.COMPRIME)
    private val doliprane = Specialite("70001", "DOLIPRANE 1000 mg, comprimé")
    private val paracetamolBiogaran = Specialite("70003", "PARACETAMOL BIOGARAN 1 g, comprimé")
    private val paracetamolBiogaranReconnu = ProduitReconnu(
        Presentation("3400930000113", paracetamolBiogaran.cis, "plaquette(s) de 8 comprimé(s)", 8),
        paracetamolBiogaran,
        null,
        listOf(paracetamolBiogaran),
        emptyList(),
        paracetamol1g,
        listOf(doliprane, paracetamolBiogaran),
    )

    @Test
    fun `un produit sans groupe mais avec une dénomination commune ouvre les substituables, elle présélectionnée`() {
        val etape = assertIs<Etape.Substituables>(scan().produitLu(paracetamolBiogaranReconnu).etape)
        assertEquals<EntreeMedicament>(paracetamol1g, etape.choisie)
    }

    @Test
    fun `choisir la dénomination commune ouvre la posologie de la ligne, rattachée à elle, avec son libellé court et son unité`() {
        val etape = assertIs<Etape.Posologie>(scan().produitLu(paracetamolBiogaranReconnu).choisirSubstituable().etape)
        assertEquals("Paracétamol 1 g", etape.ligne.libelle)
        assertEquals(UniteLigne.COMPRIME, etape.ligne.unite)
        assertEquals(Rattachement.DenominationCommune("paracetamol 1000 mg / comprime"), etape.ligne.rattachement)
        assertEquals<EntreeMedicament?>(paracetamol1g, etape.entree)
        assertEquals(paracetamolBiogaranReconnu.produit, etape.ligne.produitScanne)
    }

    @Test
    fun `le produit scanné et son équivalence ne sont créés qu'à la validation`() {
        val saisie = scan().produitLu(biogaranReconnu).choisirSubstituable().plus(Moment.SOIR).ajouterLigne()
        assertNull(saisie.retour())
        val effets = saisie.valider(Ordonnances(emptyList()), aujourdhui, ids).effets
        val ligne = effets.filterIsInstance<Effet.OrdonnanceCreee>().single().ordonnance.lignes.single()
        assertEquals(Effet.ProduitCree(biogaranReconnu.produit), effets[1])
        assertEquals(Effet.EquivalenceCreee(Equivalence(ProduitId("3400930000038"), ligne.id, Quantite.unites(1))), effets[2])
    }

    @Test
    fun `la durée se tape en chiffres, vide pour une ordonnance ponctuelle sans durée`() {
        val s = SaisieOrdonnance.nouvelle(aujourdhui).ponctuelle()
        assertEquals(7, s.avecDuree("7").brouillon.dureeNombre)
        assertEquals(10, s.avecDuree("1 0 j").brouillon.dureeNombre)
        assertNull(s.avecDuree("").brouillon.dureeNombre)
        assertEquals(999, s.avecDuree("99999").brouillon.dureeNombre)
    }

    @Test
    fun `les jours cochés passent de l'écran de posologie à la ligne enregistrée`() {
        val posologie = enTeteRemplie().ouvrirRecherche().taper("Méthotrexate 2,5 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME)
            .plus(Moment.MATIN)
            .avecRythme(ChoixRythme.CERTAINS_JOURS)
        assertEquals(posologie, posologie.ajouterLigne())
        val s = posologie.basculerJour(DayOfWeek.MONDAY).ajouterLigne()
        val ligne = s.valider(Ordonnances(emptyList()), aujourdhui, ids).ordonnances.liste.single().lignes.single()
        assertEquals(Rythme.CertainsJours(setOf(DayOfWeek.MONDAY)), ligne.rythme)
    }

    @Test
    fun `en si besoin, le compteur par prise et le délai donnent ceux de la ligne enregistrée`() {
        val posologie = enTeteRemplie().ouvrirRecherche().taper("Doliprane 1000 mg").utiliserTelQuel().avecUnite(UniteLigne.COMPRIME).avecRythme(ChoixRythme.SI_BESOIN)
        val s = posologie.plusParPrise().plusParPrise().plusParPrise().moinsParPrise().ajouterLigne()
        val ligne = s.valider(Ordonnances(emptyList()), aujourdhui, ids).ordonnances.liste.single().lignes.single()
        assertEquals(Rythme.SiBesoin(Quantite.unites(1)), ligne.rythme)
        val espacee = posologie.plusParPrise().plusDelai().plusDelai().plusDelai().moinsDelai().ajouterLigne()
            .valider(Ordonnances(emptyList()), aujourdhui, ids).ordonnances.liste.single().lignes.single()
        assertEquals(Rythme.SiBesoin(Quantite.DEMI, DelaiEntrePrises(2)), espacee.rythme)
        val quart = posologie.choisirParPrise(Quantite.QUART)
        assertEquals(Quantite.QUART, assertIs<Etape.Posologie>(quart.etape).ligne.parPrise)
        assertFalse(assertIs<Etape.Posologie>(posologie.etape).ligne.peutAjouter)
    }
}
