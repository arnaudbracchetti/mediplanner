package app.mediplanner.core

/** Une spécialité du faux, avec les substances de sa composition. */
data class SpecialiteFaux(val cis: String, val denomination: String, val substances: List<String>)

data class GroupeFaux(val code: String, val libelle: String, val membres: List<String>)

/**
 * Faux en mémoire de la base médicaments, pour les tests du module métier.
 * Même règle de correspondance que la base SQLite : début d'un mot, sans casse ni accents.
 */
class BaseMedicamentsEnMemoire(
    private val specialites: List<SpecialiteFaux>,
    private val groupes: List<GroupeFaux>,
) : BaseMedicaments {

    override fun groupesParSubstance(texte: String): List<GroupeGenerique> {
        val cis = specialites.filter { s -> s.substances.any { correspond(it, texte) } }.map { it.cis }.toSet()
        return groupes.filter { g -> g.membres.any { it in cis } }.map { GroupeGenerique(it.code, it.libelle) }
    }

    override fun specialitesParNom(texte: String): List<Specialite> =
        specialites.filter { correspond(nomDeLaDenomination(it.denomination), texte) }.map { Specialite(it.cis, it.denomination) }

    override fun specialitesHorsGroupeParSubstance(texte: String): List<Specialite> {
        val groupees = groupes.flatMap { it.membres }.toSet()
        return specialites.filter { s -> s.cis !in groupees && s.substances.any { correspond(it, texte) } }
            .map { Specialite(it.cis, it.denomination) }
    }

    override fun specialite(cis: String): Specialite? =
        specialites.firstOrNull { it.cis == cis }?.let { Specialite(it.cis, it.denomination) }

    override fun groupe(code: String): GroupeGenerique? =
        groupes.firstOrNull { it.code == code }?.let { GroupeGenerique(it.code, it.libelle) }

    private fun correspond(texte: String, recherche: String) = " ${normaliser(texte)}".contains(" ${normaliser(recherche)}")

    companion object {
        /** Le jeu de démonstration du ticket : Triatec et ramipril, Kardégic, Levothyrox sans groupe. */
        fun demo() = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("60001", "TRIATEC 5 mg, comprimé sécable", listOf("ramipril")),
                SpecialiteFaux("60002", "TRIATEC 2,5 mg, comprimé sécable", listOf("ramipril")),
                SpecialiteFaux("60003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable", listOf("ramipril")),
                SpecialiteFaux(
                    "60004",
                    "KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose",
                    listOf("acétylsalicylate de lysine", "acide acétylsalicylique"),
                ),
                SpecialiteFaux("60005", "LEVOTHYROX 75 microgrammes, comprimé sécable", listOf("lévothyroxine sodique")),
            ),
            groupes = listOf(
                GroupeFaux("101", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable", listOf("60001", "60003")),
                GroupeFaux("102", "RAMIPRIL 2,5 mg - TRIATEC 2,5 mg, comprimé sécable", listOf("60002")),
                GroupeFaux(
                    "103",
                    "ACIDE ACETYLSALICYLIQUE 75 mg - KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose",
                    listOf("60004"),
                ),
            ),
        )
    }
}
