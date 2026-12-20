package app.mediplanner.basemedicaments

import app.mediplanner.core.SchemaBaseMedicaments
import app.mediplanner.core.nomDeLaDenomination
import app.mediplanner.core.normaliser
import kotlinx.datetime.toKotlinLocalDateTime
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/** La ligne de la table `publication` : ce qui identifie une base médicaments et d'où viennent ses données. */
data class Publication(
    /** Tag de la release, `base-v<schéma>-AAAAMMJJ-HHMM` à l'heure UTC de la construction. */
    val identifiant: String,
    /** Date annoncée par la source (la `version` du datapackage), à défaut celle de la construction. */
    val dateDonnees: LocalDate,
    /** La `version` du datapackage ANSM. */
    val versionSource: String,
    val source: String = SchemaBaseMedicaments.SOURCE,
)

/** Ce que rend la construction. */
sealed interface Construction {
    /**
     * Base à publier : [fichier] (la base décompressée), [archive] (`medicaments-v<schéma>.sqlite.gz`)
     * et [description] (`medicaments-v<schéma>.json`) sont écrits côte à côte dans le dossier de sortie.
     */
    data class Reussie(
        val fichier: Path,
        val publication: Publication,
        val archive: Path,
        val description: Path,
    ) : Construction

    /** Raccourci : le jeu a la `version` ANSM de la dernière publication ; rien n'est construit ni écrit. */
    data class DejaPubliee(val versionAnsm: String) : Construction

    /** La base construite a l'empreinte de contenu de la dernière publication : rien n'est à publier ni écrit. */
    data class Inchangee(val empreinteContenu: String) : Construction

    /** Un garde-fou a refusé la base : rien n'est écrit dans le dossier de sortie. [motif] nomme le garde-fou et les valeurs vues. */
    data class Echec(val gardeFou: GardeFou, val motif: String) : Construction
}

/** Les contrôles qui peuvent refuser une construction. */
enum class GardeFou { DESCRIPTION, FORMAT, DOSAGES, VOLUMES, TEMOINS, INTEGRITE }

/** Noms des fichiers d'une publication, d'après la version du schéma. */
object FichiersPublication {
    val BASE = "medicaments-v${SchemaBaseMedicaments.VERSION}.sqlite"
    val ARCHIVE = "$BASE.gz"
    val DESCRIPTION = "medicaments-v${SchemaBaseMedicaments.VERSION}.json"
}

/**
 * Construit la base médicaments depuis le jeu ANSM Open Data décompressé dans [jeu] et l'écrit,
 * avec son archive et sa description, dans le dossier [sortie] (créé au besoin, fichiers remplacés).
 * [moment] est l'heure de la construction : il fixe la fenêtre de 3 ans des présentations arrêtées
 * et l'identifiant de publication. [derniere] est la description de la dernière publication, s'il y en a une.
 */
fun construireBaseMedicaments(
    jeu: Path,
    moment: Instant,
    sortie: Path,
    derniere: Path? = null,
    gardeFous: GardeFous = GardeFous.PUBLICATION,
): Construction {
    val utc = moment.atOffset(ZoneOffset.UTC)
    val fichier = sortie.resolve(FichiersPublication.BASE)
    val archive = sortie.resolve(FichiersPublication.ARCHIVE)
    val description = sortie.resolve(FichiersPublication.DESCRIPTION)
    val produits = listOf(fichier, archive, description)
    Files.createDirectories(sortie)
    produits.forEach(Files::deleteIfExists)
    var reussie = false
    try {
        val precedente = derniere?.let(DerniereDescription::lire)
        val ansm = JeuAnsm(jeu)
        if (precedente?.versionAnsm == ansm.version) return Construction.DejaPubliee(ansm.version)
        val publication = Publication(
            identifiant = SchemaBaseMedicaments.identifiantPublication(utc.toLocalDateTime().toKotlinLocalDateTime()),
            dateDonnees = runCatching { LocalDate.parse(ansm.version) }.getOrDefault(utc.toLocalDate()),
            versionSource = ansm.version,
        )
        val contenu = lireContenu(ansm, utc.toLocalDate())
        gardeFous.controlerDosages(contenu.dosagesLus, contenu.dosagesIllisibles)
        DriverManager.getConnection("jdbc:sqlite:$fichier").use { ecrire(it, contenu, publication) }
        val volumes = Volumes(contenu.specialites.size, contenu.presentations.size, contenu.groupes.size)
        controlerIntegrite(fichier)
        gardeFous.controlerVolumes(volumes, precedente?.volumes)
        gardeFous.controlerTemoins(fichier)
        val empreinte = empreinteContenu(fichier)
        if (precedente?.empreinteContenu == empreinte) return Construction.Inchangee(empreinte)
        compresser(fichier, archive)
        Files.writeString(
            description,
            Description(
                publication = publication,
                sha256 = sha256(fichier),
                tailleCompressee = Files.size(archive),
                empreinteContenu = empreinte,
                volumes = volumes,
            ).json(),
        )
        reussie = true
        return Construction.Reussie(fichier, publication, archive, description)
    } catch (e: EchecConstruction) {
        return Construction.Echec(e.gardeFou, e.message!!)
    } finally {
        if (!reussie) produits.forEach(Files::deleteIfExists)
    }
}

private class Specialite(val cis: String, val denomination: String, val commercialisee: Boolean)
private class Presentation(val cip: String, val cis: String, val denomination: String, val unites: Int?)
private data class Composant(val cis: String, val substance: String)
private class GroupeGenerique(val code: String, val libelle: String)
private class Membre(val codeGroupe: String, val cis: String, val role: String)

private class Contenu(
    val specialites: List<Specialite>,
    val presentations: List<Presentation>,
    val composants: List<Composant>,
    /** Les vrais autres noms des substances de chaque spécialité, par CIS. */
    val synonymes: Map<String, List<Synonyme>>,
    val groupes: List<GroupeGenerique>,
    val membres: List<Membre>,
    val denominationsCommunes: List<DenominationCommune>,
    /** Spécialités hors groupe dont on a lu les dosages, et celles écartées pour un dosage illisible. */
    val dosagesLus: Int,
    val dosagesIllisibles: List<String>,
)

/** Rôle d'une spécialité qui ne se substitue pas seule : elle n'est pas rattachée au groupe générique. */
private const val ROLE_EXCLU = "COMPLEMENTARITE_POSOLOGIQUE"

private fun lireContenu(jeu: JeuAnsm, dateConstruction: LocalDate): Contenu {
    val debutFenetre = dateConstruction.minusYears(3)
    val recipients = jeu.lignes(Tables.RECIPIENT).groupBy({ it["cip"]!! }, ::recipient)
    val presentations = mutableListOf<Presentation>()
    val commercialisees = mutableSetOf<String>()
    for (p in jeu.lignes(Tables.PRESENTATION)) {
        val statut = p["statut_commercialisation"]
        val retenue = when (statut) {
            "COMMERCIALISEE" -> p["statut"] == "ACTIVE"
            "SUSPENDUE" -> true
            "ARRETEE" -> p["date_arret_commercialisation"]?.let { !dateArret(it).isBefore(debutFenetre) } ?: false
            else -> false
        }
        if (!retenue) continue
        val cip = p["cip"]!!
        val unites = recipients[cip]?.singleOrNull()?.let(::unitesParBoite)
        presentations += Presentation(cip, p["cis"]!!, texte(p["denomination"]), unites)
        if (statut == "COMMERCIALISEE") commercialisees += p["cis"]!!
    }
    val cisRetenus = presentations.mapTo(mutableSetOf()) { it.cis }
    val specialites = jeu.lignes(Tables.SPECIALITE)
        .filter { it["cis"] in cisRetenus }
        .map { Specialite(it["cis"]!!, texte(it["denomination"]), it["cis"] in commercialisees) }
        .toList()
    val composantsLus = jeu.lignes(Tables.COMPOSANT)
        .filter { it["cis"] in cisRetenus }
        .map { ComposantLu(it["cis"]!!, it["numero_element"]!!, it["substance"], it["nature"]!!, it["dosage"], it["ordre"], it["code_substance"]) }
        .toList()
    val composants = composantsLus
        .filter { it.substance != null }
        .map { Composant(it.cis, it.substance!!) }
        .distinct()
    val noms = jeu.lignes(Tables.SUBSTANCE_NOM)
        .mapNotNull { l -> l["nom"]?.let { NomLu(l["code_substance"]!!, texte(it), l["type"] == Tables.TYPE_NOM_CANONIQUE) } }
        .toList()
    val references = jeu.lignes(Tables.ELEMENT)
        .filter { it["cis"] in cisRetenus }
        .associate { (it["cis"]!! to it["numero_element"]!!) to it["reference_dosage"] }
    val membresDuJeu = jeu.lignes(Tables.SPECIALITE_GROUPE_GENERIQUE)
        .filter { it["cis"] in cisRetenus }
        .map { Membre(it["code_groupe"]!!, it["cis"]!!, it["role"]!!) }
        .toList()
    val membres = membresDuJeu.filter { it.role != ROLE_EXCLU }
    // Hors de tout groupe : même une spécialité en complémentarité posologique, non rattachée à son groupe, en reste exclue.
    val dansUnGroupe = membresDuJeu.mapTo(mutableSetOf()) { it.cis }
    val groupesRetenus = membres.mapTo(mutableSetOf()) { it.codeGroupe }
    val groupes = jeu.lignes(Tables.GROUPE_GENERIQUE)
        .filter { it["code_groupe"] in groupesRetenus }
        .map { GroupeGenerique(it["code_groupe"]!!, texte(it["libelle"])) }
        .toList()
    val codesGroupes = groupes.mapTo(mutableSetOf()) { it.code }
    val calculees = denominationsCommunes(
        specialites.filter { it.commercialisee && it.cis !in dansUnGroupe }.map { it.cis to it.denomination },
        specialites.filter { it.cis in dansUnGroupe }.map { it.cis to it.denomination },
        composantsLus,
        references,
    )
    return Contenu(
        specialites, presentations, composants, synonymes(composantsLus, noms), groupes, membres.filter { it.codeGroupe in codesGroupes },
        calculees.denominations, calculees.lues, calculees.dosagesIllisibles,
    )
}

/**
 * Un texte affiché du jeu, avec le caractère de contrôle SUB (U+001A) que la source met à la place
 * d'un caractère perdu : entre deux espaces, c'est le tiret qui sépare générique et princeps
 * dans un libellé de groupe ; ailleurs, une apostrophe (parfois doublée d'une apostrophe droite).
 */
private fun texte(valeur: String?): String = valeur.orEmpty()
    .replace(" \u001A ", " - ")
    .replace("'\u001A", "’")
    .replace("\u001A", "’")

private fun recipient(ligne: Ligne) = Recipient(
    nombre = ligne["nombre"]?.let { it.toIntOrNull() ?: echec("Format du jeu ANSM : « $it » n'est pas un entier dans « recipient.nombre »") },
    quantite = ligne["quantite_contenance"]?.let {
        it.toDoubleOrNull() ?: echec("Format du jeu ANSM : « $it » n'est pas un nombre dans « recipient.quantite_contenance »")
    },
    unite = ligne["unite_contenance"],
)

private fun dateArret(texte: String): LocalDate = try {
    LocalDate.parse(texte)
} catch (_: DateTimeParseException) {
    echec("Format du jeu ANSM : « $texte » n'est pas une date dans « presentation.date_arret_commercialisation »")
}

private fun ecrire(c: Connection, contenu: Contenu, publication: Publication) {
    c.autoCommit = false
    c.createStatement().use { s -> SchemaBaseMedicaments.CREATION.forEach { s.execute(it) } }
    c.prepareStatement("INSERT INTO specialite (cis, denomination, commercialisee, recherche) VALUES (?, ?, ?, ?)").use { s ->
        for (sp in contenu.specialites) {
            s.setString(1, sp.cis)
            s.setString(2, sp.denomination)
            s.setInt(3, if (sp.commercialisee) 1 else 0)
            s.setString(4, normaliser(nomDeLaDenomination(sp.denomination)))
            s.addBatch()
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO presentation (cip, cis, denomination, unites) VALUES (?, ?, ?, ?)").use { s ->
        for (p in contenu.presentations) {
            s.setString(1, p.cip)
            s.setString(2, p.cis)
            s.setString(3, p.denomination)
            s.setObject(4, p.unites)
            s.addBatch()
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO composant (cis, substance, recherche) VALUES (?, ?, ?)").use { s ->
        for (co in contenu.composants) {
            s.setString(1, co.cis)
            s.setString(2, co.substance)
            s.setString(3, normaliser(co.substance))
            s.addBatch()
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO synonyme (cis, nom, recherche) VALUES (?, ?, ?)").use { s ->
        for ((cis, noms) in contenu.synonymes) {
            for (synonyme in noms) {
                s.setString(1, cis)
                s.setString(2, synonyme.nom)
                s.setString(3, synonyme.recherche)
                s.addBatch()
            }
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO groupe_generique (code_groupe, libelle) VALUES (?, ?)").use { s ->
        for (g in contenu.groupes) {
            s.setString(1, g.code)
            s.setString(2, g.libelle)
            s.addBatch()
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO specialite_groupe_generique (code_groupe, cis, role) VALUES (?, ?, ?)").use { s ->
        for (m in contenu.membres) {
            s.setString(1, m.codeGroupe)
            s.setString(2, m.cis)
            s.setString(3, m.role)
            s.addBatch()
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO denomination_commune (cle, libelle, unite, recherche) VALUES (?, ?, ?, ?)").use { s ->
        for (d in contenu.denominationsCommunes) {
            s.setString(1, d.cle)
            s.setString(2, d.libelle)
            s.setString(3, d.unite.name)
            s.setString(4, d.recherche)
            s.addBatch()
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO specialite_denomination_commune (cis, cle) VALUES (?, ?)").use { s ->
        for (d in contenu.denominationsCommunes) {
            for (cis in d.cis) {
                s.setString(1, cis)
                s.setString(2, d.cle)
                s.addBatch()
            }
        }
        s.executeBatch()
    }
    c.prepareStatement("INSERT INTO publication (identifiant, date_donnees, version_source, source) VALUES (?, ?, ?, ?)").use { s ->
        s.setString(1, publication.identifiant)
        s.setString(2, publication.dateDonnees.toString())
        s.setString(3, publication.versionSource)
        s.setString(4, publication.source)
        s.executeUpdate()
    }
    c.commit()
    c.autoCommit = true
    c.createStatement().use { it.execute("PRAGMA user_version = ${SchemaBaseMedicaments.VERSION}") }
}
