package app.mediplanner.basemedicaments

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Path
import kotlin.io.path.bufferedReader
import kotlin.io.path.exists
import kotlin.io.path.readText

/** Une ligne d'une table du jeu, réduite aux champs lus. Un champ vide vaut null. */
internal typealias Ligne = Map<String, String?>

/** Le jeu ANSM Open Data décompressé : un `datapackage.json` et un dossier par table. */
internal class JeuAnsm(private val dossier: Path) {
    private val paquet: JsonObject = dossier.resolve("datapackage.json")
        .takeIf { it.exists() }
        ?.let { Json.parseToJsonElement(it.readText()).jsonObject }
        ?: echec("Format du jeu ANSM : datapackage.json absent de $dossier")

    /** La `version` du datapackage, une date ISO dans le jeu actuel. */
    val version: String = paquet["version"]?.jsonPrimitive?.content ?: echec("datapackage.json sans « version »")

    private val ressources: Map<String, JsonObject> = paquet["resources"]?.jsonArray.orEmpty()
        .map { it.jsonObject }
        .associateBy { it["name"]!!.jsonPrimitive.content }

    /**
     * Vérifie la table [lue] du jeu contre ce que la construction en attend,
     * puis rend ses lignes, réduites aux champs lus.
     */
    fun lignes(lue: TableLue): Sequence<Ligne> {
        val ressource = ressources[lue.nom] ?: echec("Format du jeu ANSM : table « ${lue.nom} » absente du datapackage")
        controlerSchema(lue, schema(ressource))
        val fichier = dossier.resolve(ressource["path"]!!.jsonPrimitive.content)
        return sequence {
            fichier.bufferedReader().use { lecteur ->
                val enregistrements = lireCsv(lecteur).iterator()
                if (!enregistrements.hasNext()) echec("Format du jeu ANSM : table « ${lue.nom} » sans en-tête")
                val entete = enregistrements.next()
                val positions = lue.champs.associateWith { champ ->
                    entete.indexOf(champ.nom).takeIf { it >= 0 }
                        ?: echec("Format du jeu ANSM : champ « ${lue.nom}.${champ.nom} » absent de l'en-tête de ${lue.nom}/data.csv")
                }
                for ((numero, valeurs) in enregistrements.withIndex()) {
                    if (valeurs.size != entete.size) {
                        echec("Format du jeu ANSM : ligne ${numero + 1} de « ${lue.nom} » à ${valeurs.size} champs au lieu de ${entete.size}")
                    }
                    yield(positions.entries.associate { (champ, i) -> champ.nom to valeur(lue, champ, valeurs[i]) })
                }
            }
        }
    }

    private fun schema(ressource: JsonObject): JsonObject = when (val schema = ressource["schema"]) {
        is JsonObject -> schema
        null -> echec("Format du jeu ANSM : table « ${ressource["name"]?.jsonPrimitive?.content} » sans schéma")
        else -> Json.parseToJsonElement(dossier.resolve(schema.jsonPrimitive.content).readText()).jsonObject
    }

    private fun controlerSchema(lue: TableLue, schema: JsonObject) {
        val declares = schema["fields"]?.jsonArray.orEmpty().map { it.jsonObject }
            .associateBy { it["name"]!!.jsonPrimitive.content }
        for (champ in lue.champs) {
            val nom = "${lue.nom}.${champ.nom}"
            val declare = declares[champ.nom] ?: echec("Format du jeu ANSM : champ « $nom » absent du schéma")
            val type = declare["type"]?.jsonPrimitive?.content
            if (type != champ.type) echec("Format du jeu ANSM : champ « $nom » de type « $type », attendu « ${champ.type} »")
            val enumeration = declare["constraints"]?.jsonObject?.get("enum")?.jsonArray
                ?.mapTo(mutableSetOf()) { it.jsonPrimitive.content }
            if (enumeration != champ.enumeration) {
                val gagnees = enumeration.orEmpty() - champ.enumeration.orEmpty()
                val perdues = champ.enumeration.orEmpty() - enumeration.orEmpty()
                echec(
                    "Format du jeu ANSM : énumération de « $nom » changée" +
                        (if (gagnees.isNotEmpty()) ", valeurs nouvelles ${gagnees.sorted()}" else "") +
                        (if (perdues.isNotEmpty()) ", valeurs disparues ${perdues.sorted()}" else "") +
                        (if (enumeration == null) ", n'est plus déclaré comme énumération" else "") +
                        (if (champ.enumeration == null) ", n'était pas une énumération" else ""),
                )
            }
        }
    }

    private fun valeur(lue: TableLue, champ: ChampLu, texte: String): String? {
        if (texte.isEmpty()) return null
        if (champ.enumeration != null && texte !in champ.enumeration) {
            echec("Format du jeu ANSM : valeur « $texte » hors de l'énumération de « ${lue.nom}.${champ.nom} »")
        }
        return texte
    }
}

/** Une table lue par la construction et les champs qu'elle en lit. */
internal data class TableLue(val nom: String, val champs: List<ChampLu>)

/** Un champ lu, son type déclaré par le schéma de la table, et ses valeurs permises s'il est une énumération. */
internal data class ChampLu(val nom: String, val type: String, val enumeration: Set<String>? = null)

/** Échec de construction motivé ; le message est rendu tel quel au mainteneur. */
internal class EchecConstruction(val gardeFou: GardeFou, message: String) : Exception(message)

internal fun echec(message: String): Nothing = throw EchecConstruction(GardeFou.FORMAT, message)
