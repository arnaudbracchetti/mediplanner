package app.mediplanner.ui.ordonnances

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.ui.scan.ScanEcran
import app.mediplanner.ui.theme.Couleurs

/**
 * Les ordonnances, ouvertes depuis l'écran Aujourd'hui : liste, fiche et saisie.
 * Le retour système remonte d'un écran ; depuis la liste, il ferme les ordonnances.
 */
@Composable
fun OrdonnancesNavigation(vm: OrdonnancesViewModel, onFermer: () -> Unit) {
    val ordonnances by vm.ordonnances.collectAsStateWithLifecycle()
    val saisie by vm.saisie.collectAsStateWithLifecycle()
    val erreur by vm.erreur.collectAsStateWithLifecycle()
    val jour by vm.jour.collectAsStateWithLifecycle()
    // identifiant de l'ordonnance dont la fiche est ouverte
    var fiche by rememberSaveable { mutableStateOf<String?>(null) }

    val retour: () -> Unit = when {
        saisie != null -> vm::retour
        fiche != null -> { { fiche = null } }
        else -> onFermer
    }
    BackHandler(onBack = retour)
    // ouverture et retour au premier plan : les ordonnances arrivées au bout de leur durée sont archivées,
    // et les alertes de fin de validité prennent la date du jour
    LifecycleStartEffect(vm) {
        vm.relire()
        onStopOrDispose { }
    }

    Box(Modifier.fillMaxSize().background(Couleurs.Papier)) {
        val s = saisie
        val ouverte = fiche?.let { id -> ordonnances?.ordonnance(OrdonnanceId(id)) }
        when {
            s != null -> Saisie(s, erreur, vm, onEnregistree = { fiche = it.valeur }, onRetour = retour)
            ouverte != null -> FicheOrdonnanceEcran(ficheOrdonnance(ouverte, jour, vm.delaiAlerte), erreur, { vm.archiver(ouverte.id) }, retour)
            else -> ListeOrdonnancesEcran(
                cartes = ordonnances?.let { listeOrdonnances(it, jour, vm.delaiAlerte) }.orEmpty(),
                onNouvelle = vm::commencerSaisie,
                onOuvrir = { fiche = it.valeur },
                onRetour = retour,
            )
        }
    }
}

@Composable
private fun Saisie(s: SaisieOrdonnance, erreur: String?, vm: OrdonnancesViewModel, onEnregistree: (OrdonnanceId) -> Unit, onRetour: () -> Unit) {
    when (val etape = s.etape) {
        Etape.EnTete -> SaisieEnTeteEcran(
            etat = saisieEtat(s.brouillon).let { if (erreur != null) it.copy(aide = erreur) else it },
            date = s.brouillon.date,
            onDate = { d -> vm.modifier { it.avecDate(d) } },
            onPrescripteur = { t -> vm.modifier { it.avecPrescripteur(t) } },
            onPonctuelle = { p -> vm.modifier { if (p) it.ponctuelle() else it.aRenouveler() } },
            onDuree = { t -> vm.modifier { it.avecDuree(t) } },
            onUniteDuree = { u -> vm.modifier { it.avecUniteDuree(u) } },
            onAjouterLigne = { vm.modifier { it.ouvrirRecherche() } },
            onValider = { vm.valider(onEnregistree) },
            onRetour = onRetour,
        )
        is Etape.Recherche -> RechercheEcran(
            texte = etape.texte,
            etat = rechercheEtat(etape.texte, etape.resultats, etape.message),
            onTaper = { t -> vm.modifier { it.taper(t) } },
            onChoisir = { e -> vm.modifier { it.choisir(e) } },
            onTelQuel = { vm.modifier { it.utiliserTelQuel() } },
            onScanner = { vm.modifier { it.ouvrirScan() } },
            onRetour = onRetour,
        )
        is Etape.Scan -> ScanEcran(onCode = vm::codeLu, onRetour = onRetour)
        is Etape.Substituables -> SubstituablesEcran(
            etat = substituablesEtat(etape),
            filtre = etape.filtre,
            onFiltrer = { t -> vm.modifier { it.filtrerSubstituables(t) } },
            onSelectionner = { sp -> vm.modifier { it.selectionner(sp) } },
            onChoisir = { vm.modifier { it.choisirSubstituable() } },
            onRetour = onRetour,
        )
        is Etape.Posologie -> PosologieEcran(
            etat = posologieEtat(etape.ligne, etape.entree, s.heures),
            choixFin = { m -> if (m == null) choixFinParPrise(etape.ligne) else choixFin(etape.ligne, m) },
            onLibelle = { t -> vm.modifier { it.avecLibelle(t) } },
            onUnite = { u -> vm.modifier { it.avecUnite(u) } },
            onPlus = { m -> vm.modifier { it.plus(m) } },
            onMoins = { m -> vm.modifier { it.moins(m) } },
            onChoisir = { m, q -> vm.modifier { it.choisir(m, q) } },
            onHeure = { m, h -> vm.modifier { it.avecHeure(m, h) } },
            rythme = ActionsRythme(
                onRythme = { r -> vm.modifier { it.avecRythme(r) } },
                onJour = { j -> vm.modifier { it.basculerJour(j) } },
                onPlusParPrise = { vm.modifier { it.plusParPrise() } },
                onMoinsParPrise = { vm.modifier { it.moinsParPrise() } },
                onChoisirParPrise = { q -> vm.modifier { it.choisirParPrise(q) } },
            ),
            onAjouter = { vm.modifier { it.ajouterLigne() } },
            onRetour = onRetour,
        )
    }
}
