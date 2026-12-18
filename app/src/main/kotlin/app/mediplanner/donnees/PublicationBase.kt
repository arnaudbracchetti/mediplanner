package app.mediplanner.donnees

import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import kotlinx.datetime.LocalDate
import java.io.File

/** La ligne `publication` d'une base médicaments : ce qui l'identifie et d'où viennent ses données. */
data class PublicationBase(
    /** Tag de la release, `base-v<schéma>-AAAAMMJJ-HHMM`. */
    val identifiant: String,
    /** Date des données annoncée par la source. */
    val dateDonnees: LocalDate,
    /** Crédit de la source, par exemple « ANSM Open Data (data.gouv.fr), extrait transformé ». */
    val source: String,
)

/**
 * La publication de la base médicaments [fichier], lue dans sa table `publication` ;
 * null si la base manque, ne s'ouvre pas ou n'a pas de publication lisible. Appelé hors du fil principal.
 */
fun lirePublication(fichier: File): PublicationBase? {
    if (!fichier.exists()) return null
    return try {
        SQLiteDatabase.openDatabase(fichier.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT identifiant, date_donnees, source FROM publication LIMIT 1", null).use {
                if (!it.moveToFirst()) null
                else PublicationBase(it.getString(0), LocalDate.parse(it.getString(1)), it.getString(2))
            }
        }
    } catch (_: SQLException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
