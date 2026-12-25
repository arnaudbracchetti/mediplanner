package app.mediplanner.rappels

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import app.mediplanner.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

/**
 * Joue la sonnerie d'alarme du téléphone pendant 1 min, puis se tait en laissant la notification. Le son passe par le volume
 * des alarmes : il sonne en silencieux, et en Ne pas déranger tant que les alarmes y sont autorisées. Aucune décision ici :
 * [RappelsPrises] dit quand sonner et se taire.
 *
 * Service de premier plan « systemExempted », ouvert aux applis qui ont la permission d'alarme exacte : une alarme exacte
 * peut le démarrer appli fermée, le démarrage du téléphone aussi (Android l'interdit au type « mediaPlayback »).
 */
class SonnerieAlarme : Service() {
    private val fil = Handler(Looper.getMainLooper())
    private val fin = Runnable { arreter(garderNotification = true) }
    private var lecteur: MediaPlayer? = null

    /** La dernière demande reçue : s'arrêter pour elle laisse passer une nouvelle alarme déjà en route. */
    @Volatile private var derniereDemande = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        derniereDemande = startId
        val notification = intent?.getParcelableExtra(EXTRA_NOTIFICATION, Notification::class.java)
        if (notification == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startForeground(intent.getIntExtra(EXTRA_NUMERO, 0), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        enCours = this
        if (annulee) {
            arreter(garderNotification = false)
            return START_NOT_STICKY
        }
        _sonne.value = true
        if (lecteur == null) jouer(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), secours = sonDeSecours())
        fil.removeCallbacks(fin)
        fil.postDelayed(fin, DUREE_MS)
        return START_NOT_STICKY
    }

    /** Joue [son] en boucle, ou le son [secours] s'il est absent ou illisible (sonnerie supprimée ou réglée sur « aucune »). */
    private fun jouer(son: Uri?, secours: Uri?) {
        lecteur?.release()
        lecteur = null
        val suivant = { if (secours != null) jouer(secours, secours = null) }
        if (son == null) return suivant()
        val nouveau = MediaPlayer()
        lecteur = nouveau
        nouveau.setAudioAttributes(SON_D_ALARME)
        nouveau.isLooping = true
        nouveau.setOnPreparedListener { it.start() }
        nouveau.setOnErrorListener { _, quoi, detail ->
            Log.w("SonnerieAlarme", "Sonnerie illisible ($quoi, $detail)")
            suivant()
            true
        }
        try {
            nouveau.setDataSource(this, son)
            nouveau.prepareAsync()
        } catch (e: IOException) {
            Log.w("SonnerieAlarme", "Sonnerie illisible", e)
            suivant()
        } catch (e: SecurityException) {
            Log.w("SonnerieAlarme", "Sonnerie interdite", e)
            suivant()
        }
    }

    private fun sonDeSecours() = Uri.parse("android.resource://$packageName/${R.raw.rappel_prise}")

    /** La notification quitte le service tout de suite, pour pouvoir être retirée ou balayée. */
    private fun arreter(garderNotification: Boolean) {
        stopForeground(if (garderNotification) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        stopSelf(derniereDemande)
    }

    override fun onDestroy() {
        fil.removeCallbacks(fin)
        lecteur?.release()
        lecteur = null
        enCours = null
        _sonne.value = false
        eveil?.let { if (it.isHeld) it.release() }
    }

    companion object {
        /** L'alarme sonne 1 min. */
        private const val DUREE_MS = 60_000L
        private const val EXTRA_NUMERO = "numero"
        private const val EXTRA_NOTIFICATION = "notification"

        private val SON_D_ALARME = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        @Volatile private var enCours: SonnerieAlarme? = null

        /** On l'a fait taire depuis la dernière demande : si le service démarre encore, il s'arrête sans sonner. */
        @Volatile private var annulee = false

        /** Tient le téléphone éveillé depuis la réception de l'alarme : écran éteint, il se rendormirait avant la fin. */
        private var eveil: PowerManager.WakeLock? = null

        /** Le numéro de la dernière notification avec laquelle on a demandé de sonner, 0 avant la première. */
        @Volatile var numero = 0
            private set

        private val _sonne = MutableStateFlow(false)

        /** L'alarme sonne en ce moment. */
        val sonne: StateFlow<Boolean> = _sonne.asStateFlow()

        /**
         * Sonne en affichant cette [notification] sous ce [numero]. Android peut refuser de démarrer le service hors d'une alarme exacte :
         * lève alors une [IllegalStateException].
         */
        @Synchronized
        fun sonner(context: Context, numero: Int, notification: Notification) {
            annulee = false
            this.numero = numero
            context.startForegroundService(Intent(context, SonnerieAlarme::class.java).putExtra(EXTRA_NUMERO, numero).putExtra(EXTRA_NOTIFICATION, notification))
            val verrou = eveil ?: context.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mediplanner:alarme").apply { setReferenceCounted(false) }.also { eveil = it }
            verrou.acquire(DUREE_MS + 10_000L)
        }

        /** Fait taire l'alarme si elle sonne. */
        fun taire(garderNotification: Boolean) {
            annulee = true
            enCours?.arreter(garderNotification)
        }
    }
}
