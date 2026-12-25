package app.mediplanner

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mediplanner.core.ID_ESSAI
import app.mediplanner.core.PriseId
import app.mediplanner.donnees.BaseMedicamentsSqlite
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.rappels.RappelsPrises
import app.mediplanner.rappels.SonnerieAlarme
import app.mediplanner.ui.alarme.ActionsAlarme
import app.mediplanner.ui.alarme.AlarmeEcran
import app.mediplanner.ui.alarme.AlarmeViewModel
import app.mediplanner.ui.heureDuTelephone
import app.mediplanner.ui.theme.AppuiEncre
import kotlinx.coroutines.launch

/**
 * L'alarme plein écran, ouverte par sa notification par-dessus l'écran verrouillé, qu'elle allume (voir le manifeste). Elle
 * ne montre que les prises en retard ; tout le reste de l'appli demande de déverrouiller.
 */
class AlarmeActivity : ComponentActivity() {
    private val vm: AlarmeViewModel by viewModels {
        viewModelFactory {
            initializer {
                val context = applicationContext
                val base = BaseUtilisateur.de(context)
                AlarmeViewModel(
                    base, base, base, BaseMedicamentsSqlite.de(context),
                    ActionsAlarme({ RappelsPrises.noter(context, it) }, { RappelsPrises.reporterAlarme(context) }, { RappelsPrises.finirEssai(context) }),
                    ::heureDuTelephone,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) vm.recommencer(RappelsPrises.estEssai(intent))
        setContent {
            CompositionLocalProvider(LocalIndication provides AppuiEncre) {
                val etat by vm.etat.collectAsStateWithLifecycle()
                etat?.let { AlarmeEcran(it, vm::noter, ::deverrouiller, vm::reporter) }
            }
        }
        lifecycleScope.launch { vm.terminee.collect { if (it) finishAndRemoveTask() } }
        // une prise notée depuis sa notification, ou une autre qui rejoint l'alarme
        lifecycleScope.launch { RappelsPrises.changements.collect { vm.rafraichir() } }
        // l'écran reste allumé tant que ça sonne, puis s'éteint comme d'habitude
        lifecycleScope.launch {
            SonnerieAlarme.sonne.collect { sonne ->
                if (sonne) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    /** L'alarme revient alors que l'écran d'avant est resté ouvert. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.recommencer(RappelsPrises.estEssai(intent))
    }

    override fun onStart() {
        super.onStart()
        vm.rafraichir()
    }

    /** Pas tout pris : l'accueil s'ouvre sur la [prise] une fois le téléphone déverrouillé. Sans déverrouillage, l'alarme reste. */
    private fun deverrouiller(prise: PriseId) {
        if (prise == ID_ESSAI) return vm.finirEssai()
        val verrou = getSystemService(KeyguardManager::class.java)
        if (!verrou.isKeyguardLocked) return ouvrirAccueil(prise)
        verrou.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = ouvrirAccueil(prise)
            },
        )
    }

    /** L'alarme se tait et sa notification reste, pour revenir aux autres prises. */
    private fun ouvrirAccueil(prise: PriseId) {
        SonnerieAlarme.taire(garderNotification = true)
        startActivity(RappelsPrises.intentionAccueil(this, prise))
        finishAndRemoveTask()
    }
}
