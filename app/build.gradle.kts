import groovy.json.JsonSlurper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.util.Properties
import java.util.zip.GZIPInputStream

buildscript {
    repositories { mavenCentral() }
    // lecture de la base médicaments embarquée par la tâche baseMedicaments<Variante>
    dependencies { classpath(libs.sqlite.jdbc) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.mediplanner"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.mediplanner"
        minSdk = 35 // version livrée avec le Galaxy S25 (ADR 0004)
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
}

/**
 * Base médicaments embarquée dans l'APK (ADR 0003, spec #33). La tâche `baseMedicaments<Variante>` place dans un
 * dossier d'assets généré, non versionné, `medicaments-v<schéma>.sqlite` et `medicaments-v<schéma>.identifiant`
 * (lus par BaseEmbarquee), après avoir vérifié la version de schéma (`PRAGMA user_version`) et l'identifiant.
 * La base y est décompressée : la fusion des assets d'AGP décompresse de toute façon un asset `.gz`, et
 * l'empaquetage de l'APK la compresse (environ 2,5 Mo pour 6,5 Mo).
 *
 * D'où vient la base :
 * - `-PbaseMedicaments=<fichier>` : une base locale, construite par `:base-medicaments:construireBase` (`.sqlite`)
 *   ou déjà compressée (`.sqlite.gz`), pour un schéma pas encore publié ;
 * - sinon, quand le build demande une tâche qui empaquette un APK (assemble…, install…, package…, bundle…, build),
 *   la dernière publication : `<url>/medicaments-v<schéma>.json`, puis `<url>/medicaments-v<schéma>.sqlite.gz`,
 *   vérifiée par le SHA-256 du fichier décompressé et la version de schéma. `<url>` vaut par défaut
 *   `https://github.com/arnaudbracchetti/mediplanner/releases/latest/download` ; `-PbaseMedicamentsUrl=<url>` la
 *   remplace (miroir, serveur local de test). Le `.sqlite.gz` est gardé dans `build/baseMedicaments/<variante>/`,
 *   par identifiant : seule la description est relue tant qu'aucune nouvelle publication ne sort.
 * Les tests JVM et Robolectric fusionnent aussi les assets, sans empaqueter d'APK : la tâche n'y télécharge rien et
 * laisse le dossier vide. Un APK sans base échoue par [BaseMedicamentsObligatoire].
 */
abstract class BaseMedicamentsEmbarquee : DefaultTask() {
    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val base: RegularFileProperty

    /** Vrai quand le build empaquette un APK : sans base locale, la tâche télécharge alors la dernière publication. */
    @get:Input
    abstract val telecharger: Property<Boolean>

    @get:Input
    abstract val url: Property<String>

    /** La version de schéma attendue par l'appli, lue dans SchemaBaseMedicaments.VERSION de :core. */
    @get:Input
    abstract val schema: Property<Int>

    /** Les `.sqlite.gz` déjà téléchargés, par identifiant de publication. */
    @get:Internal
    abstract val telechargements: DirectoryProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    init {
        // « latest » change sans que les entrées de la tâche changent : on relit la description à chaque build d'APK.
        outputs.upToDateWhen { !telecharger.get() || base.isPresent }
    }

    @TaskAction
    fun placer() {
        val dossier = assets.get().asFile.apply { deleteRecursively(); mkdirs() }
        val numeroSchema = schema.get()
        val sqlite = File(dossier, "medicaments-v$numeroSchema.sqlite")
        val local = base.orNull?.asFile
        val origine = when {
            local != null -> local.path.also {
                if (local.name.endsWith(".gz")) decompresser(local, sqlite) else local.copyTo(sqlite)
            }
            telecharger.get() -> telechargerDernierePublication(sqlite)
            else -> return
        }
        val identifiant = verifier(sqlite, origine)
        File(dossier, "medicaments-v$numeroSchema.identifiant").writeText(identifiant)
        logger.lifecycle("Base médicaments embarquée : $identifiant ($origine)")
    }

    /** Télécharge la dernière publication dans [sqlite] et vérifie son SHA-256 ; rend l'adresse de la base. */
    private fun telechargerDernierePublication(sqlite: File): String {
        val numeroSchema = schema.get()
        val racine = url.get().trimEnd('/')
        val adresseDescription = "$racine/medicaments-v$numeroSchema.json"
        val adresseBase = "$racine/medicaments-v$numeroSchema.sqlite.gz"
        val client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build()
        val description = try {
            JsonSlurper().parseText(String(lire(client, adresseDescription), Charsets.UTF_8)) as Map<*, *>
        } catch (e: GradleException) {
            throw e
        } catch (e: Exception) {
            throw echec("description $adresseDescription illisible (${e.message})")
        }
        val identifiant = description["identifiant"] as? String
        val versionSchema = (description["versionSchema"] as? Number)?.toInt()
        val sha256 = (description["sha256"] as? String)?.lowercase()
        if (versionSchema != numeroSchema) throw echec("$adresseDescription annonce le schéma $versionSchema, l'appli attend le schéma $numeroSchema")
        if (identifiant == null || !identifiantValide(identifiant)) throw echec("identifiant mal formé dans $adresseDescription ($identifiant)")
        if (sha256 == null || !Regex("[0-9a-f]{64}").matches(sha256)) throw echec("SHA-256 absent ou mal formé dans $adresseDescription ($sha256)")

        val cache = telechargements.get().asFile.apply { mkdirs() }
        val archive = File(cache, "$identifiant.sqlite.gz")
        if (archive.isFile && runCatching { decompresser(archive, sqlite) }.isSuccess && sha256(sqlite) == sha256) {
            logger.lifecycle("Base médicaments $identifiant déjà téléchargée ($archive)")
        } else {
            logger.lifecycle("Téléchargement de la base médicaments $identifiant : $adresseBase")
            val octets = lire(client, adresseBase)
            try {
                GZIPInputStream(octets.inputStream()).use { e -> sqlite.outputStream().use { e.copyTo(it) } }
            } catch (e: java.io.IOException) {
                throw echec("$adresseBase n'est pas une archive gzip lisible (${e.message})")
            }
            val calcule = sha256(sqlite)
            if (calcule != sha256) throw echec("SHA-256 de $adresseBase décompressée $calcule, la description annonce $sha256")
            cache.listFiles()?.forEach { it.delete() }
            archive.writeBytes(octets)
        }
        val lu = verifier(sqlite, adresseBase)
        if (lu != identifiant) throw echec("$adresseBase porte l'identifiant $lu, la description annonce $identifiant")
        return adresseBase
    }

    private fun lire(client: HttpClient, adresse: String): ByteArray {
        val requete = HttpRequest.newBuilder(URI(adresse)).timeout(Duration.ofMinutes(2)).GET().build()
        val reponse = try {
            client.send(requete, HttpResponse.BodyHandlers.ofByteArray())
        } catch (e: Exception) {
            throw echec("$adresse injoignable (${e.message ?: e.javaClass.simpleName}) : pas de réseau")
        }
        return when (reponse.statusCode()) {
            200 -> reponse.body()
            404 -> throw echec("$adresse introuvable (404) : aucune publication pour le schéma ${schema.get()}")
            else -> throw echec("$adresse a répondu ${reponse.statusCode()}")
        }
    }

    /** Vérifie la version de schéma et l'identifiant de publication lus dans la base ; rend l'identifiant. */
    private fun verifier(sqlite: File, origine: String): String {
        val (version, identifiant) = org.sqlite.JDBC().connect("jdbc:sqlite:${sqlite.path}", Properties()).use { c ->
            c.createStatement().use { s ->
                val version = s.executeQuery("PRAGMA user_version").use { it.next(); it.getInt(1) }
                val identifiant = runCatching {
                    s.executeQuery("SELECT identifiant FROM publication LIMIT 1").use { if (it.next()) it.getString(1) else null }
                }.getOrNull()
                version to identifiant
            }
        }
        if (version != schema.get()) throw GradleException("Base médicaments $origine : schéma $version, l'appli attend le schéma ${schema.get()}.")
        if (identifiant == null || !identifiantValide(identifiant)) {
            throw GradleException("Base médicaments $origine : identifiant de publication absent ou mal formé ($identifiant).")
        }
        return identifiant
    }

    private fun decompresser(archive: File, cible: File) {
        GZIPInputStream(archive.inputStream()).use { e -> cible.outputStream().use { e.copyTo(it) } }
    }

    private fun sha256(fichier: File): String {
        val condensat = MessageDigest.getInstance("SHA-256")
        fichier.inputStream().use { entree ->
            val tampon = ByteArray(1 shl 16)
            while (true) {
                val lus = entree.read(tampon)
                if (lus < 0) break
                condensat.update(tampon, 0, lus)
            }
        }
        return condensat.digest().joinToString("") { "%02x".format(it) }
    }

    private fun echec(raison: String) = GradleException(
        "Base médicaments : dernière publication inutilisable : $raison.\n" +
            "Pour construire l'APK avec une base locale : ./gradlew :base-medicaments:construireBase, " +
            "puis -PbaseMedicaments=<chemin du .sqlite ou du .sqlite.gz>.",
    )

    /** Le format d'identifiant de publication, `base-v<schéma>-AAAAMMJJ-HHMM` (même format que SchemaBaseMedicaments de :core). */
    private fun identifiantValide(identifiant: String) = Regex("""base-v${schema.get()}-\d{8}-\d{4}""").matches(identifiant)
}

/** Fait échouer l'empaquetage d'un APK sans base médicaments, avec un message qui dit comment la fournir. */
abstract class BaseMedicamentsObligatoire : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val assets: DirectoryProperty

    @TaskAction
    fun verifier() {
        if (assets.get().asFileTree.none { it.name.endsWith(".identifiant") }) throw GradleException(
            "Base médicaments manquante dans l'APK : construisez-la avec ./gradlew :base-medicaments:construireBase, " +
                "puis passez-la au build avec -PbaseMedicaments=<chemin du .sqlite ou du .sqlite.gz>.",
        )
    }
}

/** Tâches qui empaquettent un APK quand on les demande au build : assemble…, install…, package…, bundle…, build. */
fun empaquetteUnApk(tache: String): Boolean = tache.substringAfterLast(':').let { nom ->
    nom == "build" || listOf("assemble", "install", "package", "bundle").any { nom.startsWith(it) }
}

androidComponents {
    val racine = rootProject.layout.projectDirectory
    // Le numéro de schéma n'est écrit qu'à un endroit : SchemaBaseMedicaments.VERSION, dans :core (comme le workflow).
    val fichierSchema = racine.file("core/src/main/kotlin/app/mediplanner/core/SchemaBaseMedicaments.kt")
    val schema = providers.fileContents(fichierSchema).asText.map { texte ->
        Regex("""(?m)^\s*const val VERSION = (\d+)\s*$""").find(texte)?.groupValues?.get(1)?.toInt()
            ?: throw GradleException("SchemaBaseMedicaments.VERSION introuvable dans ${fichierSchema.asFile}.")
    }
    // Télécharger seulement si le build empaquette un APK, donc jamais pour les tests unitaires. Les tâches demandées
    // font partie de la clé du cache de configuration : ce choix y est sûr. Une abréviation (« aD ») n'est pas
    // reconnue : l'empaquetage échoue alors par BaseMedicamentsObligatoire, avec le moyen de fournir la base.
    val telecharger = gradle.startParameter.taskNames.any(::empaquetteUnApk)
    val base = providers.gradleProperty("baseMedicaments").map { racine.file(it) }
    val url = providers.gradleProperty("baseMedicamentsUrl")
        .orElse("https://github.com/arnaudbracchetti/mediplanner/releases/latest/download")
    onVariants { variante ->
        val nom = variante.name.replaceFirstChar { it.uppercase() }
        val tache = tasks.register<BaseMedicamentsEmbarquee>("baseMedicaments$nom") {
            this.base.set(base)
            this.url.set(url)
            this.schema.set(schema)
            telechargements.set(layout.buildDirectory.dir("baseMedicaments/${variante.name}"))
            this.telecharger.set(telecharger)
        }
        variante.sources.assets?.addGeneratedSourceDirectory(tache, BaseMedicamentsEmbarquee::assets)
        val obligatoire = tasks.register<BaseMedicamentsObligatoire>("verifierBaseMedicaments$nom") {
            assets.set(tache.flatMap { it.assets })
        }
        tasks.matching { it.name == "package$nom" }.configureEach { dependsOn(obligatoire) }
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    // scan des boîtes, sur le téléphone et sans réseau (ADR 0015)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.cpp)
    // mise à jour hebdomadaire de la base médicaments en arrière-plan
    implementation(libs.work.runtime)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
