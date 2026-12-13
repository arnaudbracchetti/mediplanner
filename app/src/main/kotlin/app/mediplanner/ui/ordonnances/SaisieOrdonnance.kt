package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitReconnu
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.EntreeMedicament
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Identifiants
import app.mediplanner.core.Moment
import app.mediplanner.core.Quantite
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import app.mediplanner.core.Specialite
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Écran affiché pendant la saisie d'une ordonnance. */
sealed interface Etape {
    /** En-tête de l'ordonnance et lignes déjà ajoutées. */
    data object EnTete : Etape
    /** [resultats] : dernière réponse de la base médicaments pour [texte]. [message] : « Boîte non reconnue » après un scan. */
    data class Recherche(
        val texte: String,
        val resultats: List<EntreeMedicament> = emptyList(),
        val message: String? = null,
    ) : Etape

    /** L'appareil photo cherche le Data Matrix d'une boîte. [texteRecherche] : rendu à la recherche au retour. */
    data class Scan(val texteRecherche: String) : Etape

    /**
     * Les médicaments substituables au produit scanné, pour retrouver le nom écrit sur l'ordonnance.
     * [choisie] : la spécialité touchée, celle du produit scanné au départ.
     */
    data class Substituables(
        val reconnu: ProduitReconnu,
        val texteRecherche: String,
        val choisie: Specialite = reconnu.specialite,
        val filtre: String = "",
    ) : Etape {
        val visibles: List<Specialite> get() = reconnu.substituables(filtre)

        /** La spécialité choisie si le filtre la laisse visible, sinon la première visible. */
        val selection: Specialite? get() = choisie.takeIf { it in visibles } ?: visibles.firstOrNull()
    }

    /** [entree] : l'entrée de la base choisie, null pour une ligne libre. */
    data class Posologie(val ligne: BrouillonLigne, val entree: EntreeMedicament? = null) : Etape
}

/**
 * Le parcours de saisie : brouillon d'ordonnance et étape affichée.
 * Rien n'est enregistré avant [valider] ; quitter la saisie, c'est oublier cette valeur.
 * [heures] : l'heure de chaque moment, que l'heure forcée d'une ligne remplace.
 */
data class SaisieOrdonnance(
    val brouillon: BrouillonOrdonnance,
    val etape: Etape = Etape.EnTete,
    val heures: HeuresDesMoments = HeuresDesMoments.PAR_DEFAUT,
) {

    fun avecDate(date: LocalDate) = copy(brouillon = brouillon.avecDate(date))
    fun avecPrescripteur(texte: String) = copy(brouillon = brouillon.avecPrescripteur(texte))
    fun ponctuelle() = copy(brouillon = brouillon.ponctuelle())
    fun aRenouveler() = copy(brouillon = brouillon.aRenouveler())

    /** Durée tapée au clavier : seuls les chiffres comptent, trois au plus ; vide pour une ordonnance sans durée. */
    fun avecDuree(texte: String) =
        copy(brouillon = brouillon.avecDuree(texte.filter(Char::isDigit).take(3).toIntOrNull()))
    fun avecUniteDuree(unite: UniteDuree) = copy(brouillon = brouillon.avecUniteDuree(unite))

    fun ouvrirRecherche() = copy(etape = Etape.Recherche(""))

    /** Les résultats affichés restent jusqu'à l'arrivée de ceux du nouveau texte. */
    fun taper(texte: String) = siEtape<Etape.Recherche> {
        copy(etape = it.copy(texte = texte, resultats = if (texte.isBlank()) emptyList() else it.resultats, message = null))
    }

    /** « Scanner une boîte », à côté du champ de recherche. */
    fun ouvrirScan() = siEtape<Etape.Recherche> { copy(etape = Etape.Scan(it.texte)) }

    /**
     * Le produit reconnu par le scan, null si son CIP13 est absent de la base : retour à la recherche avec « Boîte non reconnue ».
     * Un produit d'un groupe générique ouvre les substituables ; sans groupe, il préremplit directement la ligne.
     */
    fun produitLu(reconnu: ProduitReconnu?) = siEtape<Etape.Scan> {
        when {
            reconnu == null -> copy(etape = Etape.Recherche(it.texteRecherche, message = BOITE_NON_RECONNUE))
            reconnu.groupe == null -> copy(etape = Etape.Posologie(BrouillonLigne.depuisProduit(reconnu), reconnu.specialite))
            else -> copy(etape = Etape.Substituables(reconnu, it.texteRecherche))
        }
    }

    fun filtrerSubstituables(texte: String) = siEtape<Etape.Substituables> { copy(etape = it.copy(filtre = texte)) }

    fun selectionner(specialite: Specialite) = siEtape<Etape.Substituables> { copy(etape = it.copy(choisie = specialite)) }

    /** La ligne prend le nom de la spécialité sélectionnée et s'y rattache ; sans sélection visible, rien ne change. */
    fun choisirSubstituable() = siEtape<Etape.Substituables> {
        val choisie = it.selection ?: return@siEtape this
        copy(etape = Etape.Posologie(BrouillonLigne.depuisProduit(it.reconnu, choisie), choisie))
    }

    /** Résultats de la base pour [texte] ; ignorés si l'utilisateur a tapé autre chose entre-temps. */
    fun avecResultats(texte: String, resultats: List<EntreeMedicament>) = siEtape<Etape.Recherche> {
        if (it.texte != texte) this else copy(etape = it.copy(resultats = resultats))
    }

    /** Le résultat choisi préremplit la ligne : libellé court, unité, rattachement. */
    fun choisir(entree: EntreeMedicament) = siEtape<Etape.Recherche> {
        copy(etape = Etape.Posologie(BrouillonLigne.depuis(entree), entree))
    }

    /** Le texte tapé devient le libellé d'une ligne libre. */
    fun utiliserTelQuel() = siEtape<Etape.Recherche> {
        if (it.texte.isBlank()) this else copy(etape = Etape.Posologie(BrouillonLigne.libre(it.texte)))
    }

    fun avecLibelle(texte: String) = surLigne { it.avecLibelle(texte) }
    fun avecUnite(unite: UniteLigne) = surLigne { it.avecUnite(unite) }
    fun plus(moment: Moment) = surLigne { it.plus(moment) }
    fun moins(moment: Moment) = surLigne { it.moins(moment) }
    fun choisir(moment: Moment, valeur: Quantite) = surLigne { it.choisir(moment, valeur) }
    fun avecHeure(moment: Moment, heure: LocalTime) = surLigne { it.avecHeure(moment, heure, heures) }
    fun avecRythme(choix: ChoixRythme) = surLigne { it.avecRythme(choix) }
    fun basculerJour(jour: DayOfWeek) = surLigne { it.basculerJour(jour) }
    fun plusParPrise() = surLigne { it.plusParPrise() }
    fun moinsParPrise() = surLigne { it.moinsParPrise() }
    fun choisirParPrise(valeur: Quantite) = surLigne { it.choisirParPrise(valeur) }

    fun ajouterLigne() = siEtape<Etape.Posologie> {
        if (!it.ligne.peutAjouter) this else copy(brouillon = brouillon.ajouterLigne(it.ligne), etape = Etape.EnTete)
    }

    /** Étape précédente ; null quand on quitte la saisie depuis l'en-tête. */
    fun retour(): SaisieOrdonnance? = when (val e = etape) {
        Etape.EnTete -> null
        is Etape.Recherche -> copy(etape = Etape.EnTete)
        is Etape.Scan -> copy(etape = Etape.Recherche(e.texteRecherche))
        is Etape.Substituables -> copy(etape = Etape.Recherche(e.texteRecherche))
        is Etape.Posologie -> copy(etape = Etape.Recherche(e.ligne.libelle))
    }

    fun valider(ordonnances: Ordonnances, identifiants: Identifiants): Resultat = ordonnances.creer(brouillon, identifiants)

    private inline fun surLigne(f: (BrouillonLigne) -> BrouillonLigne) =
        siEtape<Etape.Posologie> { copy(etape = it.copy(ligne = f(it.ligne))) }

    private inline fun <reified E : Etape> siEtape(f: SaisieOrdonnance.(E) -> SaisieOrdonnance): SaisieOrdonnance =
        (etape as? E)?.let { f(it) } ?: this

    companion object {
        const val BOITE_NON_RECONNUE = "Boîte non reconnue"

        fun nouvelle(aujourdhui: LocalDate) = SaisieOrdonnance(BrouillonOrdonnance.nouvelle(aujourdhui))
    }
}
