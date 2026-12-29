package app.mediplanner.ui

import app.mediplanner.core.Quantite
import app.mediplanner.core.SeuilMinimum
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil

private val JOURS = listOf("Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.", "Dim.")
private val MOIS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

/** "Sam. 12 déc." */
internal fun dateCourte(d: LocalDate) = "${JOURS[d.dayOfWeek.ordinal]} ${jour(d)} ${MOIS[d.month.ordinal]}"

private val JOURS_LONGS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

/** "lundi" */
internal fun jourDeLaSemaine(d: LocalDate) = JOURS_LONGS[d.dayOfWeek.ordinal]

/** Espace insécable : une date ne se coupe pas en fin de ligne (« 13 / sept. 2026 »). */
internal const val INSECABLE = "\u00A0"

/** "12 déc. 2026", sans coupure possible. */
internal fun dateAvecAnnee(d: LocalDate) = "${jour(d)}$INSECABLE${MOIS[d.month.ordinal]}$INSECABLE${d.year}"

/** "12 déc." */
internal fun jourEtMois(d: LocalDate) = "${jour(d)} ${MOIS[d.month.ordinal]}"

/** "aujourd'hui", "hier", "avant-hier", "demain", sinon "12 déc." */
internal fun jourRelatif(d: LocalDate, aujourdhui: LocalDate) = when (aujourdhui.daysUntil(d)) {
    -2 -> "avant-hier"
    -1 -> "hier"
    0 -> "aujourd'hui"
    1 -> "demain"
    else -> jourEtMois(d)
}

/** "05/01" */
internal fun dateNumerique(d: LocalDate) = d.day.toString().padStart(2, '0') + "/" + (d.month.ordinal + 1).toString().padStart(2, '0')

private val MOIS_LONGS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)

/** "14 décembre 2026" */
internal fun dateLongue(d: LocalDate) = "${jour(d)} ${MOIS_LONGS[d.month.ordinal]} ${d.year}"

/** "1er" pour le premier du mois, le nombre seul sinon. */
private fun jour(d: LocalDate) = if (d.day == 1) "1er" else "${d.day}"

/** "8h04" */
internal fun heure(t: LocalTime) = "${t.hour}h" + t.minute.toString().padStart(2, '0')

/** "1 comprimé", "1½ comprimés", "10 ml" : l'unité d'une ligne s'accorde au-delà de 1, sauf ml et autre. */
internal fun quantiteUnite(q: Quantite, unite: UniteLigne): String {
    val pluriel = q > Quantite.unites(1) && unite != UniteLigne.ML && unite != UniteLigne.AUTRE
    return "${q.affichage()} ${unite.libelle}" + if (pluriel) "s" else ""
}

/** « de Ramipril 10 mg », « d'Oméprazole 40 mg ». */
internal fun deNom(nom: String): String = if (nom.firstOrNull()?.lowercaseChar() in VOYELLES) "d'$nom" else "de $nom"

private val VOYELLES = "aàâeéèêiîïoôuyh".toSet()

/** L'unité d'une ligne au pluriel, sans nombre : "comprimés", "ml". */
internal fun uniteAuPluriel(unite: UniteLigne): String = quantiteUnite(Quantite.unites(2), unite).substringAfter(' ')

/** "1 jour", "7 jours". */
internal fun jours(n: Int): String = "$n jour" + if (n > 1) "s" else ""

/** "1 boîte", "3 boîtes" ; [suffixe] s'accorde aussi : "3 boîtes entrées". */
internal fun boites(n: Int, suffixe: String = ""): String =
    "$n boîte" + (if (n > 1) "s" else "") + (if (suffixe.isEmpty()) "" else " $suffixe" + if (n > 1) "s" else "")


/** « 8 comprimés », « 2 boîtes », « aucun ». */
internal fun seuilTexte(seuil: SeuilMinimum?, unite: UniteLigne): String = when (seuil?.unite) {
    null -> "aucun"
    UniteSeuil.UNITES -> quantiteUnite(Quantite.unites(seuil.valeur), unite)
    UniteSeuil.BOITES -> boites(seuil.valeur)
}
