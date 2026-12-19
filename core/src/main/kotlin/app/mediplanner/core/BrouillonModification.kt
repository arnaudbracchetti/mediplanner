package app.mediplanner.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Une différence entre l'en-tête de l'ordonnance et l'en-tête modifié. [NatureChange] couvre aussi la durée. */
sealed interface ChangementEnTete {
    data class Date(val avant: LocalDate, val apres: LocalDate) : ChangementEnTete
    data class Prescripteur(val avant: String, val apres: String) : ChangementEnTete
    data class NatureChange(val avant: Nature, val apres: Nature) : ChangementEnTete
}

/** Une différence entre une ligne de l'ordonnance et sa version modifiée, pour l'afficher côte à côte (« matin ½ → 1 »). */
sealed interface Changement {
    data class Libelle(val avant: String, val apres: String) : Changement
    data class Dose(val moment: Moment, val avant: Quantite, val apres: Quantite) : Changement

    /** Heure forcée d'un moment qui a une dose après la modification ; null pour l'heure du moment. */
    data class Heure(val moment: Moment, val avant: LocalTime?, val apres: LocalTime?) : Changement
    data class RythmeChange(val avant: Rythme, val apres: Rythme) : Changement
    data class SeuilMinimumChange(val avant: SeuilMinimum?, val apres: SeuilMinimum?) : Changement
}

/** Ce que fait la validation d'une modification. */
enum class IssueValidation {
    /** L'ordonnance est modifiée en place et reste active. */
    MODIFICATION,

    /** Toutes les lignes sont retirées : l'ordonnance est archivée à la place, une ordonnance active n'est jamais vide. */
    ARCHIVAGE,

    /** La durée de traitement modifiée finit avant aujourd'hui : l'ordonnance est modifiée puis archivée maintenant. */
    ARCHIVAGE_FIN_DE_DUREE,
}

/** Ce qui précède « Valider les modifications » : les seuls changements, et ce que fera la validation. */
data class Recapitulatif(val enTete: List<ChangementEnTete>, val lignes: List<LigneRevue>, val issue: IssueValidation)

/** Ce que la revue dit d'une ligne par rapport à l'ordonnance. */
sealed interface Mention {
    data object Inchangee : Mention
    data class Modifiee(val changements: List<Changement>) : Mention
    data object Nouvelle : Mention
    data object Retiree : Mention
}

/** Une ligne de la revue : une ligne de l'ordonnance, ou une ligne ajoutée pendant la revue. */
sealed interface LigneRevue {
    val mention: Mention

    /** Ce qui s'ouvre sur l'écran de posologie quand on touche « Modifier ». */
    val brouillon: BrouillonLigne

    /** La ligne telle qu'elle sera après la validation ; une ligne nouvelle n'a pas encore d'identifiant. */
    val actuelle: LigneOrdonnance

    /** [edition] : la ligne passée par l'écran de posologie, null si on n'y a pas touché. */
    data class Existante(val origine: LigneOrdonnance, val edition: BrouillonLigne? = null, val retiree: Boolean = false) : LigneRevue {
        override val brouillon: BrouillonLigne get() = edition ?: BrouillonLigne.depuisLigne(origine)
        /** Modifiée, une ligne reprise reste reliée à la ligne qu'elle reprend. */
        override val actuelle: LigneOrdonnance get() = edition?.ligne(origine.id)?.copy(reprend = origine.reprend) ?: origine

        override val mention: Mention
            get() {
                if (retiree) return Mention.Retiree
                val changements = changements(origine, actuelle)
                return if (changements.isEmpty()) Mention.Inchangee else Mention.Modifiee(changements)
            }
    }

    data class Nouvelle(override val brouillon: BrouillonLigne) : LigneRevue {
        override val mention: Mention get() = Mention.Nouvelle
        override val actuelle: LigneOrdonnance get() = brouillon.ligne(LigneId(""))
    }
}

/**
 * Libellé, puis doses et heures forcées dans l'ordre de la journée, puis rythme, puis seuil minimum.
 * Une heure forcée ne compte que pour un moment qui garde une dose.
 */
private fun changements(avant: LigneOrdonnance, apres: LigneOrdonnance): List<Changement> = buildList {
    if (avant.libelle != apres.libelle) add(Changement.Libelle(avant.libelle, apres.libelle))
    Moment.entries.forEach { m ->
        val a = avant.posologie.dose(m)
        val b = apres.posologie.dose(m)
        if (a != b) add(Changement.Dose(m, a, b))
    }
    Moment.entries.forEach { m ->
        val a = avant.heuresForcees[m]
        val b = apres.heuresForcees[m]
        if (!apres.posologie.dose(m).estZero && a != b) add(Changement.Heure(m, a, b))
    }
    if (avant.rythme != apres.rythme) add(Changement.RythmeChange(avant.rythme, apres.rythme))
    if (avant.seuilMinimum != apres.seuilMinimum) add(Changement.SeuilMinimumChange(avant.seuilMinimum, apres.seuilMinimum))
}

/**
 * La liste de revue des lignes d'une ordonnance, commune à la modification et au renouvellement :
 * les lignes de l'ordonnance dans leur ordre, puis les lignes ajoutées. Chaque opération désigne une ligne par sa position.
 */
data class RevueLignes(val lignes: List<LigneRevue>) {
    val aChange: Boolean get() = lignes.any { it.mention != Mention.Inchangee }

    /** Les lignes qui resteront sur l'ordonnance sans être retirées. */
    val restantes: List<LigneRevue> get() = lignes.filter { it.mention != Mention.Retiree }

    /** Le rattachement et l'unité de ligne d'une ligne existante ne changent pas : seul l'écran de posologie la modifie. */
    fun modifier(index: Int, ligne: BrouillonLigne): RevueLignes {
        check(ligne.peutAjouter) { "Ligne sans dose" }
        return remplacer(index) {
            when (it) {
                is LigneRevue.Existante -> it.copy(edition = ligne)
                is LigneRevue.Nouvelle -> LigneRevue.Nouvelle(ligne)
            }
        }
    }

    /** Une ligne existante reste dans la revue, barrée ; une ligne ajoutée en sort. */
    fun retirer(index: Int): RevueLignes = when (lignes[index]) {
        is LigneRevue.Existante -> remplacer(index) { (it as LigneRevue.Existante).copy(retiree = true) }
        is LigneRevue.Nouvelle -> RevueLignes(lignes.filterIndexed { i, _ -> i != index })
    }

    fun remettre(index: Int): RevueLignes = remplacer(index) { (it as LigneRevue.Existante).copy(retiree = false) }

    fun ajouter(ligne: BrouillonLigne): RevueLignes {
        check(ligne.peutAjouter) { "Ligne sans dose" }
        return RevueLignes(lignes + LigneRevue.Nouvelle(ligne))
    }

    /**
     * La position de la ligne retirée pendant cette revue à laquelle correspond une ligne qu'on ajoute, null sinon :
     * même unité de ligne, et même rattachement ou même libellé (casse et espaces ignorés).
     */
    fun ligneARemettre(ligne: BrouillonLigne): Int? = lignes.indexOfFirst {
        it is LigneRevue.Existante && it.retiree && it.origine.unite == ligne.unite &&
            (it.origine.rattachement != null && it.origine.rattachement == ligne.rattachement ||
                memeLibelle(it.origine.libelle, ligne.libelle))
    }.takeIf { it >= 0 }

    /**
     * « Remettre la ligne » : la ligne retirée revient avec la posologie saisie pour la ligne qu'on ajoutait,
     * en gardant son rattachement et son unité de ligne, donc son stock.
     */
    fun remettreAvec(index: Int, ligne: BrouillonLigne): RevueLignes {
        val retiree = lignes[index] as LigneRevue.Existante
        val edition = ligne.copy(rattachement = retiree.origine.rattachement, uniteFixe = true)
        return remettre(index).modifier(index, edition)
    }

    private fun remplacer(index: Int, f: (LigneRevue) -> LigneRevue) =
        RevueLignes(lignes.mapIndexed { i, l -> if (i == index) f(l) else l })

    companion object {
        /** Les lignes déjà retirées restent sur l'ordonnance, hors de la revue. */
        fun de(lignes: List<LigneOrdonnance>) = RevueLignes(lignes.filter { !it.estRetiree }.map { LigneRevue.Existante(it) })
    }
}

/** Pourquoi une ordonnance doit rester à renouveler. */
enum class RefusPonctuelle {
    /** Une ordonnance en attente la remplace déjà : il faut d'abord supprimer ou démarrer celle-ci. */
    REMPLACEE_PAR_UNE_EN_ATTENTE,
}

/**
 * Modification en place d'une ordonnance active ou en attente, tenue en mémoire tant qu'elle n'est pas validée.
 * Quitter l'écran, c'est oublier cette valeur : rien n'est écrit avant [Ordonnances.modifier].
 * [remplaceeParUneEnAttente] : une ordonnance en attente remplace celle-ci.
 */
data class BrouillonModification(
    val ordonnance: Ordonnance,
    val enTete: BrouillonOrdonnance,
    val revue: RevueLignes,
    val remplaceeParUneEnAttente: Boolean = false,
) {
    /** Les changements d'un en-tête valide ; la nature et la durée seulement quand l'en-tête est valide. */
    val changementsEnTete: List<ChangementEnTete>
        get() = buildList {
            val o = ordonnance
            if (enTete.date != o.date) add(ChangementEnTete.Date(o.date, enTete.date))
            val prescripteur = enTete.prescripteur.trim()
            if (prescripteur != o.prescripteur) add(ChangementEnTete.Prescripteur(o.prescripteur, prescripteur))
            if (enTete.enTeteValide && enTete.nature() != o.nature) add(ChangementEnTete.NatureChange(o.nature, enTete.nature()))
        }

    /** Un en-tête incomplet compte comme un changement : il diffère forcément de l'ordonnance. */
    val aChange: Boolean get() = revue.aChange || !enTete.enTeteValide || changementsEnTete.isNotEmpty()

    /** Toutes les lignes retirées : l'ordonnance est archivée à la place, l'en-tête ne compte plus. */
    private val archiveeALaPlace: Boolean get() = revue.restantes.isEmpty()

    /** Le passage à ponctuelle saisi dans l'en-tête, et la raison de son refus ; null s'il est permis ou pas demandé. */
    val refusPonctuelle: RefusPonctuelle?
        get() = RefusPonctuelle.REMPLACEE_PAR_UNE_EN_ATTENTE.takeIf { enTete.estPonctuelle && remplaceeParUneEnAttente }

    val peutValider: Boolean get() = aChange && (archiveeALaPlace || enTete.enTeteValide && refusPonctuelle == null)

    fun recapitulatif(aujourdhui: LocalDate) = Recapitulatif(
        enTete = if (archiveeALaPlace) emptyList() else changementsEnTete,
        lignes = revue.lignes.filter { it.mention != Mention.Inchangee },
        issue = when {
            archiveeALaPlace -> IssueValidation.ARCHIVAGE
            enTete.estPonctuelle && enTete.duree?.let { it.dernierJour(enTete.date) < aujourdhui } == true -> IssueValidation.ARCHIVAGE_FIN_DE_DUREE
            else -> IssueValidation.MODIFICATION
        },
    )

    fun avecEnTete(f: (BrouillonOrdonnance) -> BrouillonOrdonnance) = copy(enTete = f(enTete))
    fun ligneARemettre(ligne: BrouillonLigne): Int? = revue.ligneARemettre(ligne)
    fun remettreAvec(index: Int, ligne: BrouillonLigne) = copy(revue = revue.remettreAvec(index, ligne))

    fun modifierLigne(index: Int, ligne: BrouillonLigne) = copy(revue = revue.modifier(index, ligne))
    fun retirerLigne(index: Int) = copy(revue = revue.retirer(index))
    fun remettreLigne(index: Int) = copy(revue = revue.remettre(index))
    fun ajouterLigne(ligne: BrouillonLigne) = copy(revue = revue.ajouter(ligne))

    companion object {
        /** [existantes] : les ordonnances enregistrées, pour savoir si une ordonnance en attente remplace [o]. */
        fun de(o: Ordonnance, existantes: Ordonnances = Ordonnances(emptyList())) = BrouillonModification(
            o,
            BrouillonOrdonnance.enTeteDe(o),
            RevueLignes.de(o.lignes),
            remplaceeParUneEnAttente = existantes.remplacanteEnAttente(o.id) != null,
        )
    }
}
