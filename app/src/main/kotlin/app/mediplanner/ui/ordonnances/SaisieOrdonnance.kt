package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Identifiants
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Resultat
import app.mediplanner.core.UniteDuree
import kotlinx.datetime.LocalDate

/**
 * Le parcours de saisie : brouillon d'ordonnance et étape affichée.
 * Rien n'est enregistré avant [valider] ; quitter la saisie, c'est oublier cette valeur.
 * [existantes] : les ordonnances déjà enregistrées, pour avertir d'un doublon.
 */
data class SaisieOrdonnance(
    val brouillon: BrouillonOrdonnance,
    override val etape: Etape = Etape.EnTete,
    override val heures: HeuresDesMoments = HeuresDesMoments.PAR_DEFAUT,
    val existantes: Ordonnances = Ordonnances(emptyList()),
) : ParcoursLigne<SaisieOrdonnance> {

    override fun avecEtape(etape: Etape) = copy(etape = etape)

    fun avecDate(date: LocalDate) = copy(brouillon = brouillon.avecDate(date))
    fun avecPrescripteur(texte: String) = copy(brouillon = brouillon.avecPrescripteur(texte))
    fun ponctuelle() = copy(brouillon = brouillon.ponctuelle())
    fun aRenouveler() = copy(brouillon = brouillon.aRenouveler())

    /** Durée tapée au clavier : seuls les chiffres comptent, trois au plus ; vide pour une ordonnance sans durée. */
    fun avecDuree(texte: String) = copy(brouillon = brouillon.avecDuree(dureeTapee(texte)))
    fun avecUniteDuree(unite: UniteDuree) = copy(brouillon = brouillon.avecUniteDuree(unite))

    /** Un médicament déjà sur une ordonnance active ouvre d'abord l'avertissement de doublon. */
    override fun ajouterLigne(): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        if (!e.ligne.peutAjouter) return this
        val doublon = existantes.doublon(e.ligne) ?: return ajouterQuandMeme()
        return copy(etape = e.copy(doublon = doublon))
    }

    override fun ajouterQuandMeme(): SaisieOrdonnance {
        val e = etape as? Etape.Posologie ?: return this
        return if (!e.ligne.peutAjouter) this else copy(brouillon = brouillon.ajouterLigne(e.ligne), etape = Etape.EnTete)
    }

    /** Étape précédente ; null quand on quitte la saisie depuis l'en-tête. */
    fun retour(): SaisieOrdonnance? = if (etape == Etape.EnTete) null else retourLigne()

    fun valider(ordonnances: Ordonnances, identifiants: Identifiants): Resultat = ordonnances.creer(brouillon, identifiants)

    companion object {
        fun nouvelle(aujourdhui: LocalDate, existantes: Ordonnances = Ordonnances(emptyList())) =
            SaisieOrdonnance(BrouillonOrdonnance.nouvelle(aujourdhui), existantes = existantes)
    }
}

/** Seuls les chiffres comptent, trois au plus ; null pour une durée effacée. */
internal fun dureeTapee(texte: String): Int? = texte.filter(Char::isDigit).take(3).toIntOrNull()
