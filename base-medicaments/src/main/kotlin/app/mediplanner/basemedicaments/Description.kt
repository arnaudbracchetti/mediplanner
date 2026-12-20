package app.mediplanner.basemedicaments

import app.mediplanner.core.SchemaBaseMedicaments
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.sql.DriverManager
import java.util.zip.GZIPOutputStream

/** Nombre de spécialités, de présentations et de groupes génériques retenus dans une base. */
data class Volumes(val specialites: Int, val presentations: Int, val groupes: Int)

/**
 * Le fichier `medicaments-v<schéma>.json` publié à côté de la base : ce que l'appli lit pour savoir
 * s'il y a une nouvelle base et la vérifier, et ce que la construction suivante compare.
 */
internal class Description(
    val publication: Publication,
    /** SHA-256 du fichier SQLite décompressé. */
    val sha256: String,
    /** Taille en octets du fichier `.sqlite.gz`. */
    val tailleCompressee: Long,
    val empreinteContenu: String,
    val volumes: Volumes,
) {
    fun json(): String = JSON.encodeToString(
        kotlinx.serialization.json.JsonObject.serializer(),
        buildJsonObject {
            put("identifiant", publication.identifiant)
            put("versionSchema", SchemaBaseMedicaments.VERSION)
            put("dateDonnees", publication.dateDonnees.toString())
            put("versionAnsm", publication.versionSource)
            put("sha256", sha256)
            put("tailleCompressee", tailleCompressee)
            put("empreinteContenu", empreinteContenu)
            putJsonObject("volumes") {
                put("specialites", volumes.specialites)
                put("presentations", volumes.presentations)
                put("groupes", volumes.groupes)
            }
        },
    ) + "\n"

    private companion object {
        val JSON = Json { prettyPrint = true }
    }
}

internal fun compresser(source: Path, archive: Path) {
    GZIPOutputStream(Files.newOutputStream(archive)).use { Files.copy(source, it) }
}

internal fun sha256(fichier: Path): String {
    val condensat = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(fichier).use { entree ->
        val tampon = ByteArray(1 shl 16)
        while (true) {
            val lus = entree.read(tampon)
            if (lus < 0) break
            condensat.update(tampon, 0, lus)
        }
    }
    return hex(condensat.digest())
}

/**
 * Empreinte du contenu : SHA-256 des lignes des tables de données, dans un ordre fixe (par table, puis par clé),
 * sans la table `publication`. Elle ne change que si les données changent, pas à chaque construction.
 */
internal fun empreinteContenu(base: Path): String {
    val condensat = MessageDigest.getInstance("SHA-256")
    DriverManager.getConnection("jdbc:sqlite:$base").use { c ->
        for ((table, ordre) in TABLES_DE_DONNEES) {
            condensat.update(bloc("table", table))
            c.createStatement().use { s ->
                s.executeQuery("SELECT * FROM $table ORDER BY $ordre").use { r ->
                    val n = r.metaData.columnCount
                    while (r.next()) {
                        for (i in 1..n) condensat.update(bloc(r.metaData.getColumnName(i), r.getString(i)))
                        condensat.update(byteArrayOf(FIN_DE_LIGNE))
                    }
                }
            }
        }
    }
    return hex(condensat.digest())
}

/** Les tables de données et leur ordre de lecture : la clé, ou toutes les colonnes pour `composant` qui n'en a pas. */
private val TABLES_DE_DONNEES = listOf(
    "specialite" to "cis",
    "composant" to "cis, substance, recherche",
    "groupe_generique" to "code_groupe",
    "specialite_groupe_generique" to "code_groupe, cis",
    "presentation" to "cip",
    "denomination_commune" to "cle",
    "specialite_denomination_commune" to "cis",
)

private const val FIN_DE_LIGNE: Byte = 0x1E

/** Un champ sans ambiguïté : son nom, puis sa valeur précédée de sa longueur, ou -1 si elle est nulle. */
private fun bloc(nom: String, valeur: String?): ByteArray {
    val octets = valeur?.toByteArray(Charsets.UTF_8)
    return "$nom:${octets?.size ?: -1}:".toByteArray(Charsets.UTF_8) + (octets ?: ByteArray(0))
}

private fun hex(octets: ByteArray) = octets.joinToString("") { "%02x".format(it) }

/** Ce que la construction lit de la description de la dernière publication ; chaque champ peut manquer. */
internal class DerniereDescription(val versionAnsm: String?, val empreinteContenu: String?, val volumes: Volumes?) {
    companion object {
        fun lire(fichier: Path): DerniereDescription = try {
            val json = Json.parseToJsonElement(Files.readString(fichier)).jsonObject
            fun texte(nom: String) = json[nom]?.jsonPrimitive?.contentOrNull
            val volumes = json["volumes"]?.jsonObject?.let { v ->
                fun nombre(nom: String) = v[nom]?.jsonPrimitive?.int
                    ?: throw IllegalArgumentException("« volumes.$nom » absent")
                Volumes(nombre("specialites"), nombre("presentations"), nombre("groupes"))
            }
            DerniereDescription(texte("versionAnsm"), texte("empreinteContenu"), volumes)
        } catch (e: Exception) {
            throw EchecConstruction(
                GardeFou.DESCRIPTION,
                "Garde-fou description : dernière description $fichier illisible (${e.message})",
            )
        }
    }
}
