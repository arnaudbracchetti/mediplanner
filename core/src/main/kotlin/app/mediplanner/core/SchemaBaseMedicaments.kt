package app.mediplanner.core

import kotlinx.datetime.LocalDateTime

/**
 * Schéma de la base médicaments, partagé entre sa construction et l'appli (ADR 0003).
 * Du texte SQL seulement : :core ne dépend pas de SQLite.
 * La version est rangée dans `PRAGMA user_version` ; tout changement de schéma l'augmente.
 */
object SchemaBaseMedicaments {
    const val VERSION = 1

    /** Tables qu'une base médicaments doit contenir. */
    val TABLES = listOf(
        "specialite",
        "composant",
        "groupe_generique",
        "specialite_groupe_generique",
        "presentation",
        "publication",
    )

    /** Instructions de création des tables et des index, dans l'ordre. Aucun index sur `recherche`. */
    val CREATION = listOf(
        """
        CREATE TABLE specialite (
            cis TEXT PRIMARY KEY NOT NULL,
            denomination TEXT NOT NULL,
            commercialisee INTEGER NOT NULL,
            recherche TEXT NOT NULL
        )
        """,
        """
        CREATE TABLE composant (
            cis TEXT NOT NULL REFERENCES specialite(cis),
            substance TEXT NOT NULL,
            recherche TEXT NOT NULL
        )
        """,
        """
        CREATE TABLE groupe_generique (
            code_groupe TEXT PRIMARY KEY NOT NULL,
            libelle TEXT NOT NULL
        )
        """,
        """
        CREATE TABLE specialite_groupe_generique (
            code_groupe TEXT NOT NULL REFERENCES groupe_generique(code_groupe),
            cis TEXT NOT NULL REFERENCES specialite(cis),
            role TEXT NOT NULL,
            PRIMARY KEY (code_groupe, cis)
        )
        """,
        """
        CREATE TABLE presentation (
            cip TEXT PRIMARY KEY NOT NULL,
            cis TEXT NOT NULL REFERENCES specialite(cis),
            denomination TEXT NOT NULL,
            unites INTEGER
        )
        """,
        """
        CREATE TABLE publication (
            identifiant TEXT NOT NULL,
            date_donnees TEXT NOT NULL,
            version_source TEXT NOT NULL,
            source TEXT NOT NULL
        )
        """,
        "CREATE INDEX composant_cis ON composant(cis)",
        "CREATE INDEX specialite_groupe_generique_cis ON specialite_groupe_generique(cis)",
    ).map { it.trimIndent() }

    /** Rôle d'une spécialité de référence (princeps) dans son groupe générique. */
    const val ROLE_PRINCEPS = "REFERENCE"

    /** Crédit de la source, rangé dans `publication.source` (ADR 0016). */
    const val SOURCE = "ANSM Open Data (data.gouv.fr), extrait transformé"

    /**
     * L'identifiant d'une publication, qui est aussi le tag de sa release : `base-v<VERSION>-AAAAMMJJ-HHMM`, à l'heure
     * UTC [utc] de la construction. Le script de build de :app en garde une copie, qu'il ne peut pas lire d'ici.
     */
    fun identifiantPublication(utc: LocalDateTime): String =
        "base-v$VERSION-${chiffres(utc.year, 4)}${chiffres(utc.month.ordinal + 1)}${chiffres(utc.day)}" +
            "-${chiffres(utc.hour)}${chiffres(utc.minute)}"

    /** `AAAAMMJJ-HHMM` de l'identifiant de publication [identifiant], de tout schéma, comparable comme du texte ; vide s'il est mal formé. */
    fun dateDePublication(identifiant: String): String = IDENTIFIANT.find(identifiant)?.groupValues?.get(1).orEmpty()

    private val IDENTIFIANT = Regex("""^base-v\d+-(\d{8}-\d{4})$""")

    private fun chiffres(nombre: Int, largeur: Int = 2) = nombre.toString().padStart(largeur, '0')
}
