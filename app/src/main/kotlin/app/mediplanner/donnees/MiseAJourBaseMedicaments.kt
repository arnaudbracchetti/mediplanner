package app.mediplanner.donnees

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import app.mediplanner.core.SchemaBaseMedicaments
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.GZIPInputStream
import kotlin.time.Clock

/** Ce qu'a donné « vérifier et mettre à jour ». Sauf [AJour] et [MiseAJour], la base installée est restée en service, intacte. */
sealed interface ResultatMiseAJour {
    /** La base installée est celle de la dernière publication. */
    data object AJour : ResultatMiseAJour

    /** Une nouvelle base, aux données du [dateDonnees], est en service. */
    data class MiseAJour(val dateDonnees: LocalDate) : ResultatMiseAJour

    /** Aucune base n'est publiée pour le schéma de l'appli (404 sur la description) : il faut mettre l'appli à jour. */
    data object AppliTropAncienne : ResultatMiseAJour

    /** La description n'a pas pu être lue faute de réseau. */
    data object PasDeReseau : ResultatMiseAJour

    /** La description est lue, mais la base n'a pas pu être téléchargée. */
    data object EchecTelechargement : ResultatMiseAJour

    /** La base reçue (ou sa description) n'a pas passé les vérifications. */
    data object FichierRejete : ResultatMiseAJour
}

/** Ce que les réglages montrent de la base médicaments. */
data class EtatBaseMedicaments(
    /** Publication de la base installée (identifiant, date des données, crédit) ; null si elle ne se lit pas. */
    val publication: PublicationBase?,
    /** Dernière vérification réussie (« à jour » compris), à l'heure du téléphone ; null s'il n'y en a jamais eu. */
    val derniereVerification: LocalDateTime?,
    /** Résultat de la dernière vérification, réussie ou non ; null s'il n'y en a jamais eu. */
    val dernierResultat: ResultatMiseAJour?,
    /**
     * Une vérification a trouvé l'appli trop ancienne et aucune n'a réussi depuis : un échec d'une autre nature
     * (réseau, téléchargement, fichier) ne dit rien de la publication, la mention reste.
     */
    val appliTropAncienne: Boolean,
)

/**
 * La base médicaments du téléphone et sa mise à jour (ADR 0003, spec #33) : elle vit dans [dossier], exclu de la
 * sauvegarde (ADR 0005). La base [embarquee] dans l'APK est installée si besoin ; « vérifier et mettre à jour » lit
 * la description publiée par [http], ne télécharge la base que si elle est nouvelle, la vérifie puis la met en
 * service d'un coup. [maintenant] date les vérifications. Toutes les opérations s'appellent hors du fil principal.
 */
class MiseAJourBaseMedicaments(
    private val dossier: File,
    private val embarquee: () -> BaseEmbarquee,
    private val http: PortHttp,
    private val maintenant: () -> LocalDateTime,
) {
    private val fichier = File(dossier, FICHIER)
    private val provisoire = File(dossier, "$FICHIER.provisoire")
    private val telecharge = File(dossier, "$FICHIER.gz.provisoire")
    private val fichierEtat = File(dossier, FICHIER_ETAT)

    @Volatile private var installee = false
    @Volatile private var etatEnMemoire: Properties? = null
    @Volatile private var compteurMiseEnService = 0L

    /** Change à chaque mise en service d'une nouvelle base : [BaseMedicamentsSqlite] rouvre alors sa connexion. */
    fun miseEnService(): Long = compteurMiseEnService

    /**
     * Met en service la base embarquée si aucune base n'est installée, si la base installée n'a pas le schéma de l'appli
     * (ou ne s'ouvre pas), ou si elle est plus ancienne (date du tag). Une base plus récente, déjà téléchargée, est gardée.
     * N'agit qu'au premier appel. Rend le fichier de la base en service.
     */
    fun installerSiBesoin(): File {
        if (installee) return fichier
        synchronized(this) {
            if (!installee) {
                provisoire.delete()
                val identifiant = identifiantInstalle(fichier)
                val base = embarquee()
                if (identifiant == null || SchemaBaseMedicaments.dateDePublication(identifiant) < SchemaBaseMedicaments.dateDePublication(base.identifiant)) {
                    base.ouvrir().use { entree -> provisoire.outputStream().use { entree.copyTo(it) } }
                    mettreEnService()
                }
                installee = true
            }
        }
        return fichier
    }

    /**
     * Lit la description publiée et, si la base publiée n'est pas celle installée, la télécharge, la vérifie et la met
     * en service. Le résultat et, s'il est réussi, la date de la vérification sont conservés pour [etat].
     * Ne lève pas d'exception pour un échec attendu (réseau, fichiers) : une base qui ne peut pas être mise en service
     * rend [ResultatMiseAJour.EchecTelechargement], la base installée restant en service.
     */
    fun verifierEtMettreAJour(): ResultatMiseAJour = synchronized(this) {
        val resultat = try {
            installerSiBesoin()
            verifier()
        } catch (_: IOException) {
            ResultatMiseAJour.EchecTelechargement
        } catch (_: SQLException) {
            ResultatMiseAJour.EchecTelechargement
        } finally {
            provisoire.delete()
            telecharge.delete()
        }
        noter(resultat)
        resultat
    }

    /** L'état de la base installée et de sa dernière vérification, conservé entre deux lancements. */
    fun etat(): EtatBaseMedicaments {
        val publication = lirePublication(installerSiBesoin())
        val proprietes = lireEtat()
        return EtatBaseMedicaments(
            publication,
            proprietes.getProperty(CLE_VERIFICATION)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
            resultatLu(proprietes.getProperty(CLE_RESULTAT), proprietes.getProperty(CLE_DATE_DONNEES)),
            appliTropAncienne = proprietes.getProperty(CLE_APPLI_TROP_ANCIENNE).toBoolean(),
        )
    }

    private fun verifier(): ResultatMiseAJour {
        val json = try {
            http.lire(URL_DESCRIPTION).use { reponse ->
                when (reponse.code) {
                    200 -> reponse.corps.bufferedReader().readText()
                    404 -> return ResultatMiseAJour.AppliTropAncienne
                    else -> return ResultatMiseAJour.EchecTelechargement
                }
            }
        } catch (_: IOException) {
            return ResultatMiseAJour.PasDeReseau
        }
        val description = Description.lire(json) ?: return ResultatMiseAJour.FichierRejete

        if (description.identifiant == identifiantInstalle(fichier)) return ResultatMiseAJour.AJour

        try {
            http.lire(URL_BASE).use { reponse ->
                if (reponse.code != 200) return ResultatMiseAJour.EchecTelechargement
                telecharge.outputStream().use { reponse.corps.copyTo(it) }
            }
        } catch (_: IOException) {
            return ResultatMiseAJour.EchecTelechargement
        }
        if (telecharge.length() != description.tailleCompressee) return ResultatMiseAJour.FichierRejete
        val sha256 = try {
            decompresser(telecharge, provisoire)
        } catch (_: IOException) {
            return ResultatMiseAJour.FichierRejete
        }
        if (!sha256.equals(description.sha256, ignoreCase = true)) return ResultatMiseAJour.FichierRejete
        if (!baseValide(provisoire, description.identifiant)) return ResultatMiseAJour.FichierRejete
        val dateDonnees = lirePublication(provisoire)?.dateDonnees ?: return ResultatMiseAJour.FichierRejete

        mettreEnService()
        return ResultatMiseAJour.MiseAJour(dateDonnees)
    }

    /** Remplace la base installée par le fichier provisoire, d'un coup, puis prévient les lecteurs. */
    private fun mettreEnService() {
        if (!provisoire.renameTo(fichier)) throw IOException("Mise en service de la base médicaments impossible")
        compteurMiseEnService++
    }

    /**
     * Garde [resultat] pour [etat] : en mémoire, puis dans le fichier d'état pour les lancements suivants. Si le fichier
     * ne peut pas s'écrire, le résultat reste lisible tant que l'appli tourne, et l'ancien fichier est gardé.
     */
    private fun noter(resultat: ResultatMiseAJour) {
        val proprietes = Properties().apply { putAll(lireEtat()) }
        proprietes.setProperty(CLE_RESULTAT, nomDuResultat(resultat))
        if (resultat is ResultatMiseAJour.MiseAJour) proprietes.setProperty(CLE_DATE_DONNEES, resultat.dateDonnees.toString())
        else proprietes.remove(CLE_DATE_DONNEES)
        if (resultat == ResultatMiseAJour.AJour || resultat is ResultatMiseAJour.MiseAJour) {
            proprietes.setProperty(CLE_VERIFICATION, maintenant().toString())
            proprietes.remove(CLE_APPLI_TROP_ANCIENNE)
        }
        if (resultat == ResultatMiseAJour.AppliTropAncienne) proprietes.setProperty(CLE_APPLI_TROP_ANCIENNE, "true")
        synchronized(fichierEtat) {
            etatEnMemoire = proprietes
            val ecrit = File(dossier, "$FICHIER_ETAT.provisoire")
            val ecritEnPlace = try {
                ecrit.outputStream().use { proprietes.store(it, null) }
                ecrit.renameTo(fichierEtat)
            } catch (_: IOException) {
                false
            }
            if (!ecritEnPlace) ecrit.delete()
        }
    }

    /** L'état noté : celui de ce lancement s'il y en a un, sinon celui du fichier (vide s'il manque ou ne se lit pas). */
    private fun lireEtat(): Properties = synchronized(fichierEtat) {
        etatEnMemoire ?: Properties().apply {
            try {
                if (fichierEtat.exists()) fichierEtat.inputStream().use { load(it) }
            } catch (_: IOException) {
                clear()
            }
        }
    }

    /** Ce que l'appli lit de la description publiée `medicaments-v<schéma>.json` (voir :base-medicaments, Description.kt). */
    private class Description(val identifiant: String, val sha256: String, val tailleCompressee: Long) {
        companion object {
            /** La description, ou null si elle est illisible ou d'un autre schéma. */
            fun lire(json: String): Description? = try {
                val objet = JSONObject(json)
                if (objet.getInt("versionSchema") != SchemaBaseMedicaments.VERSION) null
                else Description(objet.getString("identifiant"), objet.getString("sha256"), objet.getLong("tailleCompressee"))
            } catch (_: JSONException) {
                null
            }
        }
    }

    companion object {
        private const val FICHIER = "medicaments.db"
        private const val FICHIER_ETAT = "medicaments-mise-a-jour.properties"
        private const val CLE_RESULTAT = "dernierResultat"
        private const val CLE_DATE_DONNEES = "dernierResultat.dateDonnees"
        private const val CLE_VERIFICATION = "derniereVerification"
        private const val CLE_APPLI_TROP_ANCIENNE = "appliTropAncienne"

        /** Adresse figée dans les applis installées : la dernière release marquée « latest » du dépôt (ADR 0003). */
        private const val PUBLICATION = "https://github.com/arnaudbracchetti/mediplanner/releases/latest/download"
        const val URL_DESCRIPTION = "$PUBLICATION/medicaments-v${SchemaBaseMedicaments.VERSION}.json"
        const val URL_BASE = "$PUBLICATION/medicaments-v${SchemaBaseMedicaments.VERSION}.sqlite.gz"

        @Volatile private var instance: MiseAJourBaseMedicaments? = null

        /** La mise à jour de la base médicaments de l'appli, une par processus. */
        fun de(context: Context): MiseAJourBaseMedicaments = instance ?: synchronized(this) {
            instance ?: context.applicationContext.let { app ->
                MiseAJourBaseMedicaments(
                    app.noBackupFilesDir,
                    { BaseEmbarquee.depuisAssets(app.assets) },
                    HttpReel,
                ) { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) }
            }.also { instance = it }
        }
    }
}

/** L'identifiant de publication de la base [fichier], null si elle manque, ne s'ouvre pas ou n'a pas le schéma de l'appli. */
private fun identifiantInstalle(fichier: File): String? {
    if (!fichier.exists()) return null
    return try {
        SQLiteDatabase.openDatabase(fichier.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            if (db.version != SchemaBaseMedicaments.VERSION) return null
            db.rawQuery("SELECT identifiant FROM publication LIMIT 1", null).use { if (it.moveToFirst()) it.getString(0) else null }
        }
    } catch (_: SQLException) {
        null
    }
}

/** Vrai si [fichier] s'ouvre, a le schéma de l'appli, toutes ses tables et la publication [identifiant]. */
private fun baseValide(fichier: File, identifiant: String): Boolean = try {
    SQLiteDatabase.openDatabase(fichier.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }
        db.version == SchemaBaseMedicaments.VERSION &&
            tables.containsAll(SchemaBaseMedicaments.TABLES) &&
            identifiantInstalle(fichier) == identifiant
    }
} catch (_: SQLException) {
    false
}

/** Décompresse l'archive gzip [source] dans [cible] et rend le SHA-256 du contenu décompressé, en hexadécimal. */
private fun decompresser(source: File, cible: File): String {
    val condensat = MessageDigest.getInstance("SHA-256")
    DigestInputStream(GZIPInputStream(source.inputStream()), condensat).use { entree ->
        cible.outputStream().use { entree.copyTo(it) }
    }
    return condensat.digest().joinToString("") { "%02x".format(it) }
}

/** Le nom de chaque résultat dans le fichier d'état ; [ResultatMiseAJour.MiseAJour] y garde en plus sa date des données. */
private val RESULTATS_NOTES = mapOf(
    "A_JOUR" to ResultatMiseAJour.AJour,
    "APPLI_TROP_ANCIENNE" to ResultatMiseAJour.AppliTropAncienne,
    "PAS_DE_RESEAU" to ResultatMiseAJour.PasDeReseau,
    "ECHEC_TELECHARGEMENT" to ResultatMiseAJour.EchecTelechargement,
    "FICHIER_REJETE" to ResultatMiseAJour.FichierRejete,
)
private const val NOM_MISE_A_JOUR = "MISE_A_JOUR"

private fun nomDuResultat(resultat: ResultatMiseAJour): String =
    if (resultat is ResultatMiseAJour.MiseAJour) NOM_MISE_A_JOUR else RESULTATS_NOTES.entries.first { it.value == resultat }.key

private fun resultatLu(nom: String?, dateDonnees: String?): ResultatMiseAJour? =
    if (nom == NOM_MISE_A_JOUR) {
        dateDonnees?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { ResultatMiseAJour.MiseAJour(it) }
    } else {
        RESULTATS_NOTES[nom]
    }
