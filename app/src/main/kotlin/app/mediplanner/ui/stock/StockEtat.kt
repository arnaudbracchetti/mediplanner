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
import app.mediplanner.core.Stock
import app.mediplanner.core.DelaiAlerteValidite
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.SituationStock
import app.mediplanner.core.alerteFinDeValidite
import app.mediplanner.core.situations
import app.mediplanner.ui.seuilTexte
import app.mediplanner.ui.boites
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.jours
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.uniteAuPluriel
import kotlinx.datetime.LocalDate

/**
 * L'onglet Stock, déjà mis en mots : la ligne de contexte (date, [bientotEpuises]), le bandeau [alerte] des prescriptions en
 * stock bas, puis [reste] sous [titreReste]. [vide] : le message qui remplace les cartes quand il n'y a aucune prescription.
 */
data class OngletStockEtat(
    val contexte: String,
    val bientotEpuises: String?,
    val alerte: BandeauStockBas?,
    val reste: List<CarteStock>,
    val vide: String?,
    val titreReste: String = "Le reste du traitement",
)

/** Le bandeau orange « Bientôt épuisés, sous 7 jours » : les prescriptions en stock bas, la moins couverte d'abord. */
data class BandeauStockBas(val titre: String, val precision: String, val cartes: List<CarteStock>)

/**
 * La jauge d'une carte, en fractions de sa largeur : [remplissage] de 0 à 1, [seuil] la place du pointillé (null : pas de
 * pointillé), [bas] orange au lieu de menthe.
 */
data class Jauge(val remplissage: Float, val seuil: Float?, val bas: Boolean)

/**
 * La carte d'une prescription : son libellé, sa [couverture] en gros avec son [unite] (jours, ou unités pour un « si besoin »),
 * le [detail] (médecin, stock en unités de la prescription), sa [jauge] et ses [mentions] quand elle est en stock bas.
 */
data class CarteStock(
    val ligne: LigneId,
    val libelle: String,
    val couverture: String,
    val unite: String,
    val detail: String,
    val jauge: Jauge,
    val mentions: List<MentionStock> = emptyList(),
)

/** Les mentions d'une prescription en stock bas, avec leur texte. */
enum class MentionStock(val libelle: String) {
    AUCUNE_BOITE("aucune boîte"),
    STOCK_BAS("stock bas"),
    ORDONNANCE_EXPIREE("ordonnance expirée"),
}

/** La jauge est pleine à 30 jours, le plus haut seuil réglable ; le pointillé du seuil tombe au même endroit pour un « si besoin ». */
private val JOURS_JAUGE = SeuilCouverture.BORNES.last

/**
 * L'onglet Stock [aujourdhui] avec le [seuil] réglé : les prescriptions en stock bas dans le bandeau, puis les autres, chaque
 * groupe la moins couverte d'abord, les « si besoin » en dernier. Jamais le mot « ligne » à l'écran : le libellé et le médecin.
 */
fun ongletStock(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate, seuil: SeuilCouverture): OngletStockEtat {
    val (basses, autres) = stock.situations(ordonnances, aujourdhui, seuil)
        .sortedBy { it.couverture ?: Int.MAX_VALUE }
        .partition { it.enStockBas }
    val carte = { s: SituationStock -> carte(s, ordonnances, aujourdhui, seuil) }
    val n = basses.size
    return OngletStockEtat(
        contexte = dateCourte(aujourdhui),
        bientotEpuises = "$n bientôt épuisé${if (n > 1) "s" else ""}".takeIf { n > 0 },
        alerte = BandeauStockBas("Bientôt épuisés", "sous ${seuil.jours} jours", basses.map(carte)).takeIf { n > 0 },
        reste = autres.map(carte),
        vide = "Aucune ordonnance active : ajoute d'abord tes ordonnances, puis entre tes boîtes.".takeIf { basses.isEmpty() && autres.isEmpty() },
    )
}

/** Le compteur de l'onglet Stock dans la barre du bas. */
fun prescriptionsEnStockBas(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate, seuil: SeuilCouverture): Int =
    stock.situations(ordonnances, aujourdhui, seuil).count { it.enStockBas }

private fun carte(s: SituationStock, ordonnances: Ordonnances, aujourdhui: LocalDate, seuil: SeuilCouverture): CarteStock {
    val l = s.ligne
    val medecin = s.ordonnance.prescripteur
    val mentions = mentions(s, ordonnances, aujourdhui)
    // « aucune boîte » n'est écrit qu'une fois : dans les mentions quand il y en a
    val aucuneBoite = MentionStock.AUCUNE_BOITE.libelle.takeIf { s.sansBoite && !s.enStockBas }
    val couverture = s.couverture
    if (couverture == null) {
        val unite = quantiteUnite(s.stock, l.unite).substringAfter(' ')
        val detail = listOfNotNull(medecin, "si besoin", l.seuilMinimum?.let { "seuil " + seuilTexte(it, l.unite) }, aucuneBoite).joinToString(" · ")
        return CarteStock(l.id, l.libelle, s.stock.affichage(), unite, detail, jaugeSiBesoin(s, seuil), mentions)
    }
    val detail = listOfNotNull(medecin, if (s.sansBoite) null else quantiteUnite(s.stock, l.unite), aucuneBoite).joinToString(" · ")
    val jauge = Jauge(minOf(1f, couverture.toFloat() / JOURS_JAUGE), checkNotNull(s.seuilJours).toFloat() / JOURS_JAUGE, s.enStockBas)
    return CarteStock(l.id, l.libelle, "$couverture", jours(couverture).substringAfter(' '), detail, jauge, mentions)
}

/** Les mentions d'une prescription en stock bas : « aucune boîte » ou « stock bas », puis « ordonnance expirée ». */
internal fun mentions(s: SituationStock, ordonnances: Ordonnances, aujourdhui: LocalDate): List<MentionStock> {
    if (!s.enStockBas) return emptyList()
    val expiree = ordonnances.alerteFinDeValidite(s.ordonnance.id, aujourdhui, DelaiAlerteValidite.PAR_DEFAUT)?.expiree == true
    return listOfNotNull(if (s.sansBoite) MentionStock.AUCUNE_BOITE else MentionStock.STOCK_BAS, MentionStock.ORDONNANCE_EXPIREE.takeIf { expiree })
}

/** En unités : pleine à seuil minimum × 30 / seuil de couverture ; sans seuil minimum, pleine à deux boîtes et sans pointillé. */
private fun jaugeSiBesoin(s: SituationStock, seuil: SeuilCouverture): Jauge {
    val avecSeuil = s.ligne.seuilMinimum != null
    val plein = if (avecSeuil) s.seuilMinimum?.let { it.milliemes.toFloat() * JOURS_JAUGE / seuil.jours } else s.unitesParBoite?.let { it.milliemes * 2f }
    val remplissage = if (plein == null || plein == 0f) 0f else minOf(1f, s.stock.milliemes / plein)
    return Jauge(remplissage, (seuil.jours.toFloat() / JOURS_JAUGE).takeIf { avecSeuil }, s.enStockBas)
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
                phraseRatio(r.produit, lignes.getValue(m.ligne).first, ratiosTapes[r.produit.cip13] ?: m.ratio?.let(::decimal).orEmpty(), r.ratioARemplir)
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

/** « 1 comprimé de Ramipril 10 mg = [valeur] comprimé(s) de Ramipril 5 mg », pour ce [produit] et cette [ligne]. */
internal fun phraseRatio(produit: Produit, ligne: LigneOrdonnance, valeur: String, aRemplir: Boolean) = PhraseRatio(
    avant = "1 ${(uniteDepuisForme(produit.conditionnement) ?: ligne.unite).libelle} de ${produit.nom} =",
    valeur = valeur,
    apres = "${unitesIndefinies(ligne.unite)} de ${ligne.libelle}",
    aRemplir = aRemplir,
)

/** « comprimé(s) » : l'unité d'une valeur qu'on ne connaît pas encore. */
private fun unitesIndefinies(unite: UniteLigne) = if (unite == UniteLigne.ML || unite == UniteLigne.AUTRE) unite.libelle else "${unite.libelle}(s)"

/** Un ratio ou une quantité écrits pour le champ : « 2 », « 0,5 », « 12,5 », sans fraction. */
internal fun decimal(q: Quantite): String {
    val entier = q.milliemes / 1000
    val reste = q.milliemes % 1000
    return if (reste == 0L) "$entier" else "$entier," + reste.toString().padStart(3, '0').trimEnd('0')
}

internal fun option(ligne: LigneOrdonnance, o: Ordonnance) =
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
