package app.mediplanner.core

/**
 * L'écran de posologie d'une ligne, tant qu'elle n'est pas ajoutée à l'ordonnance.
 * Valeur immuable : chaque opération renvoie un nouveau brouillon.
 */
data class BrouillonLigne(
    val libelle: String,
    val unite: UniteLigne = UniteLigne.COMPRIME,
    val rattachement: Rattachement? = null,
    private val doses: Map<Moment, Quantite> = emptyMap(),
) {
    fun dose(moment: Moment): Quantite = doses[moment] ?: Quantite.ZERO

    /** Le libellé se corrige à tout moment ; le rattachement ne change pas. */
    fun avecLibelle(texte: String) = copy(libelle = texte)

    fun plus(moment: Moment) = avecDose(moment, dose(moment) + unite.pas)

    /** Garde le même pas que +, et s'arrête à 0. */
    fun moins(moment: Moment) = avecDose(moment, maxOf(Quantite.ZERO, dose(moment) - unite.pas))

    /** « Ajouter la ligne » n'est possible qu'avec au moins une dose. */
    val peutAjouter: Boolean get() = libelle.isNotBlank() && Moment.entries.any { !dose(it).estZero }

    fun ligne(id: LigneId): LigneOrdonnance {
        check(peutAjouter) { "Ligne sans dose" }
        return LigneOrdonnance(
            id = id,
            libelle = libelle.trim(),
            unite = unite,
            posologie = Posologie(doses.filterValues { !it.estZero }),
            rattachement = rattachement,
        )
    }

    private fun avecDose(moment: Moment, dose: Quantite) = copy(doses = doses + (moment to dose))

    companion object {
        /** Ligne libre : le texte tapé devient le libellé, sans rattachement. */
        fun libre(texte: String) = BrouillonLigne(libelle = texte.trim())

        /** Ligne choisie dans la base : libellé court, unité déduite de la forme sinon comprimé, rattachement (ADR 0012). */
        fun depuis(entree: EntreeMedicament) = BrouillonLigne(
            libelle = entree.libelleCourt,
            unite = entree.unite ?: UniteLigne.COMPRIME,
            rattachement = entree.rattachement,
        )
    }
}
