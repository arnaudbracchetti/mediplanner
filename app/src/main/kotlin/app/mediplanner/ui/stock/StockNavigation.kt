package app.mediplanner.ui.stock

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Stock
import app.mediplanner.ui.ordonnances.FeuilleDevenirEcran
import app.mediplanner.ui.ordonnances.feuilleDevenir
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
    val detail by vm.detail.collectAsStateWithLifecycle()
    val bandeau by vm.bandeau.collectAsStateWithLifecycle()
    val reprise by vm.reprise.collectAsStateWithLifecycle()
    val aspects by vm.aspects.collectAsStateWithLifecycle()
    val bipScan by vm.bipScan.collectAsStateWithLifecycle()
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
    val o = ordonnances ?: Ordonnances(emptyList())
    val s = stock ?: Stock(emptyList(), emptyList(), emptyList())
    val d = detail
    val etatDetail = d?.let { detailPrescription(it.ligne, o, s, it.journal, aujourdhui, seuil, it.journalDeplie, it.ajustement, it.videsDepliees, it.ratioEdite, it.pasCeMedicament, it.prescrits, aspects, it.prises) }
    // une prescription retirée ou archivée ailleurs n'a plus de détail : retour à l'onglet
    LaunchedEffect(d?.ligne, etatDetail == null, ordonnances != null) {
        if (d != null && etatDetail == null && ordonnances != null) vm.fermerDetail()
    }
    val saisie = e?.saisie
    if (saisie != null) {
        BackHandler(onBack = vm::retourSaisie)
        SaisieALaMainEcran(
            saisieALaMain(saisie),
            GestesSaisie(
                onTexte = vm::texteSaisie,
                // une option est une spécialité dans la recherche, un conditionnement une fois la spécialité choisie
                onOption = { cle -> if (saisie.specialite == null) vm.choisirSpecialite(cle) else vm.choisirConditionnement(cle) },
                onVoirPlus = vm::voirPlusSaisie,
                onHorsBase = vm::ouvrirHorsBase,
                onNom = vm::nomHorsBase,
                onUnites = vm::unitesHorsBase,
                onAjouter = vm::ajouterHorsBase,
                onRetour = vm::retourSaisie,
            ),
        )
        return
    }
    val aspectOuvert = d?.aspect
    val produitAspect = aspectOuvert?.let { s.produit(it.produit) }
    val ligneAspect = d?.let { o.ligneDuTraitement(it.ligne) }
    if (e == null && aspectOuvert != null && produitAspect != null && ligneAspect != null && etatDetail != null) {
        BackHandler(onBack = vm::fermerAspect)
        ChoisirAspectEcran(
            choisirAspect(produitAspect, uniteProduit(s, produitAspect.id, ligneAspect), aspectOuvert.choix, horsBase = aspects.specialites.horsBase(produitAspect)),
            GestesAspect(vm::choisirForme, vm::choisirTeinte, vm::choisirTeinteSecondaire, vm::enregistrerAspect, vm::fermerAspect),
            erreur,
        )
        return
    }
    when (e?.etape) {
        null -> if (d != null && etatDetail != null) {
            BackHandler(onBack = vm::fermerDetail)
            DetailPrescriptionEcran(
                etatDetail,
                GestesDetail(
                    onJournal = vm::basculerJournal,
                    onAjuster = vm::ajuster,
                    onRaison = vm::choisirRaison,
                    onQuantite = vm::quantiteAjustement,
                    onNote = vm::noteAjustement,
                    onEnregistrer = vm::enregistrerAjustement,
                    onFermerAjustement = vm::fermerAjustement,
                    onVides = vm::basculerVides,
                    onRemettre = vm::remettreEnStock,
                    onAutrePrescription = vm::ouvrirReaffectation,
                    onModifierRatio = vm::modifierRatio,
                    onRatio = vm::ratioEquivalence,
                    onEnregistrerRatio = vm::enregistrerRatio,
                    onFermerRatio = vm::fermerRatio,
                    onPasCeMedicament = vm::pasCeMedicament,
                    onFermerPasCeMedicament = vm::fermerPasCeMedicament,
                    onChangerDePrescription = vm::changerDePrescription,
                    onSortirDuStock = vm::sortirDuStock,
                    onConfirmerPasCeMedicament = vm::confirmerPasCeMedicament,
                    onAspect = vm::ouvrirAspect,
                ),
                vm::fermerDetail,
                bandeau = bandeau?.texte,
                onAnnuler = vm::annuler,
                erreur = erreur,
            )
            d.feuille?.let { f ->
                FeuilleReaffectation(
                    feuilleReaffectation(f.produit, f.prescriptions, f.choix, f.ratioTape),
                    vm::choisirPrescription,
                    vm::ratioReaffectation,
                    vm::enregistrerReaffectation,
                    vm::fermerReaffectation,
                )
            }
        } else {
            OngletStockEcran(ongletStock(o, s, aujourdhui, seuil, aspects), confirmation, onEntrer = vm::commencerEntree, onCarte = vm::ouvrirDetail)
            reprise?.let { FeuilleReprise(feuilleReprise(it.nombreDeBoites), vm::reprendreEntree, vm::recommencerEntree, vm::fermerReprise) }
        }
        EtapeEntree.SCAN -> {
            val retour = { if (e.brouillon.nombreDeBoites > 0) vm.voirRecapitulatif() else vm.abandonner() }
            BackHandler(onBack = retour)
            val bip = rememberBip()
            val avecBip by rememberUpdatedState(bipScan)
            ScanEcran(
                onCode = {
                    vm.codeLu(it) {
                        vibrer(context)
                        if (avecBip) bip.sonner()
                    }
                },
                onRetour = retour,
                titre = "Entrer des boîtes",
                sousTitre = "vise le petit carré de chaque boîte, l'une après l'autre",
            ) {
                BasDuScan(
                    e.bandeau,
                    e.brouillon.nombreDeBoites,
                    vm::voirRecapitulatif,
                    onRemettre = e.aRemettre?.let { vm::remettreDepuisScan },
                    onAnnuler = e.annulable?.let { vm::annulerScan },
                    onSaisir = vm::ouvrirSaisie,
                )
            }
        }
        EtapeEntree.RECAPITULATIF -> {
            BackHandler(onBack = vm::abandonner)
            // les prescriptions d'une ordonnance commencée sont déjà possibles, avant son démarrage à « Entrer en stock »
            val monde = e.brouillon.monde(o, s, aujourdhui)
            RecapitulatifEntreeEcran(
                recapitulatifEntree(e.brouillon, monde.ordonnances, monde.stock, e.ratiosTapes, e.menu, e.repartition),
                erreur,
                GestesRecapitulatif(
                    onUnites = vm::unites,
                    onRatio = vm::ratio,
                    onChoisir = vm::choisir,
                    onAction = { index, action ->
                        when (action) {
                            ActionRangee.CHANGER, ActionRangee.RATTACHER -> vm.ouvrirRattachement(index)
                            ActionRangee.ENTAMEE -> vm.entamer(index)
                            ActionRangee.REPARTIR -> vm.ouvrirRepartition(index)
                            ActionRangee.RETIRER_UNE -> vm.retirerDerniereBoite(index)
                            ActionRangee.RETIRER -> vm.retirer(index)
                        }
                    },
                    onRestantes = vm::restantes,
                    onMenu = vm::basculerMenu,
                    onRepartition = vm::repartitionTapee,
                    onRepartir = vm::repartir,
                    onFermerRepartition = vm::fermerRepartition,
                    onNom = vm::nom,
                    onSaisir = vm::ouvrirSaisie,
                    onCommencer = vm::commencerOrdonnance,
                    onPasMaintenant = vm::pasMaintenant,
                ),
                onScanner = vm::reprendreScan,
                onValider = vm::valider,
                onRetour = vm::abandonner,
            )
            e.feuille?.let { f -> FeuilleRattachement(feuilleRattachement(f.produit, f.prescriptions), vm::rattacher, vm::fermerRattachement) }
            e.devenir?.let { d ->
                FeuilleDevenirEcran(feuilleDevenir(d, s, monde.ordonnances, "Entrer en stock"), vm::choisirDevenir, vm::confirmerDevenir, vm::annulerDevenir)
            }
        }
    }
}

/**
 * Vibration nette, à pleine force : la boîte est prise en compte, sans regarder l'écran. Le simple « tick » se sentait
 * à peine, surtout en tenant la boîte de l'autre main.
 */
private fun vibrer(context: Context) {
    val vibreur = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
    val force = if (vibreur.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
    vibreur.vibrate(VibrationEffect.createOneShot(DUREE_VIBRATION_MS, force))
}

private const val DUREE_VIBRATION_MS = 80L

/** Le bip d'une boîte prise en compte au scan ; muet si le son du téléphone ne peut pas être ouvert. */
private class Bip {
    private val son: ToneGenerator? = try {
        // le flux des notifications : le bip se tait quand le téléphone est en silencieux ou en vibreur
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
    } catch (e: RuntimeException) {
        Log.w("Scan", "Bip indisponible", e)
        null
    }

    fun sonner() {
        son?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }

    fun liberer() = son?.release()
}

/** Un bip prêt tant que le scanner est ouvert, libéré à sa fermeture. */
@Composable
private fun rememberBip(): Bip {
    val bip = remember { Bip() }
    DisposableEffect(bip) { onDispose { bip.liberer() } }
    return bip
}
