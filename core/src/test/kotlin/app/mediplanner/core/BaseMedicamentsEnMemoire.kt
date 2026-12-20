package app.mediplanner.core

/** Une spécialité du faux, avec les substances de sa composition ; [commercialisee] à faux pour une spécialité arrêtée. */
data class SpecialiteFaux(val cis: String, val denomination: String, val substances: List<String>, val commercialisee: Boolean = true)

/** [membres] : CIS des spécialités du groupe ; [princeps] : le premier membre, sauf mention contraire. */
data class GroupeFaux(val code: String, val libelle: String, val membres: List<String>, val princeps: Set<String> = setOf(membres.first()))

data class PresentationFaux(val cip13: String, val cis: String, val conditionnement: String, val unites: Int?)

/**
 * Faux en mémoire de la base médicaments, pour les tests du module métier.
 * Même règle de correspondance que la base SQLite : début d'un mot, sans casse ni accents.
 * Même filtre aussi : l'autocomplétion et les membres d'un groupe ne comptent que les spécialités commercialisées.
 */
class BaseMedicamentsEnMemoire(
    private val specialites: List<SpecialiteFaux>,
    private val groupes: List<GroupeFaux>,
    private val presentations: List<PresentationFaux> = emptyList(),
) : BaseMedicaments {

    override fun groupesParSubstance(texte: String): List<GroupeGenerique> {
        val cis = commercialisees.filter { s -> s.substances.any { correspond(it, texte) } }.map { it.cis }.toSet()
        return groupes.filter { g -> g.membres.any { it in cis } }.map { GroupeGenerique(it.code, it.libelle) }
    }

    override fun specialitesParNom(texte: String): List<Specialite> =
        commercialisees.filter { correspond(nomDeLaDenomination(it.denomination), texte) }.map { Specialite(it.cis, it.denomination) }

    override fun specialitesHorsGroupeParSubstance(texte: String): List<Specialite> {
        val groupees = groupes.flatMap { it.membres }.toSet()
        return commercialisees.filter { s -> s.cis !in groupees && s.substances.any { correspond(it, texte) } }
            .map { Specialite(it.cis, it.denomination) }
    }

    override fun specialite(cis: String): Specialite? =
        specialites.firstOrNull { it.cis == cis }?.let { Specialite(it.cis, it.denomination) }

    override fun groupe(code: String): GroupeGenerique? =
        groupes.firstOrNull { it.code == code }?.let { GroupeGenerique(it.code, it.libelle) }

    override fun presentation(cip13: String): Presentation? =
        presentations.firstOrNull { it.cip13 == cip13 }?.let { Presentation(it.cip13, it.cis, it.conditionnement, it.unites) }

    override fun presentations(cis: String): List<Presentation> =
        presentations.filter { it.cis == cis }.map { Presentation(it.cip13, it.cis, it.conditionnement, it.unites) }.sortedBy { it.conditionnement }

    override fun groupeDeLaSpecialite(cis: String): GroupeGenerique? =
        groupes.firstOrNull { cis in it.membres }?.let { GroupeGenerique(it.code, it.libelle) }

    override fun membres(codeGroupe: String): List<MembreGroupe> {
        val groupe = groupes.firstOrNull { it.code == codeGroupe } ?: return emptyList()
        return groupe.membres.mapNotNull { cis -> commercialisees.firstOrNull { it.cis == cis }?.let { Specialite(it.cis, it.denomination) }?.let { MembreGroupe(it, princeps = cis in groupe.princeps) } }
    }

    override fun substances(cis: String): List<String> = specialites.firstOrNull { it.cis == cis }?.substances.orEmpty()

    private val commercialisees get() = specialites.filter { it.commercialisee }

    private fun correspond(texte: String, recherche: String) = " ${normaliser(texte)}".contains(" ${normaliser(recherche)}")

    companion object {
        /**
         * Le jeu de démonstration : Triatec et ramipril, Kardégic, Levothyrox sans groupe,
         * des présentations à scanner, un CIP13 inconnu et une présentation dont la spécialité a disparu.
         */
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
                SpecialiteFaux("60006", "RAMIPRIL ARROW 5 mg, comprimé sécable", listOf("ramipril")),
            ),
            groupes = listOf(
                GroupeFaux("101", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable", listOf("60001", "60006", "60003")),
                GroupeFaux("102", "RAMIPRIL 2,5 mg - TRIATEC 2,5 mg, comprimé sécable", listOf("60002")),
                GroupeFaux(
                    "103",
                    "ACIDE ACETYLSALICYLIQUE 75 mg - KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose",
                    listOf("60004"),
                ),
            ),
            presentations = listOf(
                PresentationFaux(CIP_TRIATEC, "60001", "plaquette(s) PVC aluminium de 30 comprimé(s)", 30),
                PresentationFaux(CIP_RAMIPRIL_BIOGARAN, "60003", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90),
                PresentationFaux(CIP_LEVOTHYROX, "60005", "plaquette(s) PVC aluminium de 30 comprimé(s)", null),
                PresentationFaux(CIP_KARDEGIC, "60004", "30 sachet(s)-dose(s) papier aluminium", 30),
                PresentationFaux(CIP_SPECIALITE_DISPARUE, "69999", "flacon(s) de 100 ml", 1),
            ),
        )
    }
}

/** CIP13 fictifs mais valides (clé de contrôle EAN-13). */
const val CIP_TRIATEC = "3400930000014"
const val CIP_LEVOTHYROX = "3400930000021"
const val CIP_RAMIPRIL_BIOGARAN = "3400930000038"
const val CIP_KARDEGIC = "3400930000045"
const val CIP_SPECIALITE_DISPARUE = "3400930000052"
const val CIP_INCONNU = "3400930000090"
