package app.mediplanner.ui.ordonnances

import app.mediplanner.core.Duree
import app.mediplanner.core.GesteOrdonnance
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.TypeGeste
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.prolongeableAvec
import app.mediplanner.ui.dateAvecAnnee
import app.mediplanner.ui.heure
import app.mediplanner.ui.jourRelatif
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** Ce que le bouton du bandeau fait du geste. */
enum class ActionGeste { ANNULER, PROLONGER }

/**
 * Le bandeau pervenche d'une ordonnance archivée ou commencée depuis moins de 24 h (ADR 0019) : quand, jusqu'à quand,
 * et son [bouton]. Sans bouton ni [texte] : un démarrage figé par une prise notée.
 */
data class GesteFicheEtat(val titre: String, val texte: String?, val bouton: String?, val action: ActionGeste?)

/** Le bandeau du [geste] sur la fiche de [o], [maintenant] ; null s'il est figé depuis 24 h ou si l'ordonnance a changé de statut. */
fun gesteFiche(geste: GesteOrdonnance, o: Ordonnance, maintenant: LocalDateTime): GesteFicheEtat? {
    if (geste.ordonnance != o.id || maintenant >= geste.annulableJusqua) return null
    val quand = "${jourRelatif(geste.le.date, maintenant.date)} à ${heure(geste.le.time)}"
    val fin = geste.annulableJusqua
    val jusqua = "jusqu'à ${jourRelatif(fin.date, maintenant.date)} ${heure(fin.time)}"
    return when (geste.type) {
        TypeGeste.ARCHIVAGE -> GesteFicheEtat("Archivée $quand", "Tu peux l'annuler $jusqua.", "Annuler", ActionGeste.ANNULER)
            .takeIf { o.statut == StatutOrdonnance.ARCHIVEE }
        TypeGeste.DEMARRAGE -> when {
            o.statut != StatutOrdonnance.ACTIVE -> null
            geste.prisesNotees -> GesteFicheEtat("Commencée $quand", null, null, null)
            else -> GesteFicheEtat("Commencée $quand", "Tu peux la remettre en attente $jusqua.", "Annuler", ActionGeste.ANNULER)
        }
        TypeGeste.FIN_DE_DUREE -> GesteFicheEtat("Archivée à la fin du traitement", "Tu peux la prolonger $jusqua.", "Prolonger", ActionGeste.PROLONGER)
            .takeIf { o.statut == StatutOrdonnance.ARCHIVEE }
    }
}

/**
 * La feuille « Prolonger » d'une ponctuelle arrivée au bout de sa durée : la nouvelle [duree] totale, comptée depuis la date
 * de l'ordonnance, réglée par le [compteur], et le dernier jour qu'elle donne ([jusqua]).
 */
data class ProlongerEtat(val duree: Duree, val compteur: CompteurSiBesoin, val jusqua: String)

/** La durée proposée à l'ouverture : un de plus que l'ancienne, ou ce qu'il faut pour aller jusqu'à [aujourdhui]. */
fun dureeProposee(o: Ordonnance, aujourdhui: LocalDate): Duree {
    val ancienne = checkNotNull((o.nature as? Nature.Ponctuelle)?.duree) { "Seule une ponctuelle avec une durée se prolonge" }
    var duree = Duree(ancienne.nombre + 1, ancienne.unite)
    while (!o.prolongeableAvec(duree, aujourdhui)) duree = duree.copy(nombre = duree.nombre + 1)
    return duree
}

fun prolongerEtat(o: Ordonnance, duree: Duree, aujourdhui: LocalDate): ProlongerEtat {
    val texte = dureeTexte(duree)
    return ProlongerEtat(
        duree = duree,
        compteur = CompteurSiBesoin(
            valeur = texte,
            active = true,
            plusActif = true,
            // on ne descend pas sous ce qui va jusqu'à aujourd'hui
            moinsActif = duree.nombre > 1 && o.prolongeableAvec(duree.copy(nombre = duree.nombre - 1), aujourdhui),
            description = "Durée du traitement : $texte",
        ),
        jusqua = "jusqu'au ${dateAvecAnnee(duree.dernierJour(o.date))}",
    )
}

private fun dureeTexte(d: Duree) = when (d.unite) {
    UniteDuree.JOURS -> if (d.nombre == 1) "1 jour" else "${d.nombre} jours"
    UniteDuree.MOIS -> "${d.nombre} mois"
}
