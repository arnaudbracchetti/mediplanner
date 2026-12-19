package app.mediplanner.ui.stock

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Stock
import app.mediplanner.ui.scan.ScanEcran
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate

/**
 * L'onglet Stock et l'entrée de boîtes qu'il lance. Le retour depuis le scan mène au récapitulatif s'il y a déjà des boîtes,
 * sinon il abandonne ; le retour depuis le récapitulatif abandonne l'entrée : rien n'entre en stock.
 */
@Composable
fun StockNavigation(vm: StockViewModel, aujourdhui: LocalDate) {
    val ordonnances by vm.ordonnances.collectAsStateWithLifecycle()
    val stock by vm.stock.collectAsStateWithLifecycle()
    val seuil by vm.seuil.collectAsStateWithLifecycle()
    val entree by vm.entree.collectAsStateWithLifecycle()
    val confirmation by vm.confirmation.collectAsStateWithLifecycle()
    val erreur by vm.erreur.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleStartEffect(vm) {
        vm.relire()
        onStopOrDispose { }
    }
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            delay(5000)
            vm.effacerConfirmation()
        }
    }

    val e = entree
    when (e?.etape) {
        null -> OngletStockEcran(
            ongletStock(ordonnances ?: Ordonnances(emptyList()), stock ?: Stock(emptyList(), emptyList(), emptyList()), aujourdhui, seuil),
            confirmation,
            onEntrer = vm::commencerEntree,
        )
        EtapeEntree.SCAN -> {
            val retour = { if (e.brouillon.nombreDeBoites > 0) vm.voirRecapitulatif() else vm.abandonner() }
            BackHandler(onBack = retour)
            ScanEcran(
                onCode = { vm.codeLu(it) { vibrer(context) } },
                onRetour = retour,
                titre = "Entrer des boîtes",
                sousTitre = "scanne tes boîtes l'une après l'autre",
            ) {
                BasDuScan(e.bandeau, e.brouillon.nombreDeBoites, vm::voirRecapitulatif)
            }
        }
        EtapeEntree.RECAPITULATIF -> {
            BackHandler(onBack = vm::abandonner)
            RecapitulatifEntreeEcran(
                recapitulatifEntree(e.brouillon, ordonnances ?: Ordonnances(emptyList()), e.ratiosTapes),
                erreur,
                GestesRecapitulatif(
                    onUnites = vm::unites,
                    onRatio = vm::ratio,
                    onChoisir = vm::choisir,
                    onAction = { index, action ->
                        when (action) {
                            ActionRangee.CHANGER, ActionRangee.RATTACHER -> vm.ouvrirRattachement(index)
                            ActionRangee.RETIRER -> vm.retirer(index)
                        }
                    },
                ),
                onScanner = vm::reprendreScan,
                onValider = vm::valider,
                onRetour = vm::abandonner,
            )
            e.feuille?.let { f -> FeuilleRattachement(feuilleRattachement(f.produit, f.prescriptions), vm::rattacher, vm::fermerRattachement) }
        }
    }
}

/** Vibration courte : la boîte est prise en compte, sans regarder l'écran. */
private fun vibrer(context: Context) {
    val vibreur = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
    vibreur.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
}
