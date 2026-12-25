package app.mediplanner.ui.accueil

import app.mediplanner.core.Aspect
import app.mediplanner.core.DessinDose
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.Silhouette
import app.mediplanner.core.StatutPrise
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.dessinDose
import app.mediplanner.core.doseEnUnitesDeProduit
import app.mediplanner.core.silhouetteDe
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.deNom
import app.mediplanner.ui.heure
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.jourDeLaSemaine
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus

/**
 * Tout ce que l'écran Aujourd'hui affiche, déjà mis en mots. [prise] : la prise affichée, null quand il ne reste que des
 * prises manquées (elles quittent l'accueil et restent dans la [frise]). [annonce] : les prises créées après coup pas
 * encore annoncées (« 3 prises manquées pendant que le téléphone était éteint »), null sinon.
 * [siBesoin] : le traitement a une prescription « si besoin », le bouton « + Si besoin » est là.
 */
data class AccueilEtat(
    val date: String,
    val resume: String,
    val prise: PriseAffichee?,
    val frise: FriseEtat,
    val annonce: String? = null,
    val siBesoin: Boolean = false,
)

/** La prise affichée sur l'accueil, que la pastille note : [id], son moment, son heure prévue, ses tuiles. */
data class PriseAffichee(
    val id: PriseId,
    val moment: String,
    val heure: String,
    val etiquette: Etiquette,
    /** La prise, choisie dans la frise, est notée avant l'heure : « Avant l'heure : pas de rappel pour celle-ci. » */
    val avantLHeure: Boolean,
    /** Une autre prise attend : « puis Coucher 21h30 », qui passe à elle. */
    val puis: Puis?,
    val tuiles: List<TuileEtat>,
    val descriptionTuiles: String,
    val pastille: EtatPastille,
    val humeur: Humeur,
    val libellePastille: String,
    val descriptionPastille: String,
)

/** L'autre prise en attente, sous l'heure : son [texte] (« Coucher 21h30 ») ; la toucher affiche la [prise]. */
data class Puis(val prise: PriseId, val texte: String)

sealed interface Etiquette {
    data object Aucune : Etiquette
    data class Retard(val texte: String) : Etiquette
    data class Pris(val texte: String) : Etiquette

    /** Avant l'heure : « dans 4 h 30 ». */
    data class Avance(val texte: String) : Etiquette

    /** Sautée ou manquée : ni retard à rattraper, ni prise effectuée. */
    data class Neutre(val texte: String) : Etiquette
}

/**
 * Une prescription de la prise : son [nom] (le libellé de la prescription) et sa [quantite] (« 1 comprimé », ou « ½ comprimé
 * de Ramipril 10 mg » quand la boîte est d'un autre dosage). Ce qu'il faut sortir de la boîte : l'[aspect] du produit, ou la
 * [silhouette] en pointillé tant qu'il n'est pas connu, découpé ou répété selon le [dessin] de la dose. [cochee] : prise ;
 * décochée, la tuile est barrée.
 */
data class TuileEtat(
    val id: LigneId,
    val nom: String,
    val quantite: String,
    val silhouette: Silhouette,
    val aspect: Aspect?,
    val dessin: DessinDose,
    val cochee: Boolean,
)

enum class EtatPastille {
    A_NOTER, PARTIELLE, NOTEE, NOTEE_EN_PARTIE,

    /** Feuille « Si besoin » : le délai d'une prescription cochée court encore. Le disque est orange, l'appui long note quand même. */
    TROP_TOT,

    /**
     * L'appui long ne fait rien. Prise manquée : elle se note depuis « Modifier » (l'accueil n'en affiche pas, [Prises.aAfficher]) ;
     * feuille « Si besoin » : rien n'est encore coché.
     */
    INACTIVE;

    val notee: Boolean get() = this == NOTEE || this == NOTEE_EN_PARTIE

    /** L'appui long note la prise. */
    val active: Boolean get() = this == A_NOTER || this == PARTIELLE || this == TROP_TOT

    /** L'anneau est orange dès qu'il manque une ligne, avant comme après la validation. */
    val enPartie: Boolean get() = this == PARTIELLE || this == NOTEE_EN_PARTIE
}
enum class Humeur { ATTENTE, INQUIETE, CONTENTE }

/** Le rond d'une prise dans la frise (spec #93, La frise). [SI_BESOIN] : une prise déclarée, seulement en tête de « Dernières prises ». */
enum class RondFrise { EFFECTUEE, EN_PARTIE, MAINTENANT, MANQUEE, SAUTEE, A_VENIR, SI_BESOIN }

/**
 * Une [prise] « si besoin » sur la piste de la frise : son [heure], sa [place] de 0 (6h, et avant) à 1 (minuit), le [nom] du
 * médicament pris. La toucher ouvre la feuille « Dernières prises » sur elle. [figee] : plus de 24 h, atténuée.
 */
data class RepereSiBesoin(val prise: PriseId, val heure: String, val place: Float, val nom: String, val figee: Boolean)

/**
 * Une [prise] dans la frise : son moment, son heure prévue, ce qui s'est passé ([detail]) ; [affichee] : entourée de
 * citron. [choisissable] : elle attend d'être notée, la toucher l'affiche sur l'accueil ; sinon, la toucher ouvre la feuille
 * « Modifier ». [figee] : plus de 24 h, atténuée.
 */
data class MomentFrise(
    val nom: String,
    val heure: String,
    val detail: String,
    val rond: RondFrise,
    val affichee: Boolean,
    val prise: PriseId,
    val choisissable: Boolean,
    val figee: Boolean,
)

/**
 * La frise du [jour], aujourd'hui ou un jour [passe] (fond blanc) : ses [moments], le [titre] de la piste (« hier, lundi 21 »,
 * « samedi 19 », null aujourd'hui), le lien [precedent] vers le jour d'avant (« Hier » depuis aujourd'hui, « Jour
 * précédent » depuis un jour passé, null quand le jour d'avant n'a plus de prise modifiable), le lien [aujourdhui] qui
 * ramène au jour courant (null aujourd'hui). [piste] : la piste de 6h à minuit, faite pour situer les prises « si besoin »,
 * n'est tracée que si le traitement a une prescription « si besoin », ou si une prise du jour y a son repère ([reperes]). [maintenant] : la place de l'heure actuelle sur cette
 * piste, de 0 à 1 (null un jour passé ou sans piste). [delai] : sur la piste d'aujourd'hui, le délai du seul médicament « si
 * besoin » du traitement, null sans délai saisi ou s'il finit avant 6h. [rangees] : aujourd'hui, à la place de la piste et de ses
 * repères, une rangée par médicament « si besoin » dès qu'il y en a plusieurs au traitement ; de minuit à 6h, que la piste ne
 * montre pas, même pour un seul.
 */
data class FriseEtat(
    val moments: List<MomentFrise>,
    val jour: LocalDate,
    val passe: Boolean,
    val titre: String?,
    val precedent: String?,
    val aujourdhui: String?,
    val piste: Boolean,
    val maintenant: Float?,
    val reperes: List<RepereSiBesoin>,
    val delai: DelaiSurLaPiste?,
    val rangees: RangeesDelais?,
)

/**
 * Le [jour] choisi pour la frise, et le jour où il a été choisi ([choisiLe]) : passé minuit, le choix ne tient plus et la
 * frise revient à aujourd'hui, au lieu de glisser d'un jour.
 */
data class JourFrise(val jour: LocalDate, val choisiLe: LocalDate)

/** Le jour que montre la frise : celui [choisi] aujourd'hui, sinon aujourd'hui. */
private fun jourAffiche(choisi: JourFrise?, maintenant: LocalDateTime): LocalDate =
    choisi?.takeIf { it.choisiLe == maintenant.date && it.jour < maintenant.date }?.jour ?: maintenant.date

/**
 * Le jour où mène le lien « Hier » ou « Jour précédent » depuis le jour [choisi] : celui d'avant, s'il a au moins une prise
 * encore modifiable ([Prises.aUnePriseModifiableLe]) ; sinon le lien n'est pas affiché et le choix ne change pas.
 */
fun jourPrecedent(prises: Prises, choisi: JourFrise?, maintenant: LocalDateTime): JourFrise? {
    val avant = jourAffiche(choisi, maintenant).minus(UN_JOUR)
    return if (prises.aUnePriseModifiableLe(avant, maintenant)) JourFrise(avant, maintenant.date) else choisi
}

private val UN_JOUR = DatePeriod(days = 1)

/**
 * Construit l'état de l'écran Aujourd'hui : la prise à afficher ([Prises.aAfficher]) et la frise ; null s'il n'y a rien à
 * afficher : aucune prise aujourd'hui, ni prescription « si besoin », ni prise « si besoin » encore modifiable.
 * [ordonnances] : toutes, archivées comprises, pour relire le libellé d'une prescription sortie du traitement.
 * [produits] : le produit que chaque prise décompte pour une prescription ([produitDecompte]).
 * [decochees] : par prise, les prescriptions décochées avant de la noter, rangées par prise pour qu'une prescription décochée au midi ne le reste pas quand l'écran passe au soir.
 * [choisie] : la prise touchée dans la frise, affichée tant qu'elle attend. [jourFrise] : le jour choisi pour la frise,
 * aujourd'hui s'il est null ou choisi avant minuit.
 */
fun accueilEtat(
    prises: Prises,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    decochees: Map<PriseId, Set<LigneId>>,
    maintenant: LocalDateTime,
    choisie: PriseId? = null,
    jourFrise: JourFrise? = null,
): AccueilEtat? {
    val prise = prises.aAfficher(maintenant, choisie)
    val duJour = prises.du(maintenant.date)
    val siBesoin = ordonnances.siBesoin.isNotEmpty()
    if (prise == null && duJour.isEmpty() && !siBesoin && prises.declarees.none { it.estModifiable(maintenant) }) return null
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    return AccueilEtat(
        date = dateCourte(maintenant.date),
        resume = resume(duJour.count { it.enAttente(maintenant) }, duJour.size),
        prise = prise?.let { priseAffichee(prises, it, lignes, produits, decochees, maintenant, choisie) },
        frise = frise(prises, prise?.id, jourAffiche(jourFrise, maintenant), ordonnances, lignes, maintenant),
        annonce = annonce(prises.aAnnoncer),
        siBesoin = siBesoin,
    )
}

private fun priseAffichee(
    prises: Prises,
    prise: Prise,
    lignes: Map<LigneId, LigneOrdonnance>,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    decochees: Map<PriseId, Set<LigneId>>,
    maintenant: LocalDateTime,
    choisie: PriseId?,
): PriseAffichee {
    val nonPrises = if (prise.estReglee) prise.nonPrises else decochees[prise.id].orEmpty()
    val nbPris = prise.prescriptions.count { it.ligne !in nonPrises }
    val allure = allure(prise, nonPrises, maintenant)
    return PriseAffichee(
        id = prise.id,
        moment = prise.moment.libelle,
        heure = heure(prise.heurePrevue),
        etiquette = allure.etiquette,
        avantLHeure = prise.id == choisie && !prise.estArrivee(maintenant),
        puis = prises.suivanteEnAttente(prise.id, maintenant)?.let { Puis(it.id, "${it.moment.libelle} ${heure(it.heurePrevue)}") },
        tuiles = tuiles(prise, nonPrises, lignes, produits),
        descriptionTuiles = "Médicaments ${prise.moment.duMoment}",
        pastille = allure.pastille,
        humeur = allure.humeur,
        libellePastille = allure.libellePastille,
        descriptionPastille = "Maintenir pour ${if (nbPris == 0) "sauter" else "noter"} la prise ${prise.moment.duMoment}",
    )
}

/** Les tuiles de la [prise], décochées pour les prescriptions [nonPrises] : sur l'accueil et dans la feuille « Modifier ». */
internal fun tuiles(
    prise: Prise,
    nonPrises: Set<LigneId>,
    lignes: Map<LigneId, LigneOrdonnance>,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
): List<TuileEtat> = prise.prescriptions.map { pp ->
    val ligne = lignes[pp.ligne]
    tuile(pp.ligne, ligne, pp.dose, pp.ligne !in nonPrises, ligne?.let { produits(prise.id, it) })
}

/** La tuile de la prescription [id], pour cette [dose] à sortir de la boîte du [produit]. */
internal fun tuile(id: LigneId, ligne: LigneOrdonnance?, dose: Quantite, cochee: Boolean, produit: ProduitDecompte?): TuileEtat {
    val unite = ligne?.unite ?: UniteLigne.AUTRE
    val silhouette = produit?.aspect?.silhouette ?: silhouetteDe(unite)
    val aSortir = doseASortir(dose, unite, produit)
    return TuileEtat(
        id = id,
        nom = ligne?.libelle.orEmpty(),
        quantite = aSortir.texte,
        silhouette = silhouette,
        aspect = produit?.aspect,
        dessin = dessinDose(aSortir.dose, silhouette),
        cochee = cochee,
    )
}

/**
 * Ce qu'il faut sortir de la boîte : la [dose], en unités du produit, et son [texte], « 1 comprimé », ou « ½ comprimé de
 * Ramipril 10 mg » quand la boîte est d'un [autreDosage] que la prescription.
 */
internal data class DoseASortir(val dose: Quantite, val texte: String, val autreDosage: Boolean)

/** La [dose] d'une prescription en [unite] de ligne, une fois sortie de la boîte du [produit] ; null sans boîte en stock. */
internal fun doseASortir(dose: Quantite, unite: UniteLigne, produit: ProduitDecompte?): DoseASortir {
    if (produit == null || produit.ratio == Quantite.unites(1)) return DoseASortir(dose, quantite(dose, unite), autreDosage = false)
    val enUnites = doseEnUnitesDeProduit(dose, produit.ratio)
    return DoseASortir(enUnites, "${quantite(enUnites, produit.unite)} ${deNom(produit.nom)}", autreDosage = true)
}

/** La frise du [jour] : aujourd'hui, ou un jour passé. */
private fun frise(
    prises: Prises,
    affichee: PriseId?,
    jour: LocalDate,
    ordonnances: Ordonnances,
    lignes: Map<LigneId, LigneOrdonnance>,
    maintenant: LocalDateTime,
): FriseEtat {
    val siBesoin = ordonnances.siBesoin
    val passe = jour != maintenant.date
    val hier = jour == maintenant.date.minus(UN_JOUR)
    val rangees = if (passe || siBesoin.isEmpty() || (siBesoin.size == 1 && maintenant.time >= DEBUT_PISTE)) null
    else rangeesDelais(siBesoin, prises, ordonnances, maintenant)
    val reperes = if (rangees != null) emptyList() else prises.declareesLe(jour).map { p ->
        RepereSiBesoin(p.id, heure(p.heureReelle.time), placeSurLaPiste(p.heureReelle.time), lignes[p.ligne]?.libelle.orEmpty(), figee = !p.estModifiable(maintenant))
    }
    val piste = rangees == null && (siBesoin.isNotEmpty() || reperes.isNotEmpty())
    return FriseEtat(
        moments = prises.du(jour).map { p -> momentFrise(p, p.id == affichee, lignes, maintenant) },
        jour = jour,
        passe = passe,
        titre = when {
            !passe -> null
            hier -> "hier, ${jourDeLaSemaine(jour)} ${jour.day}"
            else -> "${jourDeLaSemaine(jour)} ${jour.day}"
        },
        precedent = if (!prises.aUnePriseModifiableLe(jour.minus(UN_JOUR), maintenant)) null else if (passe) "Jour précédent" else "Hier",
        aujourdhui = if (passe) "Aujourd'hui" else null,
        piste = piste,
        maintenant = if (passe || !piste) null else placeSurLaPiste(maintenant.time),
        reperes = reperes,
        delai = siBesoin.singleOrNull()?.takeIf { !passe && rangees == null }?.let { delaiSurLaPiste(it, prises.situation(it, ordonnances), maintenant) },
        rangees = rangees,
    )
}

/** La piste de la frise commence à 6h. */
private val DEBUT_PISTE = LocalTime(6, 0)
private val DEBUT_PISTE_MIN = DEBUT_PISTE.hour * 60

/** De 0 à 6h, et avant, à 1 à minuit. */
internal fun placeSurLaPiste(t: LocalTime): Float =
    ((t.hour * 60 + t.minute - DEBUT_PISTE_MIN).toFloat() / (24 * 60 - DEBUT_PISTE_MIN)).coerceIn(0f, 1f)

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
            etiquette = when {
                !prise.estArrivee(maintenant) -> Etiquette.Avance("dans ${duree(prise.minutesAvant(maintenant), espace = true)}")
                retard > 0 -> Etiquette.Retard("+${duree(retard, espace = false)}")
                else -> Etiquette.Aucune
            },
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
    val detail = when (p.statut(maintenant)) {
        StatutPrise.EFFECTUEE -> reelle!!
        StatutPrise.EFFECTUEE_EN_PARTIE -> "$reelle, sans ${p.nonPrises.joinToString(", ") { lignes[it]?.libelle.orEmpty() }}"
        StatutPrise.SAUTEE -> "sautée"
        StatutPrise.MANQUEE -> "manquée"
        StatutPrise.EN_RETARD -> "+${duree(p.retardMinutes(maintenant), espace = false)}"
        StatutPrise.A_VENIR -> if (p.estArrivee(maintenant)) "à l'heure" else "à venir"
    }
    val figee = !p.estModifiable(maintenant)
    return MomentFrise(
        nom = p.moment.libelle,
        heure = heure(p.heurePrevue),
        detail = if (figee) "figée" else detail,
        rond = rondFrise(p, maintenant),
        affichee = affichee,
        prise = p.id,
        choisissable = p.enAttente(maintenant),
        figee = figee,
    )
}

/** Le rond d'une prise, dans la frise et en tête de la feuille « Modifier ». */
internal fun rondFrise(p: Prise, maintenant: LocalDateTime): RondFrise = when (p.statut(maintenant)) {
    StatutPrise.EFFECTUEE -> RondFrise.EFFECTUEE
    StatutPrise.EFFECTUEE_EN_PARTIE -> RondFrise.EN_PARTIE
    StatutPrise.SAUTEE -> RondFrise.SAUTEE
    StatutPrise.MANQUEE -> RondFrise.MANQUEE
    StatutPrise.EN_RETARD -> RondFrise.MAINTENANT
    StatutPrise.A_VENIR -> if (p.estArrivee(maintenant)) RondFrise.MAINTENANT else RondFrise.A_VENIR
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

/** Après avoir noté ensemble des [prises] « si besoin » : « Doliprane 1000 mg et Spasfon 80 mg pris à 16h40 ». */
fun messageConfirmation(prises: List<PriseDeclaree>, ordonnances: Ordonnances): String {
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    val noms = prises.map { lignes[it.ligne]?.libelle.orEmpty() }
    val ensemble = if (noms.size < 2) noms.joinToString() else noms.dropLast(1).joinToString(", ") + " et " + noms.last()
    return "$ensemble pris à ${heure(prises.first().heureReelle.time)}"
}

/**
 * Une durée en minutes : « 45 min », puis avec [espace] « 2 h », « 4 h 30 », « 1 h 05 » (le temps qui reste avant
 * l'heure), sans espace « 2h00 », « 1h05 » (le retard, serré comme une heure).
 */
internal fun duree(minutes: Int, espace: Boolean): String {
    if (minutes < 60) return "$minutes min"
    val h = minutes / 60
    val m = (minutes % 60).toString().padStart(2, '0')
    return if (espace) "$h h" + if (minutes % 60 == 0) "" else " $m" else "${h}h$m"
}

private fun annonce(rattrapees: Int) = when (rattrapees) {
    0 -> null
    1 -> "1 prise manquée pendant que le téléphone était éteint"
    else -> "$rattrapees prises manquées pendant que le téléphone était éteint"
}

private fun resume(restantes: Int, total: Int) = when {
    total == 0 -> "Rien de prévu aujourd'hui"
    restantes == 0 -> "Plus rien à faire aujourd'hui"
    restantes == 1 -> "1 prise sur $total à faire"
    else -> "$restantes prises sur $total à faire"
}

/** « 1 comprimé », « ½ comprimé », « 2 gélules », « 5 ml » ; « ×2 » pour une unité « autre ». */
internal fun quantite(dose: Quantite, unite: UniteLigne): String =
    if (unite == UniteLigne.AUTRE) "×${dose.affichage()}" else quantiteUnite(dose, unite)
