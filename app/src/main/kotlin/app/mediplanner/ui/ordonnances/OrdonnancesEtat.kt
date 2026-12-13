package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.AlerteFinDeValidite
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.DelaiAlerteValidite
import app.mediplanner.core.Duree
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
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.alerteFinDeValidite
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.heure
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Une ligne d'ordonnance mise en mots : libellé et posologie manuscrite. */
data class LigneEtat(val libelle: String, val posologie: String)

/** Alerte de fin de validité mise en mots : [titre] est le prescripteur, [texte] dit quand l'ordonnance expire. */
data class AlerteEtat(val titre: String, val texte: String)

/** Une ordonnance dans la liste des ordonnances. [alerte] : sa fin de validité approche ou est passée. */
data class CarteOrdonnance(
    val id: OrdonnanceId,
    val prescripteur: String,
    val detail: String,
    val validite: String,
    val statut: String,
    val alerte: AlerteEtat? = null,
)

/**
 * [peutArchiver] : « Archiver » sur une ordonnance active, après [confirmationArchivage].
 * Archivée, la fiche est en lecture seule.
 */
data class FicheOrdonnanceEtat(
    val prescripteur: String,
    val detail: String,
    val validite: String,
    val statut: String,
    val alerte: AlerteEtat?,
    val lignes: List<LigneEtat>,
    val peutArchiver: Boolean,
    val confirmationArchivage: String,
    val consequenceArchivage: String,
)

/** Une unité de durée de la feuille du choix, [choisie] si c'est celle de la saisie. */
data class OptionUniteDuree(val unite: UniteDuree, val libelle: String, val choisie: Boolean)

/**
 * En-tête et lignes d'une ordonnance en cours de saisie. [aide] dit ce qui manque pour valider.
 * La durée ([libelleDuree] : validité si à renouveler, traitement si [ponctuelle]) se tape en nombre ([duree])
 * avec son unité ([uniteDuree], choisie parmi [unitesDuree]). [echeance] : le dernier jour qu'elle donne.
 */
data class SaisieEtat(
    val date: String,
    val prescripteur: String,
    val ponctuelle: Boolean,
    val nature: String,
    val libelleDuree: String,
    val duree: String,
    val indicationDuree: String,
    val uniteDuree: String,
    val unitesDuree: List<OptionUniteDuree>,
    val echeance: String?,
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

/**
 * Actives d'abord, puis en attente, puis archivées ; les plus récentes en premier.
 * L'alerte de fin de validité se calcule pour [aujourdhui], avec le [delai] réglé.
 */
fun listeOrdonnances(
    ordonnances: Ordonnances,
    aujourdhui: LocalDate,
    delai: DelaiAlerteValidite = DelaiAlerteValidite.PAR_DEFAUT,
): List<CarteOrdonnance> =
    ordonnances.liste
        .sortedWith(compareBy<Ordonnance> { ordreStatut(it.statut) }.thenByDescending { it.date })
        .map {
            CarteOrdonnance(
                id = it.id,
                prescripteur = it.prescripteur,
                detail = "du ${dateAvecAnnee(it.date)} · ${nbLignes(it.lignes.count { l -> !l.estRetiree })}",
                validite = validite(it),
                statut = statut(it),
                alerte = it.alerteFinDeValidite(aujourdhui, delai)?.let { a -> alerteEtat(a, aujourdhui) },
            )
        }

fun ficheOrdonnance(o: Ordonnance, aujourdhui: LocalDate, delai: DelaiAlerteValidite = DelaiAlerteValidite.PAR_DEFAUT) = FicheOrdonnanceEtat(
    prescripteur = o.prescripteur,
    detail = "${nature(o.nature)} du ${dateAvecAnnee(o.date)}",
    validite = validite(o),
    statut = statut(o),
    alerte = o.alerteFinDeValidite(aujourdhui, delai)?.let { alerteEtat(it, aujourdhui) },
    // une ligne retirée reste sur l'ordonnance, pour l'historique (GLOSSARY.md, Ligne retirée)
    lignes = o.lignes.map {
        val retiree = it.retireeLe
        LigneEtat(it.libelle, if (retiree != null) "retirée le ${dateAvecAnnee(retiree)}" else posologieTexte(it.unite, it.posologie::dose, it.heuresForcees::get))
    },
    peutArchiver = o.statut == StatutOrdonnance.ACTIVE,
    confirmationArchivage = "Archiver l'ordonnance du ${o.prescripteur} du ${dateAvecAnnee(o.date)} ?",
    consequenceArchivage = "Ses lignes sortent du traitement. Une ordonnance archivée ne se réactive pas.",
)

fun saisieEtat(b: BrouillonOrdonnance) = SaisieEtat(
    date = dateAvecAnnee(b.date),
    prescripteur = b.prescripteur,
    ponctuelle = b.estPonctuelle,
    nature = if (b.estPonctuelle) "ponctuelle" else "à renouveler",
    libelleDuree = if (b.estPonctuelle) "Durée" else "Valable",
    duree = b.dureeNombre?.toString().orEmpty(),
    indicationDuree = if (b.estPonctuelle) "Facultative" else "3",
    uniteDuree = unite(b.dureeUnite, b.dureeNombre ?: 2),
    unitesDuree = UniteDuree.entries.map { OptionUniteDuree(it, unite(it, 2), it == b.dureeUnite) },
    echeance = b.duree?.dernierJour(b.date)?.let { (if (b.estPonctuelle) "" else "valable ") + "jusqu'au ${dateAvecAnnee(it)}" },
    lignes = b.lignes.map { LigneEtat(it.libelle, posologieTexte(it.unite, it::dose, it::heureForcee)) },
    peutValider = b.peutValider,
    aide = when {
        b.prescripteur.isBlank() -> "Indique le prescripteur."
        !b.estPonctuelle && b.dureeNombre == null -> "Indique la durée de validité."
        !b.dureeValide -> "La durée ne peut pas être nulle."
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

/** Un médicament substituable au produit scanné : nom et dosage, et ce qu'il est par rapport à ce produit. */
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
        sousTitre = "même substance, même dosage",
        options = e.visibles.map {
            val detail = listOfNotNull(
                "le produit scanné".takeIf { _ -> it == e.reconnu.specialite },
                "princeps".takeIf { _ -> it in e.reconnu.princeps },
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
    is Nature.Ponctuelle -> "Ordonnance ponctuelle"
}

private fun validite(o: Ordonnance) = when (val n = o.nature) {
    is Nature.ARenouveler -> "valable ${duree(n.validite)}, jusqu'au ${dateAvecAnnee(n.validite.dernierJour(o.date))}"
    is Nature.Ponctuelle -> n.duree?.let { "pendant ${duree(it)}, jusqu'au ${dateAvecAnnee(it.dernierJour(o.date))}" } ?: "sans durée"
}

/**
 * Les jours se comptent jusqu'au dernier jour de validité : ce jour-là, elle « expire aujourd'hui » ;
 * le lendemain, elle est « expirée depuis » ce lendemain.
 */
private fun alerteEtat(a: AlerteFinDeValidite, aujourdhui: LocalDate): AlerteEtat {
    val texte = if (a.expiree) {
        "ordonnance expirée depuis le ${dateAvecAnnee(a.finDeValidite.plus(DatePeriod(days = 1)))}"
    } else {
        when (val jours = aujourdhui.daysUntil(a.finDeValidite)) {
            0 -> "ordonnance qui expire aujourd'hui"
            1 -> "ordonnance qui expire demain"
            else -> "ordonnance qui expire dans $jours jours"
        }
    }
    return AlerteEtat(a.prescripteur, texte)
}

private fun duree(d: Duree) = "${d.nombre} ${unite(d.unite, d.nombre)}"

private fun unite(u: UniteDuree, nombre: Int) = when (u) {
    UniteDuree.JOURS -> if (nombre <= 1) "jour" else "jours"
    UniteDuree.MOIS -> "mois"
}

private fun statut(o: Ordonnance) = when (o.statut) {
    StatutOrdonnance.EN_ATTENTE -> "en attente"
    StatutOrdonnance.ACTIVE -> "active"
    StatutOrdonnance.ARCHIVEE -> o.archiveeLe?.let { "archivée le ${dateAvecAnnee(it)}" } ?: "archivée"
}

private fun ordreStatut(s: StatutOrdonnance) = when (s) {
    StatutOrdonnance.ACTIVE -> 0
    StatutOrdonnance.EN_ATTENTE -> 1
    StatutOrdonnance.ARCHIVEE -> 2
}
