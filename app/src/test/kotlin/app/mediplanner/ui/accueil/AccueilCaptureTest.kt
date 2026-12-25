package app.mediplanner.ui.accueil

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.mediplanner.core.BrouillonPrise
import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.ui.composants.BarreNavigation
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.theme.Couleurs
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures de l'écran Aujourd'hui, à comparer avec docs/design/maquettes/accueil.html.
 * Enregistrer : ./gradlew :app:recordRoborazziDebug ; vérifier : ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class AccueilCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val midi = ExemplePrises.prise(Moment.MIDI)
    private val a1300 = ExemplePrises.a(13)

    @Composable
    private fun Ecran(etat: AccueilEtat?, confirmation: String? = null) {
        Column(Modifier.fillMaxSize().background(Couleurs.JaunePastille)) {
            Box(Modifier.weight(1f)) { AccueilEcran(etat, confirmation, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
            BarreNavigation(Onglet.AUJOURDHUI, Couleurs.JaunePastille, lignesEnStockBas = 1, onChoisir = {})
        }
    }

    private fun capture(nom: String, contenu: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent(contenu)
        compose.mainClock.advanceTimeBy(5_000)
        compose.onRoot().captureRoboImage("src/test/captures/$nom.png")
    }

    /** Six médicaments tiennent sans défiler, au-dessus de la frise. */
    @Test
    fun midiEnRetard() = capture("accueil-1-midi-en-retard") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, a1300))
    }

    @Test
    fun ramiprilDecoche() = capture("accueil-2-ramipril-decoche") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, a1300, mapOf(midi to setOf(ExemplePrises.RAMIPRIL, ExemplePrises.KARDEGIC))))
    }

    @Test
    fun priseNotee() {
        val notee = ExemplePrises.matinNote.noter(midi, setOf(ExemplePrises.RAMIPRIL), a1300).prises
        capture("accueil-3-prise-notee") {
            Ecran(ExemplePrises.etat(notee, a1300), messageConfirmation(notee.prise(midi)!!, ExemplePrises.ordonnances))
        }
    }

    /** Retour après deux jours téléphone éteint : l'annonce des prises créées après coup, au-dessus du moment. */
    @Test
    fun prisesRattrapees() = capture("accueil-5-prises-rattrapees") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote.copy(aAnnoncer = 3), a1300))
    }

    @Test
    fun priseSautee() {
        val toutes = ExemplePrises.journee.prise(midi)!!.prescriptions.map { it.ligne }.toSet()
        val sautee = ExemplePrises.matinNote.noter(midi, toutes, a1300).prises
        capture("accueil-4-prise-sautee") {
            Ecran(ExemplePrises.etat(sautee, a1300), messageConfirmation(sautee.prise(midi)!!, ExemplePrises.ordonnances))
        }
    }

    /** Soir et coucher attendent tous deux : « puis Coucher 21h30 » sous le moment. */
    @Test
    fun priseSuivante() = capture("accueil-6-prise-suivante") {
        Ecran(ExemplePrises.etat(ExemplePrises.soireeRapprochee, ExemplePrises.a(21, 40)))
    }

    /** Le soir touché dans la frise à 15h00 : « dans 4 h 30 » et l'avertissement avant l'heure. */
    @Test
    fun avantLHeure() = capture("accueil-7-avant-l-heure") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(15), choisie = ExemplePrises.prise(Moment.SOIR)))
    }

    /** « Coucher », plus petit, à côté de l'heure : choisi en avance avec l'avertissement et « puis Soir », puis en retard. */
    @Test
    fun coucherEnAvance() = capture("accueil-38-coucher-en-avance") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(20, 50), choisie = ExemplePrises.prise(Moment.COUCHER)))
    }

    @Test
    fun coucherEnRetard() = capture("accueil-39-coucher-en-retard") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, LocalDateTime(2026, 12, 22, 23, 55)))
    }

    /** Le plus long à côté du moment : « Coucher » et « pris à 22h48 ». */
    @Test
    fun coucherNote() = capture("accueil-40-coucher-note") {
        val coucher = ExemplePrises.prise(Moment.COUCHER)
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote.noter(coucher, emptySet(), ExemplePrises.a(22, 48)).prises, ExemplePrises.a(22, 48)))
    }

    /** Avec le texte du système à 150 %, l'heure passe sous « Coucher » au lieu d'être coupée. */
    @Test
    fun coucherTexteAgrandi() = capture("accueil-41-coucher-texte-agrandi") {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
            Ecran(ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(20, 50), choisie = ExemplePrises.prise(Moment.COUCHER)))
        }
    }

    /** La frise basculée sur lundi 21, fond blanc, matin figé ; dimanche n'a rien de modifiable : seulement « Aujourd'hui ». */
    @Test
    fun hier() = capture("accueil-8-hier") {
        Ecran(ExemplePrises.etat(ExemplePrises.avecHier, ExemplePrises.a(12, 20), jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)))
    }

    /** À 22h00, matin, midi et soir oubliés, pas de coucher : plus rien à afficher, la frise garde les prises manquées. */
    @Test
    fun toutManque() = capture("accueil-9-tout-manque") {
        val sansCoucher = app.mediplanner.core.Prises(ExemplePrises.journee.liste.filter { it.moment != Moment.COUCHER })
        Ecran(ExemplePrises.etat(sansCoucher, ExemplePrises.a(22)))
    }

    /**
     * Après un rattrapage de samedi à mardi matin, la frise remontée jusqu'à dimanche 20 : prises manquées encore
     * modifiables, « Jour précédent » vers samedi et « Aujourd'hui ».
     */
    @Test
    fun jourPrecedent() = capture("accueil-10-jour-precedent") {
        val dimanche = JourFrise(kotlinx.datetime.LocalDate(2026, 12, 20), ExemplePrises.MARDI)
        Ecran(ExemplePrises.etat(ExemplePrises.apresRattrapage, ExemplePrises.a(9, 5), jourFrise = dimanche))
    }

    /** Hier avec la piste : le jour est écrit dessous, sans heure actuelle. */
    @Test
    fun hierPisteSiBesoin() = capture("accueil-12-hier-piste-si-besoin") {
        val lundi = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI)
        Ecran(ExemplePrises.etat(ExemplePrises.avecHier, ExemplePrises.a(12, 20), jourFrise = lundi, ordonnances = ExemplePrises.avecSiBesoin()))
    }

    private fun feuille(nom: String, prises: Prises, id: PriseId, a: LocalDateTime, jourFrise: JourFrise? = null, regler: (BrouillonPrise) -> BrouillonPrise = { it }) {
        val b = regler(BrouillonPrise.de(prises.prise(id)!!, a))
        capture(nom) {
            Ecran(ExemplePrises.etat(prises, a, jourFrise = jourFrise))
            ModificationFeuille(modificationEtat(b, ExemplePrises.ordonnances, { _, ligne -> ExemplePrises.produits[ligne.id] }, a), GestesModification({}, {}, {}, {}, {}, {}))
        }
    }

    /** La feuille « Modifier » : six médicaments sans défiler, l'accueil et la barre du bas assombris. */
    @Test
    fun modifierEffectuee() = feuille("accueil-13-modifier", ExemplePrises.matinNote.noter(midi, setOf(ExemplePrises.RAMIPRIL), a1300).prises, midi, ExemplePrises.a(14))

    /** Midi manqué : tout décoché, à l'heure prévue. */
    @Test
    fun modifierManquee() = feuille("accueil-14-modifier-manquee", ExemplePrises.matinNote, midi, ExemplePrises.a(15))

    /** Juste après avoir noté : le « + » est désactivé, « pas après maintenant ». */
    @Test
    fun modifierPasApresMaintenant() = feuille("accueil-15-modifier-maintenant", ExemplePrises.matinNote.noter(midi, emptySet(), a1300).prises, midi, a1300)

    /** Le matin d'hier, plus de 24 h après : seulement pourquoi, et « Fermer ». */
    @Test
    fun modifierFigee() = feuille(
        "accueil-16-modifier-figee", ExemplePrises.avecHier,
        ExemplePrises.avecHier.du(ExemplePrises.LUNDI).first().id, ExemplePrises.a(12, 20), JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI),
    )

    /** Doses ¼, ½, 2, 3 et ×4, aspect inconnu coupé, et une boîte de Ramipril 10 mg pour une prescription de 5 mg. */
    private val dosesVariees = ExemplePrises.avecDosesDuMidi(
        ExemplePrises.ATORVASTATINE to Quantite.QUART,
        ExemplePrises.RAMIPRIL to Quantite.unites(1),
        ExemplePrises.OMEPRAZOLE to Quantite.unites(4),
        ExemplePrises.BISOPROLOL to Quantite.DEMI,
        ExemplePrises.KARDEGIC to Quantite.unites(3),
    )

    @Test
    fun doses() = capture("accueil-17-doses") {
        Ecran(ExemplePrises.etat(dosesVariees, a1300, produits = ExemplePrises.produitsRamipril10))
    }

    /** Un comprimé et demi, trois quarts, trois et demi, trois ronds, une demi-gélule qu'impose un autre dosage. */
    @Test
    fun dosesCoupees() = capture("accueil-18-doses-coupees") {
        val prises = ExemplePrises.avecDosesDuMidi(
            ExemplePrises.ATORVASTATINE to Quantite.parse("1,5"),
            ExemplePrises.METFORMINE to Quantite.parse("0,75"),
            ExemplePrises.RAMIPRIL to Quantite.unites(3),
            ExemplePrises.OMEPRAZOLE to Quantite.DEMI,
            ExemplePrises.BISOPROLOL to Quantite.parse("3,5"),
            ExemplePrises.KARDEGIC to Quantite.DEMI,
        )
        Ecran(ExemplePrises.etat(prises, a1300))
    }

    /** Les mêmes dessins, plus petits, dans la feuille « Modifier ». */
    @Test
    fun modifierDoses() {
        val a14h = ExemplePrises.a(14)
        val notee = dosesVariees.noter(midi, emptySet(), a1300).prises
        capture("accueil-19-modifier-doses") {
            Ecran(ExemplePrises.etat(notee, a14h, produits = ExemplePrises.produitsRamipril10))
            ModificationFeuille(
                modificationEtat(BrouillonPrise.de(notee.prise(midi)!!, a14h), ExemplePrises.ordonnances, { _, ligne -> ExemplePrises.produitsRamipril10[ligne.id] }, a14h),
                GestesModification({}, {}, {}, {}, {}, {}),
            )
        }
    }

    /** Hier : le jour passe au-dessus de la piste, le premier repère est figé ; ni zone de délai ni rangées. */
    @Test
    fun hierReperesSiBesoin() = capture("accueil-21-hier-reperes-si-besoin") {
        fun lundi(h: Int, m: Int) = LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(h, m))
        val prises = ExemplePrises.avecHier.copy(declarees = listOf(ExemplePrises.declaree("d1", lundi(9, 30)), ExemplePrises.declaree("d2", lundi(21, 10))))
        Ecran(ExemplePrises.etat(prises, a1300, jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI), ordonnances = ExemplePrises.avecDelais()))
    }

    /** La feuille « Si besoin » par-dessus l'accueil, avec les situations du prototype si-besoin-espacement. */
    private fun feuilleSiBesoin(nom: String, a: LocalDateTime, vararg prises: PriseDeclaree, b: BrouillonSiBesoin = BrouillonSiBesoin(), delai: Int = 6) = capture(nom) {
        val o = ExemplePrises.avecDelais(delai)
        val toutes = ExemplePrises.matinNote.copy(declarees = prises.toList())
        Ecran(ExemplePrises.etat(toutes, a, ordonnances = o))
        SiBesoinFeuille(siBesoinEtat(b, toutes, o, { _, ligne -> ExemplePrises.produits[ligne.id] }, a), GestesSiBesoin({}, {}, {}, {}, {}, {}))
    }

    private fun ibuprofene(id: String, quand: LocalDateTime) = ExemplePrises.declaree(id, quand, ExemplePrises.IBUPROFENE)
    private val doliprane1140 = ExemplePrises.declaree("d", ExemplePrises.a(11, 40))
    private val ibuprofeneHier = ibuprofene("i", LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(21, 0)))

    /** À l'ouverture, « Corriger une prise » à droite du titre : trop tôt pour le Doliprane, le délai de l'Ibuprofène passé à 5h00 finit de sortir, le Spasfon jamais pris. */
    @Test
    fun siBesoinTropTot() = feuilleSiBesoin("accueil-22-si-besoin", a1300, ibuprofeneHier, doliprane1140)

    /** Rien n'a jamais été pris : pas de « Corriger une prise » à droite du titre. */
    @Test
    fun siBesoinJamaisPris() = feuilleSiBesoin("accueil-42-si-besoin-jamais-pris", a1300)

    /** Le Doliprane coché trop tôt : la prise à venir et « puis 19h00 », la pastille orange. */
    @Test
    fun siBesoinCocheTropTot() = feuilleSiBesoin(
        "accueil-23-si-besoin-cochee", a1300, ibuprofeneHier, doliprane1140, b = BrouillonSiBesoin().basculer(ExemplePrises.DOLIPRANE),
    )

    /** À 19h00, les deux délais sont passés : leurs zones restent, avant le trait de maintenant. */
    @Test
    fun siBesoinDelaisPasses() = feuilleSiBesoin("accueil-26-si-besoin-delais-passes", ExemplePrises.a(19), ibuprofene("i", ExemplePrises.a(9)), doliprane1140)

    /** À 0h30, les prises de la veille au soir se lisent de la même façon. */
    @Test
    fun siBesoinApresMinuit() = feuilleSiBesoin(
        "accueil-27-si-besoin-apres-minuit", LocalDateTime(2026, 12, 23, 0, 30),
        ExemplePrises.declaree("d1", ExemplePrises.a(16)), ibuprofene("i", ExemplePrises.a(20)), ExemplePrises.declaree("d2", ExemplePrises.a(22, 10)),
    )

    /** Tout coché trop tôt avec un délai de 1 h et des prises rapprochées : les heures s'écartent, la pastille tient sans défiler. */
    @Test
    fun siBesoinSerre() = feuilleSiBesoin(
        "accueil-28-si-besoin-serre", a1300,
        ExemplePrises.declaree("d1", ExemplePrises.a(10, 50)), ExemplePrises.declaree("d2", ExemplePrises.a(11, 45)),
        ExemplePrises.declaree("d3", ExemplePrises.a(12, 40)), ibuprofene("i", ExemplePrises.a(9)),
        b = BrouillonSiBesoin(setOf(ExemplePrises.DOLIPRANE, ExemplePrises.IBUPROFENE, ExemplePrises.SPASFON)), delai = 1,
    )

    /** « Dernières prises » sur ces [cartes], au-dessus de l'accueil de 13h00. */
    private fun dernieresPrises(nom: String, vararg cartes: BrouillonPriseDeclaree) = capture(nom) {
        val prises = ExemplePrises.avecHier.copy(declarees = cartes.map { it.prise })
        val o = ExemplePrises.avecDelais()
        Ecran(ExemplePrises.etat(prises, a1300, ordonnances = o))
        DernieresPrisesFeuille(
            dernieresPrisesEtat(BrouillonDernieresPrises(cartes.toList()), prises, o, { _, ligne -> ExemplePrises.produits[ligne.id] }, a1300),
            GestesDernieresPrises({}, {}, {}, {}, {}, {}, {}),
        )
    }

    private val dolipranePris = BrouillonPriseDeclaree.de(ExemplePrises.declaree("d", ExemplePrises.a(11, 40)))
    private val spasfonPris = BrouillonPriseDeclaree.de(ExemplePrises.declaree("s", ExemplePrises.a(11, 40), ExemplePrises.SPASFON, Quantite.unites(2)))

    /** Un seul médicament : « Dernière prise », et la prochaine selon son délai. */
    @Test
    fun dernierePrise() = dernieresPrises("accueil-24-derniere-prise", dolipranePris)

    /** Trois médicaments, de jours différents : l'heure d'hier dit son jour, rien sous le nom sans délai. */
    @Test
    fun troisDernieresPrises() = dernieresPrises(
        "accueil-29-dernieres-prises", dolipranePris,
        spasfonPris,
        BrouillonPriseDeclaree.de(ExemplePrises.declaree("i", LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(21, 0)), ExemplePrises.IBUPROFENE)),
    )

    /** Une carte annulée, une prise figée, et une qui se règle encore. */
    @Test
    fun dernieresPrisesAnnuleeEtFigee() = dernieresPrises(
        "accueil-30-dernieres-prises-annulee-figee", dolipranePris.basculerAnnulation(),
        spasfonPris,
        BrouillonPriseDeclaree.de(ExemplePrises.declaree("i", LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(11, 40)), ExemplePrises.IBUPROFENE)),
    )

    /** Une seule prise, figée : il n'y a rien à enregistrer. */
    @Test
    fun dernierePriseFigee() = dernieresPrises(
        "accueil-31-derniere-prise-figee",
        BrouillonPriseDeclaree.de(ExemplePrises.declaree("d", LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(11, 40)))),
    )

    /** Aucune prise planifiée : l'accueil reste là pour les petites pastilles. */
    @Test
    fun seulementSiBesoin() = capture("accueil-25-seulement-si-besoin") {
        Ecran(ExemplePrises.etat(Prises(), a1300, ordonnances = ExemplePrises.avecSiBesoin()))
    }

    /** L'accueil et ses petites pastilles, les [n] premières du prototype. */
    private fun petites(
        nom: String, n: Int, vararg declarees: PriseDeclaree, a: LocalDateTime = a1300, prises: Prises = ExemplePrises.avecHier,
        decochees: Map<PriseId, Set<LigneId>> = emptyMap(), choisie: PriseId? = null, confirmation: String? = null, texte: Float = 1f,
    ) = capture(nom) {
        val o = ExemplePrises.avecDelais(seulement = ExemplePrises.CINQ.take(n).toSet())
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, texte)) {
            Ecran(ExemplePrises.etat(prises.copy(declarees = declarees.toList()), a, decochees, choisie, ordonnances = o), confirmation)
        }
    }

    private val ibuprofene0900 = ibuprofene("i", ExemplePrises.a(9))
    private val tiorfan0930 = ExemplePrises.declaree("t", ExemplePrises.a(9, 30), ExemplePrises.TIORFAN)

    /** Un seul médicament, le texte à droite : trop tôt, l'arc et « pas avant 17h40 » sur une ligne ; puis libre, le nom seul. */
    @Test
    fun unSeulEnAttente() = petites("accueil-43-un-si-besoin-en-attente", 1, doliprane1140)

    @Test
    fun unSeulLibre() = petites("accueil-44-un-si-besoin-libre", 1, doliprane1140, a = ExemplePrises.a(18), prises = ExemplePrises.matinNote)

    /** Trois, dont un en attente : six tuiles, et « Mes ordonnances » en entier au-dessus de la barre. */
    @Test
    fun troisEnAttente() = petites("accueil-45-trois-si-besoin-en-attente", 3, doliprane1140)

    /** Deux délais en cours côte à côte : les libellés ne se touchent pas. */
    @Test
    fun troisDeuxDelais() = petites("accueil-46-trois-si-besoin-deux-delais", 3, doliprane1140, ibuprofene0900)

    @Test
    fun troisLibres() = petites("accueil-47-trois-si-besoin-libres", 3)

    /** Au-delà de trois, une seconde ligne. */
    @Test
    fun cinqSiBesoin() = petites("accueil-48-cinq-si-besoin", 5, doliprane1140, ibuprofene0900, tiorfan0930)

    /** Le coucher choisi en avance : « puis Soir » et l'avertissement restent entre le moment et les petites pastilles. */
    @Test
    fun siBesoinPriseEnAvance() = petites(
        "accueil-49-si-besoin-prise-en-avance", 3, ExemplePrises.declaree("d", ExemplePrises.a(18, 40)), ibuprofene("i", ExemplePrises.a(17)),
        a = ExemplePrises.a(20, 50), prises = ExemplePrises.matinNote, choisie = ExemplePrises.prise(Moment.COUCHER),
    )

    @Test
    fun siBesoinPriseNotee() = petites(
        "accueil-50-si-besoin-prise-notee", 3, doliprane1140, ExemplePrises.declaree("s", a1300, ExemplePrises.SPASFON),
        prises = ExemplePrises.matinNote.noter(midi, emptySet(), a1300).prises, confirmation = "Spasfon 80 mg pris à 13h00",
    )

    /** À 22h00, plus que des prises manquées : les petites pastilles sous la phrase. */
    @Test
    fun siBesoinRienAPrendre() = petites(
        "accueil-51-si-besoin-rien-a-prendre", 3, ExemplePrises.declaree("d", ExemplePrises.a(20, 15)), a = ExemplePrises.a(22),
        prises = ExemplePrises.plusRienAPrendre,
    )

    /** Tout décoché : « Maintiens pour sauter (0/1) », le libellé le plus long, ne serre ni l'heure ni les noms. */
    @Test
    fun siBesoinASauter() = petites(
        "accueil-52-si-besoin-a-sauter", 3, ExemplePrises.declaree("d", ExemplePrises.a(18)), ibuprofene("i", ExemplePrises.a(15)),
        ExemplePrises.declaree("s", ExemplePrises.a(18), ExemplePrises.SPASFON), a = ExemplePrises.a(20), prises = ExemplePrises.matinNote,
        decochees = mapOf(ExemplePrises.prise(Moment.SOIR) to setOf(ExemplePrises.METFORMINE)),
    )

    /** Avec le texte du système à 150 %, elles passent sous la grande pastille, sur toute la largeur. */
    @Test
    fun siBesoinTexteAgrandi() = petites(
        "accueil-53-si-besoin-texte-agrandi", 3, ExemplePrises.declaree("d", ExemplePrises.a(18)), ibuprofene("i", ExemplePrises.a(15)),
        a = ExemplePrises.a(20), prises = ExemplePrises.matinNote, texte = 1.5f,
    )

    /** Des noms trop longs pour leur colonne : ils se resserrent en lettres plus étroites, entiers. */
    @Test
    fun siBesoinNomsLongs() = capture("accueil-54-si-besoin-noms-longs") {
        val e = ExemplePrises.etat(ExemplePrises.avecHier.copy(declarees = listOf(doliprane1140, ibuprofene0900)), a1300, ordonnances = ExemplePrises.avecDelais())!!
        Ecran(e.copy(petitesPastilles = e.petitesPastilles.zip(listOf("Paracétamol", "Métoclopramide", "Phloroglucinol")) { p, nom -> p.copy(nom = nom) }))
    }

    /** À 115 %, le plus grand texte où elles restent à côté de la grande : deux délais côte à côte ne se touchent pas. */
    @Test
    fun siBesoinTexte115() = petites("accueil-55-si-besoin-texte-115", 3, doliprane1140, ibuprofene0900, texte = 1.15f)
}
