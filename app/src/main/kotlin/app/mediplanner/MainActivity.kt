package app.mediplanner

import android.database.SQLException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.mediplanner.donnees.MiseAJourBaseMedicaments
import app.mediplanner.donnees.TacheMiseAJourBaseMedicaments
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.lireAJour
import app.mediplanner.ui.MediplannerApp
import app.mediplanner.ui.heureDuTelephone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { MediplannerApp() }
    }

    /**
     * Ouverture de l'appli : la base médicaments embarquée est installée si besoin, hors du fil principal (la première
     * recherche l'attendrait sinon), sa mise à jour hebdomadaire est planifiée, et les ordonnances ponctuelles
     * dont la durée est écoulée sont archivées (ADR 0011).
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
            } catch (e: SQLException) {
                // rien de perdu : la vérification reprendra à la prochaine ouverture
            }
        }
    }
}
