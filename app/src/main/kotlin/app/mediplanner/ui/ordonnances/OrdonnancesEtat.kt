package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.Specialite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.heure
import kotlinx.datetime.LocalTime

/** Une ligne d'ordonnance mise en mots : libellé et posologie manuscrite. */
data class LigneEtat(val libelle: String, val posologie: String)

/** Une ordonnance dans la liste des ordonnances. */
data class CarteOrdonnance(
    val id: OrdonnanceId,
    val prescripteur: String,
    val detail: String,
    val validite: String,
    val statut: String,
)

data class FicheOrdonnanceEtat(
    val prescripteur: String,
    val detail: String,
    val validite: String,
    val statut: String,
    val lignes: List<LigneEtat>,
)

/** En-tête et lignes d'une ordonnance en cours de saisie. [aide] dit ce qui manque pour valider. */
data class SaisieEtat(
    val date: String,
    val prescripteur: String,
    val finDeValidite: String,
    val lignes: List<LigneEtat>,
    val peutValider: Boolean,
    val aide: String?,
)

/**
 * Une colonne de l'écran de posologie. [heure] : l'heure forcée si [heureForcee], sinon celle du moment ;
 * [heureActuelle] ouvre le sélecteur d'heure, permis seulement si [heureModifiable] (le moment a une dose).
 */
data class ColonneDose(
    val moment: Moment,
    val nom: String,
    val valeur: String,
    val active: Boolean,
    val plusActif: Boolean,
    val moinsActif: Boolean,
    val description: String,
    val heure: String,
    val heureActuelle: LocalTime,
    val heureForcee: Boolean,
    val heureModifiable: Boolean,
)

/** Une unité de la liste courte, [choisie] si c'est celle de la ligne. */
data class OptionUnite(val unite: UniteLigne, val libelle: String, val choisie: Boolean)

/**
 * Barre du haut : [libelle] modifiable, [rattachement] en petit dessous.
 * [unite] : la pilule à droite de « Combien, et quand ? », qui ouvre [unites].
 */
data class PosologieEtat(
    val libelle: String,
    val rattachement: String,
    val unite: String,
    val unites: List<OptionUnite>,
    val colonnes: List<ColonneDose>,
    val peutAjouter: Boolean,
    val resume: String,
)

/** Une valeur du choix fin, [choisie] si c'est la dose du moment. */
data class OptionValeur(val quantite: Quantite, val texte: String, val choisie: Boolean)

/** Feuille du choix fin, ouverte en touchant la valeur d'un moment. */
data class ChoixFinEtat(val titre: String, val valeurs: List<OptionValeur>)

/** Actives d'abord, puis en attente, puis archivées ; les plus récentes en premier. */
fun listeOrdonnances(ordonnances: Ordonnances): List<CarteOrdonnance> =
    ordonnances.liste
        .sortedWith(compareBy<Ordonnance> { ordreStatut(it.statut) }.thenByDescending { it.date })
        .map {
            CarteOrdonnance(
                id = it.id,
                prescripteur = it.prescripteur,
                detail = "du ${dateAvecAnnee(it.date)} · ${nbLignes(it.lignes.count { l -> !l.estRetiree })}",
                validite = validite(it.nature),
                statut = statut(it.statut),
            )
        }

fun ficheOrdonnance(o: Ordonnance) = FicheOrdonnanceEtat(
    prescripteur = o.prescripteur,
    detail = "${nature(o.nature)} du ${dateAvecAnnee(o.date)}",
    validite = validite(o.nature),
    statut = statut(o.statut),
    // une ligne retirée reste sur l'ordonnance, pour l'historique (GLOSSARY.md, Ligne retirée)
    lignes = o.lignes.map {
        val retiree = it.retireeLe
        LigneEtat(it.libelle, if (retiree != null) "retirée le ${dateAvecAnnee(retiree)}" else posologieTexte(it.unite, it.posologie::dose, it.heuresForcees::get))
    },
)

fun saisieEtat(b: BrouillonOrdonnance) = SaisieEtat(
    date = dateAvecAnnee(b.date),
    prescripteur = b.prescripteur,
    finDeValidite = b.finDeValidite?.let(::dateAvecAnnee).orEmpty(),
    lignes = b.lignes.map { LigneEtat(it.libelle, posologieTexte(it.unite, it::dose, it::heureForcee)) },
    peutValider = b.peutValider,
    aide = when {
        b.prescripteur.isBlank() -> "Indique le prescripteur."
        b.finDeValidite == null -> "Indique la date de fin de validité."
        b.finDeValidite!! < b.date -> "La fin de validité ne peut pas précéder la date de l'ordonnance."
        b.lignes.isEmpty() -> "Ajoute au moins une ligne."
        else -> null
    },
)

/** Un résultat de l'autocomplétion : nom et dosage, forme en petit. */
data class ResultatRecherche(val entree: EntreeMedicament, val affichage: String, val detail: String)

/** Résultats de la base, puis « tel quel » en dernier. [message] : « Boîte non reconnue » après un scan. */
data class RechercheEtat(val resultats: List<ResultatRecherche>, val telQuel: String?, val message: String? = null)

fun rechercheEtat(texte: String, resultats: List<EntreeMedicament>, message: String? = null) = RechercheEtat(
    resultats = if (texte.isBlank()) emptyList() else resultats.map {
        val affichage = when (it) {
            is GroupeGenerique -> "${it.libelleCourt} (${generiqueDe(it)})"
            is Specialite -> it.libelleCourt
        }
        ResultatRecherche(it, affichage, it.forme)
    },
    telQuel = optionTelQuel(texte),
    message = message,
)

/** Un médicament substituable à la boîte scannée : nom et dosage, et ce qu'il est par rapport à la boîte. */
data class OptionSubstituable(val specialite: Specialite, val libelle: String, val detail: String, val choisie: Boolean)

/**
 * Liste des substituables après un scan. [siVide] : le message quand le filtre ne laisse rien ;
 * [bouton] : l'action principale, qui nomme la spécialité choisie.
 */
data class SubstituablesEtat(
    val sousTitre: String,
    val options: List<OptionSubstituable>,
    val siVide: String?,
    val bouton: String,
    val peutChoisir: Boolean,
)

fun substituablesEtat(e: Etape.Substituables): SubstituablesEtat {
    val selection = e.selection
    return SubstituablesEtat(
        sousTitre = "boîte scannée : ${e.boite.specialite.libelleCourt}",
        options = e.visibles.map {
            val detail = listOfNotNull(
                "la boîte scannée".takeIf { _ -> it == e.boite.specialite },
                "princeps".takeIf { _ -> it == e.boite.princeps },
            ).ifEmpty { listOf("générique") }.joinToString(" · ")
            OptionSubstituable(it, it.libelleCourt, detail, it == selection)
        },
        siVide = if (selection == null) "Aucun médicament ne correspond à « ${e.filtre.trim()} »." else null,
        bouton = selection?.let { "Choisir ${it.libelleCourt}" } ?: "Choisir",
        peutChoisir = selection != null,
    )
}

/** [entree] : l'entrée de la base choisie pour cette ligne, null pour une ligne libre. */
fun posologieEtat(b: BrouillonLigne, entree: EntreeMedicament? = null, heures: HeuresDesMoments = HeuresDesMoments.PAR_DEFAUT) = PosologieEtat(
    libelle = b.libelle,
    rattachement = when (entree) {
        is GroupeGenerique -> generiqueDe(entree)
        is Specialite -> "spécialité"
        null -> "ligne libre"
    },
    unite = b.unite.libelle,
    unites = UniteLigne.entries.map { OptionUnite(it, it.libelle, it == b.unite) },
    colonnes = Moment.entries.map {
        val dose = b.dose(it)
        val forcee = b.heureForcee(it)
        val heureActuelle = forcee ?: heures.heure(it)
        ColonneDose(
            moment = it,
            nom = it.libelle,
            valeur = dose.affichage(),
            active = !dose.estZero,
            plusActif = b.peutPlus(it),
            moinsActif = !dose.estZero,
            description = "${it.libelle} : ${quantiteUnite(dose, b.unite)}",
            heure = heure(heureActuelle),
            heureActuelle = heureActuelle,
            heureForcee = forcee != null,
            heureModifiable = !dose.estZero,
        )
    },
    peutAjouter = b.peutAjouter,
    resume = if (b.peutAjouter) posologieTexte(b.unite, b::dose, b::heureForcee) else "Choisis au moins une dose.",
)

fun choixFin(b: BrouillonLigne, moment: Moment) = ChoixFinEtat(
    titre = "Combien ${quand(moment)} ?",
    valeurs = b.valeursProposees.map { OptionValeur(it, it.affichage(), it == b.dose(moment)) },
)

private fun generiqueDe(g: GroupeGenerique) = "générique de ${g.princeps}"

/** Dernier résultat de la recherche : garder le texte tapé, qui donne une ligne libre. */
private fun optionTelQuel(texte: String): String? =
    texte.trim().takeIf { it.isNotEmpty() }?.let { "Utiliser \"$it\" tel quel" }

/**
 * "½ comprimé le matin à 7h00, 1 le soir" : l'unité n'est écrite qu'une fois, sur la première dose,
 * et l'heure seulement quand elle est forcée.
 */
private fun posologieTexte(unite: UniteLigne, dose: (Moment) -> Quantite, heureForcee: (Moment) -> LocalTime?): String =
    Moment.entries.filter { !dose(it).estZero }.mapIndexed { i, m ->
        val q = if (i == 0) quantiteUnite(dose(m), unite) else dose(m).affichage()
        "$q ${quand(m)}" + heureForcee(m)?.let { " à ${heure(it)}" }.orEmpty()
    }.joinToString(", ")

private fun quantiteUnite(q: Quantite, unite: UniteLigne): String {
    val pluriel = q > Quantite.unites(1) && unite != UniteLigne.ML && unite != UniteLigne.AUTRE
    return "${q.affichage()} ${unite.libelle}" + if (pluriel) "s" else ""
}

private fun quand(m: Moment) = when (m) {
    Moment.MATIN -> "le matin"
    Moment.MIDI -> "le midi"
    Moment.SOIR -> "le soir"
    Moment.COUCHER -> "au coucher"
}

private fun nbLignes(n: Int) = if (n <= 1) "$n ligne" else "$n lignes"

private fun nature(n: Nature) = when (n) {
    is Nature.ARenouveler -> "Ordonnance à renouveler"
}

private fun validite(n: Nature) = when (n) {
    is Nature.ARenouveler -> "valable jusqu'au ${dateAvecAnnee(n.finDeValidite)}"
}

private fun statut(s: StatutOrdonnance) = when (s) {
    StatutOrdonnance.EN_ATTENTE -> "en attente"
    StatutOrdonnance.ACTIVE -> "active"
    StatutOrdonnance.ARCHIVEE -> "archivée"
}

private fun ordreStatut(s: StatutOrdonnance) = when (s) {
    StatutOrdonnance.ACTIVE -> 0
    StatutOrdonnance.EN_ATTENTE -> 1
    StatutOrdonnance.ARCHIVEE -> 2
}
