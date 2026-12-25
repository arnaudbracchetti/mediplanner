package app.mediplanner.ui.accueil

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.BrouillonPrise
import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonSiBesoin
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

    /** Soir et coucher attendent tous deux : « puis Coucher 21h30 » sous l'heure. */
    @Test
    fun priseSuivante() = capture("accueil-6-prise-suivante") {
        Ecran(ExemplePrises.etat(ExemplePrises.soireeRapprochee, ExemplePrises.a(21, 40)))
    }

    /** Le soir touché dans la frise à 15h00 : « dans 4 h 30 » et l'avertissement avant l'heure. */
    @Test
    fun avantLHeure() = capture("accueil-7-avant-l-heure") {
        Ecran(ExemplePrises.etat(ExemplePrises.matinNote, ExemplePrises.a(15), choisie = ExemplePrises.prise(Moment.SOIR)))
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

    /** Avec un « si besoin » au traitement : la piste de 6h à minuit et l'heure actuelle, à côté du lien « Hier ». */
    @Test
    fun pisteSiBesoin() = capture("accueil-11-piste-si-besoin") {
        Ecran(ExemplePrises.etat(ExemplePrises.avecHier, ExemplePrises.a(12, 20), ordonnances = ExemplePrises.avecSiBesoin()))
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

    private val siBesoinDuJour = ExemplePrises.avecHier.copy(
        declarees = listOf(ExemplePrises.declaree("d1", ExemplePrises.a(10, 15)), ExemplePrises.declaree("d2", ExemplePrises.a(11, 40))),
    )

    /** Deux prises « si besoin » proches : leurs repères s'écartent, à gauche de l'heure actuelle ; six médicaments tiennent toujours. */
    @Test
    fun reperesSiBesoin() = capture("accueil-20-reperes-si-besoin") {
        Ecran(ExemplePrises.etat(siBesoinDuJour, a1300, ordonnances = ExemplePrises.avecSiBesoin()))
    }

    /** Hier : le jour passe au-dessus de la piste, le premier repère est figé. */
    @Test
    fun hierReperesSiBesoin() = capture("accueil-21-hier-reperes-si-besoin") {
        fun lundi(h: Int, m: Int) = LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(h, m))
        val prises = ExemplePrises.avecHier.copy(declarees = listOf(ExemplePrises.declaree("d1", lundi(9, 30)), ExemplePrises.declaree("d2", lundi(21, 10))))
        Ecran(ExemplePrises.etat(prises, a1300, jourFrise = JourFrise(ExemplePrises.LUNDI, ExemplePrises.MARDI), ordonnances = ExemplePrises.avecSiBesoin()))
    }

    /** La feuille « Si besoin » par-dessus l'accueil, avec les situations du prototype si-besoin-espacement. */
    private fun feuilleSiBesoin(nom: String, a: LocalDateTime, vararg prises: PriseDeclaree, b: BrouillonSiBesoin = BrouillonSiBesoin(), delai: Int = 6) = capture(nom) {
        val o = ExemplePrises.avecDelais(delai)
        val toutes = ExemplePrises.matinNote.copy(declarees = prises.toList())
        Ecran(ExemplePrises.etat(toutes, a, ordonnances = o))
        SiBesoinFeuille(siBesoinEtat(b, toutes, o, { _, ligne -> ExemplePrises.produits[ligne.id] }, a), GestesSiBesoin({}, {}, {}, {}, {}))
    }

    private fun ibuprofene(id: String, quand: LocalDateTime) = ExemplePrises.declaree(id, quand, ExemplePrises.IBUPROFENE)
    private val doliprane1140 = ExemplePrises.declaree("d", ExemplePrises.a(11, 40))
    private val ibuprofeneHier = ibuprofene("i", LocalDateTime(ExemplePrises.LUNDI, kotlinx.datetime.LocalTime(21, 0)))

    /** À l'ouverture : trop tôt pour le Doliprane, le délai de l'Ibuprofène passé à 5h00 finit de sortir, le Spasfon jamais pris. */
    @Test
    fun siBesoinTropTot() = feuilleSiBesoin("accueil-22-si-besoin", a1300, ibuprofeneHier, doliprane1140)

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
            dernieresPrisesEtat(BrouillonDernieresPrises(cartes.toList()), o, { _, ligne -> ExemplePrises.produits[ligne.id] }, a1300),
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

    /** Aucune prise planifiée : l'accueil reste là pour « + Si besoin ». */
    @Test
    fun seulementSiBesoin() = capture("accueil-25-seulement-si-besoin") {
        Ecran(ExemplePrises.etat(Prises(), a1300, ordonnances = ExemplePrises.avecSiBesoin()))
    }
}
