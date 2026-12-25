package app.mediplanner.ui.accueil

import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.SituationSiBesoin
import app.mediplanner.ui.heure
import kotlinx.datetime.LocalDateTime

/**
 * Le délai de la dernière prise, sur la piste de la frise : sa [zone], en places de 0 (6h, et avant) à 1 (minuit, et après), et
 * ce qu'en disent les lecteurs d'écran ([description]).
 */
data class DelaiSurLaPiste(val zone: ZoneDelai, val description: String)

/**
 * À la place de la piste, une rangée par prescription « si besoin » du traitement ([liste]). Toute la zone est un seul bouton :
 * il ouvre « Dernières prises » sur les [dernieres], une par médicament déjà pris ; vide, il est inactif. [description] : les
 * rangées, pour les lecteurs d'écran.
 */
data class RangeesDelais(val liste: List<RangeeDelai>, val dernieres: List<PriseId>, val description: String)

/** Un médicament : son [nom] sans dosage, son [carre], le [reste] du délai en gras (« encore 4 h 40 », null s'il ne court pas) et le [texte] qui suit. */
data class RangeeDelai(val nom: String, val carre: CarreDelai, val reste: String?, val texte: String)

/** Le carré d'une rangée : hachuré orange, vert menthe, ou en pointillé quand il n'y a rien à attendre ni à dire du délai. */
enum class CarreDelai { EN_COURS, PASSE, SANS_DELAI }

/** Le délai de cette [ligne], gardé une fois passé ; null si rien n'en tombe sur la piste du jour. */
internal fun delaiSurLaPiste(ligne: LigneOrdonnance, s: SituationSiBesoin, maintenant: LocalDateTime): DelaiSurLaPiste? {
    val debut = s.derniere?.heureReelle ?: return null
    val fin = s.fin ?: return null
    fun place(t: LocalDateTime) = if (t.date < maintenant.date) 0f else if (t.date > maintenant.date) 1f else placeSurLaPiste(t.time)
    val heure = jourEtHeure(fin, maintenant.date)
    val zone = ZoneDelai(place(debut), place(fin), heure).takeIf { it.debut < it.fin } ?: return null
    val enMots = delaiEnMots(s, maintenant)
    return DelaiSurLaPiste(zone, "${ligne.libelle}, $enMots" + if (s.delaiEnCours(maintenant)) "" else ", $heure")
}

/** Les rangées de ces prescriptions [siBesoin], dans leur ordre, celui de la feuille « Si besoin ». */
internal fun rangeesDelais(siBesoin: List<LigneOrdonnance>, prises: Prises, ordonnances: Ordonnances, maintenant: LocalDateTime): RangeesDelais {
    val noms = nomsCourts(siBesoin)
    val situations = siBesoin.map { it to prises.situation(it, ordonnances) }
    val liste = situations.map { (l, s) -> rangeeDelai(noms.getValue(l.id), s, maintenant) }
    return RangeesDelais(
        liste = liste,
        dernieres = situations.mapNotNull { (_, s) -> s.derniere?.id },
        description = "Si besoin. " + liste.joinToString(". ") { "${it.nom} : ${listOfNotNull(it.reste, it.texte).joinToString(" ")}" },
    )
}

private fun rangeeDelai(nom: String, s: SituationSiBesoin, maintenant: LocalDateTime): RangeeDelai {
    val derniere = s.derniere?.heureReelle ?: return RangeeDelai(nom, CarreDelai.SANS_DELAI, null, "jamais prise")
    val fin = s.fin ?: return RangeeDelai(nom, CarreDelai.SANS_DELAI, null, "prise ${jourEtHeure(derniere, maintenant.date)}")
    // le temps qui reste dit déjà le jour ; un délai passé hier, non
    return if (s.delaiEnCours(maintenant)) {
        RangeeDelai(nom, CarreDelai.EN_COURS, "encore ${duree(s.minutesRestantes(maintenant), espace = true)}", "(${heure(fin.time)})")
    } else {
        RangeeDelai(nom, CarreDelai.PASSE, null, "${delaiEnMots(s, maintenant)} (${jourEtHeure(fin, maintenant.date)})")
    }
}
