package app.mediplanner.basemedicaments

import java.nio.file.Path
import java.nio.file.Paths
import java.sql.DriverManager
import java.time.Instant
import kotlin.io.path.copyToRecursively
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertIs

/** Le mini-jeu ANSM écrit à la main (ressources de test), et de quoi le construire et lire la base produite. */
object JeuDeTest {
    /** Date de construction des tests : la fenêtre de 3 ans commence le 2023-12-17. */
    val MOMENT: Instant = Instant.parse("2026-12-17T06:05:00Z")

    private val SOURCE: Path = Paths.get(JeuDeTest::class.java.getResource("/jeu-ansm/datapackage.json")!!.toURI()).parent

    /** Copie modifiable du mini-jeu, dans [dossier]. */
    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    fun copier(dossier: Path): Path {
        val jeu = dossier.resolve("jeu")
        SOURCE.copyToRecursively(jeu, followLinks = false, overwrite = false)
        return jeu
    }

    /** Remplace un texte dans un fichier du jeu copié ; échoue si le texte n'y est pas. */
    fun remplacer(jeu: Path, fichier: String, avant: String, apres: String) {
        val chemin = jeu.resolve(fichier)
        val texte = chemin.readText()
        check(avant in texte) { "« $avant » absent de $fichier" }
        chemin.writeText(texte.replace(avant, apres))
    }

    /** Ajoute une ligne à la fin d'un fichier du jeu copié. */
    fun ajouter(jeu: Path, fichier: String, ligne: String) {
        val chemin = jeu.resolve(fichier)
        val texte = chemin.readText()
        chemin.writeText(texte.trimEnd('\n') + "\n" + ligne + "\n")
    }

    /** Médicaments témoins du mini-jeu : un par cas (dénomination commune, princeps, générique non commercialisé). */
    val TEMOINS = listOf(
        Temoin(
            "Kardégic 75 mg", cip13 = "3400900000011", cis = "60000001", unites = 30,
            denominationCommune = "acetylsalicylique acide 75 mg / sachet",
        ),
        Temoin("Triatec 5 mg", cip13 = "3400900000021", cis = "60000002", unites = 30, groupe = "374", princeps = true),
        Temoin(
            "Ramipril Biogaran 5 mg", cip13 = "3400900000031", cis = "60000003", unites = 30,
            groupe = "374", commercialisee = false,
        ),
    )

    /** Garde-fous à la taille du mini-jeu. */
    val GARDE_FOUS = GardeFous(temoins = TEMOINS, planchers = Volumes(specialites = 6, presentations = 6, groupes = 1))

    /** Construit [jeu] dans le dossier `sortie` de [dossier]. */
    fun construire(
        dossier: Path,
        jeu: Path = copier(dossier),
        derniere: Path? = null,
        moment: Instant = MOMENT,
        gardeFous: GardeFous = GARDE_FOUS,
    ): Construction = construireBaseMedicaments(jeu, moment, dossier.resolve("sortie"), derniere, gardeFous)

    /** Construit le mini-jeu et rend la base, en échouant si la construction échoue. */
    fun base(dossier: Path): Path {
        val construction = construire(dossier)
        assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif)
        return construction.fichier
    }
}

/** Lignes rendues par une requête, chaque ligne en liste de valeurs (null compris). */
fun lire(base: Path, sql: String): List<List<Any?>> =
    DriverManager.getConnection("jdbc:sqlite:$base").use { c ->
        c.createStatement().use { s ->
            s.executeQuery(sql).use { r ->
                val n = r.metaData.columnCount
                buildList { while (r.next()) add((1..n).map { r.getObject(it) }) }
            }
        }
    }

/** Première colonne de chaque ligne, en texte. */
fun colonne(base: Path, sql: String): List<String?> = lire(base, sql).map { it[0]?.toString() }

