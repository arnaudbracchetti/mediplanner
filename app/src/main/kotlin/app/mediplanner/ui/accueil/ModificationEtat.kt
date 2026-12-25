package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonPrise
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.StatutPrise
import app.mediplanner.ui.heure
import app.mediplanner.ui.jourDeLaSemaine
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * La feuille « Modifier » d'une prise planifiée réglée ou manquée, déjà mise en mots : son [rond], son [titre] (« Midi 12h30 ») et son
 * [etat] (« effectuée à 13h00 · modifiable jusqu'à demain 12h30 »). [saisie] : ce qui se règle, null une fois la prise figée.
 */
data class ModificationEtat(val rond: RondFrise, val titre: String, val etat: String, val saisie: SaisieModification?)

/**
 * Ce qui se règle dans la feuille : l'[heure] réelle, son [libelleHeure] (« Pris à », avec le jour quand ce n'est pas celui de
 * la prise) et ses bornes, dites par [precisionHeure] ; les [tuiles]. [annulable] : « Annuler la prise », pour une prise réglée.
 */
data class SaisieModification(
    val libelleHeure: String,
    val heure: String,
    val precisionHeure: String,
    val peutPlusTot: Boolean,
    val peutPlusTard: Boolean,
    val tuiles: List<TuileEtat>,
    val descriptionTuiles: String,
    val annulable: Boolean,
)

/** L'état de la feuille « Modifier » pour ce [brouillon]. [ordonnances] et [produits] : comme pour [accueilEtat]. */
fun modificationEtat(
    brouillon: BrouillonPrise,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): ModificationEtat {
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    val prise = brouillon.prise
    val aujourdhui = maintenant.date
    val figee = !prise.estModifiable(maintenant)
    return ModificationEtat(
        rond = rondFrise(prise, maintenant),
        titre = "${prise.moment.libelle} ${heure(prise.heurePrevue)}" + jourSiPasse(prise.date, aujourdhui),
        etat = etatEnMots(prise, maintenant, figee),
        saisie = if (figee) null else SaisieModification(
            libelleHeure = libelleHeure(brouillon, prise.date),
            heure = heure(brouillon.heure.time),
            precisionHeure = precisionHeure(brouillon, maintenant, sinon = "prévue à ${heure(prise.heurePrevue)}"),
            peutPlusTot = brouillon.peutPlusTot,
            peutPlusTard = brouillon.peutPlusTard(maintenant),
            tuiles = tuiles(prise, brouillon.nonPrises, lignes, produits),
            descriptionTuiles = "Médicaments ${prise.moment.duMoment}",
            annulable = prise.estReglee,
        ),
    )
}

private fun jourSiPasse(jour: LocalDate, aujourdhui: LocalDate) = if (jour == aujourdhui) "" else ", ${jourEnMots(jour, aujourdhui)}"

private fun libelleHeure(brouillon: BrouillonPrise, jourDeLaPrise: LocalDate) = brouillon.heure.date.let {
    if (it == jourDeLaPrise) "Pris à" else "Pris ${jourDeLaSemaine(it)} ${it.day} à"
}

private fun precisionHeure(brouillon: BrouillonPrise, maintenant: LocalDateTime, sinon: String) = when {
    !brouillon.peutPlusTard(maintenant) -> "pas après maintenant"
    !brouillon.peutPlusTot -> "pas avant ce jour-là"
    else -> sinon
}

private fun modifiableJusqua(limite: LocalDateTime, maintenant: LocalDateTime) =
    " · modifiable jusqu'à ${jourEnMots(limite.date, maintenant.date)} ${heure(limite.time)}"

private fun etatEnMots(prise: Prise, maintenant: LocalDateTime, figee: Boolean): String {
    val reelle = prise.heureReelle?.let { " à ${heure(it.time)}" }.orEmpty()
    val jusqua = if (figee) "" else modifiableJusqua(prise.modifiableJusqua, maintenant)
    val aCocher = if (figee) "" else "$jusqua. Coche ce que tu as pris, et quand."
    return when (prise.statut(maintenant)) {
        StatutPrise.EFFECTUEE -> "effectuée$reelle$jusqua"
        StatutPrise.EFFECTUEE_EN_PARTIE -> "effectuée en partie$reelle$jusqua"
        StatutPrise.SAUTEE -> "sautée$aCocher"
        StatutPrise.MANQUEE -> "manquée$aCocher"
        // la feuille ne s'ouvre pas sur une prise en attente ; l'horloge du téléphone peut avoir reculé depuis
        StatutPrise.EN_RETARD -> "en retard"
        StatutPrise.A_VENIR -> "à venir"
    }
}

/** « hier », « aujourd'hui », « demain », sinon « dimanche 20 ». */
private fun jourEnMots(jour: LocalDate, aujourdhui: LocalDate): String = when (jour) {
    aujourdhui -> "aujourd'hui"
    aujourdhui.minus(DatePeriod(days = 1)) -> "hier"
    aujourdhui.plus(DatePeriod(days = 1)) -> "demain"
    else -> "${jourDeLaSemaine(jour)} ${jour.day}"
}
