package app.mediplanner.donnees

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.MembreGroupe
import app.mediplanner.core.SchemaBaseMedicaments
import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite
import app.mediplanner.core.UniteLigne
import java.io.File

/**
 * Base médicaments lue dans son fichier SQLite, en lecture seule (ADR 0005).
 * [fichier] est appelé à la première requête, hors du fil principal : il peut installer la base (voir [MiseAJourBaseMedicaments]).
 * Quand [miseEnService] change, une nouvelle base a pris la place du fichier : la requête suivante ouvre une connexion
 * sur elle, et l'ancienne connexion n'est fermée qu'une fois finies les requêtes qui l'utilisent encore.
 * L'autocomplétion et les membres d'un groupe ou d'une dénomination commune ne lisent que les spécialités commercialisées ; les lectures par CIS,
 * par code groupe et par CIP13 lisent tout, pour reconnaître une boîte arrêtée et relire un rattachement.
 * Le texte cherché est un seul mot déjà normalisé par [app.mediplanner.core.rechercher] : il ne contient que des lettres,
 * des chiffres et des espaces, donc aucun caractère spécial pour LIKE.
 */
class BaseMedicamentsSqlite(
    private val miseEnService: () -> Long,
    private val fichier: () -> File,
) : BaseMedicaments {

    /** La base médicaments de l'appli, installée et tenue à jour par [maj]. */
    constructor(maj: MiseAJourBaseMedicaments) : this(maj::miseEnService, maj::installerSiBesoin)

    /** Une base médicaments qui ne change pas de fichier, pour les tests. */
    constructor(fichier: () -> File) : this({ 0L }, fichier)

    private var connexion: Connexion? = null

    override fun groupesParSubstance(texte: String): List<GroupeGenerique> = groupes(
        """
        SELECT DISTINCT g.code_groupe, g.libelle FROM groupe_generique g
        JOIN specialite_groupe_generique sg ON sg.code_groupe = g.code_groupe
        JOIN specialite s ON s.cis = sg.cis AND s.commercialisee = 1
        JOIN composant c ON c.cis = sg.cis
        WHERE ' ' || c.recherche LIKE ? ORDER BY g.libelle
        """,
        debutDeMot(texte),
    )

    override fun specialitesParNom(texte: String): List<Specialite> = specialites(
        "SELECT cis, denomination FROM specialite WHERE commercialisee = 1 AND ' ' || recherche LIKE ? ORDER BY denomination",
        debutDeMot(texte),
    )

    override fun specialitesHorsGroupeParSubstance(texte: String): List<Specialite> = specialites(
        """
        SELECT DISTINCT s.cis, s.denomination FROM specialite s
        JOIN composant c ON c.cis = s.cis
        WHERE s.commercialisee = 1 AND ' ' || c.recherche LIKE ?
        AND s.cis NOT IN (SELECT cis FROM specialite_groupe_generique) ORDER BY s.denomination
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

    override fun presentations(cis: String): List<Presentation> =
        lignes("SELECT cip, cis, denomination, unites FROM presentation WHERE cis = ? ORDER BY denomination", cis) {
            Presentation(it.getString(0), it.getString(1), it.getString(2), if (it.isNull(3)) null else it.getInt(3))
        }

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
        WHERE sg.code_groupe = ? AND s.commercialisee = 1 ORDER BY s.denomination
        """,
        codeGroupe,
    ) { MembreGroupe(Specialite(it.getString(0), it.getString(1)), princeps = it.getString(2) == SchemaBaseMedicaments.ROLE_PRINCEPS) }

    override fun substances(cis: String): List<String> =
        lignes("SELECT substance FROM composant WHERE cis = ? ORDER BY substance", cis) { it.getString(0) }

    override fun denominationsCommunesParSubstance(texte: String): List<DenominationCommune> = denominations(
        "SELECT cle, libelle, unite FROM denomination_commune WHERE ' ' || recherche LIKE ? ORDER BY libelle, cle",
        debutDeMot(texte),
    )

    override fun denominationCommune(cle: String): DenominationCommune? =
        denominations("SELECT cle, libelle, unite FROM denomination_commune WHERE cle = ?", cle).firstOrNull()

    override fun specialitesDeLaDenominationCommune(cle: String): List<Specialite> = specialites(
        """
        SELECT s.cis, s.denomination FROM specialite_denomination_commune sd
        JOIN specialite s ON s.cis = sd.cis
        WHERE sd.cle = ? AND s.commercialisee = 1 ORDER BY s.denomination
        """,
        cle,
    )

    override fun denominationCommuneDeLaSpecialite(cis: String): DenominationCommune? = denominations(
        """
        SELECT d.cle, d.libelle, d.unite FROM denomination_commune d
        JOIN specialite_denomination_commune sd ON sd.cle = d.cle
        WHERE sd.cis = ?
        """,
        cis,
    ).firstOrNull()

    override fun synonymes(cis: String): List<String> =
        lignes("SELECT DISTINCT nom FROM synonyme WHERE cis = ? ORDER BY nom", cis) { it.getString(0) }

    override fun groupesParSynonyme(texte: String): List<GroupeGenerique> = lignes(
        """
        SELECT g.code_groupe, g.libelle, MIN(y.nom) FROM groupe_generique g
        JOIN specialite_groupe_generique sg ON sg.code_groupe = g.code_groupe
        JOIN specialite s ON s.cis = sg.cis AND s.commercialisee = 1
        JOIN synonyme y ON y.cis = sg.cis
        WHERE ' ' || y.recherche LIKE ? GROUP BY g.code_groupe, g.libelle ORDER BY g.libelle
        """,
        debutDeMot(texte),
    ) { GroupeGenerique(it.getString(0), it.getString(1), it.getString(2)) }

    override fun denominationsCommunesParSynonyme(texte: String): List<DenominationCommune> = denominations(
        """
        SELECT d.cle, d.libelle, d.unite, MIN(y.nom) FROM denomination_commune d
        JOIN specialite_denomination_commune sd ON sd.cle = d.cle
        JOIN specialite s ON s.cis = sd.cis AND s.commercialisee = 1
        JOIN synonyme y ON y.cis = sd.cis
        WHERE ' ' || y.recherche LIKE ? GROUP BY d.cle, d.libelle, d.unite ORDER BY d.libelle, d.cle
        """,
        debutDeMot(texte),
    )

    private fun debutDeMot(texte: String) = "% $texte%"

    private fun specialites(sql: String, argument: String) = lignes(sql, argument) { Specialite(it.getString(0), it.getString(1)) }
    private fun groupes(sql: String, argument: String) = lignes(sql, argument) { GroupeGenerique(it.getString(0), it.getString(1)) }

    /**
     * Une unité que l'appli ne connaît pas (base plus récente) écarte la dénomination commune plutôt que de planter.
     * Une quatrième colonne, quand la requête en a une, est le synonyme par lequel elle a été trouvée.
     */
    private fun denominations(sql: String, argument: String) = lignes(sql, argument) { c ->
        UniteLigne.entries.firstOrNull { it.name == c.getString(2) }
            ?.let { DenominationCommune(c.getString(0), c.getString(1), it, if (c.columnCount > 3) c.getString(3) else null) }
    }.filterNotNull()

    private fun <T> lignes(sql: String, argument: String, lire: (Cursor) -> T): List<T> {
        val connexion = prendre()
        try {
            return connexion.db.rawQuery(sql.trimIndent(), arrayOf(argument)).use { c -> buildList { while (c.moveToNext()) add(lire(c)) } }
        } finally {
            rendre(connexion)
        }
    }

    /** La connexion sur la base en service, rouverte si une nouvelle base a été mise en service depuis la requête précédente. */
    @Synchronized
    private fun prendre(): Connexion {
        val enService = miseEnService()
        val actuelle = connexion
        val choisie = if (actuelle != null && actuelle.miseEnService == enService) actuelle else {
            // la nouvelle base est ouverte avant de lâcher l'ancienne : si elle ne s'ouvre pas, l'ancienne reste
            val nouvelle = Connexion(SQLiteDatabase.openDatabase(fichier().path, null, SQLiteDatabase.OPEN_READONLY), enService)
            if (actuelle != null) {
                actuelle.retiree = true
                fermerSiLibre(actuelle)
            }
            nouvelle.also { connexion = it }
        }
        choisie.requetes++
        return choisie
    }

    @Synchronized
    private fun rendre(connexion: Connexion) {
        connexion.requetes--
        fermerSiLibre(connexion)
    }

    private fun fermerSiLibre(connexion: Connexion) {
        if (connexion.retiree && connexion.requetes == 0) connexion.db.close()
    }

    /** Une connexion ouverte, la mise en service de la base qu'elle lit et le nombre de requêtes en cours dessus. */
    private class Connexion(val db: SQLiteDatabase, val miseEnService: Long) {
        var requetes = 0
        var retiree = false
    }

    companion object {
        @Volatile private var partagee: BaseMedicamentsSqlite? = null

        /** Une seule base médicaments pour toute l'appli : les écrans lisent la même connexion, tenue ouverte avec le processus. */
        fun de(context: Context): BaseMedicamentsSqlite = partagee ?: synchronized(this) {
            partagee ?: BaseMedicamentsSqlite(MiseAJourBaseMedicaments.de(context)).also { partagee = it }
        }
    }
}
