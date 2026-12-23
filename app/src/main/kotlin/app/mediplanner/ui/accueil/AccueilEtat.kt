package app.mediplanner.ui.accueil

import app.mediplanner.core.Aspect
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.Silhouette
import app.mediplanner.core.StatutPrise
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.silhouetteDe
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.heure
import app.mediplanner.ui.stock.DessinPrescription
import kotlinx.datetime.LocalDateTime

/**
 * Tout ce que l'écran Aujourd'hui affiche, déjà mis en mots. [prise] : la prise affichée, que la pastille note. [annonce] :
 * les prises créées après coup pas encore annoncées (« 3 prises manquées pendant que le téléphone était éteint »), null sinon.
 */
data class AccueilEtat(
    val prise: PriseId,
    val date: String,
    val resume: String,
    val moment: String,
    val heure: String,
    val etiquette: Etiquette,
    val tuiles: List<TuileEtat>,
    val descriptionTuiles: String,
    val pastille: EtatPastille,
    val humeur: Humeur,
    val libellePastille: String,
    val descriptionPastille: String,
    val frise: List<MomentFrise>,
    val annonce: String? = null,
)

sealed interface Etiquette {
    data object Aucune : Etiquette
    data class Retard(val texte: String) : Etiquette
    data class Pris(val texte: String) : Etiquette

    /** Sautée ou manquée : ni retard à rattraper, ni prise effectuée. */
    data class Neutre(val texte: String) : Etiquette
}

/**
 * Une prescription de la prise : son [nom] (le libellé de la prescription) et sa [quantite] (« 1 comprimé »). Le dessin
 * du produit : son [aspect], ou la [silhouette] en pointillé tant qu'il n'est pas connu. [cochee] : prise ; décochée, la
 * tuile est barrée.
 */
data class TuileEtat(
    val id: LigneId,
    val nom: String,
    val quantite: String,
    val silhouette: Silhouette,
    val aspect: Aspect?,
    val cochee: Boolean,
)

enum class EtatPastille {
    A_NOTER, PARTIELLE, NOTEE, NOTEE_EN_PARTIE,

    /** Prise manquée affichée faute d'autre : elle se note depuis « Modifier », pas depuis la pastille. */
    INACTIVE;

    val notee: Boolean get() = this == NOTEE || this == NOTEE_EN_PARTIE

    /** L'appui long note la prise. */
    val active: Boolean get() = this == A_NOTER || this == PARTIELLE

    /** L'anneau est orange dès qu'il manque une ligne, avant comme après la validation. */
    val enPartie: Boolean get() = this == PARTIELLE || this == NOTEE_EN_PARTIE
}
enum class Humeur { ATTENTE, INQUIETE, CONTENTE }

/** Le rond d'une prise dans la frise (spec #93, La frise). */
enum class RondFrise { EFFECTUEE, EN_PARTIE, MAINTENANT, MANQUEE, SAUTEE, A_VENIR }

/** Une prise dans la frise : son moment, son heure prévue, ce qui s'est passé ([detail]) ; [affichee] : entourée de citron. */
data class MomentFrise(val nom: String, val heure: String, val detail: String, val rond: RondFrise, val affichee: Boolean)

/**
 * Construit l'état de l'écran Aujourd'hui : la prise à afficher ([Prises.aAfficher]), null s'il n'y en a pas aujourd'hui.
 * [ordonnances] : toutes, archivées comprises, pour relire le libellé d'une prescription sortie du traitement.
 * [dessins] : le dessin de chaque prescription. [decochees] : par prise, les prescriptions décochées avant de la noter,
 * rangées par prise pour qu'une prescription décochée au midi ne le reste pas quand l'écran passe au soir.
 */
fun accueilEtat(
    prises: Prises,
    ordonnances: Ordonnances,
    dessins: (LigneOrdonnance) -> DessinPrescription?,
    decochees: Map<PriseId, Set<LigneId>>,
    maintenant: LocalDateTime,
): AccueilEtat? {
    val prise = prises.aAfficher(maintenant) ?: return null
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    val nonPrises = if (prise.estReglee) prise.nonPrises else decochees[prise.id].orEmpty()
    val momentMinuscule = prise.moment.libelle.lowercase()
    val nbPris = prise.prescriptions.count { it.ligne !in nonPrises }
    val allure = allure(prise, nonPrises, maintenant)
    val duJour = prises.du(prise.date)
    return AccueilEtat(
        prise = prise.id,
        date = dateCourte(maintenant.date),
        resume = resume(duJour.count { it.enAttente(maintenant) }, duJour.size),
        moment = prise.moment.libelle,
        heure = heure(prise.heurePrevue),
        etiquette = allure.etiquette,
        tuiles = prise.prescriptions.map { pp ->
            val ligne = lignes[pp.ligne]
            val unite = ligne?.unite ?: UniteLigne.AUTRE
            val dessin = ligne?.let(dessins) ?: DessinPrescription(silhouetteDe(unite), null)
            TuileEtat(pp.ligne, ligne?.libelle.orEmpty(), quantite(pp.dose, unite), dessin.silhouette, dessin.aspect, pp.ligne !in nonPrises)
        },
        descriptionTuiles = "Médicaments du $momentMinuscule",
        pastille = allure.pastille,
        humeur = allure.humeur,
        libellePastille = allure.libellePastille,
        descriptionPastille = if (nbPris == 0) "Maintenir pour sauter la prise du $momentMinuscule" else "Maintenir pour noter la prise du $momentMinuscule",
        frise = duJour.map { p -> momentFrise(p, p.id == prise.id, lignes, maintenant) },
        annonce = annonce(prises.aAnnoncer),
    )
}

/** Ce que le statut de la prise affichée décide sur l'écran : l'étiquette près de l'heure, et la pastille. */
private data class Allure(val etiquette: Etiquette, val pastille: EtatPastille, val humeur: Humeur, val libellePastille: String)

/** Un seul `when` sur le statut : un statut ajouté ne s'oublie nulle part. [nonPrises] : décochées, ou non prises une fois réglée. */
private fun allure(prise: Prise, nonPrises: Set<LigneId>, maintenant: LocalDateTime): Allure = when (val statut = prise.statut(maintenant)) {
    StatutPrise.EFFECTUEE -> Allure(Etiquette.Pris("pris à ${heure(prise.heureReelle!!.time)}"), EtatPastille.NOTEE, Humeur.CONTENTE, "Pris !")
    StatutPrise.EFFECTUEE_EN_PARTIE ->
        Allure(Etiquette.Pris("pris à ${heure(prise.heureReelle!!.time)}"), EtatPastille.NOTEE_EN_PARTIE, Humeur.CONTENTE, "Pris !")
    StatutPrise.SAUTEE -> Allure(Etiquette.Neutre("sautée"), EtatPastille.NOTEE_EN_PARTIE, Humeur.CONTENTE, "Sautée")
    StatutPrise.MANQUEE -> Allure(Etiquette.Neutre("manquée"), EtatPastille.INACTIVE, Humeur.INQUIETE, "Manquée")
    StatutPrise.A_VENIR, StatutPrise.EN_RETARD -> {
        val retard = prise.retardMinutes(maintenant)
        val total = prise.prescriptions.size
        val nbPris = total - nonPrises.size
        Allure(
            etiquette = if (retard > 0) Etiquette.Retard("+${retardTexte(retard)}") else Etiquette.Aucune,
            pastille = if (nonPrises.isEmpty()) EtatPastille.A_NOTER else EtatPastille.PARTIELLE,
            humeur = if (statut == StatutPrise.EN_RETARD) Humeur.INQUIETE else Humeur.ATTENTE,
            libellePastille = when {
                nbPris == 0 -> "Maintiens pour sauter (0/$total)"
                nonPrises.isNotEmpty() -> "Maintiens ($nbPris/$total)"
                else -> "Maintiens"
            },
        )
    }
}

/**
 * Une prise du jour dans la frise. Un moment sans prise ce jour-là n'a pas de rond : la frise ne montre que les prises du
 * jour, pour qu'un rond vide ne se lise pas « à venir ».
 */
private fun momentFrise(p: Prise, affichee: Boolean, lignes: Map<LigneId, LigneOrdonnance>, maintenant: LocalDateTime): MomentFrise {
    val reelle = p.heureReelle?.let { "à ${heure(it.time)}" }
    val (rond, detail) = when (p.statut(maintenant)) {
        StatutPrise.EFFECTUEE -> RondFrise.EFFECTUEE to reelle!!
        StatutPrise.EFFECTUEE_EN_PARTIE ->
            RondFrise.EN_PARTIE to "$reelle, sans ${p.nonPrises.joinToString(", ") { lignes[it]?.libelle.orEmpty() }}"
        StatutPrise.SAUTEE -> RondFrise.SAUTEE to "sautée"
        StatutPrise.MANQUEE -> RondFrise.MANQUEE to "manquée"
        StatutPrise.EN_RETARD -> RondFrise.MAINTENANT to "+${retardTexte(p.retardMinutes(maintenant))}"
        StatutPrise.A_VENIR ->
            if (p.estArrivee(maintenant)) RondFrise.MAINTENANT to "à l'heure" else RondFrise.A_VENIR to "à venir"
    }
    return MomentFrise(p.moment.libelle, heure(p.heurePrevue), detail, rond, affichee)
}

/** Texte de la snackbar après avoir noté une [prise] : « Midi pris à 13h00 », « …, sans Ramipril » ou « Midi sauté ». */
fun messageConfirmation(prise: Prise, ordonnances: Ordonnances): String {
    val heureReelle = requireNotNull(prise.heureReelle) { "La prise n'est pas notée" }
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    val nonPrises = prise.nonPrises
    return when {
        nonPrises.size == prise.prescriptions.size -> "${prise.moment.libelle} sauté"
        nonPrises.isEmpty() -> "${prise.moment.libelle} pris à ${heure(heureReelle.time)}"
        else -> "${prise.moment.libelle} pris à ${heure(heureReelle.time)}, sans ${nonPrises.joinToString(", ") { lignes[it]?.libelle.orEmpty() }}"
    }
}

private fun annonce(rattrapees: Int) = when (rattrapees) {
    0 -> null
    1 -> "1 prise manquée pendant que le téléphone était éteint"
    else -> "$rattrapees prises manquées pendant que le téléphone était éteint"
}

private fun retardTexte(minutes: Int) =
    if (minutes < 60) "$minutes min" else "${minutes / 60}h" + (minutes % 60).toString().padStart(2, '0')

private fun resume(restantes: Int, total: Int) = when (restantes) {
    0 -> "Plus rien à faire aujourd'hui"
    1 -> "1 prise sur $total à faire"
    else -> "$restantes prises sur $total à faire"
}

/** « 1 comprimé », « ½ comprimé », « 2 gélules », « 5 ml » ; « ×2 » pour une unité « autre ». */
private fun quantite(dose: Quantite, unite: UniteLigne): String {
    val texte = dose.affichage()
    if (unite == UniteLigne.AUTRE) return "×$texte"
    val pluriel = dose > Quantite.unites(1) && unite != UniteLigne.ML
    return "$texte ${unite.libelle}" + if (pluriel) "s" else ""
}
