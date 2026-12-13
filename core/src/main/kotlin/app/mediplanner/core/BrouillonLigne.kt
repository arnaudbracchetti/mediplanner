package app.mediplanner.core

import kotlinx.datetime.LocalTime

/**
 * L'écran de posologie d'une ligne, tant qu'elle n'est pas ajoutée à l'ordonnance.
 * Valeur immuable : chaque opération renvoie un nouveau brouillon.
 * [produitScanne] : le produit scanné pour trouver la ligne ; son équivalence avec la ligne est créée
 * à la validation de l'ordonnance.
 */
data class BrouillonLigne(
    val libelle: String,
    val unite: UniteLigne = UniteLigne.COMPRIME,
    val rattachement: Rattachement? = null,
    val produitScanne: Produit? = null,
    private val doses: Map<Moment, Quantite> = emptyMap(),
    private val heuresForcees: Map<Moment, LocalTime> = emptyMap(),
) {
    fun dose(moment: Moment): Quantite = doses[moment] ?: Quantite.ZERO

    /** Le libellé se corrige à tout moment ; le rattachement ne change pas. */
    fun avecLibelle(texte: String) = copy(libelle = texte)

    /**
     * Chaque dose déjà saisie est ramenée sur les valeurs de la nouvelle unité (pas de quart de sachet,
     * pas plus que le maximum). Une dose ramenée à 0 perd son heure forcée.
     */
    fun avecUnite(unite: UniteLigne) =
        Moment.entries.fold(copy(unite = unite)) { b, m -> b.avecDose(m, unite.arrondir(dose(m))) }

    /** Ajoute toujours le même pas ; sans effet si ce pas dépasse la valeur maximale de l'unité. */
    fun plus(moment: Moment) = if (peutPlus(moment)) avecDose(moment, dose(moment) + unite.pas) else this

    fun peutPlus(moment: Moment): Boolean = dose(moment) + unite.pas <= unite.maximum

    /** Garde le même pas que +, et s'arrête à 0. */
    fun moins(moment: Moment) = avecDose(moment, maxOf(Quantite.ZERO, dose(moment) - unite.pas))

    /** Le choix fin, ouvert en touchant la valeur d'un moment : seul chemin vers un quart. */
    val valeursProposees: List<Quantite> get() = unite.valeurs

    fun choisir(moment: Moment, valeur: Quantite) = avecDose(moment, valeur)

    fun heureForcee(moment: Moment): LocalTime? = heuresForcees[moment]

    /**
     * Change l'heure d'un moment actif. Remettre l'heure du moment ([heures]) annule l'heure forcée.
     * Sans dose à ce moment, rien ne change.
     */
    fun avecHeure(moment: Moment, heure: LocalTime, heures: HeuresDesMoments) = when {
        dose(moment).estZero -> this
        heure == heures.heure(moment) -> copy(heuresForcees = heuresForcees - moment)
        else -> copy(heuresForcees = heuresForcees + (moment to heure))
    }

    /** « Ajouter la ligne » n'est possible qu'avec au moins une dose. */
    val peutAjouter: Boolean get() = libelle.isNotBlank() && Moment.entries.any { !dose(it).estZero }

    fun ligne(id: LigneId): LigneOrdonnance {
        check(peutAjouter) { "Ligne sans dose" }
        return LigneOrdonnance(
            id = id,
            libelle = libelle.trim(),
            unite = unite,
            posologie = Posologie(doses.filterValues { !it.estZero }),
            heuresForcees = heuresForcees,
            rattachement = rattachement,
        )
    }

    /** Une dose ramenée à 0 efface l'heure forcée du moment. */
    private fun avecDose(moment: Moment, dose: Quantite) = copy(
        doses = doses + (moment to dose),
        heuresForcees = if (dose.estZero) heuresForcees - moment else heuresForcees,
    )

    companion object {
        /** Ligne libre : le texte tapé devient le libellé, sans rattachement. */
        fun libre(texte: String) = BrouillonLigne(libelle = texte.trim())

        /** Ligne choisie dans la base : libellé court, unité déduite de la forme sinon comprimé, rattachement (ADR 0012). */
        fun depuis(entree: EntreeMedicament) = BrouillonLigne(
            libelle = entree.libelleCourt,
            unite = entree.unite ?: UniteLigne.COMPRIME,
            rattachement = entree.rattachement,
        )

        /**
         * Ligne trouvée par un scan : elle prend le nom de la spécialité [choisie] parmi les substituables
         * du produit reconnu, s'y rattache, et garde le produit pour l'équivalence.
         */
        fun depuisProduit(reconnu: ProduitReconnu, choisie: Specialite = reconnu.specialite): BrouillonLigne {
            require(choisie in reconnu.substituables) { "Spécialité non substituable au produit scanné" }
            return depuis(choisie).copy(produitScanne = reconnu.produit)
        }
    }
}
