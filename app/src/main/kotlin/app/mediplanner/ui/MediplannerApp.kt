package app.mediplanner.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mediplanner.core.FiabiliteRappels
import app.mediplanner.core.PriseId
import app.mediplanner.donnees.MiseAJourBaseMedicaments
import app.mediplanner.donnees.BaseMedicamentsSqlite
import app.mediplanner.donnees.BaseUtilisateur
import app.mediplanner.donnees.IdentifiantsAleatoires
import app.mediplanner.rappels.EcransAndroid
import app.mediplanner.rappels.RappelsPrises
import app.mediplanner.ui.accueil.AccueilEcran
import app.mediplanner.ui.ordonnances.OrdonnancesNavigation
import app.mediplanner.ui.ordonnances.OrdonnancesViewModel
import app.mediplanner.ui.accueil.AccueilViewModel
import app.mediplanner.ui.accueil.DernieresPrisesFeuille
import app.mediplanner.ui.accueil.GestesDernieresPrises
import app.mediplanner.ui.accueil.GestesModification
import app.mediplanner.ui.accueil.GestesSiBesoin
import app.mediplanner.ui.accueil.ModificationFeuille
import app.mediplanner.ui.accueil.SiBesoinFeuille
import app.mediplanner.ui.composants.BarreNavigation
import app.mediplanner.ui.composants.GestesPetitesPastilles
import app.mediplanner.ui.composants.Onglet
import app.mediplanner.ui.composants.PagesOnglets
import app.mediplanner.ui.composants.Texte
import app.mediplanner.ui.composants.fondEntre
import app.mediplanner.ui.composants.onglet
import app.mediplanner.ui.composants.ongletPose
import app.mediplanner.ui.composants.ouvrir
import app.mediplanner.ui.composants.rememberPagesOnglets
import app.mediplanner.ui.pharmacie.ARapporterEcran
import app.mediplanner.ui.pharmacie.GestesARapporter
import app.mediplanner.ui.pharmacie.OngletPharmacieEcran
import app.mediplanner.ui.pharmacie.aRapporter
import app.mediplanner.ui.pharmacie.ongletPharmacie
import app.mediplanner.ui.reglages.ActionsHeures
import app.mediplanner.ui.reglages.ActionsRappels
import app.mediplanner.ui.reglages.HeuresDesMomentsViewModel
import app.mediplanner.ui.reglages.RappelsViewModel
import app.mediplanner.ui.reglages.ReglageRappel
import app.mediplanner.ui.reglages.ReglagesEcran
import app.mediplanner.ui.stock.StockNavigation
import app.mediplanner.ui.stock.StockViewModel
import app.mediplanner.ui.reglages.ReglagesViewModel
import app.mediplanner.ui.theme.Couleurs
import app.mediplanner.ui.theme.Typo
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Heure locale du téléphone (ADR 0010). */
fun heureDuTelephone(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())

/**
 * L'appli ; [ongletDemande] ou [priseDemandee] (appui sur une notification) s'ouvre par-dessus tout, puis [onOngletOuvert]
 * ou [onPriseOuverte] l'oublie. Une prise s'ouvre sur l'accueil.
 */
@Composable
fun MediplannerApp(
    ongletDemande: Onglet? = null,
    onOngletOuvert: () -> Unit = {},
    priseDemandee: PriseId? = null,
    onPriseOuverte: () -> Unit = {},
) {
    val pages = rememberPagesOnglets()
    var ordonnancesOuvertes by rememberSaveable { mutableStateOf(false) }
    var reglagesOuverts by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ongletDemande) {
        if (ongletDemande != null) {
            pages.ouvrir(ongletDemande)
            ordonnancesOuvertes = false
            reglagesOuverts = false
            onOngletOuvert()
        }
    }
    LaunchedEffect(priseDemandee) {
        if (priseDemandee != null) {
            pages.ouvrir(Onglet.AUJOURDHUI)
            ordonnancesOuvertes = false
            reglagesOuverts = false
        }
    }
    if (ordonnancesOuvertes) {
        Ordonnances(onFermer = { ordonnancesOuvertes = false })
        return
    }
    if (reglagesOuverts) {
        Reglages(onFermer = { reglagesOuverts = false })
        return
    }
    val stock = stockViewModel()
    val entree by stock.entree.collectAsStateWithLifecycle()
    val detail by stock.detail.collectAsStateWithLifecycle()
    val enStockBas by stock.enStockBas.collectAsStateWithLifecycle()
    val cochees by stock.boitesCochees.collectAsStateWithLifecycle()
    val reprise by stock.reprise.collectAsStateWithLifecycle()
    // le compteur de la barre du bas se tient à jour hors de l'onglet Stock : à l'ouverture, et au retour des ordonnances ou des réglages
    LifecycleStartEffect(stock) {
        stock.relire()
        onStopOrDispose { }
    }
    // Chaque onglet a son fond plein. Aujourd'hui est défini dans DESIGN.md ; Stock (pervenche) et Pharmacie (rose) restent à y valider.
    fun fond(onglet: Onglet) = when (onglet) {
        Onglet.AUJOURDHUI -> Couleurs.JaunePastille
        Onglet.STOCK -> Couleurs.Pervenche
        Onglet.PHARMACIE -> Couleurs.Rose
        else -> Couleurs.Papier
    }
    // l'entrée de boîtes, le détail d'une prescription et « À rapporter en pharmacie » occupent tout l'écran, sans la barre du bas
    fun occupeTout(onglet: Onglet) = (onglet == Onglet.STOCK && (entree != null || detail != null)) || (onglet == Onglet.PHARMACIE && cochees != null)
    // selon l'onglet posé : la barre ne disparaît pas, et le geste ne se coupe pas, au milieu d'un glissement
    val pleinEcran = occupeTout(pages.ongletPose)
    // la feuille « reprendre l'entrée » s'ouvre dans l'onglet Stock : on ne glisse pas dessous
    val feuilleDansLOnglet = pages.ongletPose == Onglet.STOCK && reprise != null
    val accueil = accueilViewModel()
    // ici, les ordonnances et les réglages sont fermés : l'accueil peut montrer la prise
    LaunchedEffect(priseDemandee) {
        if (priseDemandee != null) {
            accueil.ouvrirPrise(priseDemandee)
            onPriseOuverte()
        }
    }
    val rappels = rappelsViewModel()
    // « Pris » ou « Reporter » touché dans le volet des notifications, l'appli ouverte derrière
    LaunchedEffect(accueil, stock, rappels) {
        RappelsPrises.changements.collect {
            accueil.rafraichir()
            stock.relire()
            rappels.rafraichir()
        }
    }
    Column(Modifier.fillMaxSize()) {
        PagesOnglets(
            pages,
            glissable = !pleinEcran && !feuilleDansLOnglet,
            fond = { if (occupeTout(it)) Couleurs.Papier else fond(it) },
            modifier = Modifier.weight(1f),
        ) { onglet ->
            when (onglet) {
                Onglet.AUJOURDHUI -> Accueil(accueil, rappels, onOrdonnances = { ordonnancesOuvertes = true }, onReglages = { reglagesOuverts = true })
                Onglet.STOCK -> StockNavigation(stock, heureDuTelephone().date)
                Onglet.PHARMACIE -> Pharmacie(stock, onOrdonnances = { ordonnancesOuvertes = true })
                else -> EcranProvisoire(onglet.libelle)
            }
        }
        if (!pleinEcran) Barre(pages, ::fond, enStockBas)
    }
    if (pages.onglet == Onglet.AUJOURDHUI) {
        SiBesoin(accueil)
        Modification(accueil)
        DernieresPrises(accueil)
    }
}

/** À part : pendant un glissement, seule la barre se recompose à chaque image pour suivre la couleur. */
@Composable
private fun Barre(pages: PagerState, fond: (Onglet) -> Color, enStockBas: Int) {
    BarreNavigation(pages.onglet, pages.fondEntre(fond), enStockBas, onChoisir = pages::ouvrir)
}

@Composable
private fun stockViewModel(): StockViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel {
        val base = BaseUtilisateur.de(context)
        StockViewModel(base, base, base, BaseMedicamentsSqlite.de(context), IdentifiantsAleatoires, ::heureDuTelephone)
    }
}

/** L'onglet Pharmacie lit les ordonnances, le stock et les réglages du même ViewModel que l'onglet Stock : il se recalcule avec eux. */
@Composable
private fun Pharmacie(stock: StockViewModel, onOrdonnances: () -> Unit) {
    val ordonnances by stock.ordonnances.collectAsStateWithLifecycle()
    val boites by stock.stock.collectAsStateWithLifecycle()
    val seuil by stock.seuil.collectAsStateWithLifecycle()
    val horizon by stock.horizon.collectAsStateWithLifecycle()
    LifecycleStartEffect(stock) {
        stock.relire()
        onStopOrDispose { }
    }
    val cochees by stock.boitesCochees.collectAsStateWithLifecycle()
    val bandeau by stock.bandeau.collectAsStateWithLifecycle()
    val erreur by stock.erreur.collectAsStateWithLifecycle()
    val o = ordonnances ?: return
    val s = boites ?: return
    val c = cochees
    if (c != null) {
        BackHandler(onBack = stock::fermerARapporter)
        ARapporterEcran(
            aRapporter(o, s, c),
            GestesARapporter(
                onCocher = stock::cocher,
                onToutCocher = stock::toutCocher,
                onRapporter = stock::rapporter,
                onGarder = stock::garderHorsSuivi,
                onRemettre = stock::remettreDansLeTraitement,
            ),
            stock::fermerARapporter,
            bandeau = bandeau?.texte,
            onAnnuler = stock::annuler,
            erreur = erreur,
        )
        return
    }
    OngletPharmacieEcran(ongletPharmacie(o, s, heureDuTelephone().date, seuil, horizon), onARapporter = stock::ouvrirARapporter, onOrdonnances = onOrdonnances)
}

@Composable
private fun accueilViewModel(): AccueilViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel {
        val base = BaseUtilisateur.de(context)
        AccueilViewModel(base, base, base, BaseMedicamentsSqlite.de(context), ::heureDuTelephone)
    }
}

/** La feuille « Si besoin », par-dessus l'accueil et la barre du bas. */
@Composable
private fun SiBesoin(vm: AccueilViewModel) {
    val etat by vm.siBesoin.collectAsStateWithLifecycle()
    etat?.let {
        SiBesoinFeuille(it, GestesSiBesoin(vm::basculerSiBesoin, vm::moinsSiBesoin, vm::plusSiBesoin, vm::noterCochees, vm::ouvrirDernieresPrises, vm::fermerSiBesoin))
    }
}

/** La feuille « Modifier » d'une prise, par-dessus l'accueil et la barre du bas. */
@Composable
private fun Modification(vm: AccueilViewModel) {
    val etat by vm.modification.collectAsStateWithLifecycle()
    etat?.let {
        ModificationFeuille(
            it,
            GestesModification(vm::plusTot, vm::plusTard, vm::basculerModification, vm::enregistrerModification, vm::annulerPrise, vm::fermerModification),
        )
    }
}

/** La feuille « Dernières prises » des prises « si besoin », par-dessus l'accueil et la barre du bas. */
@Composable
private fun DernieresPrises(vm: AccueilViewModel) {
    val etat by vm.dernieresPrises.collectAsStateWithLifecycle()
    etat?.let {
        DernieresPrisesFeuille(
            it,
            GestesDernieresPrises(
                vm::plusTotSiBesoin, vm::plusTardSiBesoin, vm::moinsDose, vm::plusDose,
                vm::basculerAnnulation, vm::enregistrerDernieresPrises, vm::fermerDernieresPrises,
            ),
        )
    }
}

@Composable
private fun Accueil(vm: AccueilViewModel, rappels: RappelsViewModel, onOrdonnances: () -> Unit, onReglages: () -> Unit) {
    // à chaque retour sur l'accueil : ouverture de l'appli, fin d'une saisie d'ordonnance ou d'un réglage d'heure
    LifecycleResumeEffect(vm, rappels) {
        vm.rafraichir()
        rappels.rafraichir()
        onPauseOrDispose { }
    }
    val etatRappels by rappels.etat.collectAsStateWithLifecycle()
    val etat by vm.etat.collectAsStateWithLifecycle()
    val pret by vm.pret.collectAsStateWithLifecycle()
    val confirmation by vm.confirmation.collectAsStateWithLifecycle()
    AccueilEcran(etat, confirmation, vm::basculer, vm::noter, vm::ouvrirModificationNotee, vm::ouvrirModification, vm::choisir, vm::jourPrecedent, vm::aujourdhui, onOrdonnances, onReglages, pret = pret, onFermerAnnonce = vm::fermerAnnonce, gestesPetitesPastilles = GestesPetitesPastilles(vm::noterPetitePastille, vm::ouvrirSiBesoin), fiabilite = etatRappels?.fiabilite ?: FiabiliteRappels.SURE)
}

@Composable
private fun Ordonnances(onFermer: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val vm = viewModel {
        val base = BaseUtilisateur.de(context)
        OrdonnancesViewModel(depot = base, depotStock = base, depotHeures = base, base = BaseMedicamentsSqlite.de(context), identifiants = IdentifiantsAleatoires, maintenant = ::heureDuTelephone)
    }
    OrdonnancesNavigation(vm, onFermer)
}

@Composable
private fun rappelsViewModel(): RappelsViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel {
        val base = BaseUtilisateur.de(context)
        RappelsViewModel(base, base, base, { EcransAndroid.lire(context) }, { RappelsPrises.programmerEssai(context, it) }, ::heureDuTelephone)
    }
}

/**
 * Ouvre le réglage d'une ligne de la section « Rappels ». Les notifications se demandent d'abord par le dialogue d'Android ; après
 * deux refus il ne s'affiche plus, on ouvre alors leur écran de réglages.
 */
@Composable
private fun ouvrirReglage(): (ReglageRappel) -> Unit {
    val activite = LocalActivity.current ?: return {}
    var explicableAvant by rememberSaveable { mutableStateOf(false) }
    fun explicable() = activite.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee ->
        if (!accordee && !explicableAvant && !explicable()) EcransAndroid.ouvrir(activite, ReglageRappel.NOTIFICATIONS)
    }
    return { reglage ->
        val permise = activite.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (reglage == ReglageRappel.NOTIFICATIONS && !permise) {
            explicableAvant = explicable()
            demande.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            EcransAndroid.ouvrir(activite, reglage)
        }
    }
}

@Composable
private fun Reglages(onFermer: () -> Unit) {
    val context = LocalContext.current.applicationContext
    BackHandler(onBack = onFermer)
    val vm = viewModel { ReglagesViewModel(BaseUtilisateur.de(context), MiseAJourBaseMedicaments.de(context)) }
    val etat by vm.etat.collectAsStateWithLifecycle()
    val heuresVm = viewModel { HeuresDesMomentsViewModel(BaseUtilisateur.de(context)) }
    val heures by heuresVm.etat.collectAsStateWithLifecycle()
    val rappelsVm = rappelsViewModel()
    // au retour du dialogue ou de l'écran d'Android
    LifecycleResumeEffect(rappelsVm) {
        rappelsVm.rafraichir()
        onPauseOrDispose { }
    }
    // l'alarme d'essai sonne, ou une alarme en retard fait revérifier la ligne Samsung
    LaunchedEffect(rappelsVm) { RappelsPrises.changements.collect { rappelsVm.rafraichir() } }
    val rappels by rappelsVm.etat.collectAsStateWithLifecycle()
    ReglagesEcran(
        etat, onFermer, vm::mettreAJour,
        onMoinsSeuil = vm::moinsSeuil, onPlusSeuil = vm::plusSeuil, onMoinsHorizon = vm::moinsHorizon, onPlusHorizon = vm::plusHorizon,
        onBasculerRappels = vm::basculerRappels,
        onBasculerBip = vm::basculerBip,
        heures = heures,
        actionsHeures = ActionsHeures(heuresVm::choisirHeure, heuresVm::basculerAlternatives, heuresVm::basculerJour),
        rappels = rappels?.section,
        actionsRappels = ActionsRappels(ouvrirReglage(), rappelsVm::confirmerVerification, rappelsVm::essayer),
    )
}

@Composable
private fun EcranProvisoire(titre: String) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(20.dp)) {
        Texte(titre, Typo.headline)
        Texte("Bientôt ici.", Typo.handSm, Modifier.padding(top = 8.dp))
    }
}
