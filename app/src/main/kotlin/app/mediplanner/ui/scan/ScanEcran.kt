package app.mediplanner.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.mediplanner.ui.composants.BarreRetour
import app.mediplanner.ui.composants.BoutonPrincipal
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Typo
import java.util.concurrent.Executors
import zxingcpp.BarcodeReader

/**
 * Scan d'une boîte avec l'appareil photo arrière, sur le téléphone et sans réseau (ADR 0015).
 * [onCode] reçoit le texte de chaque Data Matrix ou EAN-13 lu, sur le fil principal ; c'est à l'appelant de
 * reconnaître un CIP13 et de quitter l'écran, ou de le laisser ouvert pour une rafale. Sans permission, l'écran explique
 * et propose de l'accorder. [bas] : posé sous l'aperçu (bandeau de la dernière lecture, bouton pour finir la rafale).
 */
@Composable
fun ScanEcran(
    onCode: (String) -> Unit,
    onRetour: () -> Unit,
    titre: String = "Scanner une boîte",
    sousTitre: String = "vise le petit carré imprimé sur la boîte",
    bas: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val context = LocalContext.current
    fun permise() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var autorise by remember { mutableStateOf(permise()) }
    var demandee by rememberSaveable { mutableStateOf(false) }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        autorise = it
        demandee = true
    }
    LaunchedEffect(Unit) { if (!autorise && !demandee) demande.launch(Manifest.permission.CAMERA) }
    // la permission a pu être accordée dans les réglages d'Android
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { autorise = permise() }

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        BarreRetour(
            titre,
            onRetour,
            Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp).semantics { heading() },
            sousTitre = sousTitre,
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
            when {
                autorise -> Apercu(onCode)
                !demandee -> Texte("L'appareil photo sert à lire le code de la boîte. Rien ne quitte le téléphone.", Typo.hand)
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // après un refus définitif, Android n'affiche plus la demande : seuls les réglages le permettent
                    val definitif = (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
                    Texte(
                        "L'appareil photo sert à lire le code de la boîte. Rien ne quitte le téléphone." +
                            if (definitif) " Autorise-le dans les réglages de l'appli." else "",
                        Typo.hand,
                        Modifier.padding(bottom = 16.dp),
                    )
                    BoutonPrincipal(
                        if (definitif) "Ouvrir les réglages" else "Autoriser l'appareil photo",
                        {
                            if (definitif) {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                )
                            } else {
                                demande.launch(Manifest.permission.CAMERA)
                            }
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (bas != null) Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), content = bas)
    }
}

/** Aperçu de l'appareil photo, analysé image par image ; un cadre au centre montre où viser. */
@Composable
private fun Apercu(onCode: (String) -> Unit) {
    val context = LocalContext.current
    val cycle = LocalLifecycleOwner.current
    val rappel by rememberUpdatedState(onCode)
    val analyseur = remember { Executors.newSingleThreadExecutor() }
    val principal = remember { ContextCompat.getMainExecutor(context) }
    val fournisseur = remember { ProcessCameraProvider.getInstance(context) }
    // l'appareil photo peut être prêt après la sortie de l'écran : il ne doit alors pas s'allumer
    val quitte = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose {
            quitte.set(true)
            if (fournisseur.isDone) fournisseur.get().unbindAll()
            analyseur.shutdown()
        }
    }

    Box(Modifier.fillMaxSize().background(Couleurs.Encre), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).also { vue ->
                    fournisseur.addListener({
                        if (quitte.get()) return@addListener
                        val apercu = Preview.Builder().build().also { it.surfaceProvider = vue.surfaceProvider }
                        // les Data Matrix des boîtes sont petits : une image en haute définition aide le lecteur
                        val resolution = ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                            )
                            .build()
                        val analyse = ImageAnalysis.Builder()
                            .setResolutionSelector(resolution)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        val lecteur = BarcodeReader(
                            BarcodeReader.Options(
                                formats = setOf(BarcodeReader.Format.DATA_MATRIX, BarcodeReader.Format.EAN_13),
                                tryHarder = true,
                                tryRotate = true,
                            ),
                        )
                        analyse.setAnalyzer(analyseur) { image ->
                            val textes = image.use { lecteur.read(it) }.mapNotNull { it.text }
                            if (textes.isNotEmpty()) principal.execute { textes.forEach { rappel(it) } }
                        }
                        fournisseur.get().apply {
                            unbindAll()
                            bindToLifecycle(cycle, CameraSelector.DEFAULT_BACK_CAMERA, apercu, analyse)
                        }
                    }, principal)
                }
            },
        )
        Box(Modifier.size(200.dp).border(3.dp, Couleurs.Blanc, RoundedCornerShape(16.dp)))
    }
}
