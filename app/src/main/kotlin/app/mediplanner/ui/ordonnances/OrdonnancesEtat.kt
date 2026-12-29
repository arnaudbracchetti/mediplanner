package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Rythme
import app.mediplanner.core.AlerteFinDeValidite
import app.mediplanner.core.BrouillonModification
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.BrouillonRenouvellement
import app.mediplanner.core.LigneRevue
import app.mediplanner.core.RevueLignes
import app.mediplanner.core.Changement
import app.mediplanner.core.ChangementEnTete
import app.mediplanner.core.IssueValidation
import app.mediplanner.core.Mention
import app.mediplanner.core.Rattachement
import app.mediplanner.core.DelaiAlerteValidite
import app.mediplanner.core.Duree
import app.mediplanner.core.DelaiEntrePrises
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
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
import app.mediplanner.core.UniteSeuil
import app.mediplanner.core.RefusPonctuelle
import app.mediplanner.core.alerteFinDeValidite
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.heure
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.seuilTexte
import app.mediplanner.ui.uniteAuPluriel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Une ligne d'ordonnance mise en mots : libellé et posologie manuscrite. */
data class LigneEtat(val libelle: String, val posologie: String)

/** Alerte de fin de validité mise en mots : [titre] est le prescripteur, [texte] dit quand l'ordonnance expire. */
data class AlerteEtat(val titre: String, val texte: String)

/** Le tampon d'une carte de la liste. L'ordre est celui de la liste : ce qui demande une action d'abord. */
enum class Tampon { EXPIREE, BIENTOT, RENOUVELEE, EN_ATTENTE, ACTIVE }

/**
 * Une ordonnance active ou en attente dans la liste. [texteTampon] est écrit sur le [tampon] ;
 * [suite] est la ligne manuscrite sous le détail. [suivante] : l'ordonnance en attente qui la remplace,
 * empilée sous elle.
 */
data class CarteOrdonnance(
    val id: OrdonnanceId,
    val prescripteur: String,
    val detail: String,
    val suite: String,
    val tampon: Tampon,
    val texteTampon: String,
    val suivante: CarteSuivante? = null,
)

/** L'ordonnance en attente empilée sous celle qu'elle remplace. */
data class CarteSuivante(val id: OrdonnanceId, val titre: String, val detail: String)

/** La liste des ordonnances : les cartes, et le nombre d'archivées, rangées à part. */
data class ListeOrdonnancesEtat(val cartes: List<CarteOrdonnance>, val archivees: Int)

/** Une ordonnance archivée dans l'écran des archives. */
data class LigneArchive(val id: OrdonnanceId, val prescripteur: String, val detail: String, val fin: String)

/** Les archivées d'une année (celle de leur date), les plus récentes en premier. */
data class AnneeArchives(val annee: Int, val lignes: List<LigneArchive>)

/**
 * [peutModifier] et [peutArchiver] : « Modifier » et « Archiver » (après [confirmationArchivage]) sur une ordonnance active.
 * En attente : « Commencer » (après [confirmationDemarrage]), « Modifier » et « Supprimer » (après [confirmationSuppression]) ;
 * [remplace] nomme l'ordonnance qu'elle remplace. Archivée, la fiche est en lecture seule.
 */
data class FicheOrdonnanceEtat(
    val prescripteur: String,
    val detail: String,
    val validite: String,
    val statut: String,
    val alerte: AlerteEtat?,
    val lignes: List<LigneEtat>,
    val peutModifier: Boolean,
    val peutArchiver: Boolean,
    val confirmationArchivage: String,
    val consequenceArchivage: String,
    val remplace: String? = null,
    val peutCommencer: Boolean = false,
    val peutSupprimer: Boolean = false,
    val confirmationDemarrage: String = "",
    val consequenceDemarrage: String = "",
    val confirmationSuppression: String = "",
    val consequenceSuppression: String = "",
    val renouveler: Renouveler = Renouveler.AUCUN,
    val bandeauRenouveler: AlerteEtat? = null,
    val nouvelle: OrdonnanceId? = null,
    val renouvelee: AlerteEtat? = null,
)

/**
 * « Renouveler » sur la fiche d'une ordonnance à renouveler active : bouton principal quand l'alerte de fin de validité
 * est là ([CONSEILLE]), petit bouton sinon ([POSSIBLE]). Déjà remplacée par une ordonnance en attente ([DEJA_FAIT]),
 * la fiche mène à la nouvelle. Ponctuelle, en attente ou archivée : [AUCUN].
 */
enum class Renouveler { AUCUN, POSSIBLE, CONSEILLE, DEJA_FAIT }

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
    val question: List<OptionRemplacement>? = null,
    val remplace: String? = null,
    val reprises: List<LigneRevueEtat>? = null,
    val bouton: String = "Valider l'ordonnance",
    val titre: String = "Nouvelle ordonnance",
    val sousTitre: String = nature,
    val natureModifiable: Boolean = true,
    val remplacementModifiable: Boolean = true,
)

/** Une réponse à « Elle remplace laquelle ? » : une ordonnance à renouveler active. */
data class OptionRemplacement(val id: OrdonnanceId, val prescripteur: String, val detail: String)

/** Une colonne de l'écran de posologie. [heure] : l'heure du moment, qui ne se change que dans Réglages. */
data class ColonneDose(
    val moment: Moment,
    val nom: String,
    val valeur: String,
    val active: Boolean,
    val plusActif: Boolean,
    val moinsActif: Boolean,
    val description: String,
    val heure: String,
)

/** Un compteur d'une ligne si besoin, « par prise » ou « espacer d'au moins » : comme une colonne, sans heure. */
data class CompteurSiBesoin(
    val valeur: String,
    val active: Boolean,
    val plusActif: Boolean,
    val moinsActif: Boolean,
    val description: String,
)

/** Ce que compte le seuil minimum d'un « si besoin », [choisie] si c'est celle du brouillon. */
data class OptionSeuil(val unite: UniteSeuil, val libelle: String, val choisie: Boolean)

/** Le seuil minimum facultatif d'un « si besoin » : la [valeur] du champ, vide sans seuil, et ce qu'elle compte. */
data class SeuilEtat(val valeur: String, val unites: List<OptionSeuil>)

/** Un rythme de la feuille du bas, [choisie] si c'est celui de la ligne. */
data class OptionRythme(val choix: ChoixRythme, val libelle: String, val choisie: Boolean)

/** Un jour à cocher (« Certains jours », heures alternatives) : [court] sur le bouton, [nom] pour la lecture d'écran. */
data class OptionJour(val jour: DayOfWeek, val court: String, val nom: String, val coche: Boolean)

/** Les sept jours de la semaine à cocher, « lun. » à « dim. », ceux de [coches] cochés. */
internal fun optionsJours(coches: Set<DayOfWeek>): List<OptionJour> =
    DayOfWeek.entries.map { OptionJour(it, jourCourt(it), NOMS_JOURS[it.ordinal], it in coches) }

/** Une unité de la liste courte, [choisie] si c'est celle de la ligne. */
data class OptionUnite(val unite: UniteLigne, val libelle: String, val choisie: Boolean)

/**
 * Barre du haut : [libelle] modifiable, [rattachement] en petit dessous.
 * [unite] : la pilule à droite de « Combien, et quand ? », qui ouvre [unites].
 * [rythme] : la ligne repliée, qui ouvre la feuille des [rythmes] et des [jours].
 * En [siBesoin], le compteur [parPrise] remplace les [colonnes], [delai] donne le délai entre deux prises et [seuil]
 * le seuil minimum ; tous deux null hors « si besoin ».
 * [uniteModifiable] : faux pour une ligne déjà sur l'ordonnance. [bouton] : l'action principale.
 */
data class PosologieEtat(
    val libelle: String,
    val rattachement: String,
    val unite: String,
    val unites: List<OptionUnite>,
    val colonnes: List<ColonneDose>,
    val rythme: String,
    val rythmes: List<OptionRythme>,
    val jours: List<OptionJour>,
    val siBesoin: Boolean,
    val parPrise: CompteurSiBesoin,
    val peutAjouter: Boolean,
    val resume: String,
    val uniteModifiable: Boolean = true,
    val bouton: String = "Ajouter le médicament",
    val delai: CompteurSiBesoin? = null,
    val seuil: SeuilEtat? = null,
)

/** Une valeur du choix fin, [choisie] si c'est la dose du moment. */
data class OptionValeur(val quantite: Quantite, val texte: String, val choisie: Boolean)

/** Feuille du choix fin, ouverte en touchant la valeur d'un moment. */
data class ChoixFinEtat(val titre: String, val valeurs: List<OptionValeur>)

/**
 * Les actives et les en attente, ce qui demande une action d'abord (l'ordre de [Tampon]), puis les plus récentes.
 * Une ordonnance en attente qui en remplace une active est empilée sous elle, au lieu d'avoir sa propre carte.
 * Les archivées ne sont que comptées : elles ont leur écran ([archivesOrdonnances]).
 * L'alerte de fin de validité se calcule pour [aujourdhui], avec le [delai] réglé.
 */
fun listeOrdonnances(
    ordonnances: Ordonnances,
    aujourdhui: LocalDate,
    delai: DelaiAlerteValidite = DelaiAlerteValidite.PAR_DEFAUT,
): ListeOrdonnancesEtat {
    // les actives qu'une ordonnance en attente remplacera
    val remplacees = ordonnances.liste.mapNotNull { remplacee(it, ordonnances)?.id }.toSet()
    val cartes = ordonnances.liste
        .filter { it.statut != StatutOrdonnance.ARCHIVEE }
        .filterNot { it.statut == StatutOrdonnance.EN_ATTENTE && remplacee(it, ordonnances) != null }
        .map { carte(it, ordonnances, aujourdhui, delai, it.id in remplacees) to it.date }
        .sortedWith(compareBy<Pair<CarteOrdonnance, LocalDate>> { it.first.tampon }.thenByDescending { it.second })
        .map { it.first }
    return ListeOrdonnancesEtat(cartes, ordonnances.liste.count { it.statut == StatutOrdonnance.ARCHIVEE })
}

/** L'ordonnance active que [o], en attente et à renouveler, remplacera à son démarrage. */
private fun remplacee(o: Ordonnance, ordonnances: Ordonnances): Ordonnance? =
    o.takeIf { it.statut == StatutOrdonnance.EN_ATTENTE && it.nature !is Nature.Ponctuelle }
        ?.remplace?.let(ordonnances::ordonnance)?.takeIf { it.statut == StatutOrdonnance.ACTIVE }

private fun carte(o: Ordonnance, ordonnances: Ordonnances, aujourdhui: LocalDate, delai: DelaiAlerteValidite, estRemplacee: Boolean): CarteOrdonnance {
    val detail = "${natureCourte(o.nature)} du ${dateAvecAnnee(o.date)} · ${nbLignes(o.lignes.count { !it.estRetiree })}"
    val base = CarteOrdonnance(o.id, o.prescripteur, detail, validite(o), Tampon.ACTIVE, "active")
    if (o.statut == StatutOrdonnance.EN_ATTENTE) return base.copy(suite = DEMARRE_APRES_PHARMACIE, tampon = Tampon.EN_ATTENTE, texteTampon = "en attente")
    val suivante = ordonnances.remplacanteEnAttente(o.id)?.takeIf { estRemplacee }
    if (suivante != null) {
        return base.copy(
            suite = "remplacée par celle du ${dateAvecAnnee(suivante.date)}",
            tampon = Tampon.RENOUVELEE,
            texteTampon = "renouvelée",
            suivante = CarteSuivante(
                suivante.id,
                "Nouvelle, du ${dateAvecAnnee(suivante.date)}",
                "${nbLignes(suivante.lignes.count { !it.estRetiree })} · $DEMARRE_APRES_PHARMACIE",
            ),
        )
    }
    val alerte = ordonnances.alerteFinDeValidite(o.id, aujourdhui, delai) ?: return base
    if (alerte.expiree) {
        return base.copy(
            suite = "expirée depuis le ${dateAvecAnnee(alerte.finDeValidite.plus(DatePeriod(days = 1)))}",
            tampon = Tampon.EXPIREE,
            texteTampon = "expirée",
        )
    }
    val (tampon, suite) = when (val jours = aujourdhui.daysUntil(alerte.finDeValidite)) {
        0 -> "aujourd'hui" to "expire aujourd'hui"
        1 -> "demain" to "expire demain"
        else -> "dans $jours j" to "expire dans $jours jours"
    }
    return base.copy(suite = suite, tampon = Tampon.BIENTOT, texteTampon = tampon)
}

private const val DEMARRE_APRES_PHARMACIE = "démarre après la pharmacie"

/**
 * Les archivées, par année de leur date puis de la plus récente à la plus ancienne. [recherche] garde celles dont
 * le prescripteur ou une ligne la contient, sans tenir compte des majuscules ni des accents.
 */
fun archivesOrdonnances(ordonnances: Ordonnances, recherche: String = ""): List<AnneeArchives> {
    val cherche = sansAccents(recherche.trim())
    return ordonnances.liste
        .filter { it.statut == StatutOrdonnance.ARCHIVEE }
        .filter { o -> cherche.isEmpty() || (listOf(o.prescripteur) + o.lignes.map { it.libelle }).any { sansAccents(it).contains(cherche) } }
        .sortedByDescending { it.date }
        .groupBy { it.date.year }
        .map { (annee, liste) ->
            AnneeArchives(annee, liste.map {
                LigneArchive(
                    it.id,
                    it.prescripteur,
                    "${natureCourte(it.nature)} du ${dateAvecAnnee(it.date)} · ${nbLignes(it.lignes.count { l -> !l.estRetiree })}",
                    statut(it),
                )
            })
        }
}

private fun sansAccents(texte: String) =
    java.text.Normalizer.normalize(texte, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

private fun natureCourte(n: Nature) = when (n) {
    is Nature.ARenouveler -> "à renouveler"
    is Nature.Ponctuelle -> "ponctuelle"
}

/**
 * [existantes] : toutes les ordonnances, pour l'alerte (qui disparaît quand une ordonnance en attente remplace [o])
 * et pour nommer l'ordonnance que remplace une ordonnance en attente.
 */
fun ficheOrdonnance(
    o: Ordonnance,
    aujourdhui: LocalDate,
    delai: DelaiAlerteValidite = DelaiAlerteValidite.PAR_DEFAUT,
    existantes: Ordonnances = Ordonnances(listOf(o)),
): FicheOrdonnanceEtat {
    val enAttente = o.statut == StatutOrdonnance.EN_ATTENTE
    val lien = o.remplace?.let(existantes::ordonnance)?.takeIf { enAttente }
    // passée à ponctuelle, elle garde son lien sans rien remplacer : le démarrage le cassera
    val ponctuelle = o.nature is Nature.Ponctuelle
    val remplacee = lien?.takeIf { !ponctuelle }
    // l'ordonnance remplacée, si elle n'a pas été archivée entre-temps
    val remplaceeActive = remplacee?.takeIf { it.statut == StatutOrdonnance.ACTIVE }
    val alerte = existantes.alerteFinDeValidite(o.id, aujourdhui, delai)
    val remplacante = existantes.remplacanteEnAttente(o.id)
    val renouveler = when {
        o.statut != StatutOrdonnance.ACTIVE || o.nature !is Nature.ARenouveler -> Renouveler.AUCUN
        remplacante != null -> Renouveler.DEJA_FAIT
        alerte != null -> Renouveler.CONSEILLE
        else -> Renouveler.POSSIBLE
    }
    return FicheOrdonnanceEtat(
        prescripteur = o.prescripteur,
        detail = "${nature(o.nature)} du ${dateAvecAnnee(o.date)}",
        validite = validite(o),
        statut = statut(o),
        alerte = alerte?.let { alerteEtat(it, aujourdhui) },
        // une ligne retirée reste sur l'ordonnance, pour l'historique (GLOSSARY.md, Ligne retirée)
        lignes = o.lignes.map {
            val retiree = it.retireeLe
            LigneEtat(it.libelle, if (retiree != null) "retiré le ${dateAvecAnnee(retiree)}" else posologieTexte(it))
        },
        peutModifier = o.statut == StatutOrdonnance.ACTIVE || enAttente,
        peutArchiver = o.statut == StatutOrdonnance.ACTIVE,
        confirmationArchivage = "Archiver l'ordonnance ${duPrescripteur(o)} ?",
        consequenceArchivage = "Ses médicaments sortent du traitement. Une ordonnance archivée ne se réactive pas.",
        remplace = remplacee?.let { "Remplace l'ordonnance ${duPrescripteur(it)}" },
        peutCommencer = enAttente,
        peutSupprimer = enAttente,
        confirmationDemarrage = "Commencer l'ordonnance ${duPrescripteur(o)} ?",
        consequenceDemarrage = when {
            remplaceeActive != null -> "L'ordonnance ${duPrescripteur(remplaceeActive)} sera archivée et les prises suivront la nouvelle. "
            ponctuelle && lien?.statut == StatutOrdonnance.ACTIVE -> "Ses médicaments entrent dans le traitement. L'ordonnance ${duPrescripteur(lien)} reste active. "
            else -> "Ses médicaments entrent dans le traitement. "
        } + "Ce n'est pas annulable.",
        confirmationSuppression = "Supprimer l'ordonnance en attente ${duPrescripteur(o)} ?",
        consequenceSuppression = lien?.takeIf { it.statut == StatutOrdonnance.ACTIVE }?.let { "L'ordonnance ${duPrescripteur(it)} reste active, sans changement." }
            ?: "Elle disparaît avec ses médicaments.",
        renouveler = renouveler,
        bandeauRenouveler = alerte?.takeIf { renouveler == Renouveler.CONSEILLE }?.let {
            AlerteEtat(expirationCourte(it, aujourdhui), "Touche pour la renouveler")
        },
        nouvelle = remplacante?.takeIf { renouveler == Renouveler.DEJA_FAIT }?.id,
        renouvelee = remplacante?.takeIf { renouveler == Renouveler.DEJA_FAIT }?.let {
            AlerteEtat(
                "Renouvelée par celle du ${dateAvecAnnee(it.date)}",
                "Elle commencera quand tu auras les médicaments. D'ici là, celle-ci reste active.",
            )
        },
    )
}

/** « Expire dans 14 jours », « Expire demain », « Expirée depuis le 13 janv. 2027 » : le titre du bandeau de la fiche. */
private fun expirationCourte(a: AlerteFinDeValidite, aujourdhui: LocalDate): String =
    if (a.expiree) "Expirée depuis le ${dateAvecAnnee(a.finDeValidite.plus(DatePeriod(days = 1)))}"
    else when (val jours = aujourdhui.daysUntil(a.finDeValidite)) {
        0 -> "Expire aujourd'hui"
        1 -> "Expire demain"
        else -> "Expire dans $jours jours"
    }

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
    lignes = b.lignes.map { LigneEtat(it.libelle, posologieTexte(it)) },
    peutValider = b.peutValider,
    aide = aideEnTete(b) ?: if (b.lignes.isEmpty()) "Ajoute au moins un médicament." else null,
)

/**
 * La saisie avec la question du remplacement. [SaisieEtat.question] : posée tant qu'elle n'a pas de réponse, à la place des lignes.
 * Après le choix d'une ordonnance, [SaisieEtat.remplace] la nomme et [SaisieEtat.reprises] remplace les lignes ;
 * le bouton ouvre le récapitulatif au lieu de valider.
 */
fun saisieEtat(s: SaisieOrdonnance): SaisieEtat {
    val etat = saisieEtatSansDate(s)
    if (!s.dateASaisir) return etat
    // la date proposée n'est qu'une valeur d'attente : rien ne s'en déduit tant qu'elle n'est pas choisie
    return etat.copy(date = "", echeance = null, peutValider = false, aide = "Indique la date de l'ordonnance.")
}

private fun saisieEtatSansDate(s: SaisieOrdonnance): SaisieEtat {
    val base = saisieEtat(s.brouillon)
    val question = s.question
    val r = s.renouvellement
    return when {
        question != null -> base.copy(
            question = question.map { OptionRemplacement(it.id, it.prescripteur, "du ${dateAvecAnnee(it.date)} · ${nbLignes(it.lignes.count { l -> !l.estRetiree })}") },
            peutValider = false,
            aide = aideEnTete(s.brouillon) ?: "Dis quelle ordonnance elle remplace.",
        )
        r != null -> base.copy(
            remplace = "Remplace l'ordonnance ${duPrescripteur(r.remplacee)}",
            reprises = lignesRevueEtat(r.revue),
            peutValider = r.peutValider,
            aide = aideEnTete(s.brouillon) ?: if (r.revue.restantes.isEmpty()) "Garde au moins un médicament." else null,
            bouton = "Voir le récapitulatif",
        ).let {
            if (!s.depuisFiche) it
            else it.copy(
                titre = "Renouveler",
                sousTitre = "l'ordonnance ${duPrescripteur(r.remplacee)}",
                natureModifiable = false,
                remplacementModifiable = false,
            )
        }
        else -> base
    }
}

/** « du Dr Martin du 13 septembre 2026 ». */
private fun duPrescripteur(o: Ordonnance) = "du ${o.prescripteur} du ${dateAvecAnnee(o.date)}"

/** Ce qui manque à l'en-tête pour valider. */
private fun aideEnTete(b: BrouillonOrdonnance): String? = when {
    b.prescripteur.isBlank() -> "Indique le prescripteur."
    !b.estPonctuelle && b.dureeNombre == null -> "Indique la durée de validité."
    !b.dureeValide -> "La durée ne peut pas être nulle."
    else -> null
}

/**
 * Une ligne de la revue mise en mots. [mention] : inchangée, modifiée, nouvelle ou retirée ;
 * [changements] : l'ancien et le nouveau côte à côte pour une ligne modifiée (« matin ½ → 1 »).
 * [barree] : ligne retirée, qui propose « Remettre » au lieu de « Modifier » et « Retirer ».
 */
data class LigneRevueEtat(val libelle: String, val posologie: String, val mention: String, val changements: String?, val barree: Boolean)

/** La revue d'une modification : l'en-tête comme à la saisie, puis les lignes. [peutContinuer] ouvre le récapitulatif. */
data class RevueEtat(val enTete: SaisieEtat, val lignes: List<LigneRevueEtat>, val peutContinuer: Boolean, val aide: String?)

/**
 * Les seuls changements, puis ce que fera [bouton] ; [avertissement] quand la validation archive une ordonnance.
 * [demarrage] : le bouton pose d'abord « Elle commence quand ? ». [sansChangement] : dit qu'aucune ligne ne change.
 */
data class RecapitulatifEtat(
    val enTete: List<String>,
    val lignes: List<LigneEtat>,
    val avertissement: String?,
    val bouton: String,
    val demarrage: Boolean = false,
    val sansChangement: String? = null,
)

fun revueEtat(m: BrouillonModification) = RevueEtat(
    enTete = saisieEtat(m.enTete),
    lignes = lignesRevueEtat(m.revue),
    peutContinuer = m.peutValider,
    aide = aideEnTete(m.enTete) ?: when {
        m.refusPonctuelle == RefusPonctuelle.REMPLACEE_PAR_UNE_EN_ATTENTE -> "Supprime ou démarre d'abord l'ordonnance en attente."
        !m.aChange -> "Aucun changement pour l'instant."
        else -> null
    },
)

private fun lignesRevueEtat(revue: RevueLignes) = revue.lignes.map {
    val l = it.actuelle
    val mention = it.mention
    LigneRevueEtat(
        libelle = l.libelle,
        posologie = posologieTexte(l),
        mention = mentionTexte(mention),
        changements = (mention as? Mention.Modifiee)?.let { mod -> changementsTexte(mod.changements, l.unite) },
        barree = mention == Mention.Retiree,
    )
}

private fun lignesRecapitulatif(lignes: List<LigneRevue>) = lignes.map {
    val l = it.actuelle
    val detail = when (val mention = it.mention) {
        is Mention.Modifiee -> "modifié : " + changementsTexte(mention.changements, l.unite)
        Mention.Nouvelle -> "nouveau : " + posologieTexte(l)
        else -> mentionTexte(mention)
    }
    LigneEtat(l.libelle, detail)
}

/** Les seuls changements par rapport à l'ordonnance remplacée, puis l'archivage de celle-ci au démarrage, tout de suite ou plus tard. */
fun recapitulatifEtat(r: BrouillonRenouvellement): RecapitulatifEtat {
    val recap = r.recapitulatif()
    return RecapitulatifEtat(
        enTete = emptyList(),
        lignes = lignesRecapitulatif(recap.lignes),
        sansChangement = if (recap.lignes.isEmpty()) "Tous les médicaments sont repris tels quels." else null,
        avertissement = "L'ordonnance ${duPrescripteur(recap.remplacee)} sera archivée quand la nouvelle commencera.",
        bouton = "Valider l'ordonnance",
        demarrage = true,
    )
}

fun recapitulatifEtat(m: BrouillonModification, aujourdhui: LocalDate): RecapitulatifEtat {
    val r = m.recapitulatif(aujourdhui)
    return RecapitulatifEtat(
        enTete = r.enTete.map(::changementEnTeteTexte),
        lignes = lignesRecapitulatif(r.lignes),
        avertissement = when (r.issue) {
            IssueValidation.MODIFICATION -> null
            IssueValidation.ARCHIVAGE ->
                if (m.ordonnance.statut == StatutOrdonnance.EN_ATTENTE) "Tous les médicaments sont retirés. L'ordonnance en attente sera archivée sans avoir commencé."
                else "Tous les médicaments sont retirés. L'ordonnance sera archivée, ses médicaments sortiront du traitement."
            IssueValidation.ARCHIVAGE_FIN_DE_DUREE -> {
                val fin = m.enTete.duree!!.dernierJour(m.enTete.date)
                "L'ordonnance sera archivée maintenant : sa durée de traitement s'est terminée le ${dateAvecAnnee(fin)}."
            }
        },
        bouton = when (r.issue) {
            IssueValidation.MODIFICATION -> "Valider les modifications"
            IssueValidation.ARCHIVAGE -> "Archiver l'ordonnance"
            IssueValidation.ARCHIVAGE_FIN_DE_DUREE -> "Valider et archiver"
        },
    )
}

private fun mentionTexte(m: Mention) = when (m) {
    Mention.Inchangee -> "inchangé"
    is Mention.Modifiee -> "modifié"
    Mention.Nouvelle -> "nouveau"
    Mention.Retiree -> "retiré"
}

/** « soir ½ → 1, tous les jours → le lundi ». */
private fun changementsTexte(changements: List<Changement>, unite: UniteLigne): String = changements.joinToString(", ") {
    when (it) {
        is Changement.Libelle -> "${it.avant} → ${it.apres}"
        is Changement.Dose -> "${it.moment.libelle.lowercase()} ${it.avant.affichage()} → ${it.apres.affichage()}"
        is Changement.RythmeChange -> {
            val avant = it.avant
            val apres = it.apres
            if (avant is Rythme.SiBesoin && apres is Rythme.SiBesoin) changementsSiBesoin(avant, apres)
            else "${rythmeTexte(avant)} → ${rythmeTexte(apres)}"
        }
        is Changement.SeuilMinimumChange -> "seuil ${seuilTexte(it.avant, unite)} → ${seuilTexte(it.apres, unite)}"
    }
}

/** « par prise 1 → 2, délai 6 h → 8 h », « pas de délai → délai 6 h » : seulement ce qui change. */
private fun changementsSiBesoin(avant: Rythme.SiBesoin, apres: Rythme.SiBesoin): String = listOfNotNull(
    "par prise ${avant.parPrise.affichage()} → ${apres.parPrise.affichage()}".takeIf { avant.parPrise != apres.parPrise },
    changementDelai(avant.delai, apres.delai).takeIf { avant.delai != apres.delai },
).joinToString(", ")

private fun changementDelai(avant: DelaiEntrePrises?, apres: DelaiEntrePrises?): String {
    fun texte(d: DelaiEntrePrises?) = d?.let { "délai ${delaiTexte(it)}" } ?: "pas de délai"
    return if (avant != null && apres != null) "délai ${delaiTexte(avant)} → ${delaiTexte(apres)}" else "${texte(avant)} → ${texte(apres)}"
}

/** « 6 h ». */
private fun delaiTexte(d: DelaiEntrePrises) = "${d.heures} h"

private fun entreDeuxPrises(d: DelaiEntrePrises) = "${delaiTexte(d)} entre deux prises"

private fun rythmeTexte(r: Rythme) = when (r) {
    Rythme.TousLesJours -> "tous les jours"
    is Rythme.CertainsJours -> joursTexte(r.jours)
    is Rythme.SiBesoin -> "si besoin, ${r.parPrise.affichage()} par prise" + (r.delai?.let { ", " + entreDeuxPrises(it) } ?: "")
}

/** Même nature : seule la durée change ; sinon la nature et sa durée. */
private fun changementEnTeteTexte(c: ChangementEnTete): String = when (c) {
    is ChangementEnTete.Date -> "Date : ${dateAvecAnnee(c.avant)} → ${dateAvecAnnee(c.apres)}"
    is ChangementEnTete.Prescripteur -> "Prescripteur : ${c.avant} → ${c.apres}"
    is ChangementEnTete.NatureChange -> {
        val avant = c.avant
        val apres = c.apres
        when {
            avant is Nature.ARenouveler && apres is Nature.ARenouveler -> "Validité : ${duree(avant.validite)} → ${duree(apres.validite)}"
            avant is Nature.Ponctuelle && apres is Nature.Ponctuelle -> "Durée : ${dureeTraitement(avant)} → ${dureeTraitement(apres)}"
            else -> "Nature : ${natureTexte(avant)} → ${natureTexte(apres)}"
        }
    }
}

private fun dureeTraitement(n: Nature.Ponctuelle) = n.duree?.let(::duree) ?: "sans durée"

private fun natureTexte(n: Nature) = when (n) {
    is Nature.ARenouveler -> "à renouveler, valable ${duree(n.validite)}"
    is Nature.Ponctuelle -> "ponctuelle, " + (n.duree?.let { "pendant ${duree(it)}" } ?: "sans durée")
}

/**
 * Un résultat de l'autocomplétion : nom et dosage, forme en petit, précédée de « générique de <princeps> » pour un groupe.
 * Une dénomination commune s'affiche comme un groupe, sans marque : sa forme est le nom de son unité.
 * Trouvé par un synonyme d'une de ses substances, l'un ou l'autre garde son nom officiel et montre le synonyme en petit,
 * devant la forme : « aspirine · comprimé ».
 */
data class ResultatRecherche(val entree: EntreeMedicament, val affichage: String, val detail: String)

/** Résultats de la base, puis « tel quel » en dernier. [message] : « Boîte non reconnue » après un scan. */
data class RechercheEtat(val resultats: List<ResultatRecherche>, val telQuel: String?, val message: String? = null)

fun rechercheEtat(texte: String, resultats: List<EntreeMedicament>, message: String? = null) = RechercheEtat(
    resultats = if (texte.isBlank()) emptyList() else resultats.map {
        val detail = when (it) {
            is GroupeGenerique -> listOfNotNull(generiqueDe(it), it.synonyme, it.forme).filter(String::isNotEmpty).joinToString(" · ")
            is DenominationCommune -> listOfNotNull(it.synonyme, it.forme).joinToString(" · ")
            is Specialite -> it.forme
        }
        ResultatRecherche(it, it.libelleCourt, detail)
    },
    telQuel = optionTelQuel(texte),
    message = message,
)

/**
 * Un nom qu'on peut choisir après un scan : le nom sans laboratoire, ou un médicament substituable au produit scanné.
 * [libelle] : nom et dosage ; [detail] : ce qu'il est par rapport à ce produit.
 */
data class OptionSubstituable(val entree: EntreeMedicament, val libelle: String, val detail: String, val choisie: Boolean)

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
            val detail = when (it) {
                is GroupeGenerique -> generiqueDe(it)
                is DenominationCommune -> it.forme
                is Specialite -> listOfNotNull(
                    "le produit scanné".takeIf { _ -> it == e.reconnu.specialite },
                    "princeps".takeIf { _ -> it in e.reconnu.princeps },
                    "marque".takeIf { _ -> it in e.reconnu.marques },
                ).ifEmpty { listOf("générique") }.joinToString(" · ")
            }
            OptionSubstituable(it, it.libelleCourt, detail, it == selection)
        },
        siVide = if (selection == null) "Aucun médicament ne correspond à « ${e.filtre.trim()} »." else null,
        bouton = selection?.let { "Choisir ${it.libelleCourt}" } ?: "Choisir",
        peutChoisir = selection != null,
    )
}

/**
 * [entree] : l'entrée de la base choisie pour cette ligne, null pour une ligne libre ou déjà sur l'ordonnance
 * (son rattachement n'en garde que le code). [bouton] : « Ajouter le médicament », ou « Modifier le médicament » dans une revue.
 */
fun posologieEtat(
    b: BrouillonLigne,
    entree: EntreeMedicament? = null,
    heures: HeuresDesMoments = HeuresDesMoments.PAR_DEFAUT,
    bouton: String = "Ajouter le médicament",
) = PosologieEtat(
    libelle = b.libelle,
    rattachement = when (entree) {
        is GroupeGenerique -> generiqueDe(entree)
        is DenominationCommune -> "générique"
        is Specialite -> "spécialité"
        null -> when (b.rattachement) {
            is Rattachement.GroupeGenerique, is Rattachement.DenominationCommune -> "générique"
            is Rattachement.Specialite -> "spécialité"
            null -> "tel que saisi"
        }
    },
    unite = b.unite.libelle,
    unites = UniteLigne.entries.map { OptionUnite(it, it.libelle, it == b.unite) },
    colonnes = Moment.entries.map {
        val dose = b.dose(it)
        ColonneDose(
            moment = it,
            nom = it.libelle,
            valeur = dose.affichage(),
            active = !dose.estZero,
            plusActif = b.peutPlus(it),
            moinsActif = !dose.estZero,
            description = "${it.libelle} : ${quantiteUnite(dose, b.unite)}",
            heure = heure(heures.heure(it)),
        )
    },
    rythme = when (b.choixRythme) {
        ChoixRythme.TOUS_LES_JOURS -> "Tous les jours"
        // « Le lundi », mais « lun., jeu. » en minuscule (ticket #16) ; les 7 jours sont enregistrés en tous les jours
        ChoixRythme.CERTAINS_JOURS -> when (b.jours.size) {
            0 -> "Choisis les jours"
            1 -> joursTexte(b.jours).replaceFirstChar(Char::uppercaseChar)
            DayOfWeek.entries.size -> "Tous les jours"
            else -> joursTexte(b.jours)
        }
        ChoixRythme.SI_BESOIN -> "Si besoin"
    },
    rythmes = listOf(
        ChoixRythme.TOUS_LES_JOURS to "Tous les jours",
        ChoixRythme.CERTAINS_JOURS to "Certains jours",
        ChoixRythme.SI_BESOIN to "Si besoin",
    ).map { (choix, libelle) -> OptionRythme(choix, libelle, choix == b.choixRythme) },
    jours = optionsJours(b.jours),
    siBesoin = b.choixRythme == ChoixRythme.SI_BESOIN,
    parPrise = CompteurSiBesoin(
        valeur = b.parPrise.affichage(),
        active = !b.parPrise.estZero,
        plusActif = b.peutPlusParPrise,
        moinsActif = !b.parPrise.estZero,
        description = "Par prise : ${quantiteUnite(b.parPrise, b.unite)}",
    ),
    peutAjouter = b.peutAjouter,
    delai = CompteurSiBesoin(
        valeur = b.delai?.let(::delaiTexte) ?: "pas de délai",
        active = b.delai != null,
        plusActif = b.peutPlusDelai,
        moinsActif = b.delai != null,
        description = "Espacer d'au moins : " + (b.delai?.let(::delaiTexte) ?: "pas de délai"),
    ).takeIf { b.choixRythme == ChoixRythme.SI_BESOIN },
    seuil = SeuilEtat(
        b.seuilValeur?.toString().orEmpty(),
        listOf(UniteSeuil.UNITES to uniteAuPluriel(b.unite), UniteSeuil.BOITES to "boîtes").map { (u, libelle) -> OptionSeuil(u, libelle, u == b.uniteSeuil) },
    ).takeIf { b.choixRythme == ChoixRythme.SI_BESOIN },
    uniteModifiable = !b.uniteFixe,
    bouton = bouton,
    resume = when {
        b.peutAjouter -> posologieTexte(b)
        b.choixRythme == ChoixRythme.CERTAINS_JOURS && b.jours.isEmpty() && Moment.entries.any { !b.dose(it).estZero } -> "Coche au moins un jour."
        else -> "Choisis au moins une dose."
    },
)

fun choixFin(b: BrouillonLigne, moment: Moment) = ChoixFinEtat(
    titre = "Combien ${quand(moment)} ?",
    valeurs = b.valeursProposees.map { OptionValeur(it, it.affichage(), it == b.dose(moment)) },
)

fun choixFinParPrise(b: BrouillonLigne) = ChoixFinEtat(
    titre = "Combien par prise ?",
    valeurs = b.valeursProposees.map { OptionValeur(it, it.affichage(), it == b.parPrise) },
)

private fun generiqueDe(g: GroupeGenerique) = "générique de ${g.princeps}"

/** Dernier résultat de la recherche : garder le texte tapé, qui donne une ligne libre. */
private fun optionTelQuel(texte: String): String? =
    texte.trim().takeIf { it.isNotEmpty() }?.let { "Utiliser \"$it\" tel quel" }

/** Le résumé d'un brouillon de ligne complet, tel qu'il sera enregistré. */
private fun posologieTexte(b: BrouillonLigne): String = posologieTexte(b.ligne(LigneId("")))

/** "1 comprimé le soir", avec le seuil minimum d'un « si besoin » quand il en a un. */
internal fun posologieTexte(l: LigneOrdonnance): String = posologieTexte(l.unite, l.posologie::dose, l.rythme) +
    (l.seuilMinimum?.let { " · seuil " + seuilTexte(it, l.unite) } ?: "")

/**
 * "½ comprimé le matin, 1 le soir · le lundi" : l'unité n'est écrite qu'une fois, sur la première dose,
 * et le rythme seulement quand ce n'est pas tous les jours.
 * Si besoin : "1 comprimé par prise · si besoin · 6 h entre deux prises", sans la fin s'il n'a pas de délai.
 */
private fun posologieTexte(unite: UniteLigne, dose: (Moment) -> Quantite, rythme: Rythme): String =
    when (rythme) {
        Rythme.TousLesJours -> dosesTexte(unite, dose)
        is Rythme.CertainsJours -> dosesTexte(unite, dose) + " · " + joursTexte(rythme.jours)
        is Rythme.SiBesoin -> "${quantiteUnite(rythme.parPrise, unite)} par prise · si besoin" + (rythme.delai?.let { " · " + entreDeuxPrises(it) } ?: "")
    }

private fun dosesTexte(unite: UniteLigne, dose: (Moment) -> Quantite): String =
    Moment.entries.filter { !dose(it).estZero }.mapIndexed { i, m ->
        val q = if (i == 0) quantiteUnite(dose(m), unite) else dose(m).affichage()
        "$q ${quand(m)}"
    }.joinToString(", ")

/** "le lundi" pour un seul jour, "lun., jeu." pour plusieurs, dans l'ordre de la semaine. */
private fun joursTexte(jours: Set<DayOfWeek>): String =
    jours.singleOrNull()?.let { "le ${NOMS_JOURS[it.ordinal]}" }
        ?: jours.sorted().joinToString(", ", transform = ::jourCourt)

private fun jourCourt(j: DayOfWeek) = NOMS_JOURS[j.ordinal].take(3) + "."

private val NOMS_JOURS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

private fun quand(m: Moment) = when (m) {
    Moment.MATIN -> "le matin"
    Moment.MIDI -> "le midi"
    Moment.SOIR -> "le soir"
    Moment.COUCHER -> "au coucher"
}

private fun nbLignes(n: Int) = if (n <= 1) "$n médicament" else "$n médicaments"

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
