package app.mediplanner.donnees

import kotlinx.datetime.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Au démarrage, la base embarquée dans l'APK est mise en service quand la base installée manque, n'a pas le bon schéma ou est plus ancienne. */
@RunWith(RobolectricTestRunner::class)
class InstallationBaseEmbarqueeTest {
    private val dossier = Files.createTempDirectory("no-backup").toFile()
    private val installee = File(dossier, "medicaments.db")

    @Test
    fun `sans base installée, la base embarquée est mise en service`() {
        assertEquals("EMBARQUEE", baseEnService(embarquee("base-v1-20261217-1945", "EMBARQUEE")))
    }

    @Test
    fun `une base installée d'un autre schéma est remplacée par la base embarquée`() {
        installer(base("base-v1-20270101-0000", "ANCIEN SCHEMA", version = 0))
        assertEquals("EMBARQUEE", baseEnService(embarquee("base-v1-20261217-1945", "EMBARQUEE")))
    }

    @Test
    fun `une base installée plus ancienne que la base embarquée est remplacée`() {
        installer(base("base-v1-20261210-0300", "ANCIENNE"))
        assertEquals("EMBARQUEE", baseEnService(embarquee("base-v1-20261217-1945", "EMBARQUEE")))
    }

    @Test
    fun `une base installée plus récente ou identique est gardée`() {
        installer(base("base-v1-20261224-0300", "TELECHARGEE"))
        assertEquals("TELECHARGEE", baseEnService(embarquee("base-v1-20261217-1945", "EMBARQUEE")))
        assertEquals("TELECHARGEE", baseEnService(embarquee("base-v1-20261224-0300", "EMBARQUEE")))
    }

    @Test
    fun `un fichier installé illisible est remplacé par la base embarquée`() {
        installee.writeText("pas une base")
        assertEquals("EMBARQUEE", baseEnService(embarquee("base-v1-20261217-1945", "EMBARQUEE")))
    }

    @Test
    fun `un fichier provisoire laissé par une installation interrompue est effacé`() {
        installer(base("base-v1-20261224-0300", "TELECHARGEE"))
        val provisoire = File(dossier, "medicaments.db.provisoire").apply { writeText("moitié de base") }
        assertEquals("TELECHARGEE", baseEnService(embarquee("base-v1-20261217-1945", "EMBARQUEE")))
        assertFalse(provisoire.exists())
    }

    /** Ce que lit la base médicaments après l'installation au démarrage : la dénomination de la spécialité de test. */
    private fun baseEnService(embarquee: BaseEmbarquee): String? {
        val maj = MiseAJourBaseMedicaments(dossier, { embarquee }, { throw IOException("pas de réseau") }) { LocalDateTime(2026, 12, 17, 20, 0) }
        maj.installerSiBesoin()
        return BaseMedicamentsSqlite(maj).specialite(CIS)?.denomination
    }

    private fun installer(base: File) {
        base.copyTo(installee, overwrite = true)
    }

    private companion object {
        const val CIS = "60000001"
    }
}
