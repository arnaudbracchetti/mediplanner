package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.BrouillonRenouvellement
import app.mediplanner.core.Demarrage
import app.mediplanner.core.Doublon
import app.mediplanner.core.Identifiants
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import app.mediplanner.core.UniteDuree
import kotlinx.datetime.LocalDate

/** La réponse à « Elle remplace laquelle ? ». */
sealed interface Remplacement {
    /** « Aucune, elle s'ajoute » : la saisie continue comme une première ordonnance. */
    data object Aucune : Remplacement

    /** Une ordonnance remplacée : la revue de ses lignes reprises remplace la liste des lignes. */
    data class Renouvellement(val brouillon: BrouillonRenouvellement) : Remplacement
}

/**
 * Le parcours de saisie : brouillon d'ordonnance et étape affichée.
 * Rien n'est enregistré avant [valider] ; quitter la saisie, c'est oublier cette valeur.
 * [existantes] : les ordonnances déjà enregistrées, pour la question du remplacement et pour avertir d'un doublon, que
 * l'appelant cherche dans la base médicaments (même groupe générique, même dénomination commune) et passe à [ajouterLigne].
 * [remplacement] : la réponse à « Elle remplace laquelle ? », null tant qu'elle n'est pas donnée.
 * Pendant un renouvellement, l'en-tête reste dans [brouillon] et les lignes passent par la revue.
 * [depuisFiche] : le renouvellement vient de « Renouveler » sur la fiche de l'ordonnance remplacée ; ni la nature
 * ni l'ordonnance remplacée ne se changent. [dateASaisir] : la date du [brouillon] n'est qu'une valeur d'attente,
 * l'utilisateur doit recopier celle de l'ordonnance avant de valider.
 */
data class SaisieOrdonnance(
    val brouillon: BrouillonOrdonnance,
    override val etape: Etape = Etape.EnTete,
    override val existantes: Ordonnances = Ordonnances(emptyList()),
    val remplacement: Remplacement? = null,
    val depuisFiche: Boolean = false,
    val dateASaisir: Boolean = false,
) : ParcoursLigne<SaisieOrdonnance> {

    override fun avecEtape(etape: Etape) = copy(etape = etape)

    val renouvellement: BrouillonRenouvellement? get() = (remplacement as? Remplacement.Renouvellement)?.brouillon

    /** L'ordonnance qu'on remplace ne compte pas comme doublon. */
    override val horsDoublon: Set<OrdonnanceId> get() = setOfNotNull(renouvellement?.remplacee?.id)

    /**
     * Les réponses à « Elle remplace laquelle ? », hors « Aucune, elle s'ajoute » ; null quand la question n'est pas posée :
     * ordonnance ponctuelle, aucune ordonnance à renouveler active, ou réponse déjà donnée.
     */
    val question: List<Ordonnance>?
        get() = if (remplacement != null || brouillon.estPonctuelle) null else existantes.remplacables(brouillon.prescripteur).ifEmpty { null }

    val peutValider: Boolean get() = !dateASaisir && (renouvellement?.peutValider ?: (question == null && brouillon.peutValider))

    fun avecDate(date: LocalDate) = copy(dateASaisir = false).enTete { it.avecDate(date) }
    fun avecPrescripteur(texte: String) = enTete { it.avecPrescripteur(texte) }

    /** Une ordonnance ponctuelle ne remplace rien : la réponse à la question et la revue sont oubliées. */
    fun ponctuelle() = if (depuisFiche) this else copy(remplacement = null).enTete { it.ponctuelle() }
    fun aRenouveler() = enTete { it.aRenouveler() }

    /** Durée tapée au clavier : seuls les chiffres comptent, trois au plus ; vide pour une ordonnance sans durée. */
    fun avecDuree(texte: String) = enTete { it.avecDuree(dureeTapee(texte)) }
    fun avecUniteDuree(unite: UniteDuree) = enTete { it.avecUniteDuree(unite) }

    /** « Aucune, elle s'ajoute ». */
    fun aucuneRemplacee() = if (question == null) this else copy(remplacement = Remplacement.Aucune)

    /**
     * L'ordonnance remplacée : ses lignes ouvrent la revue, toutes gardées, suivies des lignes déjà ajoutées
     * (avant de passer « à renouveler ») ; celles-ci ont été vérifiées contre toutes les ordonnances actives.
     */
    fun choisirRemplacee(id: OrdonnanceId): SaisieOrdonnance {
        val remplacee = question?.firstOrNull { it.id == id } ?: return this
        val revue = brouillon.lignes.fold(BrouillonRenouvellement.de(brouillon.copy(lignes = emptyList()), remplacee)) { r, l -> r.ajouterLigne(l) }
        return copy(brouillon = brouillon.copy(lignes = emptyList()), remplacement = Remplacement.Renouvellement(revue))
    }

    /**
     * « Changer » : la question revient et toute la revue est oubliée, lignes ajoutées comprises :
     * elles ont été vérifiées contre les doublons en excluant l'ordonnance qu'on remplaçait, ce qui ne vaut plus.
     */
    fun changerRemplacement() = if (depuisFiche) this else copy(remplacement = null)

    /** « Modifier » sur une ligne de la revue : son écran de posologie, prérempli. */
    fun modifierLigne(index: Int) = renouvellement?.let { copy(etape = Etape.Posologie(it.revue.lignes[index].brouillon, cible = index)) } ?: this

    fun retirerLigne(index: Int) = surRenouvellement { it.retirerLigne(index) }
    fun remettreLigne(index: Int) = surRenouvellement { it.remettreLigne(index) }

    /**
     * Un médicament déjà sur une ordonnance active ouvre d'abord l'avertissement de doublon. Pendant un renouvellement,
     * une ligne de la revue modifiée y revient, et une ligne ajoutée qui correspond à une ligne reprise retirée
     * propose d'abord « Remettre la ligne reprise ».
     */
    override fun ajouterLigne(doublon: Doublon?): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        if (!e.complete) return this
        val r = renouvellement
        if (r != null && e.cible != null) return surRenouvellement { it.modifierLigne(e.cible, e.ligne) }.copy(etape = Etape.EnTete)
        val aRemettre = r?.ligneARemettre(e.ligne) ?: return ajouterNouvelleLigne(doublon)
        return copy(etape = e.copy(proposition = aRemettre))
    }

    /** « Remettre la ligne reprise » : la ligne retirée revient avec la posologie saisie, et reste reliée à la ligne qu'elle reprend. */
    fun remettreLaLigne(): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        val index = e.proposition ?: return this
        return surRenouvellement { it.remettreAvec(index, e.ligne) }.copy(etape = Etape.EnTete)
    }

    /**
     * La ligne saisie s'ajoute comme nouvelle, sauf [doublon] (voir [doublonDeLaLigne]) d'une autre ordonnance active
     * que celle qu'on remplace.
     */
    fun ajouterNouvelleLigne(doublon: Doublon?): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        // un doublon déjà accepté au choix du médicament ne se redemande pas
        if (doublon == null || doublon == e.doublonAccepte) return ajouterQuandMeme()
        return copy(etape = e.copy(proposition = null, doublon = doublon))
    }

    fun fermerProposition(): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        return copy(etape = e.copy(proposition = null))
    }

    override fun ajouterQuandMeme(): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        if (!e.complete) return this
        return if (renouvellement != null) surRenouvellement { it.ajouterLigne(e.ligne) }.copy(etape = Etape.EnTete)
        else copy(brouillon = brouillon.ajouterLigne(e.ligne), etape = Etape.EnTete)
    }

    /** Le récapitulatif d'un renouvellement, avant « Valider l'ordonnance ». */
    fun ouvrirRecapitulatif() = if (etape == Etape.EnTete && renouvellement != null && peutValider) copy(etape = Etape.Recapitulatif) else this

    /** Étape précédente ; null quand on quitte la saisie depuis l'en-tête. */
    fun retour(): SaisieOrdonnance? = if (etape == Etape.EnTete) null else retourLigne()

    /**
     * Un renouvellement démarre selon la réponse à « Elle commence quand ? » : dès maintenant, l'ordonnance remplacée
     * est archivée [aujourdhui] ; plus tard, la nouvelle ordonnance est enregistrée en attente.
     */
    fun valider(ordonnances: Ordonnances, aujourdhui: LocalDate, identifiants: Identifiants, demarrage: Demarrage = Demarrage.DES_MAINTENANT): Resultat =
        renouvellement?.let { ordonnances.renouveler(it, demarrage, aujourdhui, identifiants) }
            ?: ordonnances.creer(brouillon, identifiants)

    /** L'en-tête change dans le brouillon, et dans le renouvellement en cours. */
    private fun enTete(f: (BrouillonOrdonnance) -> BrouillonOrdonnance): SaisieOrdonnance {
        val b = f(brouillon)
        return copy(brouillon = b, remplacement = renouvellement?.let { r -> Remplacement.Renouvellement(r.avecEnTete { b }) } ?: remplacement)
    }

    private fun surRenouvellement(f: (BrouillonRenouvellement) -> BrouillonRenouvellement) =
        renouvellement?.let { copy(remplacement = Remplacement.Renouvellement(f(it))) } ?: this

    companion object {
        fun nouvelle(aujourdhui: LocalDate, existantes: Ordonnances = Ordonnances(emptyList())) =
            SaisieOrdonnance(BrouillonOrdonnance.nouvelle(aujourdhui), existantes = existantes)

        /**
         * « Renouveler » sur la fiche de [remplacee] : son prescripteur et sa durée de validité, ses lignes reprises
         * toutes gardées. La date reste à saisir ; [aujourdhui] n'est que la date proposée par le sélecteur.
         */
        fun renouveler(remplacee: Ordonnance, aujourdhui: LocalDate, existantes: Ordonnances): SaisieOrdonnance {
            val enTete = BrouillonOrdonnance.enTeteDe(remplacee).avecDate(aujourdhui)
            return SaisieOrdonnance(
                brouillon = enTete,
                existantes = existantes,
                remplacement = Remplacement.Renouvellement(BrouillonRenouvellement.de(enTete, remplacee)),
                depuisFiche = true,
                dateASaisir = true,
            )
        }
    }
}

/** Seuls les chiffres comptent, trois au plus ; null pour une durée effacée. */
internal fun dureeTapee(texte: String): Int? = texte.filter(Char::isDigit).take(3).toIntOrNull()
