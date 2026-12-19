package app.mediplanner.ui.stock

import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.ui.boites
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

/**
 * Une rangée du récapitulatif : le nom du produit, « ×N », la prescription, et le champ des unités par boîte ([unites], vide
 * quand la base ne les donne pas) suivi de [uniteParBoite]. [aRemplir] : le champ est vide et bloque « Entrer en stock » (PRO-7).
 */
data class RangeeRecap(
    val produit: String,
    val fois: String,
    val prescription: String,
    val unites: String,
    val uniteParBoite: String,
    val aRemplir: Boolean = false,
)

fun recapitulatifEntree(brouillon: BrouillonEntree, ordonnances: Ordonnances): RecapEntreeEtat {
    val lignes = ordonnances.liste.flatMap { o -> o.lignes.map { it.id to (it to o.prescripteur) } }.toMap()
    val rangees = brouillon.rangees.map { r ->
        val (ligne, medecin) = lignes.getValue(r.ligne)
        RangeeRecap(
            produit = r.produit.nom,
            fois = "×${r.nombre}",
            prescription = "pour ${ligne.libelle} · $medecin",
            unites = r.unitesParBoite?.toString().orEmpty(),
            uniteParBoite = "${uniteAuPluriel(ligne.unite)} par boîte",
            aRemplir = !r.complete,
        )
    }
    val titre = if (brouillon.nombreDeBoites == 0) "Aucune boîte" else boites(brouillon.nombreDeBoites) + " à entrer"
    return RecapEntreeEtat(titre, rangees, "Entrer en stock", brouillon.peutValider)
}

/** « 3 boîtes entrées », après « Entrer en stock ». */
fun confirmationEntree(nombre: Int): String = boites(nombre, "entrée")

/** Le bandeau qui suit chaque code lu pendant la rafale. Une boîte qui n'entre pas dit pourquoi. */
fun bandeauScan(lecture: LectureBoite): String = when (lecture) {
    is LectureBoite.Ajoutee -> "${lecture.produit.nom} ajouté"
    LectureBoite.NonReconnue -> "Code non reconnu"
    is LectureBoite.SansPrescription -> "${lecture.produit?.nom ?: "Ce médicament"} n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance"
    is LectureBoite.PlusieursPrescriptions -> "${lecture.produit.nom} est sur plusieurs ordonnances : pas encore possible ici"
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
