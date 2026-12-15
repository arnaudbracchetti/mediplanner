package app.mediplanner.core

import kotlinx.datetime.LocalDate

/**
 * Saisie d'une ordonnance tenue en mémoire tant qu'elle n'est pas validée.
 * L'abandonner ne produit aucun effet : rien n'est écrit avant [Ordonnances.creer].
 */
data class BrouillonOrdonnance(
    val date: LocalDate,
    val prescripteur: String = "",
    val estPonctuelle: Boolean = false,
    val dureeNombre: Int? = null,
    val dureeUnite: UniteDuree = UniteDuree.MOIS,
    val lignes: List<BrouillonLigne> = emptyList(),
) {
    fun avecDate(date: LocalDate) = copy(date = date)
    fun avecPrescripteur(prescripteur: String) = copy(prescripteur = prescripteur)
    /**
     * Nature « ponctuelle » : ni validité ni alerte, une durée de traitement facultative, en jours par défaut.
     * « À renouveler » : une durée de validité obligatoire, en mois par défaut.
     */
    fun ponctuelle() = if (estPonctuelle) this else copy(estPonctuelle = true, dureeUnite = UniteDuree.JOURS)
    fun aRenouveler() = if (!estPonctuelle) this else copy(estPonctuelle = false, dureeUnite = UniteDuree.MOIS)

    /** La durée telle qu'écrite par le médecin : de validité si à renouveler, de traitement si ponctuelle. */
    fun avecDuree(nombre: Int?) = copy(dureeNombre = nombre)
    fun avecUniteDuree(unite: UniteDuree) = copy(dureeUnite = unite)

    /** null sans nombre saisi ou avec un nombre nul. */
    val duree: Duree? get() = dureeNombre?.takeIf { it >= 1 }?.let { Duree(it, dureeUnite) }

    fun ajouterLigne(ligne: BrouillonLigne): BrouillonOrdonnance {
        check(ligne.peutAjouter) { "Ligne sans dose" }
        return copy(lignes = lignes + ligne)
    }

    /** Une durée saisie n'est jamais nulle. */
    val dureeValide: Boolean get() = dureeNombre == null || dureeNombre >= 1

    /**
     * Une ordonnance a un prescripteur. À renouveler, elle a une durée de validité ;
     * ponctuelle, sa durée de traitement est facultative.
     */
    val enTeteValide: Boolean
        get() = prescripteur.isNotBlank() && dureeValide && (estPonctuelle || dureeNombre != null)

    /** Une ordonnance n'est jamais vide. */
    val peutValider: Boolean get() = enTeteValide && lignes.isNotEmpty()

    /** La nature saisie ; seulement pour un en-tête valide ([enTeteValide]). */
    internal fun nature(): Nature = if (estPonctuelle) Nature.Ponctuelle(duree) else Nature.ARenouveler(duree!!)

    companion object {
        fun nouvelle(aujourdhui: LocalDate) = BrouillonOrdonnance(date = aujourdhui)

        /**
         * L'en-tête d'une ordonnance enregistrée, pour le modifier ; ses lignes passent par la revue, pas par ce brouillon.
         * Sans durée, l'unité proposée est celle de la nature.
         */
        fun enTeteDe(o: Ordonnance): BrouillonOrdonnance {
            val duree = when (val n = o.nature) {
                is Nature.ARenouveler -> n.validite
                is Nature.Ponctuelle -> n.duree
            }
            val ponctuelle = o.nature is Nature.Ponctuelle
            return BrouillonOrdonnance(
                date = o.date,
                prescripteur = o.prescripteur,
                estPonctuelle = ponctuelle,
                dureeNombre = duree?.nombre,
                dureeUnite = duree?.unite ?: if (ponctuelle) UniteDuree.JOURS else UniteDuree.MOIS,
            )
        }
    }
}
