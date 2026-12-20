package app.mediplanner.basemedicaments

import app.mediplanner.core.SchemaBaseMedicaments
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager

/**
 * Écrit dans [fichier] un extrait de la base médicaments [base], au même schéma : les spécialités [cis],
 * leurs présentations, composants et synonymes, leurs groupes génériques et dénominations communes réduits à elles,
 * et la publication d'origine.
 * Sert aux tests de l'appli, sur des données réelles et sans réseau.
 */
fun extraireBaseMedicaments(base: Path, cis: Collection<String>, fichier: Path) {
    Files.deleteIfExists(fichier)
    DriverManager.getConnection("jdbc:sqlite:$fichier").use { c ->
        c.createStatement().use { s ->
            SchemaBaseMedicaments.CREATION.forEach { s.execute(it) }
            s.execute("CREATE TEMP TABLE cis_extrait (cis TEXT PRIMARY KEY)")
        }
        c.prepareStatement("INSERT OR IGNORE INTO cis_extrait VALUES (?)").use { s ->
            cis.forEach { s.setString(1, it); s.addBatch() }
            s.executeBatch()
        }
        c.prepareStatement("ATTACH DATABASE ? AS source").use { it.setString(1, base.toString()); it.execute() }
        val absents = c.createStatement().use { s ->
            s.executeQuery("SELECT cis FROM cis_extrait WHERE cis NOT IN (SELECT cis FROM source.specialite) ORDER BY cis").use { r ->
                buildList { while (r.next()) add(r.getString(1)) }
            }
        }
        require(absents.isEmpty()) { "CIS absents de la base médicaments $base : ${absents.joinToString()}" }
        c.autoCommit = false
        c.createStatement().use { s ->
            listOf(
                "INSERT INTO specialite SELECT cis, denomination, commercialisee, recherche FROM source.specialite WHERE cis IN cis_extrait",
                "INSERT INTO composant SELECT cis, substance, recherche FROM source.composant WHERE cis IN cis_extrait",
                "INSERT INTO synonyme SELECT cis, nom, recherche FROM source.synonyme WHERE cis IN cis_extrait",
                "INSERT INTO presentation SELECT cip, cis, denomination, unites FROM source.presentation WHERE cis IN cis_extrait",
                "INSERT INTO specialite_groupe_generique SELECT code_groupe, cis, role FROM source.specialite_groupe_generique WHERE cis IN cis_extrait",
                """INSERT INTO groupe_generique SELECT code_groupe, libelle FROM source.groupe_generique
                   WHERE code_groupe IN (SELECT code_groupe FROM main.specialite_groupe_generique)""",
                """INSERT INTO specialite_denomination_commune SELECT cis, cle FROM source.specialite_denomination_commune
                   WHERE cis IN cis_extrait""",
                """INSERT INTO denomination_commune SELECT cle, libelle, unite, recherche FROM source.denomination_commune
                   WHERE cle IN (SELECT cle FROM main.specialite_denomination_commune)""",
                "INSERT INTO publication SELECT identifiant, date_donnees, version_source, source FROM source.publication",
            ).forEach { s.execute(it) }
        }
        c.commit()
        c.autoCommit = true
        c.createStatement().use { s ->
            s.execute("DETACH DATABASE source")
            s.execute("PRAGMA user_version = ${SchemaBaseMedicaments.VERSION}")
            s.execute("VACUUM")
        }
    }
}
