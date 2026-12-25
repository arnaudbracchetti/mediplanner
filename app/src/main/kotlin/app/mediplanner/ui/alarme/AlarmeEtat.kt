package app.mediplanner.ui.alarme

import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.REPORT_MIN
import app.mediplanner.core.enAlarme
import app.mediplanner.ui.accueil.ProduitDecompte
import app.mediplanner.ui.accueil.TuileEtat
import app.mediplanner.ui.accueil.duree
import app.mediplanner.ui.accueil.messageConfirmation
import app.mediplanner.ui.accueil.tuiles
import app.mediplanner.ui.heure
import kotlinx.datetime.LocalDateTime

/**
 * Tout ce que l'alarme plein écran affiche, déjà mis en mots : l'[heure] en grand, le [titre] quand plusieurs prises
 * attendent (« 2 prises en retard »), un cartouche par prise, et le bouton [reporter] qui les reporte toutes. [essai] : le
 * bandeau de « Essayer l'alarme », null pour une vraie alarme ; [reporter] ferme alors l'essai.
 */
data class AlarmeEtat(val heure: String, val titre: String?, val cartouches: List<CartoucheAlarme>, val reporter: String, val essai: String? = null)

/** Le bandeau de l'alarme d'essai. */
internal const val TEXTE_ESSAI = "Essai : rien n'est noté ni décompté."

/** Une prise de l'alarme. */
sealed interface CartoucheAlarme {
    val prise: PriseId

    /** Elle attend : ses [medicaments] dessinés, son [retard] (« +1h30 »), et une pastille à maintenir. */
    data class EnAttente(
        override val prise: PriseId,
        val moment: String,
        val heurePrevue: String,
        val retard: String,
        val medicaments: List<TuileEtat>,
        val descriptionPastille: String,
    ) : CartoucheAlarme

    /** Réglée pendant que l'alarme est ouverte : une ligne, « Soir pris à 21h30 ». */
    data class Reglee(override val prise: PriseId, val texte: String) : CartoucheAlarme
}

/** L'état de l'alarme d'essai, avec les médicaments de cette [prise] d'essai ; null quand elle n'a plus rien à montrer. */
fun alarmeDEssaiEtat(
    prise: Prise,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): AlarmeEtat? = alarmeEtat(Prises(listOf(prise)), emptySet(), ordonnances, produits, maintenant)
    ?.copy(reporter = "Fermer l'essai", essai = TEXTE_ESSAI)

/**
 * L'état de l'alarme [maintenant], ou null quand plus aucune prise n'en est à l'étape alarme : elle se ferme. [vues] : les
 * prises qu'elle a montrées depuis son ouverture ; celles réglées entre-temps y restent en une ligne, celles reportées ou
 * manquées la quittent.
 */
fun alarmeEtat(
    prises: Prises,
    vues: Set<PriseId>,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): AlarmeEtat? {
    val enAlarme = prises.liste.enAlarme(maintenant)
    if (enAlarme.isEmpty()) return null
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    val reglees = prises.liste.filter { it.id in vues && it.estReglee }
    val plusieurs = enAlarme.size > 1
    return AlarmeEtat(
        heure = heure(maintenant.time),
        titre = if (plusieurs) "${enAlarme.size} prises en retard" else null,
        cartouches = (enAlarme + reglees).sortedBy { it.prevue }.map { p ->
            if (p.estReglee) {
                CartoucheAlarme.Reglee(p.id, messageConfirmation(p, ordonnances))
            } else {
                CartoucheAlarme.EnAttente(
                    prise = p.id,
                    moment = p.moment.libelle,
                    heurePrevue = heure(p.heurePrevue),
                    retard = "+${duree(p.retardMinutes(maintenant), espace = false)}",
                    medicaments = tuiles(p, emptySet(), lignes, produits),
                    descriptionPastille = "Maintenir pour noter toute la prise ${p.moment.duMoment}",
                )
            }
        },
        reporter = if (plusieurs) "Reporter les ${enAlarme.size} prises $REPORT_MIN min" else "Reporter $REPORT_MIN min",
    )
}
