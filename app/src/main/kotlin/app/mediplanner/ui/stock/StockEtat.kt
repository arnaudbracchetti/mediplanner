package app.mediplanner.ui.stock

import app.mediplanner.core.Affectation
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.uniteDepuisForme
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.ui.boites
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.uniteAuPluriel
import kotlinx.datetime.LocalDate

/**
 * L'onglet Stock, déjà mis en mots : la ligne de contexte et une carte par prescription du traitement.
 * [vide] : le message qui remplace les cartes quand il n'y a aucune prescription ; null sinon.
 */
data class OngletStockEtat(val contexte: String, val cartes: List<CarteStock>, val vide: String?)

/**
 * La carte d'une prescription : son libellé, sa [couverture] en gros avec son [unite] (jours, ou unités pour un « si besoin »),
 * et le [detail] : médecin, stock en unités de la prescription.
 */
data class CarteStock(val ligne: LigneId, val libelle: String, val couverture: String, val unite: String, val detail: String)

/**
 * L'onglet Stock, une carte par prescription du traitement, la moins couverte d'abord ; les « si besoin », sans couverture,
 * viennent en dernier. Jamais le mot « ligne » à l'écran : on affiche le libellé et le médecin.
 */
fun ongletStock(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate): OngletStockEtat {
    val medecins = ordonnances.liste.filter { it.statut == StatutOrdonnance.ACTIVE }
        .flatMap { o -> o.lignes.map { it.id to o.prescripteur } }.toMap()
    val cartes = ordonnances.traitement
        .map { it to stock.couverture(it) }
        .sortedBy { (_, couverture) -> couverture ?: Int.MAX_VALUE }
        .map { (ligne, couverture) -> carte(ligne, couverture, stock, medecins.getValue(ligne.id)) }
    val vide = "Aucune ordonnance active : ajoute d'abord tes ordonnances, puis entre tes boîtes.".takeIf { cartes.isEmpty() }
    return OngletStockEtat(dateCourte(aujourdhui), cartes, vide)
}

private fun carte(ligne: LigneOrdonnance, couverture: Int?, stock: Stock, medecin: String): CarteStock {
    val quantite = stock.stockLigne(ligne.id)
    val sansBoite = stock.boitesEnStock(ligne.id).isEmpty()
    val contenu = if (sansBoite) "aucune boîte" else quantiteUnite(quantite, ligne.unite)
    return if (couverture == null) {
        val unite = quantiteUnite(quantite, ligne.unite).substringAfter(' ')
        val detail = listOfNotNull(medecin, "si besoin", "aucune boîte".takeIf { sansBoite }).joinToString(" · ")
        CarteStock(ligne.id, ligne.libelle, quantite.affichage(), unite, detail)
    } else {
        CarteStock(ligne.id, ligne.libelle, "$couverture", if (couverture > 1) "jours" else "jour", "$medecin · $contenu")
    }
}

/** Le récapitulatif d'une entrée de boîtes, déjà mis en mots. */
data class RecapEntreeEtat(val titre: String, val rangees: List<RangeeRecap>, val bouton: String, val boutonActif: Boolean)

/** Les gestes d'une rangée du récapitulatif, avec leur texte. */
enum class ActionRangee(val libelle: String) {
    CHANGER("Changer de prescription"),
    RATTACHER("Rattacher à une prescription"),
    RETIRER("Retirer"),
}

/**
 * La phrase du ratio d'un rattachement à la main : « [avant] [valeur] [apres] », soit « 1 comprimé de Ramipril 10 mg = [2]
 * comprimé(s) de Ramipril 5 mg ». [valeur] est le champ ; [aRemplir] : il est vide ou nul et bloque « Entrer en stock ».
 */
data class PhraseRatio(val avant: String, val valeur: String, val apres: String, val aRemplir: Boolean)

/** Une prescription qu'on peut choisir pour une rangée : son libellé et son ordonnance (« Dr Martin · ordonnance du 2 nov. 2026 »). */
data class OptionPrescription(val ligne: LigneId, val libelle: String, val ordonnance: String)

/**
 * Une rangée du récapitulatif : le nom du produit, « ×N », la prescription, et le champ des unités par boîte ([unites], vide
 * quand la base ne les donne pas) suivi de [uniteParBoite]. [aRemplir] : le champ est vide et bloque « Entrer en stock » (PRO-7).
 * [ratio] : la phrase d'un rattachement à la main. [choix] : les prescriptions d'une rangée « à choisir ». [message] : ce qu'il
 * faut faire d'une boîte qui n'est sur aucune ordonnance.
 */
data class RangeeRecap(
    val produit: String,
    val fois: String,
    val prescription: String,
    val unites: String,
    val uniteParBoite: String,
    val aRemplir: Boolean = false,
    val ratio: PhraseRatio? = null,
    val choix: List<OptionPrescription> = emptyList(),
    val actions: List<ActionRangee> = emptyList(),
    val message: String? = null,
)

/**
 * Le récapitulatif d'une entrée. [ratiosTapes] : le texte tapé dans le champ du ratio, par CIP13, gardé tel quel pendant la
 * frappe (« 1, ») ; à défaut, le ratio de la rangée.
 */
fun recapitulatifEntree(brouillon: BrouillonEntree, ordonnances: Ordonnances, ratiosTapes: Map<String, String> = emptyMap()): RecapEntreeEtat {
    val lignes = ordonnances.liste.flatMap { o -> o.lignes.map { it.id to (it to o) } }.toMap()
    val rangees = brouillon.rangees.map { r ->
        val choisie = r.ligne?.let { lignes.getValue(it) }
        val pour = choisie?.let { (ligne, o) -> "${ligne.libelle} · ${o.prescripteur}" }
        val a = r.affectation
        RangeeRecap(
            produit = r.produit.nom,
            fois = "×${r.nombre}",
            prescription = when (a) {
                is Affectation.Generique -> "Générique de $pour"
                is Affectation.Memorisee, is Affectation.Manuelle -> "pour $pour"
                is Affectation.AChoisir -> "Prescription à choisir"
                is Affectation.Aucune -> "Aucune prescription de tes ordonnances actives"
            },
            unites = r.unitesParBoite?.toString().orEmpty(),
            uniteParBoite = "${choisie?.let { uniteAuPluriel(it.first.unite) } ?: "unités"} par boîte",
            aRemplir = r.unitesARemplir,
            ratio = (a as? Affectation.Manuelle)?.let { m ->
                val ligne = lignes.getValue(m.ligne).first
                PhraseRatio(
                    avant = "1 ${(uniteDepuisForme(r.produit.conditionnement) ?: ligne.unite).libelle} de ${r.produit.nom} =",
                    valeur = ratiosTapes[r.produit.cip13] ?: m.ratio?.let(::decimal).orEmpty(),
                    apres = "${unitesIndefinies(ligne.unite)} de ${ligne.libelle}",
                    aRemplir = r.ratioARemplir,
                )
            },
            choix = (a as? Affectation.AChoisir)?.candidates.orEmpty().map { option(lignes.getValue(it).first, lignes.getValue(it).second) },
            actions = when (a) {
                is Affectation.Generique, is Affectation.Manuelle -> listOf(ActionRangee.CHANGER)
                is Affectation.Aucune -> listOfNotNull(ActionRangee.RATTACHER.takeIf { ordonnances.traitement.isNotEmpty() }, ActionRangee.RETIRER)
                else -> emptyList()
            },
            message = "${r.produit.nom} n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance."
                .takeIf { a is Affectation.Aucune && !a.prescriptionProbable },
        )
    }
    val titre = if (brouillon.nombreDeBoites == 0) "Aucune boîte" else boites(brouillon.nombreDeBoites) + " à entrer"
    return RecapEntreeEtat(titre, rangees, "Entrer en stock", brouillon.peutValider)
}

/** « comprimé(s) » : l'unité d'une valeur qu'on ne connaît pas encore. */
private fun unitesIndefinies(unite: UniteLigne) = if (unite == UniteLigne.ML || unite == UniteLigne.AUTRE) unite.libelle else "${unite.libelle}(s)"

/** Un ratio écrit pour le champ : « 2 », « 0,5 », « 1,25 », sans fraction. */
internal fun decimal(q: Quantite): String {
    val entier = q.milliemes / 1000
    val reste = q.milliemes % 1000
    return if (reste == 0L) "$entier" else "$entier," + reste.toString().padStart(3, '0').trimEnd('0')
}

private fun option(ligne: LigneOrdonnance, o: Ordonnance) =
    OptionPrescription(ligne.id, ligne.libelle, "${o.prescripteur} · ordonnance du ${dateAvecAnnee(o.date)}")

/** La feuille « Pour quelle prescription est cette boîte ? » : les prescriptions probables, puis les autres. */
data class FeuilleRattachementEtat(val titre: String, val produit: String, val probables: List<OptionPrescription>, val autres: List<OptionPrescription>)

fun feuilleRattachement(produit: Produit, prescriptions: List<PrescriptionARattacher>): FeuilleRattachementEtat {
    val (probables, autres) = prescriptions.partition { it.probable }
    return FeuilleRattachementEtat(
        "Pour quelle prescription est cette boîte ?",
        produit.nom,
        probables.map { option(it.ligne, it.ordonnance) },
        autres.map { option(it.ligne, it.ordonnance) },
    )
}

/** « 3 boîtes entrées », après « Entrer en stock ». */
fun confirmationEntree(nombre: Int): String = boites(nombre, "entrée")

/** Le bandeau qui suit chaque code lu pendant la rafale. Une boîte qui attend un geste au récapitulatif le dit. */
fun bandeauScan(lecture: LectureBoite): String = when (lecture) {
    is LectureBoite.Ajoutee -> when (val a = lecture.rangee?.affectation) {
        is Affectation.AChoisir -> "${lecture.produit.nom} ajouté : prescription à choisir"
        is Affectation.Aucune ->
            if (a.prescriptionProbable) "${lecture.produit.nom} ajouté : à rattacher à une prescription"
            else "${lecture.produit.nom} n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance"
        else -> "${lecture.produit.nom} ajouté"
    }
    LectureBoite.NonReconnue -> "Code non reconnu"
    LectureBoite.Inconnue -> "Ce médicament n'est pas dans la base : il ne peut pas encore entrer ici"
}

/** Une vibration courte quand une boîte est prise en compte, pour le savoir sans regarder l'écran. */
fun vibre(lecture: LectureBoite): Boolean = lecture is LectureBoite.Ajoutee

/**
 * Le scanner lit le même code à chaque image tant que la boîte reste devant l'appareil photo : un code ne compte de nouveau
 * qu'après [delaiMs] sans l'avoir vu. Un autre code passe tout de suite. Le contrôle du double scan par numéro de série
 * viendra avec le Data Matrix complet.
 */
class FiltreLectures(private val delaiMs: Long = 1500) {
    private var dernier: String? = null
    private var vuA = 0L

    fun nouveau(texte: String, maintenantMs: Long): Boolean {
        val nouveau = texte != dernier || maintenantMs - vuA >= delaiMs
        dernier = texte
        vuA = maintenantMs
        return nouveau
    }
}
