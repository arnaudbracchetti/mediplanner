package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Doublon
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.ProduitReconnu
import app.mediplanner.core.Quantite
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

/** Message de la recherche après le scan d'une boîte absente de la base médicaments. */
const val BOITE_NON_RECONNUE = "Boîte non reconnue"

/** Écran affiché pendant la saisie ou la modification d'une ordonnance. */
sealed interface Etape {
    /** En-tête de l'ordonnance et ses lignes : celles déjà ajoutées à la saisie, ou la revue d'une modification. */
    data object EnTete : Etape

    /** [resultats] : dernière réponse de la base médicaments pour [texte]. [message] : « Boîte non reconnue » après un scan. */
    data class Recherche(
        val texte: String,
        val resultats: List<EntreeMedicament> = emptyList(),
        val message: String? = null,
    ) : Etape

    /** L'appareil photo cherche le Data Matrix d'une boîte. [texteRecherche] : rendu à la recherche au retour. */
    data class Scan(val texteRecherche: String) : Etape

    /**
     * Les médicaments substituables au produit scanné, pour retrouver le nom écrit sur l'ordonnance : le nom sans laboratoire
     * d'abord, puis les princeps ; les génériques de laboratoire n'apparaissent qu'en tapant leur nom ([ProduitReconnu.choix]).
     * [choisie] : l'entrée touchée, au départ la présélection du produit reconnu.
     */
    data class Substituables(
        val reconnu: ProduitReconnu,
        val texteRecherche: String,
        val choisie: EntreeMedicament = reconnu.preselection,
        val filtre: String = "",
    ) : Etape {
        val visibles: List<EntreeMedicament> get() = reconnu.choix(filtre)

        /** L'entrée choisie si le filtre la laisse visible, sinon la première visible. */
        val selection: EntreeMedicament? get() = choisie.takeIf { it in visibles } ?: visibles.firstOrNull()
    }

    /**
     * [entree] : l'entrée de la base choisie, null pour une ligne libre ou une ligne déjà dans la revue.
     * [cible] : la position, dans la revue d'une modification ou d'un renouvellement, de la ligne qu'on modifie ; null pour une ligne qu'on ajoute.
     * [proposition] : la position de la ligne retirée à laquelle correspond la ligne qu'on ajoute, pour proposer de la remettre.
     * [doublon] : la ligne d'une autre ordonnance active qui porte déjà ce médicament, pour avertir avant de l'ajouter.
     */
    data class Posologie(
        val ligne: BrouillonLigne,
        val entree: EntreeMedicament? = null,
        val cible: Int? = null,
        val proposition: Int? = null,
        val doublon: Doublon? = null,
    ) : Etape

    /** Les seuls changements d'une modification, avant de la valider. */
    data object Recapitulatif : Etape
}

/**
 * Le parcours qui trouve le médicament d'une ligne et saisit sa posologie, commun à la saisie et à la modification d'une ordonnance.
 * Chaque geste rend un nouveau parcours ; ce qu'on fait de la ligne finie ([ajouterLigne]) est propre à chacun.
 */
interface ParcoursLigne<P : ParcoursLigne<P>> {
    val etape: Etape

    /** L'heure de chaque moment, que l'heure forcée d'une ligne remplace. */
    val heures: HeuresDesMoments

    fun avecEtape(etape: Etape): P

    /** Les ordonnances enregistrées, où la ligne saisie peut avoir un doublon. */
    val existantes: Ordonnances

    /** Les ordonnances dont une ligne n'est pas un doublon de la ligne saisie : celle qu'on modifie, celle qu'on remplace. */
    val horsDoublon: Set<OrdonnanceId>

    /**
     * « Ajouter la ligne » sur l'écran de posologie. [doublon] : celui de la ligne saisie ([doublonDeLaLigne]), que
     * l'appelant cherche dans la base médicaments hors du thread principal ; il ne sert que si la ligne s'ajoute comme nouvelle.
     */
    fun ajouterLigne(doublon: Doublon?): P

    /** « L'ajouter quand même » après l'avertissement de doublon : une ligne indépendante de celle de l'autre ordonnance. */
    fun ajouterQuandMeme(): P

    /** « C'est le même, ne pas l'ajouter », le choix par défaut de l'avertissement de doublon : la ligne saisie est oubliée. */
    fun nePasAjouter(): P = (etape as? Etape.Posologie)?.takeIf { it.doublon != null }?.let { avecEtape(Etape.EnTete) } ?: moi

    /** L'avertissement de doublon se ferme sans choix : retour à l'écran de posologie. */
    fun fermerDoublon(): P = (etape as? Etape.Posologie)?.let { avecEtape(it.copy(doublon = null)) } ?: moi

    @Suppress("UNCHECKED_CAST")
    private val moi: P get() = this as P

    fun ouvrirRecherche(): P = avecEtape(Etape.Recherche(""))

    /** Les résultats affichés restent jusqu'à l'arrivée de ceux du nouveau texte. */
    fun taper(texte: String): P = (etape as? Etape.Recherche)?.let {
        avecEtape(it.copy(texte = texte, resultats = if (texte.isBlank()) emptyList() else it.resultats, message = null))
    } ?: moi

    /** « Scanner une boîte », à côté du champ de recherche. */
    fun ouvrirScan(): P = (etape as? Etape.Recherche)?.let { avecEtape(Etape.Scan(it.texte)) } ?: moi

    /**
     * Le produit reconnu par le scan, null si son CIP13 est absent de la base : retour à la recherche avec « Boîte non reconnue ».
     * Un produit d'un groupe générique ou d'une dénomination commune ouvre les substituables ; sans l'un ni l'autre, il
     * préremplit directement la ligne.
     */
    fun produitLu(reconnu: ProduitReconnu?): P = (etape as? Etape.Scan)?.let {
        avecEtape(
            when {
                reconnu == null -> Etape.Recherche(it.texteRecherche, message = BOITE_NON_RECONNUE)
                reconnu.groupe == null && reconnu.denomination == null -> Etape.Posologie(BrouillonLigne.depuisProduit(reconnu), reconnu.specialite)
                else -> Etape.Substituables(reconnu, it.texteRecherche)
            },
        )
    } ?: moi

    fun filtrerSubstituables(texte: String): P = (etape as? Etape.Substituables)?.let { avecEtape(it.copy(filtre = texte)) } ?: moi

    fun selectionner(entree: EntreeMedicament): P = (etape as? Etape.Substituables)?.let { avecEtape(it.copy(choisie = entree)) } ?: moi

    /** La ligne prend le libellé court et l'unité de l'entrée sélectionnée et s'y rattache ; sans sélection visible, rien ne change. */
    fun choisirSubstituable(): P = (etape as? Etape.Substituables)?.let { e ->
        e.selection?.let { avecEtape(Etape.Posologie(BrouillonLigne.depuisProduit(e.reconnu, it), it)) }
    } ?: moi

    /** Résultats de la base pour [texte] ; ignorés si l'utilisateur a tapé autre chose entre-temps. */
    fun avecResultats(texte: String, resultats: List<EntreeMedicament>): P = (etape as? Etape.Recherche)
        ?.takeIf { it.texte == texte }?.let { avecEtape(it.copy(resultats = resultats)) } ?: moi

    /** Le résultat choisi préremplit la ligne : libellé court, unité, rattachement. */
    fun choisir(entree: EntreeMedicament): P =
        (etape as? Etape.Recherche)?.let { avecEtape(Etape.Posologie(BrouillonLigne.depuis(entree), entree)) } ?: moi

    /** Le texte tapé devient le libellé d'une ligne libre. */
    fun utiliserTelQuel(): P = (etape as? Etape.Recherche)
        ?.takeIf { it.texte.isNotBlank() }?.let { avecEtape(Etape.Posologie(BrouillonLigne.libre(it.texte))) } ?: moi

    fun avecLibelle(texte: String): P = surLigne { it.avecLibelle(texte) }
    fun avecUnite(unite: UniteLigne): P = surLigne { it.avecUnite(unite) }
    fun plus(moment: Moment): P = surLigne { it.plus(moment) }
    fun moins(moment: Moment): P = surLigne { it.moins(moment) }
    fun choisir(moment: Moment, valeur: Quantite): P = surLigne { it.choisir(moment, valeur) }
    fun avecHeure(moment: Moment, heure: LocalTime): P = surLigne { it.avecHeure(moment, heure, heures) }
    fun avecRythme(choix: ChoixRythme): P = surLigne { it.avecRythme(choix) }
    fun basculerJour(jour: DayOfWeek): P = surLigne { it.basculerJour(jour) }
    fun plusParPrise(): P = surLigne { it.plusParPrise() }
    fun moinsParPrise(): P = surLigne { it.moinsParPrise() }
    fun choisirParPrise(valeur: Quantite): P = surLigne { it.choisirParPrise(valeur) }

    /** Le seuil minimum tapé : seuls les chiffres comptent, au plus quatre ; vide, pas de seuil. */
    fun avecSeuilMinimum(texte: String): P = surLigne { it.avecSeuilMinimum(texte.filter(Char::isDigit).take(4).toIntOrNull()) }
    fun avecUniteSeuil(unite: UniteSeuil): P = surLigne { it.avecUniteSeuil(unite) }

    /**
     * L'étape précédente du parcours de la ligne : on remonte vers la recherche, puis vers l'en-tête.
     * Une ligne de la revue qu'on modifiait revient directement à l'en-tête, sans rien changer.
     */
    fun retourLigne(): P = when (val e = etape) {
        Etape.EnTete, Etape.Recapitulatif, is Etape.Recherche -> avecEtape(Etape.EnTete)
        is Etape.Scan -> avecEtape(Etape.Recherche(e.texteRecherche))
        is Etape.Substituables -> avecEtape(Etape.Recherche(e.texteRecherche))
        is Etape.Posologie -> avecEtape(if (e.cible != null) Etape.EnTete else Etape.Recherche(e.ligne.libelle))
    }

    private fun surLigne(f: (BrouillonLigne) -> BrouillonLigne): P =
        (etape as? Etape.Posologie)?.let { avecEtape(it.copy(ligne = f(it.ligne))) } ?: moi
}

/**
 * Le doublon de la ligne de l'écran de posologie dans les [ParcoursLigne.existantes], null s'il n'y en a pas ou hors de
 * cet écran. Interroge la [base] médicaments : à appeler hors du thread principal ; sans [base], seul le même rattachement compte.
 */
fun ParcoursLigne<*>.doublonDeLaLigne(base: BaseMedicaments?): Doublon? =
    (etape as? Etape.Posologie)?.let { existantes.doublon(base, it.ligne, horsDoublon) }
