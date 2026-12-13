package app.mediplanner.ui.ordonnances

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Specialite
import app.mediplanner.ui.theme.Couleurs
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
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
        .avecFinDeValidite(LocalDate(2027, 12, 13))
        .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.MATIN))
        .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN).plus(Moment.SOIR))

    private fun capture(nom: String, contenu: @Composable () -> Unit) {
        compose.setContent { Box(Modifier.fillMaxSize().background(Couleurs.Papier)) { contenu() } }
        compose.onRoot().captureRoboImage("src/test/captures/$nom.png")
    }

    @Test
    fun posologieCasCourant() = capture("ordonnance-1-posologie") {
        PosologieEcran(posologieEtat(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.MATIN)), {}, {}, {}, {}, {})
    }

    @Test
    fun recherche() = capture("ordonnance-4-recherche") {
        val resultats = listOf(
            GroupeGenerique("9002", "RAMIPRIL 2,5 mg - TRIATEC 2,5 mg, comprimé sécable"),
            GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable"),
            Specialite("69000003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable"),
        )
        RechercheEcran("rami", rechercheEtat("rami", resultats), {}, {}, {}, {})
    }

    @Test
    fun posologieGenerique() = capture("ordonnance-5-posologie-generique") {
        val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")
        PosologieEcran(posologieEtat(BrouillonLigne.depuis(ramipril).plus(Moment.SOIR), ramipril), {}, {}, {}, {}, {})
    }

    @Test
    fun enTete() = capture("ordonnance-2-en-tete") {
        SaisieEnTeteEcran(saisieEtat(brouillon), brouillon.date, brouillon.finDeValidite, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun enTeteSixLignes() = capture("ordonnance-6-en-tete-six-lignes") {
        val six = listOf("Kardégic 75 mg", "Bisoprolol 2,5 mg", "Atorvastatine 20 mg", "Metformine 1000 mg")
            .fold(brouillon) { b, nom -> b.ajouterLigne(BrouillonLigne.libre(nom).plus(Moment.SOIR).plus(Moment.SOIR)) }
        SaisieEnTeteEcran(saisieEtat(six), six.date, six.finDeValidite, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun fiche() {
        val ids = object : Identifiants {
            var n = 0
            override fun ordonnance() = OrdonnanceId("o${++n}")
            override fun ligne() = LigneId("l${++n}")
        }
        val o = Ordonnances(emptyList()).creer(brouillon, ids).ordonnances
        capture("ordonnance-3-liste") { ListeOrdonnancesEcran(listeOrdonnances(o), {}, {}, {}) }
    }
}
