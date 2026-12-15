package app.mediplanner.ui.ordonnances

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.DelaiAlerteValidite
import app.mediplanner.core.Demarrage
import app.mediplanner.core.Effet
import app.mediplanner.core.Identifiants
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import app.mediplanner.core.cip13DuCode
import app.mediplanner.core.reconnaitre
import app.mediplanner.core.rechercher
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.donnees.DepotOrdonnances
import app.mediplanner.donnees.lireAJour
import android.database.SQLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/**
 * Tient les ordonnances lues dans la base utilisateur, et la saisie ou la modification en cours.
 * Elles restent en mémoire : seules [valider] et [validerModification] écrivent dans la base.
 */
class OrdonnancesViewModel(
    private val depot: DepotOrdonnances,
    private val base: BaseMedicaments,
    private val identifiants: Identifiants,
    private val aujourdhui: () -> LocalDate,
    /** Délai de l'alerte de fin de validité, un seul pour toutes les ordonnances (REG-1). */
    val delaiAlerte: DelaiAlerteValidite = DelaiAlerteValidite.PAR_DEFAUT,
) : ViewModel() {

    private val _ordonnances = MutableStateFlow<Ordonnances?>(null)
    private val _saisie = MutableStateFlow<SaisieOrdonnance?>(null)
    private val _modification = MutableStateFlow<ModificationOrdonnance?>(null)
    private val _erreur = MutableStateFlow<String?>(null)
    private val _jour = MutableStateFlow(aujourdhui())
    private var enregistrement: Job? = null
    private var recherche: Job? = null
    private var lecture: Job? = null
    private var relecture: Job? = null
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

    /** Message affiché si l'enregistrement a échoué ; la saisie est gardée pour réessayer. */
    val erreur: StateFlow<String?> = _erreur.asStateFlow()

    /**
     * Relit la base en archivant les ordonnances ponctuelles dont la durée est écoulée,
     * et reprend la date du jour pour les alertes de fin de validité.
     * Appelée chaque fois que les ordonnances reviennent au premier plan.
     */
    fun relire() {
        val jour = aujourdhui()
        if (relecture?.isActive == true || enregistrement?.isActive == true) {
            _jour.value = jour
            return
        }
        relecture = viewModelScope.launch {
            _ordonnances.value = withContext(Dispatchers.IO) { depot.lireAJour(jour) }
            _jour.value = jour
        }
    }

    fun commencerSaisie() {
        _erreur.value = null
        _saisie.value = SaisieOrdonnance.nouvelle(aujourdhui(), _ordonnances.value ?: Ordonnances(emptyList()))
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
     * « Archiver » sur la fiche, après confirmation : l'ordonnance n'est affichée archivée qu'une fois enregistrée.
     * Une ordonnance déjà archivée entre-temps (fin de durée) ne l'est pas une seconde fois.
     */
    fun archiver(id: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        if (ordonnances.ordonnance(id)?.statut != StatutOrdonnance.ACTIVE) return
        enregistrer(ordonnances.archiver(id, aujourdhui()), "L'ordonnance n'a pas pu être archivée. Réessaie.")
    }

    /** « Commencer » sur la fiche d'une ordonnance en attente, après confirmation : affichée active une fois enregistrée. */
    fun demarrer(id: OrdonnanceId) {
        val ordonnances = _ordonnances.value ?: return
        if (ordonnances.ordonnance(id)?.statut != StatutOrdonnance.EN_ATTENTE) return
        enregistrer(ordonnances.demarrer(id, aujourdhui()), "L'ordonnance n'a pas pu commencer. Réessaie.")
    }

    /** « Supprimer » sur la fiche d'une ordonnance en attente, après confirmation ; [onSupprimee] ferme la fiche une fois enregistré. */
    fun supprimer(id: OrdonnanceId, onSupprimee: () -> Unit) {
        val ordonnances = _ordonnances.value ?: return
        if (ordonnances.ordonnance(id)?.statut != StatutOrdonnance.EN_ATTENTE) return
        enregistrer(ordonnances.supprimer(id), "L'ordonnance n'a pas pu être supprimée. Réessaie.", onSupprimee)
    }

    /** Exécute les effets d'une commande de la fiche ; le nouvel état n'est affiché qu'une fois enregistré. */
    private fun enregistrer(resultat: Resultat, echec: String, ensuite: () -> Unit = {}) {
        if (enregistrement?.isActive == true) return
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { depot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = echec
                return@launch
            }
            _erreur.value = null
            _ordonnances.value = resultat.ordonnances
            ensuite()
        }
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
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { depot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = "L'ordonnance n'a pas pu être enregistrée. Réessaie."
                return@launch
            }
            _erreur.value = null
            _ordonnances.value = resultat.ordonnances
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
        val resultat = modification.valider(ordonnances, aujourdhui(), identifiants)
        enregistrement = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { depot.executer(resultat.effets) }
            } catch (e: SQLException) {
                _erreur.value = "Les modifications n'ont pas pu être enregistrées. Réessaie."
                return@launch
            }
            _erreur.value = null
            _ordonnances.value = resultat.ordonnances
            _modification.value = null
        }
    }
}
