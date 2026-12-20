package app.mediplanner.ui.stock

import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite
import app.mediplanner.core.normaliser

/**
 * « Saisir à la main » ouvert pendant une entrée de boîtes, pour une boîte qui ne se scanne pas (PRO-3). [texte] : la
 * recherche tapée ; [resultats] : les spécialités trouvées pour le texte [cherche], et s'il en reste [encore] ; [specialite] : celle touchée, avec ses
 * [conditionnements] ; [horsBase] : le formulaire d'un produit que la base ne connaît pas.
 */
data class SaisieOuverte(
    val texte: String = "",
    val resultats: List<Specialite> = emptyList(),
    val cherche: String? = null,
    val encore: Boolean = false,
    val specialite: Specialite? = null,
    val conditionnements: List<Presentation> = emptyList(),
    val horsBase: HorsBaseTape? = null,
)

/** Le nom et les unités par boîte tapés pour un produit hors base, tels quels. */
data class HorsBaseTape(val nom: String = "", val unites: String = "")

/** Une spécialité ou un conditionnement à toucher : sa [cle] (CIS ou CIP13), son [libelle] et un [detail]. */
data class OptionSaisie(val cle: String, val libelle: String, val detail: String)

/** Le formulaire hors base : les champs tels que tapés, et si le bouton est [permis] (un nom et des unités). */
data class FormulaireHorsBase(val nom: String, val unites: String, val bouton: String, val permis: Boolean)

/**
 * L'écran « Saisir à la main », déjà mis en mots. [recherche] : le champ de recherche, absent hors de la recherche ;
 * [options] : les spécialités, puis les conditionnements de celle choisie ; [vide] : ce qui remplace une liste vide ;
 * [voirPlus] : le bouton qui montre la suite d'une liste incomplète ; [horsBaseLien] : le lien vers le formulaire hors base,
 * seulement quand la liste est complète, pour ne pas croire absent un médicament qu'on n'a pas encore vu ;
 * [horsBase] : ce formulaire, ouvert.
 */
data class SaisieEtat(
    val titre: String,
    val consigne: String,
    val recherche: String?,
    val options: List<OptionSaisie>,
    val vide: String?,
    val voirPlus: String? = null,
    val horsBaseLien: String?,
    val horsBase: FormulaireHorsBase?,
)

private const val HORS_BASE = "Il n'est pas dans la base"

/** Recherche, puis conditionnement de la spécialité touchée ; ou formulaire hors base. */
fun saisieALaMain(s: SaisieOuverte): SaisieEtat {
    val horsBase = s.horsBase
    val specialite = s.specialite
    return when {
        horsBase != null -> SaisieEtat(
            titre = "Hors de la base",
            consigne = "Écris le nom imprimé sur la boîte et le nombre d'unités qu'elle contient.",
            recherche = null,
            options = emptyList(),
            vide = null,
            horsBaseLien = null,
            horsBase = FormulaireHorsBase(horsBase.nom, horsBase.unites, "Ajouter", horsBase.nom.isNotBlank() && (unitesTapees(horsBase.unites) ?: 0) > 0),
        )
        specialite != null -> SaisieEtat(
            titre = specialite.libelleCourt,
            consigne = "Choisis le conditionnement de ta boîte.",
            recherche = null,
            options = s.conditionnements.map { p -> OptionSaisie(p.cip13, p.conditionnement, p.unites?.let { "$it par boîte" } ?: "unités à compter") },
            vide = "Aucun conditionnement connu pour ce médicament.".takeIf { s.conditionnements.isEmpty() },
            horsBaseLien = HORS_BASE.takeIf { s.conditionnements.isEmpty() },
            horsBase = null,
        )
        else -> SaisieEtat(
            titre = "Saisir à la main",
            consigne = "Cherche le nom écrit sur la boîte.",
            recherche = s.texte,
            options = s.resultats.map { OptionSaisie(it.cis, it.libelleCourt, it.forme) },
            // « aucun » seulement quand la recherche du texte affiché est faite, comme l'autocomplétion des ordonnances
            vide = "Aucun médicament de ce nom dans la base."
                .takeIf { s.resultats.isEmpty() && s.cherche == s.texte && normaliser(s.texte).length >= 2 },
            voirPlus = "Voir plus".takeIf { s.encore },
            horsBaseLien = HORS_BASE.takeUnless { s.encore },
            horsBase = null,
        )
    }
}
