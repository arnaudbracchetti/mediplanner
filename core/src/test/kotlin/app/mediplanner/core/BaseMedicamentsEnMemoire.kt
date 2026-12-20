package app.mediplanner.core

/** Une spécialité du faux, avec les substances de sa composition ; [commercialisee] à faux pour une spécialité arrêtée. */
data class SpecialiteFaux(val cis: String, val denomination: String, val substances: List<String>, val commercialisee: Boolean = true)

/** [membres] : CIS des spécialités du groupe ; [princeps] : le premier membre, sauf mention contraire. */
data class GroupeFaux(val code: String, val libelle: String, val membres: List<String>, val princeps: Set<String> = setOf(membres.first()))

data class PresentationFaux(val cip13: String, val cis: String, val conditionnement: String, val unites: Int?)

/**
 * Une dénomination commune du faux : sa [cle] (opaque), son [libelle] (« Paracétamol 1 g »), son [unite] et les CIS de ses
 * [membres]. Elle se trouve par les substances de son libellé, comme la colonne de recherche de la base SQLite.
 */
data class DenominationCommuneFaux(val cle: String, val libelle: String, val unite: UniteLigne, val membres: List<String>)

/**
 * Faux en mémoire de la base médicaments, pour les tests du module métier.
 * Même règle de correspondance que la base SQLite : début d'un mot, sans casse ni accents.
 * Même filtre aussi : l'autocomplétion et les membres d'un groupe ne comptent que les spécialités commercialisées.
 * [synonymes] : les vrais autres noms d'une substance, par substance telle qu'écrite dans [SpecialiteFaux.substances].
 */
class BaseMedicamentsEnMemoire(
    private val specialites: List<SpecialiteFaux>,
    private val groupes: List<GroupeFaux>,
    private val presentations: List<PresentationFaux> = emptyList(),
    private val denominations: List<DenominationCommuneFaux> = emptyList(),
    private val synonymes: Map<String, List<String>> = emptyMap(),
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

    override fun denominationsCommunesParSubstance(texte: String): List<DenominationCommune> =
        denominations.map(::entree).filter { d -> d.substances.any { correspond(it, texte) } }

    override fun denominationCommune(cle: String): DenominationCommune? = denominations.firstOrNull { it.cle == cle }?.let(::entree)

    override fun specialitesDeLaDenominationCommune(cle: String): List<Specialite> {
        val membres = denominations.firstOrNull { it.cle == cle }?.membres.orEmpty()
        return commercialisees.filter { it.cis in membres }.map { Specialite(it.cis, it.denomination) }
    }

    override fun denominationCommuneDeLaSpecialite(cis: String): DenominationCommune? =
        denominations.firstOrNull { cis in it.membres }?.let(::entree)

    override fun synonymes(cis: String): List<String> =
        specialites.firstOrNull { it.cis == cis }?.substances.orEmpty().flatMap { synonymes[it].orEmpty() }.distinct().sorted()

    override fun groupesParSynonyme(texte: String): List<GroupeGenerique> = groupes.mapNotNull { g ->
        synonymeQuiCorrespond(g.membres, texte)?.let { GroupeGenerique(g.code, g.libelle, it) }
    }

    override fun denominationsCommunesParSynonyme(texte: String): List<DenominationCommune> = denominations.mapNotNull { d ->
        synonymeQuiCorrespond(d.membres, texte)?.let { DenominationCommune(d.cle, d.libelle, d.unite, it) }
    }

    /** Comme la base SQLite : le premier synonyme, par ordre alphabétique, d'une spécialité commercialisée parmi [cis]. */
    private fun synonymeQuiCorrespond(cis: List<String>, texte: String): String? =
        commercialisees.filter { it.cis in cis }.flatMap { synonymes(it.cis) }.filter { correspond(it, texte) }.minOrNull()

    private fun entree(d: DenominationCommuneFaux) = DenominationCommune(d.cle, d.libelle, d.unite)

    private val commercialisees get() = specialites.filter { it.commercialisee }

    private fun correspond(texte: String, recherche: String) = " ${normaliser(texte)}".contains(" ${normaliser(recherche)}")

    companion object {
        /**
         * Le paracétamol, sans groupe générique : « Paracétamol 1 g » en comprimé, gélule et sachet, « Paracétamol 500 mg »
         * et l'association avec la codéine. Doliprane et Dafalgan sont des marques ; Paracetamol Arrow, Biogaran et Accord
         * sont des génériques de laboratoire. Paracetamol Teva est arrêté.
         */
        fun paracetamol() = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("70001", "DOLIPRANE 1000 mg, comprimé", listOf("paracétamol")),
                SpecialiteFaux("70002", "PARACETAMOL ARROW 1 g, comprimé", listOf("paracétamol")),
                SpecialiteFaux("70003", "PARACETAMOL BIOGARAN 1 g, comprimé", listOf("paracétamol")),
                SpecialiteFaux("70004", "DOLIPRANE 1000 mg, gélule", listOf("paracétamol")),
                SpecialiteFaux("70005", "DAFALGAN 1000 mg, gélule", listOf("paracétamol")),
                SpecialiteFaux("70006", "DOLIPRANE 1000 mg, poudre pour solution buvable en sachet-dose", listOf("paracétamol")),
                SpecialiteFaux("70007", "DOLIPRANE 500 mg, comprimé", listOf("paracétamol")),
                SpecialiteFaux("70008", "PARACETAMOL ACCORD 500 mg, comprimé sécable", listOf("paracétamol")),
                SpecialiteFaux("70009", "DAFALGAN CODEINE, comprimé effervescent sécable", listOf("paracétamol", "phosphate de codéine hémihydraté")),
                SpecialiteFaux("70010", "PARACETAMOL TEVA 500 mg, gélule", listOf("paracétamol"), commercialisee = false),
            ),
            groupes = emptyList(),
            denominations = listOf(
                DenominationCommuneFaux("paracetamol 1000 mg / comprime", "Paracétamol 1 g", UniteLigne.COMPRIME, listOf("70001", "70002", "70003")),
                DenominationCommuneFaux("paracetamol 1000 mg / gelule", "Paracétamol 1 g", UniteLigne.GELULE, listOf("70004", "70005")),
                DenominationCommuneFaux("paracetamol 1000 mg / sachet", "Paracétamol 1 g", UniteLigne.SACHET, listOf("70006")),
                DenominationCommuneFaux("paracetamol 500 mg / comprime", "Paracétamol 500 mg", UniteLigne.COMPRIME, listOf("70007", "70008")),
                DenominationCommuneFaux(
                    "codeine 30 mg + paracetamol 500 mg / comprime",
                    "Codéine 30 mg + paracétamol 500 mg",
                    UniteLigne.COMPRIME,
                    listOf("70009"),
                ),
            ),
        )

        /**
         * L'acide acétylsalicylique, que l'ANSM nomme aussi « aspirine » : Kardégic et son générique en groupe, et sans
         * groupe « Acide acétylsalicylique 100 mg » (Aspirine Protect) et « 500 mg » (Aspirine Upsa, Aspirine Arrow, et la
         * marque Aspro).
         */
        fun aspirine() = BaseMedicamentsEnMemoire(
            specialites = listOf(
                SpecialiteFaux("80001", "ASPIRINE UPSA 500 mg, comprimé effervescent", listOf("acide acétylsalicylique")),
                SpecialiteFaux("80002", "ASPIRINE ARROW 500 mg, comprimé", listOf("acétylsalicylique (acide)")),
                SpecialiteFaux("80003", "ASPRO 500 mg, comprimé", listOf("acide acétylsalicylique")),
                SpecialiteFaux("80004", "ASPIRINE PROTECT 100 mg, comprimé gastro-résistant", listOf("acide acétylsalicylique")),
                SpecialiteFaux(
                    "80005",
                    "KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose",
                    listOf("DL-lysine (acétylsalicylate de)", "acide acétylsalicylique"),
                ),
                SpecialiteFaux(
                    "80006",
                    "ASPIRINE BIOGARAN 75 mg, poudre pour solution buvable en sachet-dose",
                    listOf("DL-lysine (acétylsalicylate de)", "acide acétylsalicylique"),
                ),
            ),
            groupes = listOf(
                GroupeFaux(
                    "81",
                    "ACIDE ACETYLSALICYLIQUE 75 mg - KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose",
                    listOf("80005", "80006"),
                ),
            ),
            denominations = listOf(
                DenominationCommuneFaux(
                    "acetylsalicylique acide 500 mg / comprime", "Acide acétylsalicylique 500 mg", UniteLigne.COMPRIME,
                    listOf("80001", "80002", "80003"),
                ),
                DenominationCommuneFaux(
                    "acetylsalicylique acide 100 mg / comprime", "Acide acétylsalicylique 100 mg", UniteLigne.COMPRIME, listOf("80004"),
                ),
            ),
            presentations = listOf(
                PresentationFaux(CIP_ASPIRINE_UPSA, "80001", "tube(s) de 20 comprimé(s)", 20),
                PresentationFaux(CIP_ASPRO, "80003", "plaquette(s) de 20 comprimé(s)", 20),
            ),
            synonymes = mapOf(
                "acide acétylsalicylique" to listOf("aspirine"),
                "acétylsalicylique (acide)" to listOf("aspirine"),
                "DL-lysine (acétylsalicylate de)" to listOf("aspirin DL-lysine"),
            ),
        )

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
const val CIP_ASPIRINE_UPSA = "3400930000106"
const val CIP_ASPRO = "3400930000113"
