package app.mediplanner.ui.stock

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Affectation
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Proposition
import app.mediplanner.core.Reponse
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.Rythme
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.SeuilMinimum
import app.mediplanner.core.UniteSeuil
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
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
private val KARDEGIC = LigneOrdonnance(LigneId("l2"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
private val DOLIPRANE = LigneOrdonnance(LigneId("l3"), "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(1)))
private val RETIREE = LigneOrdonnance(LigneId("l4"), "Amlodipine 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)), retireeLe = LocalDate(2026, 12, 1))

private fun ordonnance(id: String, medecin: String, statut: StatutOrdonnance, vararg lignes: LigneOrdonnance) =
    Ordonnance(OrdonnanceId(id), LocalDate(2026, 11, 2), medecin, Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), statut, lignes.toList())

private val ORDONNANCES = Ordonnances(
    listOf(
        ordonnance("o1", "Dr Martin", StatutOrdonnance.ACTIVE, RAMIPRIL, RETIREE),
        ordonnance("o2", "Dr Nguyen", StatutOrdonnance.ACTIVE, KARDEGIC, DOLIPRANE),
        ordonnance("o3", "Dr Leroy", StatutOrdonnance.EN_ATTENTE, RAMIPRIL.copy(id = LigneId("l9"))),
    ),
)

private val P_RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
private val P_KARDEGIC = Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", null)

private fun boite(id: String, ligne: LigneId, produit: ProduitId, restantes: Int) =
    Boite(BoiteId(id), produit, ligne, Quantite.unites(30), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

private val STOCK = Stock(
    listOf(P_RAMIPRIL, P_KARDEGIC),
    listOf(Equivalence(P_RAMIPRIL.id, RAMIPRIL.id, Quantite.unites(1)), Equivalence(P_KARDEGIC.id, KARDEGIC.id, Quantite.unites(1))),
    listOf(boite("b1", RAMIPRIL.id, P_RAMIPRIL.id, 52), boite("b2", KARDEGIC.id, P_KARDEGIC.id, 6)),
)

class OngletStockEtatTest {
    private val etat = ongletStock(ORDONNANCES, STOCK, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT)

    @Test
    fun `les prescriptions en stock bas sont dans le bandeau, triées par couverture, puis le reste du traitement`() {
        // Kardégic : 6 jours ; Ramipril : 52 jours ; Doliprane : si besoin sans seuil
        assertEquals("Bientôt épuisés", etat.alerte?.titre)
        assertEquals("moins de 7 jours", etat.alerte?.precision)
        assertEquals(listOf("Kardégic 75 mg"), etat.alerte?.cartes?.map { it.libelle })
        assertEquals(listOf("Ramipril 5 mg", "Doliprane 1000 mg"), etat.reste.map { it.libelle })
        assertEquals("Le reste du traitement", etat.titreReste)
    }

    @Test
    fun `la ligne de contexte donne la date, la légende dit ce que comptent les cartes et où tombe l'alerte`() {
        assertEquals("Sam. 19 déc.", etat.contexte)
        assertEquals("Jours de traitement restants. Le pointillé marque l'alerte à 7 jours.", etat.legende)
        val rienDeBas = ongletStock(ORDONNANCES, STOCK, AUJOURDHUI, SeuilCouverture(3))
        assertEquals("Jours de traitement restants. Le pointillé marque l'alerte à 3 jours.", rienDeBas.legende)
        assertNull(rienDeBas.alerte)
        assertNull(ongletStock(Ordonnances(emptyList()), STOCK, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).legende)
    }

    @Test
    fun `le bandeau trie par couverture, la moins couverte d'abord, et suit le seuil réglé`() {
        val etat = ongletStock(ORDONNANCES, STOCK, AUJOURDHUI, SeuilCouverture(30))
        assertEquals("moins de 30 jours", etat.alerte?.precision)
        assertEquals(listOf("Kardégic 75 mg"), etat.alerte?.cartes?.map { it.libelle })
        val tous = ongletStock(ORDONNANCES, STOCK.copy(boites = listOf(boite("b1", RAMIPRIL.id, P_RAMIPRIL.id, 20))), AUJOURDHUI, SeuilCouverture(30))
        assertEquals(listOf("Kardégic 75 mg", "Ramipril 5 mg"), tous.alerte?.cartes?.map { it.libelle })
    }

    @Test
    fun `chaque carte donne le médecin, le stock en unités de la prescription, la couverture en jours et sa jauge`() {
        val ramipril = etat.reste.single { it.libelle == "Ramipril 5 mg" }
        assertEquals(CarteStock(RAMIPRIL.id, "Ramipril 5 mg", "52", "jours", "Dr Martin · 52 comprimés", Jauge(52 / 90f, 7 / 90f, bas = false)), ramipril)
        assertEquals(
            CarteStock(KARDEGIC.id, "Kardégic 75 mg", "6", "jours", "Dr Nguyen · 6 sachets", Jauge(6 / 90f, 7 / 90f, bas = true), listOf(MentionStock.STOCK_BAS)),
            etat.alerte?.cartes?.single(),
        )
    }

    @Test
    fun `une prescription sans boîte a la mention « aucune boîte », une ordonnance expirée la mention « ordonnance expirée »`() {
        val expiree = Ordonnances(
            listOf(
                ordonnance("o1", "Dr Leroy", StatutOrdonnance.ACTIVE, RAMIPRIL).copy(date = LocalDate(2026, 9, 1), nature = Nature.ARenouveler(Duree(3, UniteDuree.MOIS))),
            ),
        )
        val carte = ongletStock(expiree, STOCK.copy(boites = emptyList()), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).alerte!!.cartes.single()
        assertEquals(listOf(MentionStock.AUCUNE_BOITE, MentionStock.ORDONNANCE_EXPIREE), carte.mentions)
        // un seul médecin : il ne lève aucun doute, la carte ne le répète pas
        assertEquals("", carte.detail)
        assertEquals(Jauge(0f, 7 / 90f, bas = true), carte.jauge)
    }

    @Test
    fun `une ordonnance expirée n'a pas de mention tant que la prescription n'est pas en stock bas`() {
        val expiree = Ordonnances(
            listOf(ordonnance("o1", "Dr Leroy", StatutOrdonnance.ACTIVE, RAMIPRIL).copy(date = LocalDate(2026, 9, 1))),
        )
        assertEquals(emptyList(), ongletStock(expiree, STOCK, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).reste.single().mentions)
    }

    @Test
    fun `pour une ponctuelle avec durée, le pointillé de la jauge est au seuil plafonné aux jours restants`() {
        // du 14 au 21 décembre : il reste 3 jours le 19
        val ponctuelle = Ordonnances(
            listOf(ordonnance("o1", "Dr Durand", StatutOrdonnance.ACTIVE, RAMIPRIL).copy(date = LocalDate(2026, 12, 14), nature = Nature.Ponctuelle(Duree(8, UniteDuree.JOURS)))),
        )
        val stock = STOCK.copy(boites = listOf(boite("b1", RAMIPRIL.id, P_RAMIPRIL.id, 6)))
        val carte = ongletStock(ponctuelle, stock, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).reste.single()
        assertEquals(Jauge(6 / 90f, 3 / 90f, bas = false), carte.jauge)
    }

    @Test
    fun `un « si besoin » compte en unités, jauge pleine à seuil × 90 sur 7, pointillé au même endroit que les autres`() {
        val paracetamol = DOLIPRANE.copy(seuilMinimum = SeuilMinimum(7, UniteSeuil.UNITES))
        val ordonnances = Ordonnances(listOf(ordonnance("o2", "Dr Nguyen", StatutOrdonnance.ACTIVE, paracetamol)))
        val stock = STOCK.copy(
            equivalences = STOCK.equivalences + Equivalence(P_RAMIPRIL.id, DOLIPRANE.id, Quantite.unites(1)),
            boites = listOf(boite("b1", DOLIPRANE.id, P_RAMIPRIL.id, 15)),
        )
        // plein à 7 × 90/7 = 90 comprimés ; 15 → un sixième
        val carte = ongletStock(ordonnances, stock, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).reste.single()
        assertEquals(CarteStock(DOLIPRANE.id, "Doliprane 1000 mg", "15", "comprimés", "si besoin · alerte sous 7 comprimés", Jauge(15 / 90f, 7 / 90f, bas = false)), carte)

        val sous = ongletStock(ordonnances, stock.copy(boites = listOf(boite("b1", DOLIPRANE.id, P_RAMIPRIL.id, 3))), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT)
        assertEquals(listOf(MentionStock.STOCK_BAS), sous.alerte!!.cartes.single().mentions)
    }

    @Test
    fun `un « si besoin » sans seuil n'a pas de pointillé, sa jauge est pleine à deux boîtes, et une prescription sans boîte le dit`() {
        val stock = STOCK.copy(
            equivalences = STOCK.equivalences + Equivalence(P_RAMIPRIL.id, DOLIPRANE.id, Quantite.unites(1)),
            boites = listOf(boite("b1", DOLIPRANE.id, P_RAMIPRIL.id, 15)),
        )
        // deux boîtes de 30
        val carte = ongletStock(ORDONNANCES, stock, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).reste.single { it.ligne == DOLIPRANE.id }
        assertEquals(Jauge(.25f, null, bas = false), carte.jauge)
        assertEquals("Dr Nguyen · si besoin", carte.detail)

        val vide = etat.reste.single { it.ligne == DOLIPRANE.id }
        assertEquals(CarteStock(DOLIPRANE.id, "Doliprane 1000 mg", "0", "comprimé", "Dr Nguyen · si besoin · aucune boîte", Jauge(0f, null, bas = false)), vide)
    }

    @Test
    fun `l'écran sans traitement l'explique`() {
        assertEquals(null, etat.vide)
        assertEquals(
            "Aucune ordonnance en cours : ajoute d'abord tes ordonnances, puis entre tes boîtes.",
            ongletStock(Ordonnances(emptyList()), STOCK, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT).vide,
        )
    }

    @Test
    fun `le mot « ligne » n'apparaît jamais`() {
        val cartes = etat.reste + etat.alerte!!.cartes
        val textes = cartes.flatMap { listOf(it.libelle, it.couverture, it.unite, it.detail) + it.mentions.map { m -> m.libelle } } +
            listOfNotNull(etat.contexte, etat.legende, etat.alerte!!.titre, etat.alerte!!.precision, etat.titreReste)
        assertTrue(textes.none { "ligne" in it.lowercase() })
    }

    @Test
    fun `la barre du bas compte les prescriptions en stock bas`() {
        assertEquals(1, prescriptionsEnStockBas(ORDONNANCES, STOCK, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT))
        assertEquals(2, prescriptionsEnStockBas(ORDONNANCES, STOCK.copy(boites = emptyList()), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT))
    }
}

class RecapitulatifEntreeEtatTest {
    private val brouillon = BrouillonEntree()
        .ajouter(P_RAMIPRIL, RAMIPRIL.id).ajouter(P_RAMIPRIL, RAMIPRIL.id)
        .ajouter(P_KARDEGIC, KARDEGIC.id)

    @Test
    fun `une rangée par produit et par prescription, avec « ×N » et les unités par boîte préremplies`() {
        val etat = recapitulatifEntree(brouillon, ORDONNANCES)

        assertEquals("3 boîtes à entrer", etat.titre)
        assertEquals(
            RangeeRecap(
                "Ramipril Biogaran 5 mg", "×2", "pour Ramipril 5 mg · Dr Martin", "30", "comprimés par boîte",
                actions = listOf(ActionRangee.CHANGER),
                menu = listOf(ActionRangee.ENTAMEE, ActionRangee.RETIRER_UNE, ActionRangee.RETIRER),
            ),
            etat.rangees[0],
        )
        assertEquals(
            RangeeRecap("Kardégic 75 mg", "×1", "pour Kardégic 75 mg · Dr Nguyen", "", "sachets par boîte", aRemplir = true,
                actions = listOf(ActionRangee.CHANGER), menu = listOf(ActionRangee.ENTAMEE, ActionRangee.RETIRER_UNE),
            ),
            etat.rangees[1],
        )
        assertFalse(etat.boutonActif)
        assertEquals("Entrer en stock", etat.bouton)
    }

    @Test
    fun `le bouton final est permis quand chaque rangée a ses unités`() {
        val etat = recapitulatifEntree(brouillon.avecUnitesParBoite(1, 30), ORDONNANCES)
        assertTrue(etat.boutonActif)
        assertFalse(etat.rangees[1].aRemplir)
    }

    @Test
    fun `sans boîte lue, le récapitulatif invite à scanner`() {
        val etat = recapitulatifEntree(BrouillonEntree(), ORDONNANCES)
        assertEquals("Aucune boîte", etat.titre)
        assertFalse(etat.boutonActif)
    }

    @Test
    fun `la confirmation compte les boîtes entrées`() {
        assertEquals("3 boîtes entrées", confirmationEntree(3))
        assertEquals("1 boîte entrée", confirmationEntree(1))
    }
}

class CommencerUneOrdonnanceEtatTest {
    private val leroy = OrdonnanceId("o3")
    private val brouillon = BrouillonEntree(BrouillonEntree().ajouter(P_RAMIPRIL, RAMIPRIL.id).rangees, listOf(Proposition(leroy)))

    @Test
    fun `en tête du récapitulatif, un bandeau par ordonnance en attente propose de la commencer`() {
        val etat = recapitulatifEntree(brouillon, ORDONNANCES)

        assertEquals(
            listOf(BandeauCommencer(leroy, "Ces boîtes sont pour la nouvelle ordonnance du Dr Leroy, pas encore commencée. La commencer ? Ses médicaments compteront dans ton traitement.", "Commencer", "Pas maintenant")),
            etat.aCommencer,
        )
    }

    @Test
    fun `une fois répondu, le bandeau disparaît`() {
        assertEquals(emptyList(), recapitulatifEntree(brouillon.pasMaintenant(leroy), ORDONNANCES).aCommencer)
        assertEquals(emptyList(), recapitulatifEntree(brouillon.copy(propositions = listOf(Proposition(leroy, Reponse.COMMENCER))), ORDONNANCES).aCommencer)
    }
}

class GeneriquesEtRattachementEtatTest {
    private val zentiva = Produit("3400930000069", "Ramipril Zentiva 10 mg", "30 comprimé(s)", 30)
    private val ligneRamipril = RAMIPRIL.copy(rattachement = Rattachement.GroupeGenerique("101"))
    private val ordonnances = Ordonnances(listOf(ORDONNANCES.liste[0].copy(lignes = listOf(ligneRamipril, RETIREE))) + ORDONNANCES.liste.drop(1))

    private fun rangee(affectation: Affectation, produit: Produit = zentiva) =
        recapitulatifEntree(BrouillonEntree().ajouter(produit, affectation), ordonnances).rangees.single()

    @Test
    fun `un générique proposé par le groupe montre sa prescription et permet d'en changer`() {
        val r = rangee(Affectation.Generique(RAMIPRIL.id), P_RAMIPRIL)

        assertEquals("Générique de Ramipril 5 mg · Dr Martin", r.prescription)
        assertEquals(listOf(ActionRangee.CHANGER), r.actions)
        assertEquals(null, r.ratio)
    }

    @Test
    fun `un rattachement à la main montre la phrase du ratio, même quand il vaut 1`() {
        val deux = rangee(Affectation.Manuelle(RAMIPRIL.id, Quantite.unites(2)))
        assertEquals("pour Ramipril 5 mg · Dr Martin", deux.prescription)
        assertEquals(PhraseRatio("1 comprimé de Ramipril Zentiva 10 mg =", "2", "comprimé(s) de Ramipril 5 mg", aRemplir = false), deux.ratio)
        assertEquals(listOf(ActionRangee.CHANGER), deux.actions)

        assertEquals("1", rangee(Affectation.Manuelle(RAMIPRIL.id, Quantite.unites(1))).ratio?.valeur)
        assertEquals("0,5", rangee(Affectation.Manuelle(RAMIPRIL.id, Quantite.DEMI)).ratio?.valeur)
    }

    @Test
    fun `un ratio vide est à remplir et bloque le bouton final, le texte tapé est gardé tel quel`() {
        val brouillon = BrouillonEntree().ajouter(zentiva, Affectation.Manuelle(RAMIPRIL.id, null))

        val etat = recapitulatifEntree(brouillon, ordonnances, ratiosTapes = mapOf(cleRatio(zentiva.id, RAMIPRIL.id) to ""))
        assertEquals(PhraseRatio("1 comprimé de Ramipril Zentiva 10 mg =", "", "comprimé(s) de Ramipril 5 mg", aRemplir = true), etat.rangees.single().ratio)
        assertFalse(etat.boutonActif)

        val enCours = recapitulatifEntree(brouillon.avecRatio(0, Quantite.unites(1)), ordonnances, ratiosTapes = mapOf(cleRatio(zentiva.id, RAMIPRIL.id) to "1,"))
        assertEquals("1,", enCours.rangees.single().ratio?.valeur)
    }

    @Test
    fun `une rangée à choisir propose ses prescriptions, avec leur ordonnance, sans présélection, et bloque le bouton final`() {
        val brouillon = BrouillonEntree().ajouter(P_RAMIPRIL, Affectation.AChoisir(listOf(RAMIPRIL.id, KARDEGIC.id)))

        val etat = recapitulatifEntree(brouillon, ordonnances)

        val r = etat.rangees.single()
        assertEquals("Prescription à choisir", r.prescription)
        assertEquals(
            listOf(
                OptionPrescription(RAMIPRIL.id, "Ramipril 5 mg", "Dr Martin · ordonnance du 2 nov. 2026", "aucune boîte de ce produit"),
                OptionPrescription(KARDEGIC.id, "Kardégic 75 mg", "Dr Nguyen · ordonnance du 2 nov. 2026", "aucune boîte de ce produit"),
            ),
            r.choix,
        )
        assertFalse(etat.boutonActif)
    }

    @Test
    fun `une rangée sans prescription se rattache ou se retire, et bloque le bouton final`() {
        val r = rangee(Affectation.Aucune(prescriptionProbable = true))

        assertEquals("Sur aucune de tes ordonnances en cours", r.prescription)
        assertEquals(listOf(ActionRangee.RATTACHER, ActionRangee.RETIRER_UNE), r.actions)
        assertEquals(null, r.message)
    }

    @Test
    fun `un produit inconnu de la base demande son nom et ses unités, puis se rattache, sans dire de saisir l'ordonnance`() {
        val inconnu = Produit("3400930000090", "", "", null)
        val brouillon = BrouillonEntree().ajouter(inconnu, Affectation.Aucune(prescriptionProbable = false), aCompleter = true)

        val r = recapitulatifEntree(brouillon, ordonnances).rangees.single()
        val nomme = recapitulatifEntree(brouillon.avecNom(0, "Tahor 20 mg"), ordonnances).rangees.single()

        assertEquals("Produit inconnu", r.produit)
        assertEquals(ChampNom("Nom du produit", "", aRemplir = true, aide = "Écris le nom imprimé sur la boîte."), r.nom)
        assertTrue(r.aRemplir)
        assertEquals(null, r.message)
        assertEquals(listOf(ActionRangee.RATTACHER, ActionRangee.RETIRER_UNE), r.actions)
        assertEquals("Produit inconnu", nomme.produit)
        assertEquals(ChampNom("Nom du produit", "Tahor 20 mg", aRemplir = false), nomme.nom)
    }

    @Test
    fun `un produit connu n'a pas de champ de nom`() {
        assertEquals(null, rangee(Affectation.Aucune(prescriptionProbable = true)).nom)
    }

    @Test
    fun `un médicament qui n'est sur aucune ordonnance dit de saisir d'abord l'ordonnance`() {
        val r = rangee(Affectation.Aucune(prescriptionProbable = false))

        assertEquals("Ramipril Zentiva 10 mg n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance.", r.message)
        assertEquals(listOf(ActionRangee.RATTACHER, ActionRangee.RETIRER_UNE), r.actions)
    }

    @Test
    fun `la feuille de rattachement met les probables en tête et donne l'ordonnance de chaque prescription`() {
        val o1 = ordonnances.liste[0]
        val o2 = ordonnances.liste[1]
        val feuille = feuilleRattachement(
            zentiva,
            listOf(PrescriptionARattacher(ligneRamipril, o1, true), PrescriptionARattacher(KARDEGIC, o2, false), PrescriptionARattacher(DOLIPRANE, o2, false)),
        )

        assertEquals("Pour quelle prescription est cette boîte ?", feuille.titre)
        assertEquals("Ramipril Zentiva 10 mg", feuille.produit)
        assertEquals(listOf(OptionPrescription(RAMIPRIL.id, "Ramipril 5 mg", "Dr Martin · ordonnance du 2 nov. 2026")), feuille.probables)
        assertEquals(listOf("Kardégic 75 mg", "Doliprane 1000 mg"), feuille.autres.map { it.libelle })
    }

    @Test
    fun `sans prescription choisie, l'unité n'est pas devinée, et une fois rattachée c'est celle de la prescription`() {
        val gel = Produit("3400930199848", "Arnigel", "1 tube(s) alumino-plastique de 45 g", null)

        assertEquals("unités par boîte", rangee(Affectation.Aucune(true), gel).uniteParBoite)
        assertEquals("unités par boîte", rangee(Affectation.AChoisir(listOf(RAMIPRIL.id, KARDEGIC.id)), gel).uniteParBoite)
        assertEquals("sachets par boîte", rangee(Affectation.Manuelle(KARDEGIC.id, Quantite.unites(1)), gel).uniteParBoite)
    }

    @Test
    fun `le mot « ligne » n'apparaît jamais dans le récapitulatif`() {
        val brouillon = BrouillonEntree()
            .ajouter(zentiva, Affectation.Manuelle(RAMIPRIL.id, Quantite.unites(2)))
            .ajouter(P_KARDEGIC, Affectation.Aucune(false))
        val textes = recapitulatifEntree(brouillon, ordonnances).rangees
            .flatMap { listOfNotNull(it.prescription, it.message, it.ratio?.avant, it.ratio?.apres) + it.actions.map { a -> a.libelle } }
        assertTrue(textes.none { "ligne" in it.lowercase() })
    }
}

class CasCourantsRecapitulatifEtatTest {
    private val leroy = RAMIPRIL.copy(id = LigneId("l8"))
    private val ordonnances = Ordonnances(ORDONNANCES.liste + ordonnance("o4", "Dr Leroy", StatutOrdonnance.ACTIVE, leroy))
    private val stock = Stock(
        listOf(P_RAMIPRIL),
        listOf(Equivalence(P_RAMIPRIL.id, RAMIPRIL.id, Quantite.unites(1)), Equivalence(P_RAMIPRIL.id, leroy.id, Quantite.unites(1))),
        listOf(boite("b1", RAMIPRIL.id, P_RAMIPRIL.id, 12)),
    )
    private val trois = (1..3).fold(BrouillonEntree()) { b, _ -> b.ajouter(P_RAMIPRIL, Affectation.AChoisir(listOf(RAMIPRIL.id, leroy.id))) }

    @Test
    fun `avec plusieurs prescriptions, chacune dit son ordonnance et ce qui lui est déjà affecté de ce produit, sans présélection`() {
        val r = recapitulatifEntree(trois, ordonnances, stock).rangees.single()

        assertEquals("Prescription à choisir", r.prescription)
        assertEquals(
            listOf(
                OptionPrescription(RAMIPRIL.id, "Ramipril 5 mg", "Dr Martin · ordonnance du 2 nov. 2026", "déjà 12 comprimés de ce produit"),
                OptionPrescription(leroy.id, "Ramipril 5 mg", "Dr Leroy · ordonnance du 2 nov. 2026", "aucune boîte de ce produit"),
            ),
            r.choix,
        )
    }

    @Test
    fun `une fois choisie, le sélecteur reste et marque la prescription choisie`() {
        val etat = recapitulatifEntree(trois.choisir(0, leroy.id, stock), ordonnances, stock)

        val r = etat.rangees.single()
        assertEquals("pour Ramipril 5 mg · Dr Leroy", r.prescription)
        assertEquals(listOf(false, true), r.choix.map { it.choisie })
        assertEquals(listOf(ActionRangee.CHANGER), r.actions)
        assertTrue(etat.boutonActif)
    }

    @Test
    fun `une seule prescription possible, pas de sélecteur`() {
        val r = recapitulatifEntree(BrouillonEntree().ajouter(P_RAMIPRIL, RAMIPRIL.id), ORDONNANCES).rangees.single()

        assertEquals(emptyList(), r.choix)
    }

    @Test
    fun `le menu « Corriger » offre la boîte entamée, « Répartir », « Retirer une boîte » et « Retirer toutes ces boîtes » selon les boîtes`() {
        val brouillon = trois.choisir(0, RAMIPRIL.id, stock).ajouter(P_KARDEGIC, KARDEGIC.id).entamer(0)

        val (fermees, entamee, kardegic) = recapitulatifEntree(brouillon, ordonnances, stock).rangees

        assertEquals(listOf(ActionRangee.ENTAMEE, ActionRangee.REPARTIR, ActionRangee.RETIRER_UNE, ActionRangee.RETIRER), fermees.menu)
        assertEquals(listOf(ActionRangee.RETIRER_UNE), entamee.menu)
        assertEquals(listOf(ActionRangee.ENTAMEE, ActionRangee.RETIRER_UNE), kardegic.menu)
        assertEquals(listOf("Une boîte est déjà entamée", "Partager avec une autre prescription", "Retirer une boîte", "Retirer toutes ces boîtes"), fermees.menu.map { it.libelle })
    }

    @Test
    fun `chaque rangée qui a une prescription, ou qui attend un choix, peut changer de prescription`() {
        val brouillon = trois.choisir(0, RAMIPRIL.id, stock).repartir(0, 1).entamer(0).ajouter(P_KARDEGIC, KARDEGIC.id)

        val rangees = recapitulatifEntree(brouillon, ordonnances, stock).rangees

        assertEquals(List(4) { listOf(ActionRangee.CHANGER) }, rangees.map { it.actions })
    }

    @Test
    fun `le mot « rangée » n'apparaît jamais à l'écran`() {
        val brouillon = trois.choisir(0, RAMIPRIL.id, stock).ajouter(P_KARDEGIC, Affectation.Aucune(true))
        val textes = ActionRangee.entries.map { it.libelle } +
            recapitulatifEntree(brouillon, ordonnances, stock, menu = 0, repartition = RepartitionOuverte(0, "1")).rangees
                .flatMap { listOfNotNull(it.prescription, it.message, it.repartition?.question) }
        assertTrue(textes.none { "rangée" in it.lowercase() })
    }

    @Test
    fun `seul le menu touché est ouvert`() {
        val etat = recapitulatifEntree(trois.ajouter(P_KARDEGIC, KARDEGIC.id), ordonnances, stock, menu = 1)

        assertEquals(listOf(false, true), etat.rangees.map { it.menuOuvert })
    }

    @Test
    fun `la boîte entamée a sa rangée ×1 et demande ce qu'il en reste, sans dépasser une boîte pleine`() {
        val entamee = BrouillonEntree().ajouter(P_RAMIPRIL, RAMIPRIL.id).ajouter(P_RAMIPRIL, RAMIPRIL.id).entamer(0)

        val etat = recapitulatifEntree(entamee, ORDONNANCES)
        val r = etat.rangees[1]
        assertEquals("×1", r.fois)
        assertTrue(r.entamee)
        assertFalse(etat.rangees[0].entamee)
        assertEquals(ChampRestantes("Il en reste", "", "comprimés", aRemplir = true, aide = "Compte ce qu'il reste dans la boîte entamée."), r.restantes)
        assertFalse(etat.boutonActif)
        assertEquals(ChampRestantes("Il en reste", "12", "comprimés", aRemplir = false), recapitulatifEntree(entamee.avecUnitesRestantes(1, 12), ORDONNANCES).rangees[1].restantes)
        assertEquals("Pas plus de 30 : c'est une boîte pleine.", recapitulatifEntree(entamee.avecUnitesRestantes(1, 31), ORDONNANCES).rangees[1].restantes?.aide)
        assertEquals(null, etat.rangees[0].restantes)
    }

    @Test
    fun `« Répartir » demande combien de boîtes vont sur une autre prescription, en en laissant au moins une`() {
        fun panneau(texte: String) = recapitulatifEntree(trois, ordonnances, stock, repartition = RepartitionOuverte(0, texte)).rangees.single().repartition

        assertEquals(PanneauRepartition("Combien de ces 3 boîtes vont sur une autre prescription ?", "1", permis = true), panneau("1"))
        assertEquals(false, panneau("3")?.permis)
        assertEquals(false, panneau("")?.permis)
        assertEquals(null, recapitulatifEntree(trois, ordonnances, stock).rangees.single().repartition)
    }

    @Test
    fun `à la réouverture, l'entrée en cours se reprend ou se recommence`() {
        assertEquals(FeuilleRepriseEtat("Une entrée est en cours", "Reprendre l'entrée en cours (3 boîtes)", "Recommencer à zéro"), feuilleReprise(3))
        assertEquals("Reprendre l'entrée en cours (1 boîte)", feuilleReprise(1).reprendre)
    }

    @Test
    fun `le mot « ligne » n'apparaît jamais dans les nouveaux gestes`() {
        val textes = ActionRangee.entries.map { it.libelle } + feuilleReprise(2).let { listOf(it.titre, it.reprendre, it.recommencer) }
        assertTrue(textes.none { "ligne" in it.lowercase() })
    }
}

class BandeauScanTest {
    @Test
    fun `chaque lecture donne son bandeau`() {
        assertEquals("Ramipril Biogaran 5 mg ajouté", bandeauScan(LectureBoite.Ajoutee(BrouillonEntree(), P_RAMIPRIL)))
        assertEquals("Code non reconnu : vise le petit carré imprimé sur la boîte", bandeauScan(LectureBoite.NonReconnue))
        val inconnu = Produit("3400930000090", "", "", null)
        assertEquals(
            "Produit inconnu ajouté : complète-le au récapitulatif",
            bandeauScan(LectureBoite.Ajoutee(BrouillonEntree().ajouter(inconnu, Affectation.Aucune(false), aCompleter = true), inconnu)),
        )
        fun ajoutee(affectation: Affectation) = LectureBoite.Ajoutee(BrouillonEntree().ajouter(P_RAMIPRIL, affectation), P_RAMIPRIL)
        assertEquals("Ramipril Biogaran 5 mg ajouté", bandeauScan(ajoutee(Affectation.Generique(RAMIPRIL.id))))
        assertEquals("Ramipril Biogaran 5 mg ajouté : prescription à choisir", bandeauScan(ajoutee(Affectation.AChoisir(listOf(RAMIPRIL.id)))))
        assertEquals("Ramipril Biogaran 5 mg ajouté : prescription à choisir", bandeauScan(ajoutee(Affectation.Aucune(true))))
        assertEquals(
            "Ramipril Biogaran 5 mg n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance",
            bandeauScan(ajoutee(Affectation.Aucune(false))),
        )
    }

    @Test
    fun `dès la deuxième boîte du même produit, le bandeau compte ses boîtes et change à chaque boîte`() {
        val deux = BrouillonEntree().ajouter(P_RAMIPRIL, Affectation.Generique(RAMIPRIL.id)).ajouter(P_RAMIPRIL, Affectation.Generique(RAMIPRIL.id))
        assertEquals("Ramipril Biogaran 5 mg ajouté (2\u00A0boîtes)", bandeauScan(LectureBoite.Ajoutee(deux, P_RAMIPRIL)))
        val trois = deux.ajouter(P_RAMIPRIL, Affectation.Generique(RAMIPRIL.id))
        assertEquals("Ramipril Biogaran 5 mg ajouté (3\u00A0boîtes)", bandeauScan(LectureBoite.Ajoutee(trois, P_RAMIPRIL)))
        // une boîte entamée sortie dans sa propre rangée compte toujours
        assertEquals("Ramipril Biogaran 5 mg ajouté (3\u00A0boîtes)", bandeauScan(LectureBoite.Ajoutee(trois.entamer(0), P_RAMIPRIL)))
    }

    @Test
    fun `après « Annuler », le bandeau dit quelle boîte a été retirée`() {
        assertEquals("Scan annulé : Ramipril Biogaran 5 mg retiré", bandeauAnnulation(P_RAMIPRIL))
    }

    private fun boite(statut: StatutBoite, ligne: LigneId = RAMIPRIL.id) = Boite(
        BoiteId("b1"), P_RAMIPRIL.id, ligne, Quantite.unites(30), if (statut == StatutBoite.VIDE) Quantite.ZERO else Quantite.unites(30), statut,
        entreeLe = LocalDate(2026, 11, 3), videeLe = LocalDate(2026, 12, 2).takeIf { statut == StatutBoite.VIDE }, serie = "S1",
    )

    @Test
    fun `une boîte déjà scannée, déjà en stock ou vidée le dit`() {
        assertEquals("Boîte déjà scannée", bandeauScan(LectureBoite.DejaScannee))
        assertEquals("Cette boîte est déjà en stock (entrée le 3 nov.)", bandeauScan(LectureBoite.DejaEnStock(boite(StatutBoite.FERMEE))))
        assertEquals("Ramipril Biogaran 5 mg : boîte vidée le 2 déc.", bandeauScan(LectureBoite.Videe(boite(StatutBoite.VIDE), P_RAMIPRIL, peutRevenir = true)))
        assertEquals(
            "Ramipril Biogaran 5 mg : boîte vidée le 2 déc., elle ne peut plus revenir en stock",
            bandeauScan(LectureBoite.Videe(boite(StatutBoite.VIDE), P_RAMIPRIL, peutRevenir = false)),
        )
        assertEquals("Ramipril Biogaran 5 mg : à remettre en stock, dis au récapitulatif ce qu'il en reste", bandeauRemise(P_RAMIPRIL))
    }

    @Test
    fun `une boîte rapportée en pharmacie ou sortie du suivi, rescannée, dit sa cause`() {
        val rapportee = boite(StatutBoite.VIDE).copy(videePar = RaisonAjustement.RAPPORTEE)
        val sortie = boite(StatutBoite.VIDE).copy(videePar = RaisonAjustement.SORTIE_DU_SUIVI)

        assertEquals("Ramipril Biogaran 5 mg : rapportée en pharmacie le 2 déc.", bandeauScan(LectureBoite.Videe(rapportee, P_RAMIPRIL, peutRevenir = false)))
        assertEquals(
            "Ramipril Biogaran 5 mg : gardée hors suivi le 2 déc., elle ne peut plus revenir en stock",
            bandeauScan(LectureBoite.Videe(sortie, P_RAMIPRIL, peutRevenir = false)),
        )
    }

    @Test
    fun `« Remettre en stock » n'est proposé que pour une boîte vidée qui peut revenir`() {
        val peut = LectureBoite.Videe(boite(StatutBoite.VIDE), P_RAMIPRIL, peutRevenir = true)
        assertEquals(peut, aRemettre(peut))
        assertNull(aRemettre(peut.copy(peutRevenir = false)))
        assertNull(aRemettre(LectureBoite.Ajoutee(BrouillonEntree(), P_RAMIPRIL)))
    }

    @Test
    fun `une boîte remise s'affiche sur sa prescription, sans unités par boîte ni changement de prescription, avec ce qu'il en reste`() {
        val rangee = recapitulatifEntree(BrouillonEntree().remettre(boite(StatutBoite.VIDE), P_RAMIPRIL), ORDONNANCES).rangees.single()

        assertTrue(rangee.remise)
        assertEquals("pour Ramipril 5 mg · Dr Martin", rangee.prescription)
        assertEquals(emptyList(), rangee.actions)
        assertEquals(listOf(ActionRangee.RETIRER_UNE), rangee.menu)
        assertEquals(ChampRestantes("Il en reste", "", "comprimés", aRemplir = true, aide = "Compte ce qu'il reste dans cette boîte."), rangee.restantes)
    }

    @Test
    fun `seule une boîte ajoutée fait vibrer`() {
        assertTrue(vibre(LectureBoite.Ajoutee(BrouillonEntree(), P_RAMIPRIL)))
        assertFalse(vibre(LectureBoite.NonReconnue))
        assertFalse(vibre(LectureBoite.DejaScannee))
        assertFalse(vibre(LectureBoite.DejaEnStock(boite(StatutBoite.FERMEE))))
        assertFalse(vibre(LectureBoite.Videe(boite(StatutBoite.VIDE), P_RAMIPRIL, peutRevenir = true)))
    }
}

class FiltreLecturesTest {
    @Test
    fun `le même code vu sans interruption ne compte qu'une fois, un autre code passe tout de suite`() {
        val filtre = FiltreLectures(delaiMs = 1500)
        assertTrue(filtre.nouveau("A", 0))
        assertFalse(filtre.nouveau("A", 500))
        assertFalse(filtre.nouveau("A", 1800))
        assertTrue(filtre.nouveau("B", 1900))
        assertTrue(filtre.nouveau("B", 4000))
    }
}
