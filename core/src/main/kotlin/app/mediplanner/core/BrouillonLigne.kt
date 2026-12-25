package app.mediplanner.core

import kotlinx.datetime.DayOfWeek

/** Le rythme choisi dans la feuille du bas, avant d'être complet (certains jours sans jour coché). */
enum class ChoixRythme { TOUS_LES_JOURS, CERTAINS_JOURS, SI_BESOIN }

/**
 * L'écran de posologie d'une ligne, tant qu'elle n'est pas ajoutée à l'ordonnance.
 * Valeur immuable : chaque opération renvoie un nouveau brouillon.
 * [produitScanne] : le produit scanné pour trouver la ligne ; son équivalence avec la ligne est créée
 * à la validation de l'ordonnance.
 * [uniteFixe] : ligne déjà sur l'ordonnance, dont l'unité de ligne ne change pas (pour changer de médicament,
 * on retire la ligne et on en ajoute une nouvelle).
 * [delai] : le délai facultatif entre deux prises d'un « si besoin », jamais proposé par l'appli.
 * [seuilValeur] et [uniteSeuil] : le seuil minimum facultatif d'un « si besoin », tel que saisi.
 */
data class BrouillonLigne(
    val libelle: String,
    val unite: UniteLigne = UniteLigne.COMPRIME,
    val rattachement: Rattachement? = null,
    val produitScanne: Produit? = null,
    private val doses: Map<Moment, Quantite> = emptyMap(),
    val choixRythme: ChoixRythme = ChoixRythme.TOUS_LES_JOURS,
    val jours: Set<DayOfWeek> = emptySet(),
    val parPrise: Quantite = Quantite.ZERO,
    val delai: DelaiEntrePrises? = null,
    val uniteFixe: Boolean = false,
    val seuilValeur: Int? = null,
    val uniteSeuil: UniteSeuil = UniteSeuil.UNITES,
) {
    fun dose(moment: Moment): Quantite = doses[moment] ?: Quantite.ZERO

    /** Le libellé se corrige à tout moment ; le rattachement ne change pas. */
    fun avecLibelle(texte: String) = copy(libelle = texte)

    /**
     * Chaque dose déjà saisie est ramenée sur les valeurs de la nouvelle unité (pas de quart de sachet,
     * pas plus que le maximum). Sans effet si l'unité est fixe.
     */
    fun avecUnite(unite: UniteLigne) = if (uniteFixe) this else
        Moment.entries.fold(copy(unite = unite, parPrise = unite.arrondir(parPrise))) { b, m -> b.avecDose(m, unite.arrondir(dose(m))) }

    /** Ajoute toujours le même pas ; sans effet si ce pas dépasse la valeur maximale de l'unité. */
    fun plus(moment: Moment) = avecDose(moment, unite.plusUnPas(dose(moment)))

    fun peutPlus(moment: Moment): Boolean = unite.peutPlus(dose(moment))

    /** Garde le même pas que +, et s'arrête à 0. */
    fun moins(moment: Moment) = avecDose(moment, maxOf(Quantite.ZERO, dose(moment) - unite.pas))

    /** Le choix fin, ouvert en touchant la valeur d'un moment : seul chemin vers un quart. */
    val valeursProposees: List<Quantite> get() = unite.valeurs

    fun choisir(moment: Moment, valeur: Quantite) = avecDose(moment, valeur)

    /** Le compteur « par prise » du si besoin : mêmes pas, même maximum et même choix fin que les moments. */
    fun plusParPrise() = copy(parPrise = unite.plusUnPas(parPrise))

    val peutPlusParPrise: Boolean get() = unite.peutPlus(parPrise)

    fun moinsParPrise() = copy(parPrise = maxOf(Quantite.ZERO, parPrise - unite.pas))

    fun choisirParPrise(valeur: Quantite) = copy(parPrise = valeur)

    /** Le compteur « Espacer d'au moins » du si besoin : une heure de plus, 1 h depuis « pas de délai », sans dépasser le maximum. */
    fun plusDelai() = if (peutPlusDelai) copy(delai = DelaiEntrePrises((delai?.heures ?: 0) + 1)) else this

    val peutPlusDelai: Boolean get() = delai?.heures != DelaiEntrePrises.MAXIMUM

    /** Une heure de moins ; sous 1 h, il n'y a plus de délai. */
    fun moinsDelai() = copy(delai = delai?.takeIf { it.heures > 1 }?.let { DelaiEntrePrises(it.heures - 1) })

    /** Le seuil minimum d'un « si besoin » : vide ou 0, pas de seuil. */
    fun avecSeuilMinimum(valeur: Int?) = copy(seuilValeur = valeur?.takeIf { it > 0 })

    fun avecUniteSeuil(unite: UniteSeuil) = copy(uniteSeuil = unite)

    /**
     * Changer de rythme garde les doses et les jours déjà saisis : revenir en arrière ne les perd pas.
     * Un rythme planifié retire le délai entre deux prises.
     */
    fun avecRythme(choix: ChoixRythme) = copy(choixRythme = choix, delai = delai.takeIf { choix == ChoixRythme.SI_BESOIN })

    /** Coche ou décoche un jour de « Certains jours ». */
    fun basculerJour(jour: DayOfWeek) = copy(jours = if (jour in jours) jours - jour else jours + jour)

    /**
     * « Ajouter la ligne » n'est possible qu'avec au moins une dose (la dose par prise en « Si besoin »),
     * et au moins un jour coché en « Certains jours ».
     */
    val peutAjouter: Boolean
        get() = libelle.isNotBlank() && when (choixRythme) {
            ChoixRythme.TOUS_LES_JOURS -> auMoinsUneDose
            ChoixRythme.CERTAINS_JOURS -> auMoinsUneDose && jours.isNotEmpty()
            ChoixRythme.SI_BESOIN -> !parPrise.estZero
        }

    private val auMoinsUneDose: Boolean get() = Moment.entries.any { !dose(it).estZero }

    fun ligne(id: LigneId): LigneOrdonnance {
        check(peutAjouter) { "Ligne sans dose" }
        // en si besoin, les doses par moment restent dans le brouillon mais ne s'appliquent pas ; le seuil minimum, l'inverse
        val siBesoin = choixRythme == ChoixRythme.SI_BESOIN
        return LigneOrdonnance(
            id = id,
            libelle = libelle.trim(),
            unite = unite,
            posologie = Posologie(if (siBesoin) emptyMap() else doses.filterValues { !it.estZero }),
            rythme = rythme(),
            rattachement = rattachement,
            seuilMinimum = seuilValeur?.takeIf { siBesoin }?.let { SeuilMinimum(it, uniteSeuil) },
        )
    }

    /** Les 7 jours cochés, c'est tous les jours. */
    private fun rythme(): Rythme = when (choixRythme) {
        ChoixRythme.TOUS_LES_JOURS -> Rythme.TousLesJours
        ChoixRythme.CERTAINS_JOURS -> if (jours.size == DayOfWeek.entries.size) Rythme.TousLesJours else Rythme.CertainsJours(jours)
        ChoixRythme.SI_BESOIN -> Rythme.SiBesoin(parPrise, delai)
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

        /** L'écran de posologie prérempli avec une ligne de l'ordonnance, pour la modifier. */
        fun depuisLigne(l: LigneOrdonnance) = BrouillonLigne(
            libelle = l.libelle,
            unite = l.unite,
            rattachement = l.rattachement,
            doses = l.posologie.moments.associateWith(l.posologie::dose),
            choixRythme = when (l.rythme) {
                Rythme.TousLesJours -> ChoixRythme.TOUS_LES_JOURS
                is Rythme.CertainsJours -> ChoixRythme.CERTAINS_JOURS
                is Rythme.SiBesoin -> ChoixRythme.SI_BESOIN
            },
            jours = (l.rythme as? Rythme.CertainsJours)?.jours.orEmpty(),
            parPrise = (l.rythme as? Rythme.SiBesoin)?.parPrise ?: Quantite.ZERO,
            delai = (l.rythme as? Rythme.SiBesoin)?.delai,
            uniteFixe = true,
            seuilValeur = l.seuilMinimum?.valeur,
            uniteSeuil = l.seuilMinimum?.unite ?: UniteSeuil.UNITES,
        )

        /**
         * Ligne trouvée par un scan : elle prend le libellé court et l'unité de l'entrée [choisie] (le groupe générique
         * du produit reconnu ou l'une de ses spécialités substituables, sa dénomination commune ou l'une des spécialités de
         * celle-ci), s'y rattache, et garde le produit pour l'équivalence.
         */
        fun depuisProduit(reconnu: ProduitReconnu, choisie: EntreeMedicament = reconnu.preselection): BrouillonLigne {
            require(choisie in reconnu.substituables || choisie == reconnu.groupe || choisie == reconnu.denomination || choisie in reconnu.specialitesDeLaDenomination) {
                "Entrée non substituable au produit scanné"
            }
            return depuis(choisie).copy(produitScanne = reconnu.produit)
        }
    }
}
