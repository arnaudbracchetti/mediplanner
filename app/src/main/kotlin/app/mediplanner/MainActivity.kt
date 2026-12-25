package app.mediplanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.SQLException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.compose.setContent
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.CompositionLocalProvider
import app.mediplanner.ui.theme.AppuiEncre
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.mediplanner.core.PriseId
import app.mediplanner.donnees.MiseAJourBaseMedicaments
import app.mediplanner.donnees.TacheMiseAJourBaseMedicaments
import app.mediplanner.rappels.GenerationPrises
import app.mediplanner.rappels.RappelsPrises
import app.mediplanner.rappels.RappelsStockBas
import app.mediplanner.ui.MediplannerApp
import app.mediplanner.ui.composants.Onglet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    /** L'onglet demandé par l'appui sur une notification, ouvert puis oublié. */
    private var ongletDemande by mutableStateOf<Onglet?>(null)

    /** La prise demandée par l'appui sur sa notification, ouverte puis oubliée. */
    private var priseDemandee by mutableStateOf<PriseId?>(null)

    private val permissionNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) demander(intent)
        setContent {
            // l'appui pâlit à l'encre au lieu de la tache grise d'Android
            CompositionLocalProvider(LocalIndication provides AppuiEncre) {
                MediplannerApp(
                    ongletDemande, onOngletOuvert = { ongletDemande = null },
                    priseDemandee = priseDemandee, onPriseOuverte = { priseDemandee = null },
                )
            }
        }
        // les rappels ont besoin de la permission de notifier ; Android cesse de la demander après deux refus
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissionNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        demander(intent)
    }

    private fun demander(intent: Intent?) {
        ongletDemande = ongletDe(intent)
        priseDemandee = intent?.getStringExtra(RappelsPrises.EXTRA_PRISE)?.let(::PriseId)
    }

    private fun ongletDe(intent: Intent?): Onglet? =
        intent?.getStringExtra(RappelsStockBas.EXTRA_ONGLET)?.let { nom -> Onglet.entries.firstOrNull { it.name == nom } }

    /**
     * Ouverture de l'appli : la base médicaments embarquée est installée si besoin, hors du fil principal (la première
     * recherche l'attendrait sinon), sa mise à jour hebdomadaire est planifiée, les ordonnances ponctuelles
     * dont la durée est écoulée sont archivées et les prises régénérées (ADR 0011). Le rappel de stock bas est réévalué à la même occasion.
     */
    override fun onStart() {
        super.onStart()
        val context = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            TacheMiseAJourBaseMedicaments.planifier(context)
            try {
                MiseAJourBaseMedicaments.de(context).installerSiBesoin()
            } catch (e: IOException) {
                // rien de perdu : l'installation sera retentée à la première lecture de la base
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                GenerationPrises.regenerer(context)
                RappelsStockBas.reevaluer(context)
            } catch (e: SQLException) {
                // rien de perdu : la vérification reprendra à la prochaine ouverture
            }
        }
    }
}
