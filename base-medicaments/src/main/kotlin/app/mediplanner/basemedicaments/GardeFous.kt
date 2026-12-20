package app.mediplanner.basemedicaments

import app.mediplanner.core.SchemaBaseMedicaments
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import org.sqlite.SQLiteConfig

/**
 * Un vrai médicament qui doit se retrouver tel quel dans toute base publiée : sa présentation [cip13],
 * sa spécialité [cis], ses [unites] par boîte (null : non calculables), son indicateur [commercialisee],
 * son [groupe] générique (null : aucun groupe) et, dans ce groupe, s'il en est le [princeps], et la clé de sa
 * [denominationCommune] (null : aucune). Un format de dosage qui change fait ainsi échouer la construction.
 */
data class Temoin(
    val nom: String,
    val cip13: String,
    val cis: String,
    val unites: Int?,
    val commercialisee: Boolean = true,
    val groupe: String? = null,
    val princeps: Boolean = false,
    val denominationCommune: String? = null,
)

/** Les contrôles d'une construction avant publication, réglables pour les tests du mini-jeu. */
data class GardeFous(
    val temoins: List<Temoin>,
    /** Volumes minimaux quand la dernière description n'en donne pas. */
    val planchers: Volumes = PLANCHERS,
    /** Baisse relative tolérée de chaque volume par rapport à la dernière description. */
    val baisseMaximale: Double = BAISSE_MAXIMALE,
    /** Part maximale des spécialités hors groupe écartées des dénominations communes pour un dosage illisible. */
    val dosagesIllisiblesMaximum: Double = DOSAGES_ILLISIBLES_MAXIMUM,
) {
    companion object {
        /** Les garde-fous d'une vraie publication. */
        val PUBLICATION = GardeFous(TEMOINS)
    }
}

const val BAISSE_MAXIMALE = 0.10

/**
 * Jeu du 2026-12-14 : 688 spécialités hors groupe sur 2382 écartées pour un dosage illisible (29 %), surtout des gels,
 * solutions et collyres dosés pour 100 ml et des préparations homéopathiques. Un format de dosage qui change les fait
 * toutes passer au-delà ; la marge absorbe les variations d'un mois à l'autre.
 */
const val DOSAGES_ILLISIBLES_MAXIMUM = 0.40

val PLANCHERS = Volumes(specialites = 12_000, presentations = 15_000, groupes = 1_000)

/** Médicaments témoins réels, relevés dans le jeu ANSM du 2026-12-14. */
val TEMOINS = listOf(
    // Sachets dosés en mg : unités = nombre de sachets. Pas de groupe générique : dénomination commune, dosée comme
    // la boîte, par la fraction active (acide acétylsalicylique 75 mg) et non par le sel (DL-lysine 135 mg).
    Temoin(
        "Kardégic 75 mg, 30 sachets", cip13 = "3400934744198", cis = "64755969", unites = 30,
        denominationCommune = "acetylsalicylique acide 75 mg / sachet",
    ),
    // Princeps et générique du même groupe.
    Temoin("Triatec 5 mg, 30 comprimés", cip13 = "3400936440579", cis = "63524315", unites = 30, groupe = "374", princeps = true),
    Temoin("Ramipril Biogaran 5 mg, 30 comprimés", cip13 = "3400937253765", cis = "61599041", unites = 30, groupe = "374"),
    // Spécialité arrêtée depuis moins de 3 ans : reconnue au scan, plus commercialisée.
    Temoin(
        "Triatec 1,25 mg, 30 comprimés", cip13 = "3400936439740", cis = "67103203", unites = 30,
        commercialisee = false, groupe = "372", princeps = true,
    ),
    // Substance sans groupe générique. Dosée comme la boîte et l'ordonnance, par la substance active (lévothyroxine
    // sodique 88 µg), et non par la fraction active (85,58 µg). Dosée en sel, sa clé garde le sel ; son libellé,
    // « Lévothyroxine 88 µg », ne l'affiche pas : aucune autre dénomination commune ne s'écrit pareil.
    Temoin(
        "Lévothyrox 88 µg, 30 comprimés", cip13 = "3400930157930", cis = "63409505", unites = 30,
        denominationCommune = "levothyroxine sodique 0,088 mg / comprime",
    ),
    // Comprimés en plaquettes, unité comptable, sans puis avec nombre de plaquettes.
    Temoin(
        "Doliprane 1000 mg, 8 comprimés", cip13 = "3400935955838", cis = "60234100", unites = 8,
        denominationCommune = "paracetamol 1000 mg / comprime",
    ),
    Temoin("Famenpax, 2 plaquettes de 20 comprimés", cip13 = "3400926617110", cis = "60014894", unites = 40),
    // Sirop en flacon unique : pas d'unités par boîte.
    Temoin("Toplexil sirop, 1 flacon de 150 ml", cip13 = "3400935957849", cis = "62982231", unites = null, groupe = "912", princeps = true),
)

/**
 * Volumes : aucun ne baisse de plus de [GardeFous.baisseMaximale] par rapport à la dernière publication ;
 * faute de volumes publiés, chacun atteint son plancher.
 */
internal fun GardeFous.controlerVolumes(volumes: Volumes, derniers: Volumes?) {
    val mesures = listOf(
        Triple("spécialités", volumes.specialites, derniers?.specialites ?: planchers.specialites),
        Triple("présentations", volumes.presentations, derniers?.presentations ?: planchers.presentations),
        Triple("groupes", volumes.groupes, derniers?.groupes ?: planchers.groupes),
    )
    val ecarts = mesures.mapNotNull { (nom, vu, reference) ->
        when {
            derniers == null -> "$nom $vu, sous le plancher de $reference".takeIf { vu < reference }
            vu < reference * (1 - baisseMaximale) ->
                "$nom $vu contre $reference à la dernière publication, " +
                    "baisse de ${pourcent(1 - vu.toDouble() / reference)} % (au plus ${pourcent(baisseMaximale)} %)"
            else -> null
        }
    }
    if (ecarts.isNotEmpty()) throw EchecConstruction(GardeFou.VOLUMES, "Garde-fou volumes : " + ecarts.joinToString(" ; "))
}

private fun pourcent(fraction: Double) = Math.round(fraction * 100)

/**
 * Dosages : si le format des dosages change dans le jeu ANSM, les dénominations communes se vident sans bruit. La part
 * des [lues] (spécialités hors groupe dont on a lu les dosages) écartées pour un dosage [illisibles] ne dépasse pas
 * [GardeFous.dosagesIllisiblesMaximum].
 */
internal fun GardeFous.controlerDosages(lues: Int, illisibles: List<String>) {
    if (lues == 0) return
    val part = illisibles.size.toDouble() / lues
    if (part <= dosagesIllisiblesMaximum) return
    throw EchecConstruction(
        GardeFou.DOSAGES,
        "Garde-fou dosages : ${illisibles.size} spécialités hors groupe sur $lues écartées des dénominations communes " +
            "pour un dosage illisible, soit ${pourcent(part)} % (au plus ${pourcent(dosagesIllisiblesMaximum)} %) : " +
            illisibles.take(10).joinToString(", ") + if (illisibles.size > 10) "…" else "",
    )
}

/**
 * Intégrité : la [base] écrite se rouvre, a la version du schéma et toutes ses tables ; chaque `cis` de `presentation`,
 * de `specialite_groupe_generique` et de `specialite_denomination_commune` existe dans `specialite` ; chaque dénomination
 * commune a au moins une spécialité, aucune spécialité n'est à la fois dans un groupe et dans une dénomination commune,
 * et deux dénominations communes n'ont jamais le même libellé et la même unité (la recherche les afficherait en double).
 */
internal fun controlerIntegrite(base: Path) {
    fun refus(motif: String): Nothing = throw EchecConstruction(GardeFou.INTEGRITE, "Garde-fou intégrité : $motif")
    val config = SQLiteConfig().apply { setReadOnly(true) }
    val connexion = try {
        config.createConnection("jdbc:sqlite:$base").also { c -> c.createStatement().use { it.execute("SELECT count(*) FROM sqlite_master") } }
    } catch (e: SQLException) {
        refus("la base écrite ne se rouvre pas (${e.message})")
    }
    connexion.use { c ->
        fun colonne(sql: String): List<String> = c.createStatement().use { s ->
            s.executeQuery(sql).use { r -> buildList { while (r.next()) add(r.getString(1)) } }
        }
        val version = colonne("PRAGMA user_version").single()
        if (version != SchemaBaseMedicaments.VERSION.toString()) {
            refus("user_version $version au lieu de ${SchemaBaseMedicaments.VERSION}")
        }
        val tables = colonne("SELECT name FROM sqlite_master WHERE type = 'table'").toSet()
        val absentes = SchemaBaseMedicaments.TABLES.filterNot { it in tables }
        if (absentes.isNotEmpty()) refus("tables absentes : " + absentes.joinToString(", "))
        fun liste(valeurs: List<String>) = valeurs.take(10).joinToString(", ") + if (valeurs.size > 10) " (${valeurs.size} en tout)" else ""
        val orphelins = listOf("presentation", "specialite_groupe_generique", "specialite_denomination_commune").mapNotNull { table ->
            colonne("SELECT DISTINCT cis FROM $table WHERE cis NOT IN (SELECT cis FROM specialite) ORDER BY cis")
                .takeIf { it.isNotEmpty() }
                ?.let { "$table.cis " + liste(it) }
        }
        val sansDenomination = colonne(
            "SELECT DISTINCT cle FROM specialite_denomination_commune WHERE cle NOT IN (SELECT cle FROM denomination_commune) ORDER BY cle",
        )
        val ecarts = listOfNotNull(
            orphelins.takeIf { it.isNotEmpty() }?.let { "CIS absents de specialite : " + it.joinToString(" ; ") },
            sansDenomination.takeIf { it.isNotEmpty() }?.let { "dénominations communes absentes de denomination_commune : " + liste(it) },
        )
        if (ecarts.isNotEmpty()) refus(ecarts.joinToString(" ; "))
        val vides = colonne(
            "SELECT cle FROM denomination_commune WHERE cle NOT IN (SELECT cle FROM specialite_denomination_commune) ORDER BY cle",
        )
        if (vides.isNotEmpty()) refus("dénominations communes sans spécialité : " + liste(vides))
        val enDouble = colonne(
            "SELECT cis FROM specialite_denomination_commune WHERE cis IN (SELECT cis FROM specialite_groupe_generique) ORDER BY cis",
        )
        if (enDouble.isNotEmpty()) refus("spécialités à la fois dans un groupe générique et une dénomination commune : " + liste(enDouble))
        val memeLibelle = colonne(
            "SELECT libelle || ' (' || unite || ')' FROM denomination_commune GROUP BY libelle, unite HAVING count(*) > 1 ORDER BY 1",
        )
        if (memeLibelle.isNotEmpty()) refus("dénominations communes de même libellé et de même unité : " + liste(memeLibelle))
    }
}

/** Témoins : chacun se retrouve dans la [base] écrite, avec exactement ce qu'on attend de lui. */
internal fun GardeFous.controlerTemoins(base: Path) {
    val ecarts = DriverManager.getConnection("jdbc:sqlite:$base").use { c ->
        temoins.mapNotNull { temoin -> ecart(c, temoin)?.let { "${temoin.nom} (CIP13 ${temoin.cip13})$it" } }
    }
    if (ecarts.isNotEmpty()) throw EchecConstruction(GardeFou.TEMOINS, "Garde-fou témoins : " + ecarts.joinToString(" ; "))
}

private fun ecart(c: Connection, temoin: Temoin): String? {
    val sql = """
        SELECT p.cis, p.unites, s.commercialisee, g.code_groupe, g.role, d.cle
        FROM presentation p
        JOIN specialite s ON s.cis = p.cis
        LEFT JOIN specialite_groupe_generique g ON g.cis = p.cis
        LEFT JOIN specialite_denomination_commune d ON d.cis = p.cis
        WHERE p.cip = ?
        ORDER BY g.code_groupe
        LIMIT 1
    """
    val vu = c.prepareStatement(sql).use { s ->
        s.setString(1, temoin.cip13)
        s.executeQuery().use { r ->
            if (!r.next()) return " absent de la base"
            Temoin(
                nom = temoin.nom,
                cip13 = temoin.cip13,
                cis = r.getString(1),
                unites = r.getObject(2)?.let { (it as Number).toInt() },
                commercialisee = r.getInt(3) == 1,
                groupe = r.getString(4),
                princeps = r.getString(5) == SchemaBaseMedicaments.ROLE_PRINCEPS,
                denominationCommune = r.getString(6),
            )
        }
    }
    fun ouiNon(b: Boolean) = if (b) "oui" else "non"
    val differences = listOfNotNull(
        "CIS ${vu.cis} au lieu de ${temoin.cis}".takeIf { vu.cis != temoin.cis },
        "unités ${vu.unites ?: "aucune"} au lieu de ${temoin.unites ?: "aucune"}".takeIf { vu.unites != temoin.unites },
        "commercialisée ${ouiNon(vu.commercialisee)} au lieu de ${ouiNon(temoin.commercialisee)}"
            .takeIf { vu.commercialisee != temoin.commercialisee },
        "groupe ${vu.groupe ?: "aucun"} au lieu de ${temoin.groupe ?: "aucun"}".takeIf { vu.groupe != temoin.groupe },
        "princeps ${ouiNon(vu.princeps)} au lieu de ${ouiNon(temoin.princeps)}"
            .takeIf { temoin.groupe != null && vu.princeps != temoin.princeps },
        "dénomination commune ${vu.denominationCommune ?: "aucune"} au lieu de ${temoin.denominationCommune ?: "aucune"}"
            .takeIf { vu.denominationCommune != temoin.denominationCommune },
    )
    return differences.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = " : ")
}
