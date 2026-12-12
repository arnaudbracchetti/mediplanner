// Cœur métier en Kotlin pur, sans dépendance Android (ADR 0004).
// Seules des bibliothèques disponibles en Kotlin Multiplatform sont autorisées ici.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(libs.kotlinx.datetime)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
