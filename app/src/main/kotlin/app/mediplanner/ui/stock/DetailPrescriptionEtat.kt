package app.mediplanner.ui.stock

import app.mediplanner.core.Affectation
import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Effet
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Mouvement
import app.mediplanner.core.NOTE_PAS_CE_MEDICAMENT
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PrescriptionARattacher
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.ResultatStock
import app.mediplanner.core.SaisieAjustement
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.Stock
import app.mediplanner.core.TypeMouvement
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.situations
import app.mediplanner.core.uniteDepuisForme
import app.mediplanner.ui.boites as nombreDeBoites
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.dateCourte
import app.mediplanner.ui.jours
import app.mediplanner.ui.ordonnances.posologieTexte
import app.mediplanner.ui.quantiteUnite
import app.mediplanner.ui.seuilTexte
import app.mediplanner.ui.uniteAuPluriel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * Le détail d'une prescription, tout sur un écran, déjà mis en mots : en tête son [stock] en unités de la prescription, sa
 * [couverture] et ses [mentions] ; puis, sous [sectionBoites], ses boîtes non vides rangées par produit ([aucuneBoite] quand il
 * n'y en a pas) ; puis
 * ses derniers [mouvements] ([journalVide] quand il n'y en a pas), et [lienJournal], le lien qui déplie ou replie la suite ;
 * puis, sous [titreEquivalents], les produits [equivalents] à la prescription et leur ratio ;
 * enfin [vides], ses boîtes vides repliées, null quand il n'y en a pas.
 */
data class DetailPrescriptionEtat(
    val ligne: LigneId,
    val titre: String,
    val sousTitre: String,
    val stock: String,
    val couverture: String,
    val mentions: List<MentionStock>,
    /** Les jours de traitement mènent le résumé ; un « si besoin », sans couverture, garde ses unités en tête. */
    val enJours: Boolean = true,
    val sectionBoites: SectionBoites,
    val produits: List<GroupeProduit>,
    val aucuneBoite: String?,
    val mouvements: List<JourMouvements>,
    val journalVide: String?,
    val lienJournal: String?,
    val vides: BoitesVides? = null,
    val equivalents: List<ProduitEquivalent> = emptyList(),
    val titreEquivalents: String = "",
)

/**
 * Un produit équivalent à la prescription : son [nom] et son [ratio] en clair (« 1 cp = 2 cp de Ramipril 5 mg »), les gestes
 * [modifier] et [pasCeMedicament], et le panneau ouvert de l'un ou de l'autre : [ratioOuvert] ou [retrait].
 */
data class ProduitEquivalent(
    val produit: ProduitId,
    val nom: String,
    val ratio: String,
    val ratioOuvert: PanneauRatio? = null,
    val retrait: PanneauPasCeMedicament? = null,
    val modifier: String = "Modifier l'équivalence",
    val pasCeMedicament: String = "Ce n'est pas ce médicament",
)

/** « Modifier le ratio » ouvert : la [phrase] et son champ, « Enregistrer » si [peutEnregistrer]. */
data class PanneauRatio(val phrase: PhraseRatio, val peutEnregistrer: Boolean)

/**
 * « Ce n'est pas ce médicament » ouvert : la [phrase], puis chaque boîte non vide de ce produit avec [changer] et [sortir] ;
 * sans boîte, « Confirmer » si [peutConfirmer].
 */
data class PanneauPasCeMedicament(
    val phrase: String,
    val boites: List<BoiteARegler>,
    val peutConfirmer: Boolean,
    val changer: String = "Changer de prescription",
    val sortir: String = "Sortir du stock",
)

/** Une boîte à régler avant que l'équivalence disparaisse : « entamée · 12 / 30 comprimés · entrée le 1er déc. ». */
data class BoiteARegler(val id: BoiteId, val texte: String)

/** « Modifier le ratio » ouvert sur le produit [produit], avec le [texte] tapé. */
data class RatioEdite(val produit: ProduitId, val texte: String) {
    val ratioLu: Quantite? get() = ratioLu(texte)
    val permis: Boolean get() = ratioPermis(ratioLu)
}

/** « Boîtes vides (N) », replié tant que [boites] est vide. */
data class BoitesVides(val titre: String, val nombre: String, val boites: List<LigneBoiteVide>)

/**
 * Une boîte vide : son produit, quand elle s'est vidée, le geste [action] (null quand son produit ne compte plus pour la
 * prescription) et, ouvert, le panneau de [remise] en stock.
 */
data class LigneBoiteVide(val id: BoiteId, val nom: String, val detail: String, val action: String?, val remise: PanneauAjustement? = null)

/** Le titre de la zone des boîtes, et leur nombre à côté, pour qu'on sache que les cartes blanches sont des boîtes. */
data class SectionBoites(val titre: String, val nombre: String)

/** Les boîtes d'un même produit, sous son vrai nom ; [ratio] en clair quand il ne vaut pas 1. */
data class GroupeProduit(val nom: String, val boites: List<CarteBoite>, val ratio: String? = null, val dessin: DessinProduit? = null)

/**
 * La carte d'une boîte : son [statut] (fermée, entamée), sa [quantite] restante sur initiale en unités du produit, et le
 * [detail] (date d'entrée, péremption quand elle est connue). [ajustement] : le panneau « Ajuster » déplié dans la carte.
 */
data class CarteBoite(
    val id: BoiteId,
    val statut: String,
    val quantite: String,
    val detail: String,
    val ajustement: PanneauAjustement? = null,
    val autrePrescription: String = "Changer de prescription",
)

/**
 * « Ajuster » ouvert sur la [boite], tel que tapé : la [raison] choisie, la [quantite] et la [note] (pour « autre »).
 * [remise] : « Remettre en stock » d'une boîte vide, un inventaire sans choix de raison.
 */
data class AjustementOuvert(
    val boite: BoiteId,
    val raison: RaisonAjustement? = null,
    val quantite: String = "",
    val note: String = "",
    val remise: Boolean = false,
) {
    /** La raison touchée : inventaire et autre préremplissent le compte réel avec la valeur de l'appli, perte et casse rien. */
    fun avecRaison(r: RaisonAjustement, b: Boite) = copy(
        raison = r,
        quantite = if (r.saisie == SaisieAjustement.COMPTE_REEL) decimal(b.unitesRestantes) else "",
    )

    /** La quantité tapée, null quand elle est vide ou illisible. */
    val quantiteLue: Quantite? get() = ratioLu(ratioTape(quantite))

    /** La note de « autre », null quand elle est vide ou que la raison n'est pas « autre ». */
    val noteLue: String? get() = note.trim().takeIf { it.isNotEmpty() && raison == RaisonAjustement.AUTRE }

    companion object {
        fun remise(boite: BoiteId) = AjustementOuvert(boite, RaisonAjustement.INVENTAIRE, remise = true)
    }
}

/**
 * Le panneau « Ajuster » d'une boîte : les [raisons] d'abord, puis la [question] et la [quantite] en [unite] (inventaire, autre,
 * perte, casse), ou la [phrase] de « jeté » ; la [note] de « autre », null pour les autres raisons ; « Enregistrer » si
 * [peutEnregistrer], et seulement une fois la raison choisie.
 */
data class PanneauAjustement(
    val raisons: List<ChoixRaison>,
    val question: String?,
    val quantite: String,
    val unite: String,
    val phrase: String?,
    val note: String?,
    val peutEnregistrer: Boolean,
    val raisonChoisie: Boolean,
)

data class ChoixRaison(val raison: RaisonAjustement, val libelle: String, val choisie: Boolean)

/** Les mouvements d'un même jour, le plus récent d'abord. */
data class JourMouvements(val jour: String, val mouvements: List<LigneJournal>)

/** Une rangée du journal : son [type], le produit, et la [variation] en unités de la boîte. */
data class LigneJournal(val type: String, val texte: String, val variation: String)

/** Les derniers mouvements montrés avant « Tout le journal ». */
private const val DERNIERS_MOUVEMENTS = 4

/**
 * Le détail de la prescription [ligne] [aujourdhui], avec son [journal] dans l'ordre où il a été écrit. [journalDeplie] :
 * tous les mouvements, sinon les 4 derniers. [ajustement] : « Ajuster » ouvert sur une boîte ; [videsDepliees] : les boîtes
 * vides montrées ; [ratioEdite] : « Modifier le ratio » ouvert ; [pasCeMedicament] : le produit sur lequel « Ce n'est pas ce
 * médicament » est ouvert ; [prescrits] : les produits qui sont le médicament prescrit lui-même, absents des
 * produits équivalents (leurs boîtes se corrigent par « Ajuster ») ; [aspects] : le dessin de chaque produit en stock ;
 * [prises] : les prises qui ont causé des mouvements du journal. Null quand la prescription n'est plus dans le traitement.
 */
fun detailPrescription(
    ligne: LigneId,
    ordonnances: Ordonnances,
    stock: Stock,
    journal: List<Mouvement>,
    aujourdhui: LocalDate,
    seuil: SeuilCouverture,
    journalDeplie: Boolean,
    ajustement: AjustementOuvert? = null,
    videsDepliees: Boolean = false,
    ratioEdite: RatioEdite? = null,
    pasCeMedicament: ProduitId? = null,
    prescrits: Set<ProduitId> = emptySet(),
    aspects: AspectsConnus? = null,
    prises: List<Prise> = emptyList(),
): DetailPrescriptionEtat? {
    val s = stock.situations(ordonnances, aujourdhui, seuil).firstOrNull { it.ligne.id == ligne } ?: return null
    val l = s.ligne
    val couverture = when {
        s.couverture == null -> listOfNotNull("si besoin", l.seuilMinimum?.let { "alerte sous " + seuilTexte(it, l.unite) }).joinToString(" · ")
        else -> jours(s.couverture!!) + " de traitement"
    }
    val boites = stock.boitesEnStock(ligne).sortedBy { it.entreeLe }
    val produits = boites.groupBy { it.produit }.map { (produit, bs) ->
        GroupeProduit(
            stock.nomProduit(produit),
            bs.map { b ->
                val unite = uniteProduit(stock, b.produit, l)
                carteBoite(b, unite).copy(ajustement = ajustement?.takeIf { it.boite == b.id && !it.remise }?.let { panneau(it, b, unite, stock) })
            },
            ratioEnClair(stock, produit, l).takeIf { stock.ratio(produit, ligne) != Quantite.unites(1) },
            aspects?.let { dessinProduit(stock, produit, l, it) },
        )
    }
    val equivalents = stock.equivalences.filter { it.ligne == ligne && it.produit !in prescrits }.map { e ->
        val produit = stock.produit(e.produit) ?: Produit(e.produit, null, e.produit.valeur, "", null)
        ProduitEquivalent(
            produit = e.produit,
            nom = produit.nom,
            ratio = ratioEnClair(stock, e.produit, l),
            ratioOuvert = ratioEdite?.takeIf { it.produit == e.produit }?.let { r -> PanneauRatio(phraseRatio(produit, l, r.texte, !r.permis), r.permis) },
            retrait = pasCeMedicament?.takeIf { it == e.produit }?.let { panneauRetrait(stock, produit, l) },
        )
    }
    val vides = stock.boites.filter { it.ligne == ligne && it.statut == StatutBoite.VIDE }.sortedByDescending { it.videeLe ?: it.entreeLe }
    val prisesParId = prises.associateBy { it.id }
    val recents = journal.asReversed().filter { it.ligne == ligne || it.vers == ligne }
    val montres = if (journalDeplie) recents else recents.take(DERNIERS_MOUVEMENTS)
    return DetailPrescriptionEtat(
        ligne = ligne,
        titre = l.libelle,
        sousTitre = "${s.ordonnance.prescripteur} · ${posologieTexte(l)}",
        stock = quantiteUnite(s.stock, l.unite),
        couverture = couverture,
        mentions = mentions(s, ordonnances, aujourdhui),
        enJours = s.couverture != null,
        sectionBoites = SectionBoites("Boîtes en stock", "${boites.size}"),
        produits = produits,
        aucuneBoite = "Aucune boîte. Pour en ajouter, scanne-la depuis l'onglet Stock.".takeIf { produits.isEmpty() },
        mouvements = montres.groupBy { jour(it.le.date, aujourdhui) }.map { (jour, ms) ->
            JourMouvements(jour, ms.map { ligneJournal(it, ligne, stock, ordonnances, prisesParId) })
        },
        journalVide = "Rien encore : aucune boîte n'est entrée pour ce médicament.".takeIf { recents.isEmpty() },
        lienJournal = when {
            recents.size <= DERNIERS_MOUVEMENTS -> null
            journalDeplie -> "Moins"
            else -> "Tout l'historique"
        },
        equivalents = equivalents,
        titreEquivalents = "Ces produits sont équivalents à ${l.libelle}",
        vides = vides.takeIf { it.isNotEmpty() }?.let { vs ->
            BoitesVides("Boîtes vides", "${vs.size}", if (!videsDepliees) emptyList() else vs.map { b ->
                LigneBoiteVide(
                    id = b.id,
                    nom = stock.nomProduit(b.produit),
                    detail = b.videeLe?.let { "vidée le ${jourCourt(it)}" } ?: "entrée le ${jourCourt(b.entreeLe)}",
                    action = "Remettre en stock".takeIf { stock.estEquivalent(b.produit, ligne) },
                    remise = ajustement?.takeIf { it.boite == b.id && it.remise }?.let { panneau(it, b, uniteProduit(stock, b.produit, l), stock) },
                )
            })
        },
    )
}

/** « 1 cp = 2 cp de Ramipril 5 mg » : le ratio de ce produit pour la prescription [l], en abrégé. */
private fun ratioEnClair(stock: Stock, produit: ProduitId, l: LigneOrdonnance): String {
    val ratio = stock.ratio(produit, l.id)
    return "1 ${enLettres(Quantite.unites(1), uniteProduit(stock, produit, l))} = ${decimal(ratio)} ${enLettres(ratio, l.unite)} de ${l.libelle}"
}

/** L'unité en toutes lettres, accordée à [q] : « comprimé », « comprimés », « ml ». Jamais d'abréviation à l'écran. */
private fun enLettres(q: Quantite, unite: UniteLigne): String = quantiteUnite(q, unite).substringAfter(' ')

private fun panneauRetrait(stock: Stock, produit: Produit, l: LigneOrdonnance): PanneauPasCeMedicament {
    val boites = stock.boitesARegler(produit.id, l.id).sortedBy { it.entreeLe }
    val unite = uniteProduit(stock, produit.id, l)
    return PanneauPasCeMedicament(
        phrase = if (boites.isEmpty()) "${produit.nom} ne comptera plus pour ${l.libelle}."
        else "Il reste ${nombreDeBoites(boites.size)} de ${produit.nom} pour cette prescription. " +
            if (boites.size > 1) "Que deviennent-elles ?" else "Que devient-elle ?",
        boites = boites.map { b -> carteBoite(b, unite).let { c -> BoiteARegler(b.id, "${c.statut} · ${c.quantite} · ${c.detail}") } },
        peutConfirmer = boites.isEmpty(),
    )
}

/** La feuille « Pour quelle prescription est cette boîte ? » ouverte depuis le détail, puis, au besoin, la phrase du ratio. */
data class FeuilleReaffectationEtat(
    val titre: String,
    val produit: String,
    val probables: List<OptionPrescription>,
    val autres: List<OptionPrescription>,
    val choisie: OptionPrescription? = null,
    val ratio: PhraseRatio? = null,
    val peutEnregistrer: Boolean = false,
)

/**
 * La feuille qui déplace une boîte de ce [produit] : les [prescriptions] du traitement, probables d'abord. Une fois choisie
 * une prescription sans équivalence avec le produit ([choix]), la phrase du ratio et son texte [ratioTape] ; « Enregistrer »
 * exige un ratio positif.
 */
fun feuilleReaffectation(
    produit: Produit,
    prescriptions: List<PrescriptionARattacher>,
    choix: Affectation.Manuelle?,
    ratioTape: String?,
): FeuilleReaffectationEtat {
    val liste = feuilleRattachement(produit, prescriptions)
    val choisie = choix?.let { c -> prescriptions.firstOrNull { it.ligne.id == c.ligne } }
    val permis = ratioPermis(choix?.ratio)
    return FeuilleReaffectationEtat(
        titre = liste.titre,
        produit = liste.produit,
        probables = liste.probables,
        autres = liste.autres,
        choisie = choisie?.let { option(it.ligne, it.ordonnance) },
        ratio = choisie?.let { phraseRatio(produit, it.ligne, ratioTape ?: choix.ratio?.let(::decimal).orEmpty(), !permis) },
        peutEnregistrer = choisie != null && permis,
    )
}

/**
 * Le bandeau qui suit un geste du détail, avec « Annuler » : « Ramipril Arrow 10 mg compté pour Ramipril 5 mg (Dr Roux) »,
 * « … sorti du stock », « … ne compte plus pour Ramipril 5 mg (Dr Martin) » quand l'équivalence disparaît, le nouveau ratio
 * (« Ramipril Arrow 10 mg : 1 cp = 3 cp de Ramipril 5 mg »), ou, pour un ajustement, [bandeauAjustement].
 */
fun bandeauStock(resultat: ResultatStock, avant: Stock, ordonnances: Ordonnances): String {
    val supprimee = resultat.effets.filterIsInstance<Effet.EquivalenceSupprimee>().firstOrNull()
    val modifiee = resultat.effets.filterIsInstance<Effet.EquivalenceModifiee>().firstOrNull()?.equivalence
    val mouvement = resultat.effets.filterIsInstance<Effet.MouvementAjoute>().firstOrNull()?.mouvement
    return when {
        supprimee != null -> "${avant.nomProduit(supprimee.produit)} ne compte plus pour ${nomPrescription(supprimee.ligne, ordonnances)}"
        modifiee != null -> {
            val ligne = ordonnances.liste.flatMap { it.lignes }.single { it.id == modifiee.ligne }
            "${avant.nomProduit(modifiee.produit)} : ${ratioEnClair(resultat.stock, modifiee.produit, ligne)}"
        }
        mouvement == null -> error("Geste sans effet à dire")
        mouvement.type == TypeMouvement.REAFFECTATION ->
            "${avant.nomProduit(avant.boites.single { it.id == mouvement.boite }.produit)} compté pour ${nomPrescription(checkNotNull(mouvement.vers), ordonnances)}"
        mouvement.note == NOTE_PAS_CE_MEDICAMENT -> "${avant.nomProduit(avant.boites.single { it.id == mouvement.boite }.produit)} sorti du stock"
        else -> bandeauAjustement(resultat, avant, ordonnances)
    }
}

/** « Ramipril 5 mg (Dr Roux) » : le médecin lève le doute entre deux prescriptions du même médicament. */
private fun nomPrescription(ligne: LigneId, ordonnances: Ordonnances): String =
    ordonnances.liste.firstNotNullOfOrNull { o -> o.lignes.firstOrNull { it.id == ligne }?.let { "${it.libelle} (${o.prescripteur})" } }
        ?: "une autre prescription"

private val LIBELLES_RAISON = mapOf(
    RaisonAjustement.INVENTAIRE to "recompté",
    RaisonAjustement.PERTE to "perte",
    RaisonAjustement.CASSE to "casse",
    RaisonAjustement.JETE to "jeté",
    RaisonAjustement.AUTRE to "autre",
    RaisonAjustement.RAPPORTEE to "rapportée en pharmacie",
    RaisonAjustement.SORTIE_DU_SUIVI to "gardée hors suivi",
)

private fun panneau(a: AjustementOuvert, b: Boite, unite: UniteLigne, stock: Stock): PanneauAjustement {
    val r = a.raison
    return PanneauAjustement(
        raisons = if (a.remise) emptyList() else LIBELLES_RAISON
            // rapportée et sortie du suivi ne s'offrent qu'aux boîtes hors traitement, sur l'écran « À rapporter en pharmacie »
            .filterKeys { !it.horsTraitementSeulement }
            .map { (raison, libelle) -> ChoixRaison(raison, libelle, raison == r) },
        question = when (r?.saisie) {
            SaisieAjustement.COMPTE_REEL -> "Il en reste"
            SaisieAjustement.EN_MOINS -> "Combien en moins ?"
            SaisieAjustement.AUCUNE, null -> null
        },
        quantite = a.quantite,
        unite = uniteAuPluriel(unite),
        phrase = "Toute la boîte sort du stock (${quantiteUnite(b.unitesRestantes, unite)}).".takeIf { r?.saisie == SaisieAjustement.AUCUNE },
        note = a.note.takeIf { r == RaisonAjustement.AUTRE },
        peutEnregistrer = r != null && stock.peutAjuster(b.id, r, a.quantiteLue),
        raisonChoisie = r != null,
    )
}

/** Le bandeau qui suit un ajustement, avec « Annuler » : « Ramipril Biogaran 5 mg : perte, -2 comprimés ». */
fun bandeauAjustement(resultat: ResultatStock, avant: Stock, ordonnances: Ordonnances): String {
    val mouvement = resultat.effets.filterIsInstance<Effet.MouvementAjoute>().single().mouvement
    if (mouvement.variation.estZero) return "Recompté : rien ne change"
    val boite = avant.boites.single { it.id == mouvement.boite }
    val unite = ordonnances.ligneDuTraitement(boite.ligne)?.let { uniteProduit(avant, boite.produit, it) }
        ?: UniteLigne.COMPRIME
    val hausse = mouvement.variation > Quantite.ZERO
    val ecart = quantiteUnite(if (hausse) mouvement.variation else Quantite.ZERO - mouvement.variation, unite)
    val signe = if (hausse) "+" else "-"
    return "${avant.nomProduit(boite.produit)} : ${LIBELLES_RAISON.getValue(checkNotNull(mouvement.raison))}, $signe$ecart"
}

/** L'unité d'un produit, lue dans son conditionnement ; à défaut, celle de la prescription. */
internal fun uniteProduit(stock: Stock, id: ProduitId, ligne: LigneOrdonnance): UniteLigne =
    stock.produit(id)?.conditionnement?.let(::uniteDepuisForme) ?: ligne.unite

/** Le vrai nom du produit ; son identifiant s'il n'est pas mémorisé. */
private fun Stock.nomProduit(id: ProduitId): String = produit(id)?.nom ?: id.valeur

private fun carteBoite(b: Boite, unite: UniteLigne) = CarteBoite(
    id = b.id,
    statut = if (b.statut == StatutBoite.FERMEE) "fermée" else "entamée",
    // une boîte fermée est pleine : son seul nombre suffit
    quantite = if (b.statut == StatutBoite.FERMEE) quantiteUnite(b.unitesInitiales, unite)
    else "${b.unitesRestantes.affichage()} sur ${quantiteUnite(b.unitesInitiales, unite)}",
    detail = listOfNotNull("entrée le ${jourCourt(b.entreeLe)}", b.peremption?.let { "périme le ${dateAvecAnnee(it)}" }).joinToString(" · "),
)

/**
 * Une rangée du journal de la prescription [ligne] ; un rattachement dit d'où vient la boîte, ou où elle est partie ; une
 * prise, et l'ouverture d'office qu'elle a causée, la prise qui l'a causée (« Prise du matin, 22 déc. »).
 */
private fun ligneJournal(m: Mouvement, ligne: LigneId, stock: Stock, ordonnances: Ordonnances, prises: Map<PriseId, Prise>): LigneJournal {
    val produit = stock.boites.firstOrNull { it.id == m.boite }?.let { stock.nomProduit(it.produit) }.orEmpty()
    val cause = m.prise?.let { prises[it] }
    val precision = when {
        cause != null -> "Prise ${DU_MOMENT.getValue(cause.moment)}, ${jourCourt(cause.date)}"
        m.type == TypeMouvement.REAFFECTATION && m.vers == ligne -> "depuis " + nomPrescription(m.ligne, ordonnances)
        m.type == TypeMouvement.REAFFECTATION -> "vers " + nomPrescription(checkNotNull(m.vers), ordonnances)
        else -> m.raison?.let { r -> listOfNotNull(LIBELLES_RAISON.getValue(r), m.note).joinToString(", ") }
    }
    return LigneJournal(
        type = when (m.type) {
            TypeMouvement.ENTREE_DE_BOITE -> "entrée"
            TypeMouvement.AJUSTEMENT -> "correction"
            TypeMouvement.REAFFECTATION -> "déplacée"
            TypeMouvement.OUVERTURE -> "ouverture"
            TypeMouvement.PRISE -> "prise"
        },
        texte = listOfNotNull(produit, precision).joinToString(" · "),
        // une boîte qui change de prescription ou qu'on ouvre garde ses unités
        variation = if (m.type == TypeMouvement.REAFFECTATION || m.type == TypeMouvement.OUVERTURE) "" else variation(m.variation),
    )
}

/** « Prise du matin » : le moment après « Prise ». */
private val DU_MOMENT = mapOf(Moment.MATIN to "du matin", Moment.MIDI to "du midi", Moment.SOIR to "du soir", Moment.COUCHER to "du coucher")

/** « +30 », « -1½ ». */
private fun variation(q: Quantite): String = if (q > Quantite.ZERO) "+" + q.affichage() else q.affichage()

/** « Aujourd'hui », « Hier », sinon « Sam. 12 déc. ». */
private fun jour(d: LocalDate, aujourdhui: LocalDate): String = when (d) {
    aujourdhui -> "Aujourd'hui"
    aujourdhui.minus(DatePeriod(days = 1)) -> "Hier"
    else -> dateCourte(d)
}

/** « 2 déc. » : la date courte sans le jour de la semaine. */
private fun jourCourt(d: LocalDate): String = dateCourte(d).substringAfter(' ')

