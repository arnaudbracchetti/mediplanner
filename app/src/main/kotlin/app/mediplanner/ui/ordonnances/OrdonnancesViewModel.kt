package app.mediplanner.ui.ordonnances

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.DelaiAlerteValidite
import app.mediplanner.core.Demarrage
import app.mediplanner.core.Devenir
import app.mediplanner.core.DevenirBoites
import app.mediplanner.core.Effet
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Doublon
import app.mediplanner.core.Duree
import app.mediplanner.core.GesteOrdonnance
import app.mediplanner.core.TypeGeste
import app.mediplanner.core.annulerDeplacements
import app.mediplanner.core.Identifiants
import app.mediplanner.core.IssueValidation
import app.mediplanner.core.BoiteId
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import app.mediplanner.core.Stock
import app.mediplanner.core.apresGeste
import app.mediplanner.core.queDeviennentCesBoites
import app.mediplanner.core.cip13DuCode
import app.mediplanner.core.reconnaitre
import app.mediplanner.core.rechercher
import app.mediplanner.core.Nature
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.DepotHeuresDesMoments
import app.mediplanner.donnees.DepotStock
import app.mediplanner.donnees.lireAJour
import android.database.SQLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * Un geste sur les ordonnances qui attend la réponse à « Que deviennent ces boîtes ? » : le [geste] calculé sur les ordonnances,
 * le [devenir] de ses boîtes, choisi dans la feuille, et le [stock] lu avant. Rien n'est écrit avant [OrdonnancesViewModel.confirmerDevenir].
 */
class GesteEnAttente internal constructor(
    val geste: Resultat,
    /** Les ordonnances d'avant le geste, et ce qu'il faut garder pour l'annuler : son type et son ordonnance (ADR 0019). */
    internal val avant: Ordonnances,
    internal val annulable: Pair<TypeGeste, OrdonnanceId>?,
    val devenir: DevenirBoites,
    val stock: Stock,
    /** Le bouton de la feuille, qui dit le geste : « Archiver l'ordonnance », « Commencer »… */
    val bouton: String,
    internal val echec: String,
    internal val ensuite: () -> Unit,
) {
    val feuille: FeuilleDevenirEtat get() = feuilleDevenir(devenir, stock, geste.ordonnances, bouton)

    internal fun avec(devenir: DevenirBoites) = GesteEnAttente(geste, avant, annulable, devenir, stock, bouton, echec, ensuite)
}

/** Le bandeau qui suit un geste annulable : « Ordonnance archivée · Annuler », quelques secondes. */
data class BandeauGeste(val ordonnance: OrdonnanceId, val texte: String)

/** La mention d'une ordonnance qui vient de commencer : ses boîtes passées sans question d'une prescription non reprise. */
data class InformationFiche(val ordonnance: OrdonnanceId, val texte: String)

/**
 * Tient les ordonnances lues dans la base utilisateur, et la saisie ou la modification en cours.
 * Elles restent en mémoire : seuls les gestes validés écrivent dans la base. Un geste qui fait sortir des boîtes non vides
 * du traitement attend d'abord la réponse à « Que deviennent ces boîtes ? » ; ses effets d'ordonnances et de stock
 * s'écrivent ensemble, dans une seule transaction.
 */
class OrdonnancesViewModel(
    private val depot: DepotOrdonnances,
    private val depotStock: DepotStock,
    private val depotHeures: DepotHeuresDesMoments,
    private val base: BaseMedicaments,
    private val identifiants: Identifiants,
    private val maintenant: () -> LocalDateTime,
    /** Délai de l'alerte de fin de validité, un seul pour toutes les ordonnances (REG-1). */
    val delaiAlerte: DelaiAlerteValidite = DelaiAlerteValidite.PAR_DEFAUT,
) : ViewModel() {

    private val _ordonnances = MutableStateFlow<Ordonnances?>(null)
    private val _saisie = MutableStateFlow<SaisieOrdonnance?>(null)
    private val _modification = MutableStateFlow<ModificationOrdonnance?>(null)
    private val _erreur = MutableStateFlow<String?>(null)
    private val _jour = MutableStateFlow(aujourdhui())
    private val _devenir = MutableStateFlow<GesteEnAttente?>(null)
    private val _information = MutableStateFlow<InformationFiche?>(null)
    private val _heures = MutableStateFlow(HeuresDesMoments.PAR_DEFAUT)
    private val _gestes = MutableStateFlow<List<GesteOrdonnance>>(emptyList())
    private val _bandeau = MutableStateFlow<BandeauGeste?>(null)
    private var effacementBandeau: Job? = null
    private var enregistrement: Job? = null
    private var recherche: Job? = null
    private var lecture: Job? = null
    private var verification: Job? = null
    private var relecture: Job? = null
    private var ajout: Job? = null
    private var texteCherche: String? = null

    /** null tant que la base n'est pas lue. */
    val ordonnances: StateFlow<Ordonnances?> = _ordonnances.asStateFlow()
    val saisie: StateFlow<SaisieOrdonnance?> = _saisie.asStateFlow()

    /** La modification d'une ordonnance active, ouverte par « Modifier » sur sa fiche ; jamais en même temps qu'une saisie. */
    val modification: StateFlow<ModificationOrdonnance?> = _modification.asStateFlow()

    /** L'étape affichée de la saisie ou de la modification ouverte. */
    private val etape: Etape? get() = _saisie.value?.etape ?: _modification.value?.etape

    /** Le jour des alertes de fin de validité, relu avec les ordonnances par [relire]. */
    val jour: StateFlow<LocalDate> = _jour.asStateFlow()

    /** Le geste qui attend « Que deviennent ces boîtes ? », feuille ouverte ; null sinon. */
    val devenir: StateFlow<GesteEnAttente?> = _devenir.asStateFlow()

    /** La mention à afficher sur la fiche de l'ordonnance qui vient de commencer. */
    val information: StateFlow<InformationFiche?> = _information.asStateFlow()

    /** Le dernier geste annulable de chaque ordonnance, relu avec elles (ADR 0019). */
    val gestes: StateFlow<List<GesteOrdonnance>> = _gestes.asStateFlow()

    /** Le bandeau « Annuler » qui suit un archivage ou un démarrage ; null sinon. */
    val bandeau: StateFlow<BandeauGeste?> = _bandeau.asStateFlow()

    /** L'heure, pour savoir si un geste s'annule encore. */
    fun maintenant(): LocalDateTime = maintenant.invoke()

    /** Les heures habituelles réglées par le patient, affichées sur l'écran de posologie ; relues par [relire]. */
    val heures: StateFlow<HeuresDesMoments> = _heures.asStateFlow()

    private fun aujourdhui(): LocalDate = maintenant().date

    /** Message affiché si l'enregistrement a échoué ; la saisie est gardée pour réessayer. */
    val erreur: StateFlow<String?> = _erreur.asStateFlow()

    /**
     * Relit la base en archivant les ordonnances ponctuelles dont la durée est écoulée,
     * et reprend la date du jour pour les alertes de fin de validité et les heures habituelles des moments.
     * Appelée chaque fois que les ordonnances reviennent au premier plan.
     */
    fun relire() {
        val jour = aujourdhui()
        relireHeures()
        if (relecture?.isActive == true || enregistrement?.isActive == true) {
            _jour.value = jour
            return
        }
        relecture = viewModelScope.launch {
            val (ordonnances, gestes) = withContext(Dispatchers.IO) { depot.lireAJour(maintenant()) to depot.gestes() }
            _ordonnances.value = ordonnances
            _gestes.value = gestes
            _jour.value = jour
        }
    }

    /** Des heures illisibles laissent celles déjà affichées : l'écran de posologie reste utilisable. */
    private fun relireHeures() {
        viewModelScope.launch {
            try {
                _heures.value = withContext(Dispatchers.IO) { depotHeures.lireHeuresReglees().habituelles }
            } catch (e: SQLException) {
                // les heures affichées restent celles lues avant, ou celles par défaut
            }
        }
    }

    fun commencerSaisie() {
        _erreur.value = null
        _information.value = null
        _saisie.value = SaisieOrdonnance.nouvelle(aujourdhui(), _ordonnances.value ?: Ordonnances(emptyList()))
    }

    /**
     * « Renouveler » sur la fiche d'une ordonnance à renouveler active, pas encore remplacée : la revue de ses lignes
     * s'ouvre déjà remplie, la date de la nouvelle ordonnance à saisir.
     */
    fun commencerRenouvellement(id: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        val o = ordonnances.ordonnance(id)
            ?.takeIf { it.statut == StatutOrdonnance.ACTIVE && it.nature is Nature.ARenouveler && ordonnances.remplacanteEnAttente(id) == null }
            ?: return
        _erreur.value = null
        _information.value = null
        _saisie.value = SaisieOrdonnance.renouveler(o, aujourdhui(), ordonnances)
    }

    /** Applique un geste de l'utilisateur au brouillon. */
    fun modifier(f: (SaisieOrdonnance) -> SaisieOrdonnance) {
        _saisie.update { it?.let(f) }
        rechercherSiBesoin()
    }

    /** « Modifier » sur la fiche d'une ordonnance active ou en attente : la revue s'ouvre, rien ne change avant la validation. */
    fun commencerModification(id: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        val o = ordonnances.ordonnance(id)?.takeIf { it.statut != StatutOrdonnance.ARCHIVEE } ?: return
        _erreur.value = null
        _modification.value = ModificationOrdonnance.de(o, ordonnances)
    }

    /** Applique un geste de l'utilisateur à la modification. */
    fun reviser(f: (ModificationOrdonnance) -> ModificationOrdonnance) {
        _modification.update { it?.let(f) }
        rechercherSiBesoin()
    }

    /** « Ajouter la ligne » sur l'écran de posologie, une fois son doublon cherché (voir [avecDoublon]). */
    fun ajouterLigne() = avecDoublon({ s, d -> s.ajouterLigne(d) }, { m, d -> m.ajouterLigne(d) })

    /** « L'ajouter comme nouvelle » plutôt que remettre la ligne retirée, une fois son doublon cherché. */
    fun ajouterNouvelleLigne() = avecDoublon({ s, d -> s.ajouterNouvelleLigne(d) }, { m, d -> m.ajouterNouvelleLigne(d) })

    /**
     * Cherche le doublon de la ligne de l'écran de posologie dans la base médicaments, hors du thread principal, puis
     * applique le geste. Une base illisible ne bloque pas l'ajout : seul le même rattachement ou le même libellé compte.
     * Le geste est oublié si l'écran a changé entre-temps.
     */
    private fun avecDoublon(
        saisie: (SaisieOrdonnance, Doublon?) -> SaisieOrdonnance,
        modification: (ModificationOrdonnance, Doublon?) -> ModificationOrdonnance,
    ) {
        val parcours: ParcoursLigne<*> = _saisie.value ?: _modification.value ?: return
        val etape = parcours.etape as? Etape.Posologie ?: return
        if (ajout?.isActive == true) return
        ajout = viewModelScope.launch {
            val doublon = try {
                withContext(Dispatchers.IO) { parcours.doublonDeLaLigne(base) }
            } catch (e: SQLException) {
                parcours.doublonDeLaLigne(null)
            }
            _saisie.update { s -> s?.takeIf { memeEcran(it.etape, etape) }?.let { saisie(it, doublon) } ?: s }
            _modification.update { m -> m?.takeIf { memeEcran(it.etape, etape) }?.let { modification(it, doublon) } ?: m }
            rechercherSiBesoin()
        }
    }

    /** Le même écran de posologie, même si la recherche du doublon au choix du médicament a fini entre-temps. */
    private fun memeEcran(maintenant: Etape, avant: Etape.Posologie) =
        maintenant is Etape.Posologie && maintenant.copy(doublonCherche = avant.doublonCherche) == avant

    /** Étape précédente, ou abandon de la saisie ou de la modification depuis l'en-tête : rien n'est enregistré. */
    fun retour() {
        _saisie.update { it?.retour() }
        _modification.update { it?.retour() }
        rechercherSiBesoin()
    }

    /**
     * Interroge la base médicaments quand le texte de la recherche a changé, y compris au retour de la posologie.
     * Une base illisible ne bloque pas la saisie : il reste « tel quel ».
     */
    private fun rechercherSiBesoin() {
        verifierDoublonSiBesoin()
        val texte = (etape as? Etape.Recherche)?.texte
        if (texte == texteCherche) return
        texteCherche = texte
        recherche?.cancel()
        if (texte == null) return
        recherche = viewModelScope.launch {
            val resultats = try {
                withContext(Dispatchers.IO) { base.rechercher(texte) }
            } catch (e: SQLException) {
                emptyList()
            }
            _saisie.update { it?.avecResultats(texte, resultats) }
            _modification.update { it?.avecResultats(texte, resultats) }
        }
    }

    /**
     * Cherche, hors du thread principal, le doublon du médicament qu'on vient de choisir, pour avertir avant la posologie.
     * Quitter l'écran de posologie entre-temps oublie la recherche. Une base illisible ne bloque pas : seul le même
     * rattachement ou le même libellé compte.
     */
    private fun verifierDoublonSiBesoin() {
        val parcours: ParcoursLigne<*>? = _saisie.value ?: _modification.value
        val etape = parcours?.etape as? Etape.Posologie
        if (etape == null || etape.doublonCherche) {
            verification?.cancel()
            return
        }
        if (verification?.isActive == true) return
        verification = viewModelScope.launch {
            val doublon = try {
                withContext(Dispatchers.IO) { parcours.doublonDeLaLigne(base) }
            } catch (e: SQLException) {
                parcours.doublonDeLaLigne(null)
            }
            _saisie.update { it?.doublonAuChoix(doublon) }
            _modification.update { it?.doublonAuChoix(doublon) }
        }
    }

    /**
     * Un code lu par le scan. Les codes qui ne sont pas un CIP13 (autre code-barres sur la boîte) sont ignorés
     * et le scan continue ; le premier CIP13 est cherché dans la base, les lectures suivantes sont ignorées.
     * Une base illisible se traite comme un produit non reconnu : la recherche reste possible.
     */
    fun codeLu(texte: String) {
        val cip13 = cip13DuCode(texte) ?: return
        if (etape !is Etape.Scan || lecture?.isActive == true) return
        lecture = viewModelScope.launch {
            val reconnu = try {
                withContext(Dispatchers.IO) { base.reconnaitre(cip13) }
            } catch (e: SQLException) {
                null
            }
            _saisie.update { it?.produitLu(reconnu) }
            _modification.update { it?.produitLu(reconnu) }
            rechercherSiBesoin()
        }
    }

    /**
     * « Archiver » sur la fiche, sans confirmation : l'ordonnance n'est affichée archivée qu'une fois enregistrée, et le geste
     * s'annule pendant 24 h (ADR 0019). Une ordonnance déjà archivée entre-temps (fin de durée) ne l'est pas une seconde fois.
     */
    fun archiver(id: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        if (ordonnances.ordonnance(id)?.statut != StatutOrdonnance.ACTIVE) return
        appliquer(
            ordonnances, ordonnances.archiver(id, aujourdhui()), "Archiver l'ordonnance", "L'ordonnance n'a pas pu être archivée. Réessaie.",
            annulable = TypeGeste.ARCHIVAGE to id,
        )
    }

    /** « Commencer » sur la fiche d'une ordonnance en attente, sans confirmation : affichée active une fois enregistrée. */
    fun demarrer(id: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        if (ordonnances.ordonnance(id)?.statut != StatutOrdonnance.EN_ATTENTE) return
        appliquer(
            ordonnances, ordonnances.demarrer(id, aujourdhui()), "Commencer", "L'ordonnance n'a pas pu commencer. Réessaie.",
            annulable = TypeGeste.DEMARRAGE to id,
        )
    }

    /**
     * « Annuler » dans le bandeau ou sur la fiche : défait l'archivage ou le démarrage de l'ordonnance [id] (ADR 0019).
     * Le geste et le stock sont relus d'abord : une prise notée depuis, sur l'ordonnance démarrée, fige le démarrage.
     */
    fun annulerGeste(id: OrdonnanceId) = defaire(id, "L'annulation n'a pas pu se faire. Réessaie.") { ordonnances, geste, maintenant ->
        ordonnances.annuler(geste, maintenant)
    }

    /** « Prolonger » une ponctuelle archivée à la fin de sa durée, avec sa nouvelle [duree] (ADR 0019). */
    fun prolonger(id: OrdonnanceId, duree: Duree) = defaire(id, "L'ordonnance n'a pas pu être prolongée. Réessaie.") { ordonnances, geste, maintenant ->
        ordonnances.prolonger(geste, duree, maintenant)
    }

    private fun defaire(id: OrdonnanceId, echec: String, defaire: (Ordonnances, GesteOrdonnance, LocalDateTime) -> Resultat) {
        if (enregistrement?.isActive == true || _devenir.value != null) return
        effacerBandeau()
        enregistrement = viewModelScope.launch {
            val maintenant = maintenant()
            val resultat = try {
                withContext(Dispatchers.IO) {
                    val geste = depot.gestes().firstOrNull { it.ordonnance == id }?.takeIf { it.annulable(maintenant) }
                    if (geste == null) return@withContext null
                    val annule = defaire(depot.lire(), geste, maintenant)
                    val boites = if (geste.deplacements.isEmpty()) emptyList()
                    else depotStock.lireStock().annulerDeplacements(geste, annule.ordonnances, maintenant, identifiants).effets
                    depot.executer(annule.effets + boites)
                    annule.ordonnances
                }
            } catch (e: SQLException) {
                _erreur.value = echec
                return@launch
            } catch (e: IllegalStateException) {
                // l'ordonnance a changé de statut entre-temps : le geste n'a plus d'objet
                _erreur.value = echec
                return@launch
            }
            _gestes.value = withContext(Dispatchers.IO) { depot.gestes() }
            if (resultat == null) {
                _erreur.value = "Ce n'est plus possible : une prise a été notée, ou 24 h sont passées."
                return@launch
            }
            _erreur.value = null
            _information.value = null
            _ordonnances.value = resultat
        }
    }

    private fun montrerBandeau(b: BandeauGeste) {
        effacementBandeau?.cancel()
        _bandeau.value = b
        effacementBandeau = viewModelScope.launch {
            delay(DUREE_BANDEAU_MS)
            _bandeau.value = null
        }
    }

    /** Le bandeau disparaît : son délai est passé, ou un autre écran s'ouvre. */
    fun effacerBandeau() {
        effacementBandeau?.cancel()
        _bandeau.value = null
    }

    /** « Supprimer » sur la fiche d'une ordonnance en attente, après confirmation ; [onSupprimee] ferme la fiche une fois enregistré. */
    fun supprimer(id: OrdonnanceId, onSupprimee: () -> Unit) {
        val ordonnances = _ordonnances.value ?: return
        if (ordonnances.ordonnance(id)?.statut != StatutOrdonnance.EN_ATTENTE) return
        appliquer(ordonnances, ordonnances.supprimer(id), "Supprimer", "L'ordonnance n'a pas pu être supprimée. Réessaie.", ensuite = onSupprimee)
    }

    /**
     * Applique le [geste] calculé sur les ordonnances [avant] : lit le stock, puis ouvre « Que deviennent ces boîtes ? » si des
     * boîtes non vides sortent du traitement sans passer d'office sur une ligne reprise ou sur la nouvelle ordonnance ; sinon
     * l'enregistre tout de suite. [sansQuestion] : les boîtes passent hors traitement d'office (fin de durée d'une ponctuelle).
     */
    private fun appliquer(
        avant: Ordonnances,
        geste: Resultat,
        bouton: String,
        echec: String,
        sansQuestion: Boolean = false,
        annulable: Pair<TypeGeste, OrdonnanceId>? = null,
        ensuite: () -> Unit = {},
    ) {
        if (enregistrement?.isActive == true || _devenir.value != null) return
        _information.value = null
        // sans prescription qui quitte le traitement (création, suppression d'une ordonnance en attente), aucune boîte n'est en jeu
        val restantes = geste.ordonnances.traitement.map { it.id }.toSet()
        if (avant.traitement.all { it.id in restantes }) {
            enregistrement = viewModelScope.launch {
                enregistrer(GesteEnAttente(geste, avant, annulable, DevenirBoites(emptyList()), Stock(emptyList(), emptyList(), emptyList()), bouton, echec, ensuite))
            }
            return
        }
        enregistrement = viewModelScope.launch {
            val lu = try {
                withContext(Dispatchers.IO) { depotStock.lireStock() }
            } catch (e: SQLException) {
                _erreur.value = echec
                return@launch
            }
            val devenir = if (sansQuestion) DevenirBoites(emptyList()) else lu.queDeviennentCesBoites(avant, geste)
            val enAttente = GesteEnAttente(geste, avant, annulable, devenir, lu, bouton, echec, ensuite)
            if (devenir.aDemander) _devenir.value = enAttente else enregistrer(enAttente)
        }
    }

    private fun echec(enAttente: GesteEnAttente) {
        _devenir.value = null
        _erreur.value = enAttente.echec
    }

    /** Dans la feuille, le patient choisit ce que devient la [boite]. */
    fun choisirDevenir(boite: BoiteId, devenir: Devenir) {
        _devenir.update { it?.avec(it.devenir.choisir(boite, devenir)) }
    }

    /** Le bouton de la feuille : le geste et les réaffectations choisies s'enregistrent ensemble. */
    fun confirmerDevenir() {
        val enAttente = _devenir.value ?: return
        if (!enAttente.devenir.peutValider || enregistrement?.isActive == true) return
        enregistrement = viewModelScope.launch { enregistrer(enAttente) }
    }

    /** « Annuler » dans la feuille : le geste lui-même est annulé, rien n'est écrit ; une saisie ou une modification reste ouverte. */
    fun annulerDevenir() {
        if (enregistrement?.isActive == true) return
        _devenir.value = null
    }

    /**
     * Exécute les effets du geste puis ceux du stock, dans une seule transaction ; le nouvel état n'est affiché qu'une fois
     * enregistré. Le stock est relu juste avant, pour qu'une prise ou un ajustement fait pendant que la feuille était ouverte
     * ne soit pas écrasé. En cas d'échec, la feuille se ferme, le geste n'a pas eu lieu et le message le dit.
     */
    private suspend fun enregistrer(enAttente: GesteEnAttente) {
        val le = maintenant()
        val annulable = try {
            withContext(Dispatchers.IO) {
                val effetsStock = if (enAttente.devenir.automatiques.isEmpty() && enAttente.devenir.rangees.isEmpty()) emptyList()
                else depotStock.lireStock().apresGeste(enAttente.geste, enAttente.devenir, le, identifiants).effets
                val annulable = enAttente.annulable?.let { (type, id) ->
                    GesteOrdonnance.de(type, id, enAttente.avant, enAttente.geste.ordonnances, effetsStock, le)
                }
                depot.executer(enAttente.geste.effets + effetsStock + listOfNotNull(annulable?.let { Effet.GesteEnregistre(it) }))
                annulable
            }
        } catch (e: SQLException) {
            echec(enAttente)
            return
        } catch (e: IllegalStateException) {
            // une boîte vidée ou changée de prescription entre-temps : le domaine refuse la réaffectation
            echec(enAttente)
            return
        }
        _devenir.value = null
        _erreur.value = null
        _ordonnances.value = enAttente.geste.ordonnances
        if (annulable != null) {
            _gestes.update { gestes -> gestes.filter { it.ordonnance != annulable.ordonnance } + annulable }
            montrerBandeau(BandeauGeste(annulable.ordonnance, if (annulable.type == TypeGeste.DEMARRAGE) "Ordonnance commencée" else "Ordonnance archivée"))
        }
        val commencee = enAttente.geste.effets.firstNotNullOfOrNull { e ->
            when (e) {
                is Effet.OrdonnanceDemarree -> e.ordonnance
                is Effet.OrdonnanceCreee -> e.ordonnance.id
                else -> null
            }
        }
        _information.value = mentionTransferts(enAttente.devenir)?.let { texte -> commencee?.let { InformationFiche(it, texte) } }
        enAttente.ensuite()
    }

    /**
     * Enregistre l'ordonnance saisie dans la base, puis seulement l'affiche et appelle [onEnregistree].
     * Un renouvellement démarre selon [demarrage] : dès maintenant, il archive l'ordonnance remplacée ; plus tard, il reste en attente.
     * En cas d'échec, rien n'est affiché comme enregistré et la saisie reste ouverte.
     */
    fun valider(onEnregistree: (OrdonnanceId) -> Unit, demarrage: Demarrage = Demarrage.DES_MAINTENANT) {
        if (enregistrement?.isActive == true) return
        val saisie = _saisie.value ?: return
        val ordonnances = _ordonnances.value ?: return
        if (!saisie.peutValider) return
        // l'ordonnance remplacée, archivée entre-temps (fin de durée, autre écran), ne se remplace plus
        val remplacee = saisie.renouvellement?.remplacee?.id
        if (remplacee != null && ordonnances.ordonnance(remplacee)?.statut != StatutOrdonnance.ACTIVE) {
            _erreur.value = "L'ordonnance remplacée a été archivée entre-temps. Reviens en arrière et touche « Changer »."
            return
        }
        val resultat = saisie.valider(ordonnances, aujourdhui(), identifiants, demarrage)
        // un renouvellement qui commence dès maintenant archive l'ordonnance remplacée : il s'annule comme « Commencer »
        val commencee = resultat.effets.filterIsInstance<Effet.OrdonnanceCreee>().firstOrNull()?.ordonnance
            ?.takeIf { it.statut == StatutOrdonnance.ACTIVE && it.remplace != null }
        appliquer(
            ordonnances, resultat, "Commencer", "L'ordonnance n'a pas pu être enregistrée. Réessaie.",
            annulable = commencee?.let { TypeGeste.DEMARRAGE to it.id },
        ) {
            _saisie.value = null
            resultat.effets.filterIsInstance<Effet.OrdonnanceCreee>().firstOrNull()?.let { onEnregistree(it.ordonnance.id) }
        }
    }

    /**
     * Enregistre la modification validée dans la base, puis seulement l'affiche et ferme la revue.
     * En cas d'échec, rien n'est affiché comme enregistré et le récapitulatif reste ouvert.
     */
    fun validerModification() {
        if (enregistrement?.isActive == true) return
        val modification = _modification.value ?: return
        val ordonnances = _ordonnances.value ?: return
        val id = modification.brouillon.ordonnance.id
        // archivée ou démarrée entre-temps : la modification n'a plus d'objet
        if (ordonnances.ordonnance(id)?.statut != modification.brouillon.ordonnance.statut || !modification.brouillon.peutValider) return
        val jour = aujourdhui()
        val issue = modification.brouillon.recapitulatif(jour).issue
        val resultat = modification.valider(ordonnances, jour, identifiants)
        appliquer(
            ordonnances,
            resultat,
            if (issue == IssueValidation.ARCHIVAGE) "Archiver l'ordonnance" else "Valider les modifications",
            "Les modifications n'ont pas pu être enregistrées. Réessaie.",
            // une ponctuelle arrivée au bout de sa durée : ses boîtes passent hors traitement d'office
            sansQuestion = issue == IssueValidation.ARCHIVAGE_FIN_DE_DUREE,
        ) { _modification.value = null }
    }
}

/** Le temps du bandeau « Annuler » qui suit un geste, comme dans le Stock. */
private const val DUREE_BANDEAU_MS = 5_000L
