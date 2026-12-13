package app.mediplanner

import android.database.SQLException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.lireAJour
import app.mediplanner.ui.MediplannerApp
import app.mediplanner.ui.heureDuTelephone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { MediplannerApp() }
    }

    /** Ouverture de l'appli : les ordonnances ponctuelles dont la durée est écoulée sont archivées (ADR 0011). */
    override fun onStart() {
        super.onStart()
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
