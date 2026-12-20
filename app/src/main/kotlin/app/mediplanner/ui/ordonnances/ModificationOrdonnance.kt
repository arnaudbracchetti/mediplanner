package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonModification
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Doublon
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Identifiants
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.UniteDuree
import kotlinx.datetime.LocalDate

/**
 * Le parcours de modification d'une ordonnance active ou en attente : la revue de ses lignes sous son en-tête ([Etape.EnTete]),
 * l'écran de posologie d'une ligne, puis le récapitulatif. Rien n'est enregistré avant [valider] ;
 * quitter la revue, c'est oublier cette valeur. [existantes] : les ordonnances enregistrées, pour avertir d'un doublon,
 * que l'appelant cherche dans la base médicaments (même groupe générique, même dénomination commune) et passe à [ajouterLigne].
 */
data class ModificationOrdonnance(
    val brouillon: BrouillonModification,
    override val etape: Etape = Etape.EnTete,
    override val heures: HeuresDesMoments = HeuresDesMoments.PAR_DEFAUT,
    override val existantes: Ordonnances = Ordonnances(emptyList()),
) : ParcoursLigne<ModificationOrdonnance> {

    override fun avecEtape(etape: Etape) = copy(etape = etape)

    /**
     * L'ordonnance modifiée ne compte pas comme doublon ; une ordonnance en attente reprend l'ordonnance qu'elle remplace,
     * qui ne compte pas non plus.
     */
    override val horsDoublon: Set<OrdonnanceId>
        get() = setOfNotNull(brouillon.ordonnance.id, brouillon.ordonnance.remplace.takeIf { brouillon.ordonnance.statut == StatutOrdonnance.EN_ATTENTE })

    fun avecDate(date: LocalDate) = enTete { it.avecDate(date) }
    fun avecPrescripteur(texte: String) = enTete { it.avecPrescripteur(texte) }
    fun ponctuelle() = enTete { it.ponctuelle() }
    fun aRenouveler() = enTete { it.aRenouveler() }
    fun avecDuree(texte: String) = enTete { it.avecDuree(dureeTapee(texte)) }
    fun avecUniteDuree(unite: UniteDuree) = enTete { it.avecUniteDuree(unite) }

    /** « Modifier » sur une ligne de la revue : son écran de posologie, prérempli. */
    fun modifierLigne(index: Int) = copy(etape = Etape.Posologie(brouillon.revue.lignes[index].brouillon, cible = index))

    fun retirerLigne(index: Int) = copy(brouillon = brouillon.retirerLigne(index))
    fun remettreLigne(index: Int) = copy(brouillon = brouillon.remettreLigne(index))

    /**
     * La ligne modifiée revient dans la revue. Une ligne ajoutée qui correspond à une ligne retirée
     * ouvre d'abord la proposition « Remettre la ligne » ; sinon, déjà sur une autre ordonnance active,
     * l'avertissement de doublon.
     */
    override fun ajouterLigne(doublon: Doublon?): ModificationOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        if (!e.ligne.peutAjouter) return this
        if (e.cible != null) return copy(brouillon = brouillon.modifierLigne(e.cible, e.ligne), etape = Etape.EnTete)
        val aRemettre = brouillon.ligneARemettre(e.ligne) ?: return ajouterNouvelleLigne(doublon)
        return copy(etape = e.copy(proposition = aRemettre))
    }

    /** « Remettre la ligne » : la ligne retirée revient avec la posologie saisie. */
    fun remettreLaLigne(): ModificationOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        val index = e.proposition ?: return this
        return copy(brouillon = brouillon.remettreAvec(index, e.ligne), etape = Etape.EnTete)
    }

    /**
     * La ligne saisie s'ajoute comme nouvelle, même si elle correspond à une ligne retirée, sauf [doublon]
     * (voir [doublonDeLaLigne]) d'une autre ordonnance.
     */
    fun ajouterNouvelleLigne(doublon: Doublon?): ModificationOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        if (doublon == null) return ajouterQuandMeme()
        return copy(etape = e.copy(proposition = null, doublon = doublon))
    }

    override fun ajouterQuandMeme(): ModificationOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        if (!e.ligne.peutAjouter) return this
        return copy(brouillon = brouillon.ajouterLigne(e.ligne), etape = Etape.EnTete)
    }

    fun fermerProposition(): ModificationOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        return copy(etape = e.copy(proposition = null))
    }

    fun ouvrirRecapitulatif() = if (etape == Etape.EnTete && brouillon.peutValider) copy(etape = Etape.Recapitulatif) else this

    /** Étape précédente ; null quand on quitte la revue, ce qui annule tout. */
    fun retour(): ModificationOrdonnance? = if (etape == Etape.EnTete) null else retourLigne()

    fun valider(ordonnances: Ordonnances, aujourdhui: LocalDate, identifiants: Identifiants): Resultat =
        ordonnances.modifier(brouillon, aujourdhui, identifiants)

    private fun enTete(f: (BrouillonOrdonnance) -> BrouillonOrdonnance) =
        copy(brouillon = brouillon.avecEnTete(f))

    companion object {
        fun de(o: Ordonnance, existantes: Ordonnances = Ordonnances(emptyList())) =
            ModificationOrdonnance(BrouillonModification.de(o, existantes), existantes = existantes)
    }
}
