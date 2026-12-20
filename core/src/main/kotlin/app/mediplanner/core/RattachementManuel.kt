package app.mediplanner.core

/**
 * Une réponse à « Pour quelle prescription est cette boîte ? » : une [ligne] du traitement, avec son [ordonnance] pour la
 * reconnaître (médecin, date). [probable] : même substance que le produit d'après la base, rattachée à la dénomination
 * commune du produit ou à l'une de ses spécialités (même sel ou non, ADR 0018), ou ligne libre dont le libellé partage un mot
 * avec le nom du produit. Probable ne veut pas dire reconnue : la boîte n'y est jamais rangée d'office.
 */
data class PrescriptionARattacher(val ligne: LigneOrdonnance, val ordonnance: Ordonnance, val probable: Boolean)

/**
 * « Rattacher à une prescription » : les lignes non retirées des ordonnances actives, jamais d'une ordonnance archivée ou en
 * attente, les probables en tête. Pas de recherche : l'ordre des ordonnances est gardé dans chaque groupe.
 */
fun Ordonnances.prescriptionsARattacher(produit: Produit, base: BaseMedicaments): List<PrescriptionARattacher> {
    val cis = produit.cip13?.let { base.presentation(it) }?.cis
    val substancesDuProduit = cis?.let { base.substances(it) }.orEmpty().map(::normaliser).toSet()
    val denominationDuProduit = cis?.let { base.denominationCommuneDeLaSpecialite(it) }
    val memeDenomination = denominationDuProduit?.let { d ->
        base.specialitesDeLaDenominationCommune(d.cle).map { it.rattachement } + d.rattachement
    }.orEmpty().toSet()
    val motsDuProduit = mots(produit.nom)
    return liste.filter { it.statut == StatutOrdonnance.ACTIVE }
        .flatMap { o -> o.lignes.filter { !it.estRetiree }.map { it to o } }
        .map { (ligne, o) ->
            val probable = if (ligne.estLibre) mots(ligne.libelle).any { it in motsDuProduit }
            else ligne.rattachement in memeDenomination || substances(ligne.rattachement, base).any { it in substancesDuProduit }
            PrescriptionARattacher(ligne, o, probable)
        }
        .sortedBy { !it.probable }
}

/** Les substances d'une spécialité rattachée, ou de tous les membres d'un groupe ou d'une dénomination commune, normalisées. */
private fun substances(rattachement: Rattachement?, base: BaseMedicaments): Set<String> = when (rattachement) {
    is Rattachement.Specialite -> base.substances(rattachement.code)
    is Rattachement.GroupeGenerique -> base.membres(rattachement.code).flatMap { base.substances(it.specialite.cis) }
    is Rattachement.DenominationCommune -> base.specialitesDeLaDenominationCommune(rattachement.code).flatMap { base.substances(it.cis) }
    null -> emptyList()
}.map(::normaliser).toSet()

/** Les mots d'un libellé qui nomment un médicament : au moins trois lettres, ni chiffre ni unité de dosage. */
private fun mots(libelle: String): Set<String> =
    normaliser(libelle).split(' ').filter { m -> m.length >= 3 && m.all(Char::isLetter) && m !in UNITES_DE_DOSAGE }.toSet()

private val UNITES_DE_DOSAGE = setOf("microgramme", "microgrammes", "milligramme", "milligrammes", "gramme", "grammes", "unites", "mmol")

/**
 * Le ratio prérempli d'un rattachement à la main : le dosage du [produit] divisé par celui de la [ligne], quand les deux
 * libellés en portent un dans la même unité (10 mg / 5 mg → 2 ; 40 mg / 80 mg → 0,5) ; sinon 1. Arrondi au millième le plus proche (ADR 0009).
 */
fun ratioPrerempli(produit: String, ligne: String): Quantite {
    val a = dosage(produit)
    val b = dosage(ligne)
    if (a == null || b == null || a.second != b.second || b.first.estZero) return Quantite.unites(1)
    return Quantite.milliemes((a.first.milliemes * 1000 + b.first.milliemes / 2) / b.first.milliemes)
}

/** Le premier dosage d'un libellé, avec son unité ramenée à une forme unique : « 2,5 mg » → (2,5 ; mg). */
private fun dosage(libelle: String): Pair<Quantite, String>? {
    val m = DOSAGE.find(libelle.lowercase()) ?: return null
    val unite = when (val u = m.groupValues[2]) {
        "µg", "mcg", "microgramme", "microgrammes" -> "µg"
        "milligramme", "milligrammes" -> "mg"
        "gramme", "grammes" -> "g"
        else -> u
    }
    return Quantite.parse(m.groupValues[1]) to unite
}

private val DOSAGE = Regex("""(\d+(?:[.,]\d{1,3})?)\s*(microgrammes?|milligrammes?|grammes?|µg|mcg|mg|g|ml|ui)(?![\p{L}])""")

/**
 * Le [produit] est le médicament écrit sur la [ligne], et non l'un de ses équivalents : de la spécialité à laquelle elle est
 * rattachée, quel que soit le conditionnement ; pour une ligne libre ou rattachée à un groupe, du même libellé (sans casse,
 * accents ni ponctuation).
 */
fun BaseMedicaments.estLeMedicamentPrescrit(produit: Produit, ligne: LigneOrdonnance): Boolean {
    val r = ligne.rattachement
    if (r is Rattachement.Specialite) return produit.cip13?.let { presentation(it) }?.cis == r.code
    return normaliser(produit.nom).replace(" ", "") == normaliser(ligne.libelle).replace(" ", "")
}
