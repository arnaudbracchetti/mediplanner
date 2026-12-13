package app.mediplanner.donnees

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.MembreGroupe
import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite
import app.mediplanner.core.nomDeLaDenomination
import app.mediplanner.core.normaliser
import java.io.File

/**
 * Base médicaments lue dans son fichier SQLite, en lecture seule (ADR 0005).
 * [fichier] est appelé à la première requête, hors du fil principal : il peut installer la base.
 * Le texte cherché est un seul mot déjà normalisé par [app.mediplanner.core.rechercher] : il ne contient que des lettres,
 * des chiffres et des espaces, donc aucun caractère spécial pour LIKE.
 */
class BaseMedicamentsSqlite(private val fichier: () -> File) : BaseMedicaments {

    private val db: SQLiteDatabase by lazy {
        SQLiteDatabase.openDatabase(fichier().path, null, SQLiteDatabase.OPEN_READONLY)
    }

    override fun groupesParSubstance(texte: String): List<GroupeGenerique> = groupes(
        """
        SELECT DISTINCT g.code_groupe, g.libelle FROM groupe_generique g
        JOIN specialite_groupe_generique sg ON sg.code_groupe = g.code_groupe
        JOIN composant c ON c.cis = sg.cis
        WHERE ' ' || c.recherche LIKE ? ORDER BY g.libelle LIMIT $LIMITE
        """,
        debutDeMot(texte),
    )

    override fun specialitesParNom(texte: String): List<Specialite> = specialites(
        "SELECT cis, denomination FROM specialite WHERE ' ' || recherche LIKE ? ORDER BY denomination LIMIT $LIMITE",
        debutDeMot(texte),
    )

    override fun specialitesHorsGroupeParSubstance(texte: String): List<Specialite> = specialites(
        """
        SELECT DISTINCT s.cis, s.denomination FROM specialite s
        JOIN composant c ON c.cis = s.cis
        WHERE ' ' || c.recherche LIKE ?
        AND s.cis NOT IN (SELECT cis FROM specialite_groupe_generique) ORDER BY s.denomination LIMIT $LIMITE
        """,
        debutDeMot(texte),
    )

    override fun specialite(cis: String): Specialite? =
        specialites("SELECT cis, denomination FROM specialite WHERE cis = ?", cis).firstOrNull()

    override fun groupe(code: String): GroupeGenerique? =
        groupes("SELECT code_groupe, libelle FROM groupe_generique WHERE code_groupe = ?", code).firstOrNull()

    override fun presentation(cip13: String): Presentation? =
        lignes("SELECT cip, cis, denomination, unites FROM presentation WHERE cip = ?", cip13) {
            Presentation(it.getString(0), it.getString(1), it.getString(2), if (it.isNull(3)) null else it.getInt(3))
        }.firstOrNull()

    override fun groupeDeLaSpecialite(cis: String): GroupeGenerique? = groupes(
        """
        SELECT g.code_groupe, g.libelle FROM groupe_generique g
        JOIN specialite_groupe_generique sg ON sg.code_groupe = g.code_groupe
        WHERE sg.cis = ? ORDER BY g.code_groupe LIMIT 1
        """,
        cis,
    ).firstOrNull()

    override fun membres(codeGroupe: String): List<MembreGroupe> = lignes(
        """
        SELECT s.cis, s.denomination, sg.role FROM specialite_groupe_generique sg
        JOIN specialite s ON s.cis = sg.cis
        WHERE sg.code_groupe = ? ORDER BY s.denomination
        """,
        codeGroupe,
    ) { MembreGroupe(Specialite(it.getString(0), it.getString(1)), princeps = it.getString(2) == ROLE_PRINCEPS) }

    private fun debutDeMot(texte: String) = "% $texte%"

    private fun specialites(sql: String, argument: String) = lignes(sql, argument) { Specialite(it.getString(0), it.getString(1)) }
    private fun groupes(sql: String, argument: String) = lignes(sql, argument) { GroupeGenerique(it.getString(0), it.getString(1)) }

    private fun <T> lignes(sql: String, argument: String, lire: (Cursor) -> T): List<T> =
        db.rawQuery(sql.trimIndent(), arrayOf(argument)).use { c -> buildList { while (c.moveToNext()) add(lire(c)) } }

    private companion object {
        const val LIMITE = 50
        const val ROLE_PRINCEPS = "REFERENCE"
    }
}

/**
 * Installe la base de démonstration dans le dossier exclu de la sauvegarde (ADR 0005), depuis le script
 * des assets, puis remplit les colonnes de recherche avec [normaliser]. Réinstallée quand [VERSION] change.
 */
object BaseMedicamentsDemo {
    private const val VERSION = 3 // 2 : présentations à scanner (ticket #18) ; 3 : pantoprazole 20 mg réel
    private const val SCRIPT = "medicaments-demo.sql"

    @Synchronized
    fun installer(context: Context): File {
        val fichier = File(context.noBackupFilesDir, "medicaments.db")
        if (fichier.exists() && version(fichier) == VERSION) return fichier
        val provisoire = File(context.noBackupFilesDir, "medicaments.db.provisoire").apply { delete() }
        SQLiteDatabase.openOrCreateDatabase(provisoire, null).use { db ->
            db.beginTransaction()
            try {
                instructions(context.assets.open(SCRIPT).bufferedReader().use { it.readText() }).forEach(db::execSQL)
                remplirRecherche(db, "specialite", "cis", "denomination") { nomDeLaDenomination(it) }
                remplirRecherche(db, "composant", "rowid", "substance") { it }
                db.version = VERSION
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        check(provisoire.renameTo(fichier)) { "Installation de la base médicaments impossible" }
        return fichier
    }

    private fun version(fichier: File): Int =
        SQLiteDatabase.openDatabase(fichier.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }

    /** Découpe le script en instructions : une instruction finit par « ; » en fin de ligne, les commentaires « -- » sont ignorés. */
    private fun instructions(script: String): List<String> =
        script.lines().filterNot { it.trimStart().startsWith("--") }.joinToString("\n")
            .split(Regex(";\\s*\n")).map { it.trim().removeSuffix(";") }.filter { it.isNotEmpty() }

    private fun remplirRecherche(db: SQLiteDatabase, table: String, cle: String, colonne: String, texte: (String) -> String) {
        val valeurs = db.rawQuery("SELECT $cle, $colonne FROM $table", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
        }
        valeurs.forEach { (id, valeur) ->
            db.execSQL("UPDATE $table SET recherche = ? WHERE $cle = ?", arrayOf(normaliser(texte(valeur)), id))
        }
    }
}
