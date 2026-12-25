package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonSiBesoin
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.SituationSiBesoin
import app.mediplanner.core.finApres
import app.mediplanner.core.minutesEntre
import app.mediplanner.ui.heure
import app.mediplanner.ui.jourRelatif
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * La feuille « Si besoin » : une rangée par prescription « si besoin » du traitement, sur un [axe] commun centré sur
 * maintenant, et la pastille qui note celles qu'on a cochées. [tropTot] : « Doliprane : 4 h 40 trop tôt », pour chaque
 * prescription cochée dont le délai court encore ; la pastille passe en orange, sans rien bloquer. [dernieres] : la dernière
 * prise de chaque médicament déjà pris, que « Corriger une prise » ouvre ; vide, le lien n'est pas là.
 */
data class SiBesoinEtat(
    val axe: AxeSiBesoin,
    val rangees: List<RangeeSiBesoin>,
    val pastille: EtatPastille,
    val libellePastille: String,
    val descriptionPastille: String,
    val tropTot: List<String>,
    val dernieres: List<PriseId>,
)

/** Les deux heures écrites sur l'axe, 8 h avant et 8 h après maintenant. */
data class AxeSiBesoin(val avant: String, val apres: String) {
    companion object {
        /** L'axe va de 9 h avant à 9 h après maintenant. */
        private const val DEMI_AXE_MIN = 9 * 60
        private const val REPERE_MIN = 8 * 60

        /** La place de ses deux heures. */
        val PLACE_AVANT = place(-REPERE_MIN)
        val PLACE_APRES = place(REPERE_MIN)

        fun autourDe(maintenant: LocalDateTime) = AxeSiBesoin(heureDans(maintenant.time, -REPERE_MIN), heureDans(maintenant.time, REPERE_MIN))

        /** De 0 (9 h avant maintenant) à 1 (9 h après), à cet écart de [minutes] ; au-delà si l'heure est hors de l'axe. */
        internal fun place(minutes: Int): Float = 0.5f + minutes / (2f * DEMI_AXE_MIN)

        private fun heureDans(t: LocalTime, minutes: Int): String {
            val m = (t.hour * 60 + t.minute + minutes).mod(24 * 60)
            return heure(LocalTime(m / 60, m % 60))
        }
    }
}

/**
 * Une prescription « si besoin » : sa [dose], ce que dit son [delai] (« pas avant 17h40 », « 6 h passées », « jamais prise »,
 * « pas de délai saisi »), sa [derniere] prise pour les lecteurs d'écran (« dernière prise hier 22h10 ») et sa [ligneDeTemps].
 */
data class RangeeSiBesoin(val dose: DoseAAjuster, val delai: String, val derniere: String, val ligneDeTemps: LigneDeTempsEtat)

/**
 * La piste d'une prescription, en places de 0 à 1 sur l'axe : ses [prises], la [zone] du délai de la dernière, gardée une
 * fois le délai passé, et la [suivante], celle d'une prise notée maintenant (« puis 19h00 »), si elle est cochée.
 */
data class LigneDeTempsEtat(val prises: List<RepereDeTemps>, val zone: ZoneDelai?, val suivante: ZoneDelai?)

data class RepereDeTemps(val heure: String, val place: Float)

/** Le temps à laisser passer, coupé aux bords de l'axe, et son [heure] de fin. */
data class ZoneDelai(val debut: Float, val fin: Float, val heure: String)

/** Une prescription « si besoin » avec le compteur de sa dose. [peutMoins], [peutPlus] : un pas de moins ou de plus est possible. */
data class DoseAAjuster(val tuile: TuileEtat, val peutMoins: Boolean, val peutPlus: Boolean)

/** L'état de la feuille « Si besoin » pour ce [brouillon]. [produits] : comme pour [accueilEtat]. */
fun siBesoinEtat(
    brouillon: BrouillonSiBesoin,
    prises: Prises,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): SiBesoinEtat {
    val lignes = ordonnances.siBesoin
    val situations = lignes.associate { it.id to prises.situation(it, ordonnances) }
    val cochees = lignes.filter { it.id in brouillon.cochees }
    val noms = nomsCourts(lignes)
    val tropTot = cochees.filter { situations.getValue(it.id).delaiEnCours(maintenant) }.map { l ->
        "${noms.getValue(l.id)} : ${duree(situations.getValue(l.id).minutesRestantes(maintenant), espace = true)} trop tôt"
    }
    return SiBesoinEtat(
        axe = AxeSiBesoin.autourDe(maintenant),
        rangees = lignes.map { l ->
            val s = situations.getValue(l.id)
            val cochee = l.id in brouillon.cochees
            val dose = brouillon.dose(l)
            RangeeSiBesoin(
                dose = DoseAAjuster(tuile(l.id, l, dose, cochee, produits(null, l)), l.unite.peutMoins(dose), l.unite.peutPlus(dose)),
                delai = delaiEnMots(s, maintenant),
                derniere = s.derniere?.let { "dernière prise ${jourRelatif(it.date, maintenant.date)} ${heure(it.heureReelle.time)}" } ?: "jamais prise",
                ligneDeTemps = ligneDeTemps(s, cochee, maintenant),
            )
        },
        pastille = when {
            cochees.isEmpty() -> EtatPastille.INACTIVE
            tropTot.isNotEmpty() -> EtatPastille.TROP_TOT
            else -> EtatPastille.A_NOTER
        },
        libellePastille = when {
            cochees.isEmpty() -> "Coche ce que tu prends"
            tropTot.isNotEmpty() -> "Maintiens quand même"
            else -> "Maintiens"
        },
        descriptionPastille = if (tropTot.isEmpty()) "Maintenir pour noter la prise si besoin"
        else (listOf("Maintenir quand même pour noter la prise si besoin") + tropTot).joinToString(". "),
        tropTot = tropTot,
        dernieres = lignes.mapNotNull { situations.getValue(it.id).derniere?.id },
    )
}

internal fun delaiEnMots(s: SituationSiBesoin, maintenant: LocalDateTime): String {
    val delai = s.delai ?: return "pas de délai saisi"
    val fin = s.fin ?: return "jamais prise"
    if (!s.delaiEnCours(maintenant)) return "${duree(delai.heures * 60, espace = true)} ${if (delai.heures == 1) "passée" else "passées"}"
    return pasAvant(jourEtHeure(fin, maintenant.date))
}

/** « pas avant 17h40 » : le délai court encore. [separateur] : un retour à la ligne quand la place manque. */
internal fun pasAvant(heure: String, separateur: String = " ") = "pas avant$separateur$heure"

private fun ligneDeTemps(s: SituationSiBesoin, cochee: Boolean, maintenant: LocalDateTime): LigneDeTempsEtat {
    fun place(t: LocalDateTime) = AxeSiBesoin.place(minutesEntre(maintenant, t))
    fun zone(debut: LocalDateTime, fin: LocalDateTime, texte: String) =
        ZoneDelai(place(debut).coerceIn(0f, 1f), place(fin).coerceIn(0f, 1f), texte).takeIf { it.debut < it.fin }
    return LigneDeTempsEtat(
        prises = s.prises.map { RepereDeTemps(heure(it.heureReelle.time), place(it.heureReelle)) }.filter { it.place in 0f..1f }.distinct(),
        zone = s.fin?.let { zone(s.derniere!!.heureReelle, it, heure(it.time)) },
        suivante = s.delai?.takeIf { cochee }?.finApres(maintenant)?.let { zone(maintenant, it, "puis ${heure(it.time)}") },
    )
}

/** Un dosage à la fin d'un libellé, et ce qui le suit : « 1000 mg », « 2,5 mg, comprimé », « 100 000 UI ». */
private val DOSAGE = Regex("""\s+\d+([ \u00A0]\d{3})*([.,]\d+)?[ \u00A0]?(mg|g|[µμ]g|mcg|microgrammes?|ml|UI|MUI|%)(?!\p{L}).*$""", RegexOption.IGNORE_CASE)

/**
 * Le nom de chaque prescription sans son dosage : « Doliprane ». Le libellé entier quand deux ne s'en distinguent plus, ou
 * pour une association (« Ibuprofène 400 mg + caféine 100 mg »).
 */
internal fun nomsCourts(lignes: List<LigneOrdonnance>): Map<LigneId, String> {
    fun court(l: LigneOrdonnance) = if ('+' in l.libelle) l.libelle else l.libelle.replace(DOSAGE, "")
    val combien = lignes.groupingBy { court(it).lowercase() }.eachCount()
    return lignes.associate { l -> l.id to court(l).let { if (combien[it.lowercase()] == 1) it else l.libelle } }
}
