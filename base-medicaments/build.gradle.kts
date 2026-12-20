// Construction de la base médicaments depuis le jeu ANSM Open Data (spec #33, ADR 0016).
// Module JVM lancé en local ou par l'Action ; il n'est pas embarqué dans l'appli.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(libs.sqlite.jdbc)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// ./gradlew :base-medicaments:construireBase [-Pjeu=<dossier décompressé>] [-Pderniere=<description.json>] [-Psortie=<dossier>]
// Sans -Pjeu, télécharge le jeu par son lien stable data.gouv.fr. -Pderniere : description de la dernière
// publication (absente ou vide : première publication). Chemins relatifs à la racine du dépôt.
// Dans le dossier de sortie (build/base par défaut) : medicaments-v<schéma>.sqlite, .sqlite.gz et .json quand la base
// est à publier, et toujours le fichier `resultat` (clé=valeur, pour $GITHUB_OUTPUT) :
// resultat=a-publier | deja-publiee | inchangee (code 0) ; resultat=echec, garde-fou, motif (code 1).
tasks.register<JavaExec>("construireBase") {
    group = "base médicaments"
    description = "Construit la base médicaments depuis le jeu ANSM Open Data."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("app.mediplanner.basemedicaments.CommandeKt")
    workingDir = rootDir
    val jeu = providers.gradleProperty("jeu")
    val derniere = providers.gradleProperty("derniere")
    val sortie = providers.gradleProperty("sortie")
        .orElse(layout.buildDirectory.dir("base").map { it.asFile.path })
    argumentProviders.add(CommandLineArgumentProvider {
        listOf("construire", sortie.get()) +
            listOfNotNull(jeu.orNull?.let { listOf("--jeu", it) }, derniere.orNull?.let { listOf("--derniere", it) }).flatten()
    })
}

// Le numéro de schéma n'est écrit qu'à un endroit : SchemaBaseMedicaments.VERSION, dans :core (comme pour :app et le workflow).
val schemaBase = providers.fileContents(rootProject.layout.projectDirectory.file("core/src/main/kotlin/app/mediplanner/core/SchemaBaseMedicaments.kt"))
    .asText.map { texte ->
        Regex("""(?m)^\s*const val VERSION = (\d+)\s*$""").find(texte)?.groupValues?.get(1)
            ?: throw GradleException("SchemaBaseMedicaments.VERSION introuvable.")
    }

// ./gradlew :base-medicaments:extraireBase [-Pbase=<base>] -Pcis=<fichier, un CIS par ligne> [-Psortie=<fichier>]
// Sans -Pbase : la base construite par construireBase dans build/base.
tasks.register<JavaExec>("extraireBase") {
    group = "base médicaments"
    description = "Produit un extrait de la base médicaments pour une liste de CIS."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("app.mediplanner.basemedicaments.CommandeKt")
    workingDir = rootDir
    val base = providers.gradleProperty("base")
        .orElse(schemaBase.flatMap { v -> layout.buildDirectory.file("base/medicaments-v$v.sqlite") }.map { it.asFile.path })
    val cis = providers.gradleProperty("cis")
    val sortie = providers.gradleProperty("sortie")
        .orElse(layout.buildDirectory.file("base/extrait.sqlite").map { it.asFile.path })
    argumentProviders.add(CommandLineArgumentProvider {
        listOf("extraire", base.get(), cis.get(), sortie.get())
    })
}
