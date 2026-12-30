package app.mediplanner.ui.stock

import app.mediplanner.core.Affectation
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.LectureBoite
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.Rangee
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.uniteDepuisForme
import app.mediplanner.core.OrdonnanceId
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
import app.mediplanner.ui.jourEtMois
import app.mediplanner.ui.jours
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.uniteAuPluriel
import kotlinx.datetime.LocalDate

/**
 * L'onglet Stock, déjà mis en mots : la ligne de contexte (la date), la [legende] des cartes sous le titre, le bandeau [alerte]
 * des prescriptions en stock bas, puis [reste] sous [titreReste]. [vide] : le message qui remplace les cartes quand il n'y a
 * aucune prescription.
 */
data class OngletStockEtat(
    val contexte: String,
    val legende: String?,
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
    /** Le dessin de la boîte décomptée, ou la silhouette en pointillé d'un produit en stock sans aspect ; null sans boîte. */
    val dessin: DessinPrescription? = null,
)

/** Les mentions d'une prescription en stock bas, avec leur texte. */
enum class MentionStock(val libelle: String) {
    AUCUNE_BOITE("aucune boîte"),
    STOCK_BAS("stock bas"),
    ORDONNANCE_EXPIREE("ordonnance expirée"),
}

/**
 * La jauge est pleine à 90 jours, un trimestre, l'horizon le plus long de la liste pharmacie : 56 et 90 jours se distinguent,
 * et le pointillé du seuil reste lisible. Il tombe au même endroit pour un « si besoin ».
 */
private const val JOURS_JAUGE = 90

/**
 * L'onglet Stock [aujourdhui] avec le [seuil] réglé : les prescriptions en stock bas dans le bandeau, puis les autres, chaque
 * groupe la moins couverte d'abord, les « si besoin » en dernier. Jamais le mot « ligne » à l'écran : le libellé et le médecin.
 * [aspects] : le dessin de chaque vignette, en pointillé tant qu'un produit en stock de la prescription n'a pas d'aspect.
 */
fun ongletStock(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate, seuil: SeuilCouverture, aspects: AspectsConnus? = null): OngletStockEtat {
    val (basses, autres) = stock.situations(ordonnances, aujourdhui, seuil)
        .sortedBy { it.couverture ?: Int.MAX_VALUE }
        .partition { it.enStockBas }
    // le médecin ne lève un doute que s'il y en a plusieurs
    val plusieursMedecins = (basses + autres).map { it.ordonnance.prescripteur }.distinct().size > 1
    val carte = { s: SituationStock ->
        carte(s, ordonnances, aujourdhui, seuil, plusieursMedecins).copy(dessin = aspects?.let { dessinCarte(stock, s.ligne, it) })
    }
    val n = basses.size
    return OngletStockEtat(
        contexte = dateCourte(aujourdhui),
        legende = "Jours de traitement restants. Le pointillé marque l'alerte à ${seuil.jours} jours."
            .takeIf { (basses + autres).any { it.couverture != null } },
        alerte = BandeauStockBas("Bientôt épuisés", "moins de ${seuil.jours} jours", basses.map(carte)).takeIf { n > 0 },
        reste = autres.map(carte),
        vide = "Aucune ordonnance en cours : ajoute d'abord tes ordonnances, puis entre tes boîtes.".takeIf { basses.isEmpty() && autres.isEmpty() },
    )
}

/** Le compteur de l'onglet Stock dans la barre du bas. */
fun prescriptionsEnStockBas(ordonnances: Ordonnances, stock: Stock, aujourdhui: LocalDate, seuil: SeuilCouverture): Int =
    stock.situations(ordonnances, aujourdhui, seuil).count { it.enStockBas }

private fun carte(s: SituationStock, ordonnances: Ordonnances, aujourdhui: LocalDate, seuil: SeuilCouverture, avecMedecin: Boolean): CarteStock {
    val l = s.ligne
    val medecin = s.ordonnance.prescripteur.takeIf { avecMedecin }
    val mentions = mentions(s, ordonnances, aujourdhui)
    // « aucune boîte » n'est écrit qu'une fois : dans les mentions quand il y en a
    val aucuneBoite = MentionStock.AUCUNE_BOITE.libelle.takeIf { s.sansBoite && !s.enStockBas }
    val couverture = s.couverture
    if (couverture == null) {
        val unite = quantiteUnite(s.stock, l.unite).substringAfter(' ')
        val detail = listOfNotNull(medecin, "si besoin", l.seuilMinimum?.let { "alerte sous " + seuilTexte(it, l.unite) }, aucuneBoite).joinToString(" · ")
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

/**
 * Le récapitulatif d'une entrée de boîtes, déjà mis en mots ; en tête, [aCommencer] : un bandeau par ordonnance en attente
 * que ses boîtes concernent, tant qu'il n'a pas de réponse.
 */
data class RecapEntreeEtat(
    val titre: String,
    val rangees: List<RangeeRecap>,
    val bouton: String,
    val boutonActif: Boolean,
    val aCommencer: List<BandeauCommencer> = emptyList(),
)

/** « Ces boîtes sont pour l'ordonnance du Dr X, en attente. La commencer ? », avec ses deux réponses. */
data class BandeauCommencer(val ordonnance: OrdonnanceId, val texte: String, val commencer: String, val pasMaintenant: String)

/**
 * Les gestes d'une rangée du récapitulatif, avec leur texte : sous la rangée, ou dans son menu « Corriger ». Le mot « rangée »
 * n'est jamais à l'écran : on parle des boîtes. « Retirer une boîte » enlève la dernière scannée ; sur une rangée d'une seule
 * boîte, c'est le seul retrait offert.
 */
enum class ActionRangee(val libelle: String) {
    CHANGER("Changer de prescription"),
    RATTACHER("Choisir sa prescription"),
    ENTAMEE("Une boîte est déjà entamée"),
    REPARTIR("Partager avec une autre prescription"),
    RETIRER_UNE("Retirer une boîte"),
    RETIRER("Retirer toutes ces boîtes"),
}

/**
 * Le champ d'une boîte entrée entamée : « [avant] [valeur] [apres] », soit « Il en reste [12] comprimés ». [aRemplir] : vide,
 * nul ou plus qu'une boîte pleine, il bloque « Entrer en stock », et [aide] dit quoi faire.
 */
data class ChampRestantes(val avant: String, val valeur: String, val apres: String, val aRemplir: Boolean, val aide: String? = null)

/**
 * Le champ du nom d'un produit que la base ne connaît pas : son [libelle], la [valeur] tapée ; [aRemplir] : vide, il bloque
 * « Entrer en stock », et [aide] dit quoi faire.
 */
data class ChampNom(val libelle: String, val valeur: String, val aRemplir: Boolean, val aide: String? = null)

/** « Répartir » ouvert sur la rangée [index], avec le nombre de boîtes tapé tel quel. */
data class RepartitionOuverte(val index: Int, val texte: String)

/** Le panneau « Répartir » d'une rangée : sa [question], le champ du nombre de boîtes et si le bouton est [permis]. */
data class PanneauRepartition(val question: String, val valeur: String, val permis: Boolean)

/** La feuille qui s'ouvre sur « Entrer des boîtes » quand une entrée a été laissée en cours. */
data class FeuilleRepriseEtat(val titre: String, val reprendre: String, val recommencer: String)

fun feuilleReprise(boites: Int) = FeuilleRepriseEtat("Une entrée est en cours", "Reprendre l'entrée en cours (${boites(boites)})", "Recommencer à zéro")

/** Le nombre de boîtes tapé dans « Répartir » : il en faut au moins une de chaque côté. */
fun nombreAPartager(texte: String, rangee: Rangee): Int? = unitesTapees(texte)?.takeIf { it in 1 until rangee.nombre }

/**
 * La phrase du ratio d'un rattachement à la main : « [avant] [valeur] [apres] », soit « 1 comprimé de Ramipril 10 mg = [2]
 * comprimé(s) de Ramipril 5 mg ». [valeur] est le champ ; [aRemplir] : il est vide ou nul et bloque « Entrer en stock ».
 */
data class PhraseRatio(val avant: String, val valeur: String, val apres: String, val aRemplir: Boolean)

/**
 * Une prescription qu'on peut choisir pour une rangée : son libellé et son ordonnance (« Dr Martin · ordonnance du 2 nov. 2026 »).
 * Dans le récapitulatif, [deja] dit les unités de ce produit qui lui sont déjà affectées, et [choisie] marque le choix fait.
 */
data class OptionPrescription(val ligne: LigneId, val libelle: String, val ordonnance: String, val deja: String? = null, val choisie: Boolean = false)

/**
 * Une rangée du récapitulatif : le nom du produit, « ×N », la prescription, et le champ des unités par boîte ([unites], vide
 * quand la base ne les donne pas) suivi de [uniteParBoite]. [aRemplir] : le champ est vide et bloque « Entrer en stock » (PRO-7).
 * [ratio] : la phrase d'un rattachement à la main. [choix] : les prescriptions d'une rangée « à choisir ». [message] : ce qu'il
 * faut faire d'une boîte qui n'est sur aucune ordonnance. [menu] : les gestes de « Corriger », déplié quand [menuOuvert].
 * [entamee] et [restantes] : la boîte entrée entamée. [repartition] : « Répartir » ouvert sur cette rangée. [remise] : une
 * boîte vidée remise en stock, sur sa prescription d'avant, dont seules les unités restantes se saisissent. [nom] : le champ
 * du nom d'un produit inconnu de la base, que le patient complète.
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
    val menu: List<ActionRangee> = emptyList(),
    val menuOuvert: Boolean = false,
    val entamee: Boolean = false,
    val restantes: ChampRestantes? = null,
    val repartition: PanneauRepartition? = null,
    val remise: Boolean = false,
    val nom: ChampNom? = null,
)

/**
 * Le récapitulatif d'une entrée. [stock] : pour dire, à chaque prescription possible, ce qui lui est déjà affecté du produit.
 * [ratiosTapes] : le texte tapé dans le champ du ratio, par produit et prescription ([cleRatio]), gardé tel quel pendant la frappe (« 1, ») ; à défaut, le
 * ratio de la rangée. [menu] : la rangée dont le menu « Corriger » est déplié ; [repartition] : « Répartir » ouvert.
 */
fun recapitulatifEntree(
    brouillon: BrouillonEntree,
    ordonnances: Ordonnances,
    stock: Stock = Stock(emptyList(), emptyList(), emptyList()),
    ratiosTapes: Map<String, String> = emptyMap(),
    menu: Int? = null,
    repartition: RepartitionOuverte? = null,
): RecapEntreeEtat {
    val lignes = ordonnances.liste.flatMap { o -> o.lignes.map { it.id to (it to o) } }.toMap()
    val rangees = brouillon.rangees.mapIndexed { i, r ->
        val choisie = r.ligne?.let { lignes[it] }
        val pour = choisie?.let { (ligne, o) -> "${ligne.libelle} · ${o.prescripteur}" }
        val a = r.affectation
        val possibles = (a as? Affectation.AChoisir)?.candidates ?: r.candidates
        val unite = choisie?.let { uniteAuPluriel(it.first.unite) } ?: "unités"
        RangeeRecap(
            produit = if (r.aCompleter) "Produit inconnu" else r.produit.nom,
            fois = "×${r.nombre}",
            prescription = when (a) {
                is Affectation.Generique -> "Générique de $pour"
                is Affectation.Memorisee, is Affectation.Manuelle -> "pour $pour"
                is Affectation.AChoisir -> "Prescription à choisir"
                is Affectation.Aucune -> "Sur aucune de tes ordonnances en cours"
            },
            unites = r.unitesParBoite?.toString().orEmpty(),
            uniteParBoite = "$unite par boîte",
            aRemplir = r.unitesARemplir,
            ratio = (a as? Affectation.Manuelle)?.let { m ->
                lignes[m.ligne]?.let { phraseRatio(r.produit, it.first, ratiosTapes[cleRatio(r.produit.id, m.ligne)] ?: m.ratio?.let(::decimal).orEmpty(), r.ratioARemplir) }
            },
            choix = possibles.mapNotNull { id ->
                val (ligne, o) = lignes[id] ?: return@mapNotNull null
                option(ligne, o).copy(deja = deja(stock, r.produit, ligne), choisie = id == r.ligne)
            },
            actions = if (r.remise != null) {
                emptyList()
            } else if (a is Affectation.Aucune) {
                listOfNotNull(ActionRangee.RATTACHER.takeIf { ordonnances.traitement.isNotEmpty() }, retirer(r))
            } else {
                listOf(ActionRangee.CHANGER)
            },
            // un produit inconnu n'a pas encore de nom à chercher dans les ordonnances : il se rattache
            message = "${r.produit.nom} n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance."
                .takeIf { a is Affectation.Aucune && !a.prescriptionProbable && !r.aCompleter },
            nom = if (!r.aCompleter) null else ChampNom(
                "Nom du produit",
                r.produit.nom,
                aRemplir = r.nomARemplir,
                aide = "Écris le nom imprimé sur la boîte.".takeIf { r.nomARemplir },
            ),
            menu = listOfNotNull(
                ActionRangee.ENTAMEE.takeIf { r.peutEntamer },
                ActionRangee.REPARTIR.takeIf { r.peutRepartir },
                ActionRangee.RETIRER_UNE.takeIf { a !is Affectation.Aucune || r.nombre > 1 },
                ActionRangee.RETIRER.takeIf { a !is Affectation.Aucune && r.nombre > 1 },
            ),
            menuOuvert = menu == i,
            entamee = r.entamee,
            remise = r.remise != null,
            restantes = if (!r.entamee) null else ChampRestantes(
                avant = "Il en reste",
                valeur = r.unitesRestantes?.toString().orEmpty(),
                apres = unite,
                aRemplir = r.restantesARemplir,
                aide = when {
                    !r.restantesARemplir -> null
                    (r.unitesRestantes ?: 0) > (r.unitesParBoite ?: Int.MAX_VALUE) -> "Pas plus de ${r.unitesParBoite} : c'est une boîte pleine."
                    r.remise != null -> "Compte ce qu'il reste dans cette boîte."
                    else -> "Compte ce qu'il reste dans la boîte entamée."
                },
            ),
            repartition = repartition?.takeIf { it.index == i && r.peutRepartir }?.let {
                PanneauRepartition("Combien de ces ${boites(r.nombre)} vont sur une autre prescription ?", it.texte, nombreAPartager(it.texte, r) != null)
            },
        )
    }
    val titre = if (brouillon.nombreDeBoites == 0) "Aucune boîte" else boites(brouillon.nombreDeBoites) + " à entrer"
    val aCommencer = brouillon.aProposer.mapNotNull { id ->
        val o = ordonnances.ordonnance(id) ?: return@mapNotNull null
        BandeauCommencer(id, texteCommencer(o), "Commencer", "Pas maintenant")
    }
    return RecapEntreeEtat(titre, rangees, "Entrer en stock", brouillon.peutValider, aCommencer)
}

/**
 * Le bandeau d'une ordonnance en attente : ce qu'elle est, et ce que change « Commencer » ; une ordonnance renouvelée prend la
 * place de celle qu'elle remplace.
 */
private fun texteCommencer(o: Ordonnance): String =
    "Ces boîtes sont pour la nouvelle ordonnance du ${o.prescripteur}, pas encore commencée. La commencer ? " +
        if (o.remplace != null) "Elle remplacera l'ancienne dans ton traitement." else "Ses médicaments compteront dans ton traitement."

/** Retirer d'une rangée sans prescription, à côté de « Rattacher » : toutes ses boîtes, ou la seule qu'elle a. */
private fun retirer(r: Rangee) = if (r.nombre > 1) ActionRangee.RETIRER else ActionRangee.RETIRER_UNE

/** Le texte tapé d'un ratio se garde par produit et par prescription : deux rangées du même produit peuvent en avoir deux. */
fun cleRatio(produit: ProduitId, ligne: LigneId) = "${produit.valeur} ${ligne.valeur}"

/** « déjà 12 comprimés de ce produit » : les unités restantes de ce [produit] déjà affectées à la [ligne]. */
private fun deja(stock: Stock, produit: Produit, ligne: LigneOrdonnance): String {
    val unites = stock.unitesDuProduit(produit.id, ligne.id)
    if (unites.estZero) return "aucune boîte de ce produit"
    return "déjà ${quantiteUnite(unites, uniteDepuisForme(produit.conditionnement) ?: ligne.unite)} de ce produit"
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

/**
 * Le bandeau qui suit chaque code lu pendant la rafale. Une boîte qui attend un geste au récapitulatif le dit ; une boîte vidée
 * qu'on rescanne n'entre pas, et le bandeau dit si elle peut revenir (« Remettre en stock », voir [aRemettre]).
 * Dès la deuxième boîte d'un même produit, le bandeau compte ses boîtes : il change à chaque boîte scannée.
 */
fun bandeauScan(lecture: LectureBoite): String = when (lecture) {
    is LectureBoite.Ajoutee -> {
        val nombre = lecture.brouillon.rangees.filter { it.produit.id == lecture.produit.id }.sumOf { it.nombre }
        // espace insécable : « (2 boîtes) » ne se coupe pas en fin de ligne
        val compte = if (nombre > 1) " (${boites(nombre).replace(' ', '\u00A0')})" else ""
        if (lecture.rangee?.aCompleter == true) "Produit inconnu ajouté$compte : complète-le au récapitulatif" else when (val a = lecture.rangee?.affectation) {
            is Affectation.AChoisir -> "${lecture.produit.nom} ajouté$compte : prescription à choisir"
            is Affectation.Aucune ->
                if (a.prescriptionProbable) "${lecture.produit.nom} ajouté$compte : prescription à choisir"
                else "${lecture.produit.nom} n'est sur aucune de tes ordonnances : saisis d'abord l'ordonnance$compte"
            else -> "${lecture.produit.nom} ajouté$compte"
        }
    }
    is LectureBoite.Videe -> {
        val cause = when (lecture.boite.videePar) {
            RaisonAjustement.RAPPORTEE -> "rapportée en pharmacie"
            RaisonAjustement.SORTIE_DU_SUIVI -> "gardée hors suivi"
            else -> "boîte vidée"
        }
        val videe = "${lecture.produit.nom} : $cause" + lecture.boite.videeLe?.let { " le ${jourEtMois(it)}" }.orEmpty()
        // une boîte rapportée n'est plus à la maison : inutile de dire qu'elle ne peut pas revenir
        if (lecture.peutRevenir || lecture.boite.videePar == RaisonAjustement.RAPPORTEE) videe else "$videe, elle ne peut plus revenir en stock"
    }
    is LectureBoite.DejaEnStock -> "Cette boîte est déjà en stock (entrée le ${jourEtMois(lecture.boite.entreeLe)})"
    LectureBoite.DejaScannee -> "Boîte déjà scannée"
    LectureBoite.NonReconnue -> "Code non reconnu : vise le petit carré imprimé sur la boîte"
}

/** La boîte vidée rescannée que le bandeau propose de « Remettre en stock » ; null quand elle ne peut pas revenir. */
fun aRemettre(lecture: LectureBoite): LectureBoite.Videe? = (lecture as? LectureBoite.Videe)?.takeIf { it.peutRevenir }

/** Le bandeau après « Remettre en stock » : la boîte attend au récapitulatif ce qu'il en reste. */
fun bandeauRemise(produit: Produit) = "${produit.nom} : à remettre en stock, dis au récapitulatif ce qu'il en reste"

/** Une vibration nette, et le bip s'il est activé, quand une boîte est prise en compte, pour le savoir sans regarder l'écran. */
fun vibre(lecture: LectureBoite): Boolean = lecture is LectureBoite.Ajoutee

/** Le bandeau après « Annuler » sur le bandeau d'une boîte qu'on vient d'ajouter : elle a quitté le récapitulatif. */
fun bandeauAnnulation(produit: Produit) = "Scan annulé : ${produit.nom} retiré"

/**
 * Le scanner lit le même code à chaque image tant que la boîte reste devant l'appareil photo : un code ne compte de nouveau
 * qu'après [delaiMs] sans l'avoir vu. Un autre code passe tout de suite. Une boîte rescannée plus tard est reconnue
 * à son numéro de série par [app.mediplanner.core.BrouillonEntree.boiteLue].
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
