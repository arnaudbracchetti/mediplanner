package app.mediplanner.basemedicaments

import app.mediplanner.core.SchemaBaseMedicaments
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.readLines
import kotlin.io.path.writeText
import kotlin.system.exitProcess

/**
 * Lien stable du jeu ANSM Open Data sur data.gouv.fr (ADR 0016). Jamais l'URL datée vers laquelle il
 * redirige : data.gouv.fr la supprime à la publication suivante.
 */
const val URL_JEU_ANSM = "https://www.data.gouv.fr/api/1/datasets/r/c27bc8a4-3c4c-4ab9-b05a-8d3cc6bf1d9b"

/**
 * Commande lancée par Gradle, autour de [construireBaseMedicaments] et [extraireBaseMedicaments] :
 * - `construire <dossier de sortie> [--jeu <dossier du jeu décompressé>] [--derniere <description.json>]` :
 *   sans `--jeu`, télécharge et décompresse le jeu ; `--derniere` absent, ou fichier absent ou vide :
 *   première publication. Voir [construire] pour ce qu'elle rend ;
 * - `extraire <base> <fichier de CIS, un par ligne> <sortie>`.
 */
fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "construire" -> construire(args.drop(1))
        "extraire" -> extraire(Paths.get(args[1]), Paths.get(args[2]), Paths.get(args[3]))
        else -> usage()
    }
}

private fun usage(): Nothing {
    System.err.println(
        "Usage : construire <sortie> [--jeu <jeu>] [--derniere <description.json>] | extraire <base> <cis> <sortie>",
    )
    exitProcess(CODE_USAGE)
}

/** Nom du fichier de résultat écrit dans le dossier de sortie, au format `clé=valeur` de `$GITHUB_OUTPUT`. */
const val FICHIER_RESULTAT = "resultat"

private const val CODE_ECHEC = 1
private const val CODE_USAGE = 2

/**
 * Construit la base dans le dossier de sortie et y écrit toujours le fichier [FICHIER_RESULTAT] :
 * - `resultat=a-publier` (code 0) : `medicaments-v<schéma>.sqlite.gz` et `medicaments-v<schéma>.json` sont à publier,
 *   avec `identifiant`, `date-donnees` et `version-ansm` ;
 * - `resultat=deja-publiee` (code 0) : même `version` ANSM que la dernière publication, rien n'est construit ;
 * - `resultat=inchangee` (code 0) : même empreinte du contenu que la dernière publication, rien à publier ;
 * - `resultat=echec` (code 1) : un garde-fou a refusé la base, avec `garde-fou` et `motif` ; rien n'est produit.
 * Les fichiers de la base ne sont dans le dossier de sortie que pour `a-publier`.
 */
private fun construire(args: List<String>) {
    val sortie = args.firstOrNull()?.takeUnless { it.startsWith("--") }?.let { Paths.get(it) } ?: usage()
    val options = args.drop(1).chunked(2).associate { option ->
        if (option.size != 2 || option[0] !in setOf("--jeu", "--derniere")) usage()
        option[0] to Paths.get(option[1])
    }
    // Un arrêt imprévu (téléchargement, disque) ne doit pas laisser le résultat d'une exécution précédente.
    Files.deleteIfExists(sortie.resolve(FICHIER_RESULTAT))
    val jeu = options["--jeu"]
    val derniere = options["--derniere"]?.takeIf { it.exists() && it.fileSize() > 0 }
    if (derniere == null) println("Pas de dernière description : première publication, planchers de volumes appliqués")
    val moment = Instant.now()
    val dossier = jeu ?: telechargerJeu()
    val construction = try {
        construireBaseMedicaments(dossier, moment, sortie, derniere)
    } finally {
        if (jeu == null) dossier.parent.toFile().deleteRecursively()
    }
    val resultat = when (construction) {
        is Construction.Reussie -> {
            val p = construction.publication
            println("Base médicaments ${p.identifiant} à publier, dans $sortie")
            println("Données du ${p.dateDonnees}, version ANSM ${p.versionSource}")
            println(volumes(construction.fichier))
            mapOf(
                "resultat" to "a-publier",
                "identifiant" to p.identifiant,
                "date-donnees" to p.dateDonnees.toString(),
                "version-ansm" to p.versionSource,
            )
        }
        is Construction.DejaPubliee -> {
            println("Version ANSM ${construction.versionAnsm} déjà publiée : rien à construire")
            mapOf("resultat" to "deja-publiee", "version-ansm" to construction.versionAnsm)
        }
        is Construction.Inchangee -> {
            println("Contenu inchangé depuis la dernière publication (empreinte ${construction.empreinteContenu}) : rien à publier")
            mapOf("resultat" to "inchangee")
        }
        is Construction.Echec -> {
            System.err.println("Construction en échec : ${construction.motif}")
            mapOf(
                "resultat" to "echec",
                "garde-fou" to construction.gardeFou.name.lowercase(),
                "motif" to construction.motif.replace(Regex("\\s*\\R\\s*"), " "),
            )
        }
    }
    sortie.createDirectories()
    sortie.resolve(FICHIER_RESULTAT).writeText(resultat.entries.joinToString("") { (cle, valeur) -> "$cle=$valeur\n" })
    if (construction is Construction.Echec) exitProcess(CODE_ECHEC)
}

private fun extraire(base: Path, fichierCis: Path, sortie: Path) {
    val cis = fichierCis.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
    sortie.toAbsolutePath().parent.createDirectories()
    extraireBaseMedicaments(base, cis, sortie)
    println("Extrait de ${cis.size} spécialités écrit dans $sortie")
    println(volumes(sortie))
}

private fun volumes(base: Path): String =
    java.sql.DriverManager.getConnection("jdbc:sqlite:$base").use { c ->
        (SchemaBaseMedicaments.TABLES - "publication")
            .joinToString(", ") { table ->
                c.createStatement().use { s -> s.executeQuery("SELECT count(*) FROM $table").use { it.next(); "$table ${it.getInt(1)}" } }
            }
    }

/** Télécharge le zip du jeu par son lien stable et le décompresse dans un dossier provisoire. */
private fun telechargerJeu(): Path {
    val dossier = Files.createTempDirectory("jeu-ansm")
    val zip = dossier.resolve("datapackage.zip")
    println("Téléchargement de $URL_JEU_ANSM")
    val client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()
    val reponse = client.send(HttpRequest.newBuilder(URI(URL_JEU_ANSM)).build(), HttpResponse.BodyHandlers.ofFile(zip))
    check(reponse.statusCode() == 200) { "Téléchargement du jeu ANSM en échec : HTTP ${reponse.statusCode()}" }
    val data = dossier.resolve("data").createDirectories()
    ZipInputStream(Files.newInputStream(zip)).use { entree ->
        generateSequence { entree.nextEntry }.forEach { e ->
            val cible = data.resolve(e.name).normalize()
            check(cible.startsWith(data)) { "Entrée de zip hors du dossier : ${e.name}" }
            if (e.isDirectory) cible.createDirectories()
            else {
                cible.parent.createDirectories()
                Files.copy(entree, cible, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
    return data
}
