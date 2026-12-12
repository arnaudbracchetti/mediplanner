package app.mediplanner.ui.accueil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mediplanner.core.Journee
import app.mediplanner.core.Moment
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/** Durée d'affichage du message de confirmation, avec "Annuler". */
const val DUREE_CONFIRMATION_MS = 5_000L

/**
 * Tient la journée en mémoire (pas encore de base), les lignes décochées et l'heure courante.
 * [horloge] donne l'heure locale du téléphone (ADR 0010).
 */
class AccueilViewModel(
    private val horloge: () -> LocalDateTime,
    journeeInitiale: Journee,
) : ViewModel() {

    private val journee = MutableStateFlow(journeeInitiale)
    private val decochees = MutableStateFlow(emptyMap<Moment, Set<String>>())
    private val maintenant = MutableStateFlow(horloge())
    private val _confirmation = MutableStateFlow<String?>(null)
    private var momentNote: Moment? = null
    private var masquage: Job? = null

    val confirmation: StateFlow<String?> = _confirmation.asStateFlow()

    val etat: StateFlow<AccueilEtat?> = combine(journee, decochees, maintenant, ::accueilEtat)
        .stateIn(viewModelScope, SharingStarted.Eagerly, accueilEtat(journeeInitiale, emptyMap(), maintenant.value))

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                maintenant.value = horloge()
            }
        }
    }

    fun basculer(ligne: String) {
        val moment = journee.value.priseCourante(maintenant.value)?.moment ?: return
        val lignes = decochees.value[moment].orEmpty()
        decochees.value += moment to (if (ligne in lignes) lignes - ligne else lignes + ligne)
    }

    fun noter() {
        val a = horloge()
        maintenant.value = a
        val prise = journee.value.priseCourante(a) ?: return
        if (prise.estNotee) return
        val notee = journee.value.valider(prise.moment, decochees.value[prise.moment].orEmpty(), a)
        journee.value = notee
        decochees.value -= prise.moment
        momentNote = prise.moment
        _confirmation.value = messageConfirmation(notee.prise(prise.moment)!!)
        masquage?.cancel()
        masquage = viewModelScope.launch {
            delay(DUREE_CONFIRMATION_MS)
            _confirmation.value = null
        }
    }

    /** Annule la dernière prise notée et remet les lignes décochées comme avant. */
    fun annuler() {
        val moment = momentNote ?: return
        val validation = journee.value.prise(moment)?.validation
        journee.value = journee.value.annuler(moment)
        decochees.value += moment to validation?.lignesNonPrises.orEmpty()
        momentNote = null
        masquage?.cancel()
        _confirmation.value = null
    }
}
