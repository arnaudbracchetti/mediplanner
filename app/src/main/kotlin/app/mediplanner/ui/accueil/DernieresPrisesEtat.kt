package app.mediplanner.ui.accueil

import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.heure
import app.mediplanner.ui.jourRelatif
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * La feuille « Dernières prises » : une carte par prise « si besoin », et un seul « Enregistrer ». [enregistrable] : au moins
 * une prise se règle encore.
 */
data class DernieresPrisesEtat(val titre: String, val cartes: List<CartePrise>, val enregistrable: Boolean)

/**
 * La carte d'une [prise] : son médicament et le dessin de sa dose ([tuile]). [precision], sous le nom : « Prochaine prise pas
 * avant 17h40 », « sera supprimée » ou « hier 11h40, ne se modifie plus » ; null quand la prescription n'a pas de délai.
 * [annulee] : le nom est barré, et « Garder » remplace « Supprimer ». [figee] : ni l'un ni l'autre. [reglage] : null pour une
 * prise annulée ou figée.
 */
data class CartePrise(
    val prise: PriseId,
    val tuile: TuileEtat,
    val precision: String?,
    val annulee: Boolean,
    val figee: Boolean,
    val reglage: ReglagePrise?,
)

/**
 * L'[heure] et la [dose] d'une carte, avec leurs bornes. [jour] : « hier » ou « avant-hier » au-dessus de l'heure, null
 * aujourd'hui. [doseEnMots] : « 1 comprimé », pour les lecteurs d'écran.
 */
data class ReglagePrise(
    val jour: String?,
    val heure: String,
    val peutPlusTot: Boolean,
    val peutPlusTard: Boolean,
    val dose: String,
    val doseEnMots: String,
    val peutMoins: Boolean,
    val peutPlus: Boolean,
)

/**
 * L'état de « Dernières prises » pour ce [brouillon]. Les [prises] telles qu'en base, celles que la feuille ne montre pas
 * comprises. [ordonnances] et [produits] : comme pour [accueilEtat].
 */
fun dernieresPrisesEtat(
    brouillon: BrouillonDernieresPrises,
    prises: Prises,
    ordonnances: Ordonnances,
    produits: (PriseId?, LigneOrdonnance) -> ProduitDecompte?,
    maintenant: LocalDateTime,
): DernieresPrisesEtat {
    val lignes = ordonnances.liste.flatMap { it.lignes }.associateBy { it.id }
    val corrigees = prises.corrigees(brouillon, maintenant)
    return DernieresPrisesEtat(
        titre = if (brouillon.cartes.size == 1) "Dernière prise" else "Dernières prises",
        cartes = brouillon.cartes.map { b ->
            // ce que dira l'accueil après « Enregistrer » : le délai de l'ordonnance en cours, même si la prise date d'avant un
            // renouvellement, depuis la plus récente du médicament, qui peut être une autre prise
            val fin = lignes[ordonnances.repriseDe(b.prise.ligne)]?.let { corrigees.situation(it, ordonnances).fin }
            val prochaine = fin?.let { "Prochaine prise pas avant ${jourEtHeure(it, maintenant.date)}" }
            val ligne = lignes[b.prise.ligne]
            carte(b, ligne, ligne?.let { produits(b.prise.id, it) }, prochaine, maintenant)
        },
        enregistrable = brouillon.estModifiable(maintenant),
    )
}

private fun carte(b: BrouillonPriseDeclaree, ligne: LigneOrdonnance?, produit: ProduitDecompte?, prochaine: String?, maintenant: LocalDateTime): CartePrise {
    val figee = !b.prise.estModifiable(maintenant)
    val dose = if (figee) b.prise.dose else b.dose
    val unite = ligne?.unite ?: UniteLigne.AUTRE
    return CartePrise(
        prise = b.prise.id,
        tuile = tuile(b.prise.ligne, ligne, dose, cochee = true, produit),
        precision = when {
            figee -> "${jourEtHeure(b.prise.heureReelle, maintenant.date)}, ne se modifie plus"
            b.annulee -> "sera supprimée"
            else -> prochaine
        },
        annulee = b.annulee && !figee,
        figee = figee,
        reglage = if (figee || b.annulee) null else ReglagePrise(
            jour = jourSiAutre(b.heure.date, maintenant.date),
            heure = heure(b.heure.time),
            peutPlusTot = b.peutPlusTot,
            peutPlusTard = b.peutPlusTard(maintenant),
            dose = dose.affichage(),
            doseEnMots = quantite(dose, unite),
            peutMoins = unite.peutMoins(dose),
            peutPlus = unite.peutPlus(dose),
        ),
    )
}

/** « 17h40 », « hier 11h40 », « demain 4h10 », « 3 déc. 18h05 ». */
internal fun jourEtHeure(quand: LocalDateTime, aujourdhui: LocalDate) =
    listOfNotNull(jourSiAutre(quand.date, aujourdhui), heure(quand.time)).joinToString(" ")

private fun jourSiAutre(jour: LocalDate, aujourdhui: LocalDate) = if (jour == aujourdhui) null else jourRelatif(jour, aujourdhui)
