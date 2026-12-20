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
import app.mediplanner.donnees.MiseAJourBaseMedicaments
import app.mediplanner.donnees.TacheMiseAJourBaseMedicaments
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.lireAJour
import app.mediplanner.rappels.RappelsStockBas
import app.mediplanner.ui.MediplannerApp
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.heureDuTelephone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    /** L'onglet demandé par l'appui sur une notification, ouvert puis oublié. */
    private var ongletDemande by mutableStateOf<Onglet?>(null)

    private val permissionNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) ongletDemande = ongletDe(intent)
        setContent {
            // l'appui pâlit à l'encre au lieu de la tache grise d'Android
            CompositionLocalProvider(LocalIndication provides AppuiEncre) {
                MediplannerApp(ongletDemande, onOngletOuvert = { ongletDemande = null })
            }
        }
        // le rappel de stock bas a besoin de la permission de notifier ; Android cesse de la demander après deux refus
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissionNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ongletDemande = ongletDe(intent)
    }

    private fun ongletDe(intent: Intent?): Onglet? =
        intent?.getStringExtra(RappelsStockBas.EXTRA_ONGLET)?.let { nom -> Onglet.entries.firstOrNull { it.name == nom } }

    /**
     * Ouverture de l'appli : la base médicaments embarquée est installée si besoin, hors du fil principal (la première
     * recherche l'attendrait sinon), sa mise à jour hebdomadaire est planifiée, et les ordonnances ponctuelles
     * dont la durée est écoulée sont archivées (ADR 0011). Le rappel de stock bas est réévalué à la même occasion.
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
        val base = BaseUtilisateur.de(this)
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                base.lireAJour(heureDuTelephone().date)
                RappelsStockBas.reevaluer(context)
            } catch (e: SQLException) {
                // rien de perdu : la vérification reprendra à la prochaine ouverture
            }
        }
    }
}
