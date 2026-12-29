package app.mediplanner.ui.ordonnances

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.mediplanner.core.Nature
import app.mediplanner.ui.composants.Confirmation
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.ui.scan.ScanEcran
import app.mediplanner.ui.theme.Couleurs
import kotlinx.datetime.LocalDate

/**
 * Les ordonnances, ouvertes depuis l'écran Aujourd'hui : liste, fiche, saisie (avec le renouvellement) et modification.
 * Le retour système remonte d'un écran ; depuis la liste, il ferme les ordonnances.
 */
@Composable
fun OrdonnancesNavigation(vm: OrdonnancesViewModel, onFermer: () -> Unit) {
    val ordonnances by vm.ordonnances.collectAsStateWithLifecycle()
    val saisie by vm.saisie.collectAsStateWithLifecycle()
    val modification by vm.modification.collectAsStateWithLifecycle()
    val erreur by vm.erreur.collectAsStateWithLifecycle()
    val jour by vm.jour.collectAsStateWithLifecycle()
    val devenir by vm.devenir.collectAsStateWithLifecycle()
    val information by vm.information.collectAsStateWithLifecycle()
    val gestes by vm.gestes.collectAsStateWithLifecycle()
    val bandeau by vm.bandeau.collectAsStateWithLifecycle()
    // identifiant de l'ordonnance dont la fiche est ouverte
    var fiche by rememberSaveable { mutableStateOf<String?>(null) }
    // l'écran des archives est ouvert (une fiche peut s'ouvrir par-dessus), avec sa recherche
    var archives by rememberSaveable { mutableStateOf(false) }
    var recherche by rememberSaveable { mutableStateOf("") }

    val retour: () -> Unit = when {
        saisie != null || modification != null -> vm::retour
        fiche != null -> { { fiche = null } }
        archives -> { { archives = false; recherche = "" } }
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
        val m = modification
        val ouverte = fiche?.let { id -> ordonnances?.ordonnance(OrdonnanceId(id)) }
        when {
            s != null -> Saisie(s, erreur, vm, onEnregistree = { fiche = it.valeur }, onRetour = retour)
            m != null -> Modification(m, erreur, jour, vm, onRetour = retour)
            ouverte != null -> FicheOrdonnanceEcran(
                ficheOrdonnance(ouverte, jour, vm.delaiAlerte, existantes = ordonnances!!, geste = gestes.firstOrNull { it.ordonnance == ouverte.id }, maintenant = vm.maintenant()),
                erreur,
                information = information?.takeIf { it.ordonnance == ouverte.id }?.texte,
                onModifier = { vm.commencerModification(ouverte.id) },
                onArchiver = { vm.archiver(ouverte.id) },
                onRetour = retour,
                onCommencer = { vm.demarrer(ouverte.id) },
                onSupprimer = { vm.supprimer(ouverte.id) { fiche = null } },
                onRenouveler = { vm.commencerRenouvellement(ouverte.id) },
                onVoirNouvelle = { fiche = it.valeur },
                onAnnulerGeste = { vm.annulerGeste(ouverte.id) },
                prolonger = (ouverte.nature as? Nature.Ponctuelle)?.duree?.let {
                    ProlongerFiche(dureeProposee(ouverte, jour), { d -> prolongerEtat(ouverte, d, jour) }, { d -> vm.prolonger(ouverte.id, d) })
                },
            )
            archives -> {
                val toutes = ordonnances ?: Ordonnances(emptyList())
                ArchivesEcran(
                    annees = archivesOrdonnances(toutes, recherche),
                    total = toutes.liste.count { it.statut == StatutOrdonnance.ARCHIVEE },
                    recherche = recherche,
                    onRecherche = { recherche = it },
                    onOuvrir = { fiche = it.valeur },
                    onRetour = retour,
                )
            }
            else -> ListeOrdonnancesEcran(
                etat = listeOrdonnances(ordonnances ?: Ordonnances(emptyList()), jour, vm.delaiAlerte),
                onNouvelle = vm::commencerSaisie,
                onOuvrir = { fiche = it.valeur },
                onArchives = { archives = true },
                onRetour = retour,
            )
        }
        // « Que deviennent ces boîtes ? » par-dessus l'écran du geste, qui reste ouvert si on annule
        devenir?.let { enAttente -> FeuilleDevenirEcran(enAttente.feuille, vm::choisirDevenir, vm::confirmerDevenir, vm::annulerDevenir) }
        // « Ordonnance archivée · Annuler », quelques secondes après le geste (ADR 0019)
        Confirmation(
            bandeau?.texte,
            { bandeau?.let { vm.annulerGeste(it.ordonnance) } },
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun Saisie(s: SaisieOrdonnance, erreur: String?, vm: OrdonnancesViewModel, onEnregistree: (OrdonnanceId) -> Unit, onRetour: () -> Unit) {
    val heures by vm.heures.collectAsStateWithLifecycle()
    when (s.etape) {
        Etape.EnTete -> SaisieEnTeteEcran(
            etat = saisieEtat(s).let { if (erreur != null) it.copy(aide = erreur) else it },
            date = s.brouillon.date,
            onDate = { d -> vm.modifier { it.avecDate(d) } },
            onPrescripteur = { t -> vm.modifier { it.avecPrescripteur(t) } },
            onPonctuelle = { p -> vm.modifier { if (p) it.ponctuelle() else it.aRenouveler() } },
            onDuree = { t -> vm.modifier { it.avecDuree(t) } },
            onUniteDuree = { u -> vm.modifier { it.avecUniteDuree(u) } },
            onAjouterLigne = { vm.modifier { it.ouvrirRecherche() } },
            // un renouvellement passe d'abord par le récapitulatif
            onValider = { if (s.renouvellement != null) vm.modifier { it.ouvrirRecapitulatif() } else vm.valider(onEnregistree) },
            onRetour = onRetour,
            remplacement = ActionsRemplacement(
                onChoisir = { id -> vm.modifier { it.choisirRemplacee(id) } },
                onAucune = { vm.modifier { it.aucuneRemplacee() } },
                onChanger = { vm.modifier { it.changerRemplacement() } },
            ),
            reprises = ActionsRevue(
                onAjouter = { vm.modifier { it.ouvrirRecherche() } },
                onModifier = { i -> vm.modifier { it.modifierLigne(i) } },
                onRetirer = { i -> vm.modifier { it.retirerLigne(i) } },
                onRemettre = { i -> vm.modifier { it.remettreLigne(i) } },
            ),
        )
        Etape.Recapitulatif -> s.renouvellement?.let { r ->
            RecapitulatifEcran(recapitulatifEtat(r), erreur, { d -> vm.valider(onEnregistree, d) }, onRetour)
        }
        else -> Box(Modifier.fillMaxSize()) {
            val etape = s.etape
            EtapeLigne(etape, heures, vm::modifier, vm::codeLu, vm::ajouterLigne, onRetour)
            if (etape is Etape.Posologie && etape.proposition != null) {
                PropositionRemettre(
                    onRemettre = { vm.modifier { it.remettreLaLigne() } },
                    onNouvelle = vm::ajouterNouvelleLigne,
                    onFermer = { vm.modifier { it.fermerProposition() } },
                    reprise = true,
                )
            }
            AvertissementDoublonSiBesoin(etape, vm::modifier)
        }
    }
}

/**
 * La revue sous l'en-tête, l'écran de posologie avec la proposition « Remettre la ligne » ou l'avertissement de doublon,
 * puis le récapitulatif.
 */
@Composable
private fun Modification(m: ModificationOrdonnance, erreur: String?, aujourdhui: LocalDate, vm: OrdonnancesViewModel, onRetour: () -> Unit) {
    val heures by vm.heures.collectAsStateWithLifecycle()
    when (val etape = m.etape) {
        Etape.EnTete -> RevueEcran(
            etat = revueEtat(m.brouillon),
            date = m.brouillon.enTete.date,
            enTete = ActionsEnTete(
                onDate = { d -> vm.reviser { it.avecDate(d) } },
                onPrescripteur = { t -> vm.reviser { it.avecPrescripteur(t) } },
                onPonctuelle = { p -> vm.reviser { if (p) it.ponctuelle() else it.aRenouveler() } },
                onDuree = { t -> vm.reviser { it.avecDuree(t) } },
                onUniteDuree = { u -> vm.reviser { it.avecUniteDuree(u) } },
            ),
            lignes = ActionsRevue(
                onAjouter = { vm.reviser { it.ouvrirRecherche() } },
                onModifier = { i -> vm.reviser { it.modifierLigne(i) } },
                onRetirer = { i -> vm.reviser { it.retirerLigne(i) } },
                onRemettre = { i -> vm.reviser { it.remettreLigne(i) } },
            ),
            onContinuer = { vm.reviser { it.ouvrirRecapitulatif() } },
            onRetour = onRetour,
        )
        Etape.Recapitulatif -> RecapitulatifEcran(recapitulatifEtat(m.brouillon, aujourdhui), erreur, { vm.validerModification() }, onRetour)
        else -> Box(Modifier.fillMaxSize()) {
            EtapeLigne(etape, heures, vm::reviser, vm::codeLu, vm::ajouterLigne, onRetour)
            if (etape is Etape.Posologie && etape.proposition != null) {
                PropositionRemettre(
                    onRemettre = { vm.reviser { it.remettreLaLigne() } },
                    onNouvelle = vm::ajouterNouvelleLigne,
                    onFermer = { vm.reviser { it.fermerProposition() } },
                )
            }
            AvertissementDoublonSiBesoin(etape, vm::reviser)
        }
    }
}

/**
 * Sur l'écran de posologie, l'avertissement quand le médicament est déjà sur une autre ordonnance active : dès son choix,
 * ou à l'ajout si le nom a changé depuis.
 */
@Composable
private fun <P : ParcoursLigne<P>> AvertissementDoublonSiBesoin(etape: Etape, modifier: ((P) -> P) -> Unit) {
    val doublon = (etape as? Etape.Posologie)?.doublon ?: return
    AvertissementDoublon(
        prescripteur = doublon.prescripteur,
        libelle = doublon.ligne.libelle,
        onNePasAjouter = { modifier { it.nePasAjouter() } },
        onAjouter = { modifier { it.accepterDoublon() } },
        onFermer = { modifier { it.fermerDoublon() } },
    )
}

/** Les écrans qui trouvent un médicament et saisissent sa posologie, communs à la saisie et à la modification. */
@Composable
private fun <P : ParcoursLigne<P>> EtapeLigne(
    etape: Etape,
    heures: HeuresDesMoments,
    modifier: ((P) -> P) -> Unit,
    onCode: (String) -> Unit,
    onAjouter: () -> Unit,
    onRetour: () -> Unit,
) {
    when (etape) {
        Etape.EnTete, Etape.Recapitulatif -> Unit
        is Etape.Recherche -> RechercheEcran(
            texte = etape.texte,
            etat = rechercheEtat(etape.texte, etape.resultats, etape.message),
            onTaper = { t -> modifier { it.taper(t) } },
            onChoisir = { e -> modifier { it.choisir(e) } },
            onTelQuel = { modifier { it.utiliserTelQuel() } },
            onScanner = { modifier { it.ouvrirScan() } },
            onRetour = onRetour,
        )
        is Etape.Scan -> ScanEcran(onCode = onCode, onRetour = onRetour)
        is Etape.Substituables -> SubstituablesEcran(
            etat = substituablesEtat(etape),
            filtre = etape.filtre,
            onFiltrer = { t -> modifier { it.filtrerSubstituables(t) } },
            onSelectionner = { sp -> modifier { it.selectionner(sp) } },
            onChoisir = { modifier { it.choisirSubstituable() } },
            onRetour = onRetour,
        )
        is Etape.Posologie -> PosologieEcran(
            etat = posologieEtat(
                etape.ligne, etape.entree, heures, if (etape.cible != null) "Modifier le médicament" else "Ajouter le médicament",
                uniteAChoisir = etape.uniteAChoisir,
            ),
            choixFin = { m -> if (m == null) choixFinParPrise(etape.ligne) else choixFin(etape.ligne, m) },
            onLibelle = { t -> modifier { it.avecLibelle(t) } },
            onUnite = { u -> modifier { it.avecUnite(u) } },
            onPlus = { m -> modifier { it.plus(m) } },
            onMoins = { m -> modifier { it.moins(m) } },
            onChoisir = { m, q -> modifier { it.choisir(m, q) } },
            rythme = ActionsRythme(
                onRythme = { r -> modifier { it.avecRythme(r) } },
                onJour = { j -> modifier { it.basculerJour(j) } },
                onPlusParPrise = { modifier { it.plusParPrise() } },
                onMoinsParPrise = { modifier { it.moinsParPrise() } },
                onChoisirParPrise = { q -> modifier { it.choisirParPrise(q) } },
                onPlusDelai = { modifier { it.plusDelai() } },
                onMoinsDelai = { modifier { it.moinsDelai() } },
                onSeuil = { t -> modifier { it.avecSeuilMinimum(t) } },
                onUniteSeuil = { u -> modifier { it.avecUniteSeuil(u) } },
            ),
            onAjouter = onAjouter,
            onRetour = onRetour,
        )
    }
}
