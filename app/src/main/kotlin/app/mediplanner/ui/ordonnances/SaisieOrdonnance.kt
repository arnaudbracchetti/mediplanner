package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Identifiants
import app.mediplanner.core.Moment
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import kotlinx.datetime.LocalDate

/** Écran affiché pendant la saisie d'une ordonnance. */
sealed interface Etape {
    /** En-tête de l'ordonnance et lignes déjà ajoutées. */
    data object EnTete : Etape
    data class Recherche(val texte: String) : Etape
    data class Posologie(val ligne: BrouillonLigne) : Etape
}

/**
 * Le parcours de saisie : brouillon d'ordonnance et étape affichée.
 * Rien n'est enregistré avant [valider] ; quitter la saisie, c'est oublier cette valeur.
 */
data class SaisieOrdonnance(val brouillon: BrouillonOrdonnance, val etape: Etape = Etape.EnTete) {

    fun avecDate(date: LocalDate) = copy(brouillon = brouillon.avecDate(date))
    fun avecPrescripteur(texte: String) = copy(brouillon = brouillon.avecPrescripteur(texte))
    fun avecFinDeValidite(date: LocalDate?) = copy(brouillon = brouillon.avecFinDeValidite(date))

    fun ouvrirRecherche() = copy(etape = Etape.Recherche(""))

    fun taper(texte: String) = siEtape<Etape.Recherche> { copy(etape = Etape.Recherche(texte)) }

    /** Le texte tapé devient le libellé d'une ligne libre. */
    fun utiliserTelQuel() = siEtape<Etape.Recherche> {
        if (it.texte.isBlank()) this else copy(etape = Etape.Posologie(BrouillonLigne.libre(it.texte)))
    }

    fun plus(moment: Moment) = siEtape<Etape.Posologie> { copy(etape = Etape.Posologie(it.ligne.plus(moment))) }
    fun moins(moment: Moment) = siEtape<Etape.Posologie> { copy(etape = Etape.Posologie(it.ligne.moins(moment))) }

    fun ajouterLigne() = siEtape<Etape.Posologie> {
        if (!it.ligne.peutAjouter) this else copy(brouillon = brouillon.ajouterLigne(it.ligne), etape = Etape.EnTete)
    }

    /** Étape précédente ; null quand on quitte la saisie depuis l'en-tête. */
    fun retour(): SaisieOrdonnance? = when (val e = etape) {
        Etape.EnTete -> null
        is Etape.Recherche -> copy(etape = Etape.EnTete)
        is Etape.Posologie -> copy(etape = Etape.Recherche(e.ligne.libelle))
    }

    fun valider(ordonnances: Ordonnances, identifiants: Identifiants): Resultat = ordonnances.creer(brouillon, identifiants)

    private inline fun <reified E : Etape> siEtape(f: SaisieOrdonnance.(E) -> SaisieOrdonnance): SaisieOrdonnance =
        (etape as? E)?.let { f(it) } ?: this

    companion object {
        fun nouvelle(aujourdhui: LocalDate) = SaisieOrdonnance(BrouillonOrdonnance.nouvelle(aujourdhui))
    }
}
