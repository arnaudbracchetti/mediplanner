package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mediplanner.ui.composants.Confirmation
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.ProduitReconnu
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Presentation
import app.mediplanner.core.BrouillonModification
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Demarrage
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.GesteOrdonnance
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.TypeGeste
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Quantite
import app.mediplanner.core.Specialite
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.theme.Couleurs
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures des écrans de saisie d'ordonnance.
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class OrdonnancesCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val aujourdhui = LocalDate(2026, 12, 13)
    private val brouillon = BrouillonOrdonnance.nouvelle(aujourdhui)
        .avecPrescripteur("Dr Martin")
        .avecDuree(12)
        .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.MATIN))
        .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN).plus(Moment.SOIR))

    private fun capture(nom: String, contenu: @Composable () -> Unit) {
        compose.setContent { Box(Modifier.fillMaxSize().background(Couleurs.Papier)) { contenu() } }
        compose.onRoot().captureRoboImage("src/test/captures/$nom.png")
    }

    @Composable
    private fun Posologie(ligne: BrouillonLigne, entree: EntreeMedicament? = null, feuille: FeuillePosologie? = null, uniteAChoisir: Boolean = false) =
        PosologieEcran(
            posologieEtat(ligne, entree, uniteAChoisir = uniteAChoisir),
            { m -> if (m == null) choixFinParPrise(ligne) else choixFin(ligne, m) },
            {}, {}, {}, {}, { _, _ -> },
            ActionsRythme({}, {}, {}, {}, {}, {}, {}, {}, {}),
            {}, {}, feuille,
        )

    @Test
    fun posologieSiBesoin() = capture("ordonnance-18-posologie-si-besoin") {
        Posologie(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise().avecSeuilMinimum(8))
    }

    @Test
    fun posologieSiBesoinAvecDelai() = capture("ordonnance-35-posologie-si-besoin-delai") {
        val doliprane = BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise().avecSeuilMinimum(8)
        Posologie((1..6).fold(doliprane) { b, _ -> b.plusDelai() })
    }

    @Test
    fun posologieRythmeCertainsJours() = capture("ordonnance-19-rythme-certains-jours") {
        Posologie(
            BrouillonLigne.libre("Méthotrexate 2,5 mg").plus(Moment.MATIN).avecRythme(ChoixRythme.CERTAINS_JOURS)
                .basculerJour(DayOfWeek.MONDAY).basculerJour(DayOfWeek.THURSDAY),
        )
    }

    @Test
    fun posologieUniteAChoisir() = capture("ordonnance-44-posologie-unite-a-choisir") {
        Posologie(BrouillonLigne.libre("Préparation magistrale").plus(Moment.SOIR), uniteAChoisir = true)
    }

    @Test
    fun posologieCasCourant() = capture("ordonnance-1-posologie") {
        Posologie(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.MATIN))
    }

    @Test
    fun posologieChoixFin() = capture("ordonnance-8-posologie-choix-fin") {
        Posologie(BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.parse("0,75")), feuille = FeuillePosologie.ChoixFin(Moment.MATIN))
    }

    @Test
    fun posologieUnite() = capture("ordonnance-9-posologie-unite") {
        Posologie(BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET), feuille = FeuillePosologie.Unite)
    }

    @Test
    fun avertissementDoublon() = capture("ordonnance-22-doublon") {
        Posologie(BrouillonLigne.libre("Kardégic 75 mg").plus(Moment.MIDI))
        AvertissementDoublon("Dr Durand", "Kardégic 75 mg", {}, {}, {})
    }

    @Test
    fun recherche() = capture("ordonnance-4-recherche") {
        val resultats = listOf(
            GroupeGenerique("9002", "RAMIPRIL 2,5 mg - TRIATEC 2,5 mg, comprimé sécable"),
            GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable"),
            Specialite("69000002", "TRIATEC 2,5 mg, comprimé sécable"),
            Specialite("69000001", "TRIATEC 5 mg, comprimé sécable"),
        )
        RechercheEcran("rami", rechercheEtat("rami", resultats), {}, {}, {}, {}, {})
    }

    @Test
    fun rechercheParSynonyme() = capture("ordonnance-34-recherche-synonyme") {
        val resultats = listOf(
            GroupeGenerique(
                "1708",
                "CLOPIDOGREL (HYDROGENOSULFATE DE) équivalant à CLOPIDOGREL 75 mg + ACIDE ACETYLSALICYLIQUE 75 mg - DUOPLAVIN 75 mg/75 mg, comprimé pelliculé",
                "aspirine",
            ),
            DenominationCommune("acetylsalicylique acide 100 mg / comprime", "Acide acétylsalicylique 100 mg", UniteLigne.COMPRIME, "aspirine"),
            DenominationCommune("acetylsalicylique acide 500 mg / comprime", "Acide acétylsalicylique 500 mg", UniteLigne.COMPRIME, "aspirine"),
            DenominationCommune("acetylsalicylique acide 75 mg / sachet", "Acide acétylsalicylique 75 mg", UniteLigne.SACHET, "aspirine"),
            Specialite("61952274", "DUOPLAVIN 75 mg/75 mg, comprimé pelliculé"),
        )
        RechercheEcran("aspirine", rechercheEtat("aspirine", resultats), {}, {}, {}, {}, {})
    }

    @Test
    fun rechercheBoiteNonReconnue() = capture("ordonnance-11-boite-non-reconnue") {
        RechercheEcran("", rechercheEtat("", emptyList(), BOITE_NON_RECONNUE), {}, {}, {}, {}, {})
    }

    @Test
    fun substituables() = capture("ordonnance-10-substituables") {
        val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")
        val triatec = Specialite("69000001", "TRIATEC 5 mg, comprimé sécable")
        val biogaran = Specialite("69000003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable")
        val reconnu = ProduitReconnu(
            Presentation("3400930000038", biogaran.cis, "plaquette(s) PVC aluminium de 90 comprimé(s)", 90),
            biogaran,
            ramipril,
            listOf(
                biogaran,
                triatec,
                Specialite("69000009", "RAMIPRIL ARROW 5 mg, comprimé sécable"),
                Specialite("69000010", "RAMIPRIL EG 5 mg, comprimé sécable"),
                Specialite("69000011", "RAMIPRIL TEVA 5 mg, comprimé sécable"),
            ),
            listOf(triatec),
        )
        SubstituablesEcran(substituablesEtat(Etape.Substituables(reconnu, "")), "", {}, {}, {}, {})
    }

    @Test
    fun posologieGenerique() = capture("ordonnance-5-posologie-generique") {
        val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")
        Posologie(BrouillonLigne.depuis(ramipril).plus(Moment.SOIR), ramipril)
    }

    @Test
    fun enTete() = capture("ordonnance-2-en-tete") {
        SaisieEnTeteEcran(saisieEtat(brouillon), brouillon.date, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun enTeteSixLignes() = capture("ordonnance-6-en-tete-six-lignes") {
        val six = listOf("Kardégic 75 mg", "Bisoprolol 2,5 mg", "Atorvastatine 20 mg", "Metformine 1000 mg")
            .fold(brouillon) { b, nom -> b.ajouterLigne(BrouillonLigne.libre(nom).plus(Moment.SOIR).plus(Moment.SOIR)) }
        SaisieEnTeteEcran(saisieEtat(six), six.date, {}, {}, {}, {}, {}, {}, {}, {})
    }

    private fun ids() = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private val ponctuelle = BrouillonOrdonnance.nouvelle(aujourdhui)
        .avecPrescripteur("Dr Durand")
        .ponctuelle()
        .avecDuree(7)
        .ajouterLigne(BrouillonLigne.libre("Amoxicilline 1 g").plus(Moment.MATIN).plus(Moment.MATIN).plus(Moment.SOIR).plus(Moment.SOIR))

    @Test
    fun fiche() {
        val o = Ordonnances(emptyList()).creer(brouillon, ids()).ordonnances
        capture("ordonnance-3-liste") { ListeOrdonnancesEcran(listeOrdonnances(o, aujourdhui), {}, {}, {}, {}) }
    }

    @Test
    fun enTetePonctuelle() = capture("ordonnance-12-en-tete-ponctuelle") {
        SaisieEnTeteEcran(saisieEtat(ponctuelle), ponctuelle.date, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun enTeteUniteDuree() = capture("ordonnance-15-unite-duree") {
        SaisieEnTeteEcran(saisieEtat(brouillon), brouillon.date, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun ficheArchiveeAnnulable() {
        val ordonnances = Ordonnances(emptyList()).creer(ponctuelle, ids()).ordonnances
        val o = ordonnances.archiver(ordonnances.liste.single().id, aujourdhui).ordonnances.liste.single()
        val geste = GesteOrdonnance(TypeGeste.ARCHIVAGE, o.id, LocalDateTime(2026, 12, 13, 14, 30))
        capture("ordonnance-13-archivee-annulable") {
            FicheOrdonnanceEcran(ficheOrdonnance(o, aujourdhui, geste = geste, maintenant = LocalDateTime(2026, 12, 13, 18, 0)), null, {}, {}, {})
        }
    }

    @Test
    fun bandeauApresArchivage() {
        val ordonnances = Ordonnances(emptyList()).creer(ponctuelle, ids()).ordonnances
        val o = ordonnances.archiver(ordonnances.liste.single().id, aujourdhui).ordonnances.liste.single()
        val le = LocalDateTime(2026, 12, 13, 14, 30)
        capture("ordonnance-40-bandeau-annuler") {
            Box(Modifier.fillMaxSize()) {
                FicheOrdonnanceEcran(ficheOrdonnance(o, aujourdhui, geste = GesteOrdonnance(TypeGeste.ARCHIVAGE, o.id, le), maintenant = le), null, {}, {}, {})
                Confirmation("Ordonnance archivée", {}, Modifier.align(Alignment.BottomCenter).padding(12.dp))
            }
        }
    }

    /** La ponctuelle de 7 jours du 13 décembre, archivée le 20 au matin à la fin de sa durée. */
    private fun finDeDuree(): app.mediplanner.core.Ordonnance {
        val ordonnances = Ordonnances(emptyList()).creer(ponctuelle, ids()).ordonnances
        return ordonnances.archiverEnFinDeDuree(LocalDateTime(2026, 12, 20, 8, 0)).ordonnances.liste.single()
    }

    private fun prolongerFiche(o: app.mediplanner.core.Ordonnance): ProlongerFiche {
        val jour = LocalDate(2026, 12, 20)
        return ProlongerFiche(dureeProposee(o, jour), { prolongerEtat(o, it, jour) }, {})
    }

    @Test
    fun ficheFinDeDuree() {
        val o = finDeDuree()
        val geste = GesteOrdonnance(TypeGeste.FIN_DE_DUREE, o.id, LocalDateTime(2026, 12, 20, 8, 0))
        capture("ordonnance-41-fin-de-duree-prolonger") {
            FicheOrdonnanceEcran(
                ficheOrdonnance(o, LocalDate(2026, 12, 20), geste = geste, maintenant = LocalDateTime(2026, 12, 20, 9, 0)),
                null, {}, {}, {}, prolonger = prolongerFiche(o),
            )
        }
    }

    @Test
    fun feuilleProlonger() {
        val o = finDeDuree()
        val geste = GesteOrdonnance(TypeGeste.FIN_DE_DUREE, o.id, LocalDateTime(2026, 12, 20, 8, 0))
        capture("ordonnance-42-feuille-prolonger") {
            FicheOrdonnanceEcran(
                ficheOrdonnance(o, LocalDate(2026, 12, 20), geste = geste, maintenant = LocalDateTime(2026, 12, 20, 9, 0)),
                null, {}, {}, {}, prolonger = prolongerFiche(o), feuilleProlongerInitiale = true,
            )
        }
    }

    @Test
    fun ficheArchivee() {
        val o = Ordonnances(emptyList()).creer(ponctuelle, ids()).ordonnances.archiverEnFinDeDuree(LocalDate(2026, 12, 20)).ordonnances
        capture("ordonnance-14-archivee") { FicheOrdonnanceEcran(ficheOrdonnance(o.liste.single(), LocalDate(2026, 12, 20)), null, {}, {}, {}) }
    }

    /** Le 1er décembre 2027 : Dr Leroy expirée depuis le 1er, Dr Martin dans le délai, la ponctuelle sans alerte. */
    private fun troisOrdonnances(): Ordonnances {
        val leroy = BrouillonOrdonnance.nouvelle(LocalDate(2027, 9, 1))
            .avecPrescripteur("Dr Leroy")
            .avecDuree(3)
            .ajouterLigne(BrouillonLigne.libre("Metformine 500 mg").plus(Moment.MATIN).plus(Moment.MATIN))
        val ids = ids()
        return Ordonnances(emptyList()).creer(brouillon, ids).ordonnances
            .creer(leroy, ids).ordonnances
            .creer(ponctuelle.avecDate(LocalDate(2027, 11, 28)), ids).ordonnances
    }

    private val premierDecembre = LocalDate(2027, 12, 1)

    @Test
    fun listeAvecAlertes() = capture("ordonnance-16-liste-alertes") {
        ListeOrdonnancesEcran(listeOrdonnances(troisOrdonnances(), premierDecembre), {}, {}, {}, {})
    }

    /** Les trois ordonnances, plus un renouvellement en attente du Dr Martin et deux archivées. */
    private fun avecPileEtArchives(): Ordonnances {
        // d'autres identifiants que ceux des trois ordonnances
        val ids = object : Identifiants {
            var n = 0
            override fun ordonnance() = OrdonnanceId("a${++n}")
            override fun ligne() = LigneId("al${++n}")
            override fun boite() = error("Pas de boîte ici")
            override fun mouvement() = error("Pas de mouvement ici")
            override fun produit() = ProduitId("hors-base")
        }
        val trois = troisOrdonnances()
        val martin = trois.ordonnance(OrdonnanceId("o1"))!!
        val nouvelle = martin.copy(id = OrdonnanceId("n1"), date = LocalDate(2027, 11, 30), statut = StatutOrdonnance.EN_ATTENTE, remplace = martin.id)
        return Ordonnances(trois.liste + nouvelle)
            .creer(ponctuelle.avecDate(LocalDate(2027, 3, 2)), ids).ordonnances
            .let { o -> o.archiver(o.liste.last().id, LocalDate(2027, 3, 9)).ordonnances }
            .creer(brouillon.avecDate(LocalDate(2026, 11, 20)).avecPrescripteur("Dr Petit"), ids).ordonnances
            .let { o -> o.archiver(o.liste.last().id, LocalDate(2027, 11, 20)).ordonnances }
    }

    @Test
    fun listeAvecPile() = capture("ordonnance-28-liste-pile") {
        ListeOrdonnancesEcran(listeOrdonnances(avecPileEtArchives(), premierDecembre), {}, {}, {}, {})
    }

    @Test
    fun archives() = capture("ordonnance-29-archives") {
        val o = avecPileEtArchives()
        ArchivesEcran(archivesOrdonnances(o), 2, "", {}, {}, {})
    }

    @Test
    fun ficheAvecAlerte() {
        val martin = troisOrdonnances().ordonnance(OrdonnanceId("o1"))!!
        capture("ordonnance-17-fiche-alerte") { FicheOrdonnanceEcran(ficheOrdonnance(martin, premierDecembre), null, {}, {}, {}) }
    }

    /** Dr Martin du 13 décembre 2026, valable 12 mois, et son renouvellement ouvert depuis la fiche le 1er décembre 2027. */
    private fun renouvellementDepuisFiche(): Pair<Ordonnances, SaisieOrdonnance> {
        val o = Ordonnances(emptyList()).creer(brouillon, ids()).ordonnances
        return o to SaisieOrdonnance.renouveler(o.liste.single(), premierDecembre, o)
    }

    @Test
    fun ficheSansAlerte() {
        val o = Ordonnances(emptyList()).creer(brouillon, ids()).ordonnances
        capture("ordonnance-36-fiche-renouveler-sans-alerte") { FicheOrdonnanceEcran(ficheOrdonnance(o.liste.single(), aujourdhui), null, {}, {}, {}) }
    }

    @Test
    fun ficheDejaRenouvelee() {
        val (o, s) = renouvellementDepuisFiche()
        val apres = s.avecDate(LocalDate(2027, 11, 30)).valider(o, premierDecembre, ids(), Demarrage.PLUS_TARD).ordonnances
        capture("ordonnance-37-fiche-deja-renouvelee") {
            FicheOrdonnanceEcran(ficheOrdonnance(apres.liste.first(), premierDecembre, existantes = apres), null, {}, {}, {})
        }
    }

    @Test
    fun renouvelerDateASaisir() = capture("ordonnance-38-renouveler-date-a-saisir") {
        val (_, s) = renouvellementDepuisFiche()
        SaisieEnTeteEcran(saisieEtat(s), s.brouillon.date, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun renouvelerDateSaisie() = capture("ordonnance-39-renouveler-date-saisie") {
        val s = renouvellementDepuisFiche().second.avecDate(LocalDate(2027, 11, 30))
        SaisieEnTeteEcran(saisieEtat(s), s.brouillon.date, {}, {}, {}, {}, {}, {}, {}, {})
    }

    /** Levothyrox inchangée, Ramipril modifiée, Bisoprolol retirée, Kardégic nouvelle, et un prescripteur corrigé. */
    private fun quatreMentions(): BrouillonModification {
        val o = Ordonnances(emptyList()).creer(
            brouillon.ajouterLigne(BrouillonLigne.libre("Bisoprolol 2,5 mg").plus(Moment.MATIN).plus(Moment.MATIN)),
            ids(),
        ).ordonnances.liste.single()
        return BrouillonModification.de(o)
            .modifierLigne(1, BrouillonLigne.depuisLigne(o.lignes[1]).plus(Moment.MATIN))
            .retirerLigne(2)
            .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET).plus(Moment.MIDI).plus(Moment.MIDI))
            .avecEnTete { it.avecPrescripteur("Dr Martine") }
    }

    private val actionsEnTete = ActionsEnTete({}, {}, {}, {}, {})

    /** Écran plus haut, pour voir les quatre mentions d'un coup. */
    @Test
    @Config(qualifiers = "w360dp-h1000dp-xhdpi")
    fun revueModification() = capture("ordonnance-20-revue-modification") {
        val m = quatreMentions()
        RevueEcran(revueEtat(m), m.enTete.date, actionsEnTete, ActionsRevue({}, {}, {}, {}), {}, {})
    }

    @Test
    fun recapitulatifModification() = capture("ordonnance-21-recapitulatif") {
        RecapitulatifEcran(recapitulatifEtat(quatreMentions(), LocalDate(2026, 12, 20)), null, {}, {})
    }

    /** Deux ordonnances à renouveler actives, puis une nouvelle du Dr Martin qui en remplace une. */
    private fun renouvellement(): SaisieOrdonnance {
        val ids = ids()
        val existantes = listOf(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 10, 2)).avecPrescripteur("Dr Durand").avecDuree(12)
                .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET).plus(Moment.MIDI).plus(Moment.MIDI)),
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
                .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR).plus(Moment.SOIR))
                .ajouterLigne(BrouillonLigne.libre("Bisoprolol 2,5 mg").plus(Moment.MATIN)),
        ).fold(Ordonnances(emptyList())) { o, b -> o.creer(b, ids).ordonnances }
        return SaisieOrdonnance.nouvelle(aujourdhui, existantes).avecPrescripteur("Dr Martin").avecDuree("3")
    }

    @Test
    fun questionRemplacement() = capture("ordonnance-23-elle-remplace-laquelle") {
        SaisieEnTeteEcran(saisieEtat(renouvellement()), aujourdhui, {}, {}, {}, {}, {}, {}, {}, {})
    }

    private fun reprisesRevues(): SaisieOrdonnance {
        val s = renouvellement()
        return s.choisirRemplacee(s.question!!.first().id).modifierLigne(1).plus(Moment.SOIR).ajouterLigne().retirerLigne(2)
    }

    @Test
    @Config(qualifiers = "w360dp-h1000dp-xhdpi")
    fun revueLignesReprises() = capture("ordonnance-24-lignes-reprises") {
        SaisieEnTeteEcran(saisieEtat(reprisesRevues()), aujourdhui, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun demarrageRenouvellement() = capture("ordonnance-25-elle-commence-quand") {
        RecapitulatifEcran(recapitulatifEtat(reprisesRevues().renouvellement!!), null, {}, {}, demarrageInitial = true, choixInitial = Demarrage.PLUS_TARD)
    }

    /** Toutes les ordonnances après un renouvellement enregistré en attente le 14 décembre. */
    private fun avecEnAttente(): Ordonnances {
        val s = reprisesRevues()
        val nouveaux = object : Identifiants {
            var n = 0
            override fun ordonnance() = OrdonnanceId("n${++n}")
            override fun ligne() = LigneId("n${++n}")
            override fun boite() = error("Pas de boîte ici")
            override fun mouvement() = error("Pas de mouvement ici")
            override fun produit() = ProduitId("hors-base")
        }
        return s.valider(s.existantes, LocalDate(2026, 12, 14), nouveaux, Demarrage.PLUS_TARD).ordonnances
    }

    @Test
    fun ficheEnAttente() = capture("ordonnance-26-fiche-en-attente") {
        val ordonnances = avecEnAttente()
        FicheOrdonnanceEcran(ficheOrdonnance(ordonnances.liste.last(), LocalDate(2026, 12, 14), existantes = ordonnances), null, {}, {}, {})
    }

    @Test
    fun commenceeAnnulable() = capture("ordonnance-27-commencee-annulable") {
        val enAttente = avecEnAttente()
        val nouvelle = enAttente.liste.last().id
        val ordonnances = enAttente.demarrer(nouvelle, LocalDate(2026, 12, 14)).ordonnances
        val geste = GesteOrdonnance(TypeGeste.DEMARRAGE, nouvelle, LocalDateTime(2026, 12, 14, 10, 5))
        FicheOrdonnanceEcran(
            ficheOrdonnance(ordonnances.ordonnance(nouvelle)!!, LocalDate(2026, 12, 14), existantes = ordonnances, geste = geste, maintenant = LocalDateTime(2026, 12, 14, 11, 0)),
            null, {}, {}, {},
        )
    }

    @Test
    fun commenceeFigee() = capture("ordonnance-43-commencee-figee") {
        val enAttente = avecEnAttente()
        val nouvelle = enAttente.liste.last().id
        val ordonnances = enAttente.demarrer(nouvelle, LocalDate(2026, 12, 14)).ordonnances
        val geste = GesteOrdonnance(TypeGeste.DEMARRAGE, nouvelle, LocalDateTime(2026, 12, 14, 10, 5), prisesNotees = true)
        FicheOrdonnanceEcran(
            ficheOrdonnance(ordonnances.ordonnance(nouvelle)!!, LocalDate(2026, 12, 14), existantes = ordonnances, geste = geste, maintenant = LocalDateTime(2026, 12, 14, 21, 0)),
            null, {}, {}, {},
        )
    }
}

