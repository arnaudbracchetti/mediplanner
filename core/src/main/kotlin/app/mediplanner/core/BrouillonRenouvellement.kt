package app.mediplanner.core

/** Ce qui précède « Valider l'ordonnance » d'un renouvellement : les seuls changements, et l'ordonnance qui sera archivée. */
data class RecapitulatifRenouvellement(val lignes: List<LigneRevue>, val remplacee: Ordonnance)

/** « Elle commence quand ? » à la validation d'un renouvellement. */
enum class Demarrage {
    /** La nouvelle ordonnance démarre à la validation, l'ordonnance remplacée est archivée aujourd'hui. */
    DES_MAINTENANT,

    /**
     * « Quand j'aurai les médicaments » : la nouvelle ordonnance reste en attente, hors du traitement, et l'ordonnance remplacée
     * reste active avec ses prises jusqu'à [Ordonnances.demarrer].
     */
    PLUS_TARD,
}

/**
 * Renouvellement d'une ordonnance à renouveler active ([remplacee]) par une nouvelle ([enTete]), tenu en mémoire
 * tant qu'il n'est pas validé. La revue part des lignes de l'ordonnance remplacée, toutes gardées :
 * chacune deviendra une ligne reprise. Rien n'est écrit avant [Ordonnances.renouveler].
 */
data class BrouillonRenouvellement(val enTete: BrouillonOrdonnance, val remplacee: Ordonnance, val revue: RevueLignes) {
    /** Une ordonnance ponctuelle ne remplace rien, et une ordonnance n'est jamais vide ; un renouvellement à l'identique se valide. */
    val peutValider: Boolean get() = enTete.enTeteValide && !enTete.estPonctuelle && revue.restantes.isNotEmpty()

    fun recapitulatif() = RecapitulatifRenouvellement(revue.lignes.filter { it.mention != Mention.Inchangee }, remplacee)

    fun avecEnTete(f: (BrouillonOrdonnance) -> BrouillonOrdonnance) = copy(enTete = f(enTete))
    fun ligneARemettre(ligne: BrouillonLigne): Int? = revue.ligneARemettre(ligne)
    fun remettreAvec(index: Int, ligne: BrouillonLigne) = copy(revue = revue.remettreAvec(index, ligne))

    fun modifierLigne(index: Int, ligne: BrouillonLigne) = copy(revue = revue.modifier(index, ligne))
    fun retirerLigne(index: Int) = copy(revue = revue.retirer(index))
    fun remettreLigne(index: Int) = copy(revue = revue.remettre(index))
    fun ajouterLigne(ligne: BrouillonLigne) = copy(revue = revue.ajouter(ligne))

    companion object {
        fun de(enTete: BrouillonOrdonnance, remplacee: Ordonnance) = BrouillonRenouvellement(enTete, remplacee, RevueLignes.de(remplacee.lignes))
    }
}
