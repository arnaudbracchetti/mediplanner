package app.mediplanner.donnees

import android.database.sqlite.SQLiteDatabase
import app.mediplanner.core.SchemaBaseMedicaments
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La base médicaments du téléphone se met à jour d'après la description publiée : elle ne descend que si elle est nouvelle,
 * n'est mise en service que vérifiée, et la base installée reste intacte en cas d'échec.
 */
@RunWith(RobolectricTestRunner::class)
class MiseAJourBaseMedicamentsTest {
    private val dossier = Files.createTempDirectory("no-backup").toFile()
    private val http = FauxHttp()
    private var maintenant = LocalDateTime(2026, 12, 21, 3, 0)
    private val embarquee = embarquee(EMBARQUEE, "EMBARQUEE")

    private fun miseAJour() = MiseAJourBaseMedicaments(dossier, { embarquee }, http) { maintenant }

    @Test
    fun `une description du même identifiant que la base installée rend « à jour », sans télécharger la base`() {
        http.publier(base(EMBARQUEE, "EMBARQUEE"), EMBARQUEE)
        val maj = miseAJour()
        assertEquals(ResultatMiseAJour.AJour, maj.verifierEtMettreAJour())
        assertEquals(listOf(URL_DESCRIPTION), http.lues)
    }

    @Test
    fun `une nouvelle base est mise en service et lue dès la requête suivante, sans recréer la base médicaments`() {
        val maj = miseAJour()
        val medicaments = BaseMedicamentsSqlite(maj)
        assertEquals("EMBARQUEE", medicaments.specialite(CIS)?.denomination)
        http.publier(base(NOUVELLE, "NOUVELLE", dateDonnees = "2026-12-21"), NOUVELLE)

        assertEquals(ResultatMiseAJour.MiseAJour(LocalDate(2026, 12, 21)), maj.verifierEtMettreAJour())
        assertEquals("NOUVELLE", medicaments.specialite(CIS)?.denomination)
        assertEquals(NOUVELLE, maj.etat().publication?.identifiant)
    }

    @Test
    fun `une empreinte fausse rejette le fichier et garde la base installée`() {
        http.publier(base(NOUVELLE, "NOUVELLE"), NOUVELLE, sha256 = "0".repeat(64))
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `une base d'un autre schéma est rejetée`() {
        http.publier(base(NOUVELLE, "NOUVELLE", version = SchemaBaseMedicaments.VERSION + 1), NOUVELLE)
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `une base de l'ancien schéma, sans dénominations communes, est rejetée`() {
        http.publier(base(NOUVELLE, "NOUVELLE", version = SchemaBaseMedicaments.VERSION - 1), NOUVELLE)
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `une base à laquelle manque la table des dénominations communes est rejetée`() {
        http.publier(base(NOUVELLE, "NOUVELLE", sansTable = "denomination_commune"), NOUVELLE)
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `une base à laquelle manque une table est rejetée`() {
        http.publier(base(NOUVELLE, "NOUVELLE", sansTable = "presentation"), NOUVELLE)
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `une base dont l'identifiant n'est pas celui de la description est rejetée`() {
        http.publier(base(EMBARQUEE, "AUTRE"), NOUVELLE)
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `un fichier tronqué est rejeté`() {
        http.publier(base(NOUVELLE, "NOUVELLE"), NOUVELLE, tronquer = true)
        assertBaseConservee(ResultatMiseAJour.FichierRejete)
    }

    @Test
    fun `une description absente, en 404, dit que l'appli est trop ancienne`() {
        http.reponses[URL_DESCRIPTION] = { ReponseHttp(404, ByteArray(0).inputStream()) }
        assertBaseConservee(ResultatMiseAJour.AppliTropAncienne)
    }

    @Test
    fun `sans réseau, rien ne change`() {
        http.reseau = false
        assertBaseConservee(ResultatMiseAJour.PasDeReseau)
    }

    @Test
    fun `un téléchargement de la base qui échoue garde la base installée`() {
        http.publier(base(NOUVELLE, "NOUVELLE"), NOUVELLE)
        http.reponses[URL_BASE] = { throw IOException("connexion coupée") }
        assertBaseConservee(ResultatMiseAJour.EchecTelechargement)
        http.reponses[URL_BASE] = { ReponseHttp(500, ByteArray(0).inputStream()) }
        assertBaseConservee(ResultatMiseAJour.EchecTelechargement)
    }

    @Test
    fun `une mise en service impossible rend un échec noté, sans lever d'exception ni laisser de fichier provisoire`() {
        val maj = miseAJour()
        maj.installerSiBesoin()
        http.publier(base(NOUVELLE, "NOUVELLE"), NOUVELLE)
        val telechargement = http.reponses.getValue(URL_BASE)
        // la base en service devient un dossier non vide : rien ne peut prendre sa place
        http.reponses[URL_BASE] = {
            File(dossier, "medicaments.db").apply { delete(); mkdir() }.resolve("occupe").writeText("x")
            telechargement()
        }

        assertEquals(ResultatMiseAJour.EchecTelechargement, maj.verifierEtMettreAJour())
        assertEquals(ResultatMiseAJour.EchecTelechargement, maj.etat().dernierResultat)
        assertEquals(emptyList(), dossier.list()!!.filter { it.contains("provisoire") })
    }

    @Test
    fun `un état qui ne peut pas s'écrire n'empêche pas la vérification, et son résultat se relit tant que l'appli tourne`() {
        File(dossier, "medicaments-mise-a-jour.properties").apply { mkdir() }.resolve("occupe").writeText("x")
        http.publier(base(EMBARQUEE, "EMBARQUEE"), EMBARQUEE)
        val maj = miseAJour()

        assertEquals(ResultatMiseAJour.AJour, maj.verifierEtMettreAJour())
        assertEquals(ResultatMiseAJour.AJour, maj.etat().dernierResultat)
        assertEquals(maintenant, maj.etat().derniereVerification)
        assertEquals(emptyList(), dossier.list()!!.filter { it.contains("provisoire") })
    }

    @Test
    fun `les fichiers provisoires laissés par une mise à jour interrompue sont effacés au passage suivant`() {
        val residus = listOf("medicaments.db.provisoire", "medicaments.db.gz.provisoire").map { File(dossier, it).apply { writeText("moitié") } }
        http.publier(base(EMBARQUEE, "EMBARQUEE"), EMBARQUEE)
        assertEquals(ResultatMiseAJour.AJour, miseAJour().verifierEtMettreAJour())
        residus.forEach { assertFalse(it.exists(), it.name) }
    }

    @Test
    fun `l'état donne la publication installée, la dernière vérification réussie et le dernier résultat, conservés entre deux lancements`() {
        assertEquals(
            EtatBaseMedicaments(PublicationBase(EMBARQUEE, LocalDate(2026, 12, 14), SchemaBaseMedicaments.SOURCE), null, null, appliTropAncienne = false),
            miseAJour().etat(),
        )

        http.publier(base(EMBARQUEE, "EMBARQUEE"), EMBARQUEE)
        miseAJour().verifierEtMettreAJour()
        maintenant = LocalDateTime(2026, 12, 28, 3, 0)
        http.reseau = false
        miseAJour().verifierEtMettreAJour()

        val etat = miseAJour().etat()
        assertEquals(LocalDateTime(2026, 12, 21, 3, 0), etat.derniereVerification)
        assertEquals(ResultatMiseAJour.PasDeReseau, etat.dernierResultat)
    }

    @Test
    fun `le résultat d'une mise à jour se relit avec sa date des données`() {
        http.publier(base(NOUVELLE, "NOUVELLE", dateDonnees = "2026-12-21"), NOUVELLE)
        miseAJour().verifierEtMettreAJour()
        val etat = miseAJour().etat()
        assertEquals(ResultatMiseAJour.MiseAJour(LocalDate(2026, 12, 21)), etat.dernierResultat)
        assertEquals(maintenant, etat.derniereVerification)
    }

    @Test
    fun `l'appli trop ancienne reste notée malgré un échec suivant, jusqu'à une vérification réussie`() {
        http.reponses[URL_DESCRIPTION] = { ReponseHttp(404, ByteArray(0).inputStream()) }
        miseAJour().verifierEtMettreAJour()
        assertTrue(miseAJour().etat().appliTropAncienne)

        http.reseau = false
        miseAJour().verifierEtMettreAJour()
        assertTrue(miseAJour().etat().appliTropAncienne)

        http.reseau = true
        http.publier(base(EMBARQUEE, "EMBARQUEE"), EMBARQUEE)
        miseAJour().verifierEtMettreAJour()
        assertFalse(miseAJour().etat().appliTropAncienne)
    }

    /** Le résultat est [attendu], et la base installée est toujours la base embarquée, sans fichier provisoire à côté. */
    private fun assertBaseConservee(attendu: ResultatMiseAJour) {
        val maj = miseAJour()
        val medicaments = BaseMedicamentsSqlite(maj)
        assertEquals("EMBARQUEE", medicaments.specialite(CIS)?.denomination)
        assertEquals(attendu, maj.verifierEtMettreAJour())
        assertEquals("EMBARQUEE", medicaments.specialite(CIS)?.denomination)
        assertEquals(EMBARQUEE, maj.etat().publication?.identifiant)
        assertNull(maj.etat().derniereVerification)
        assertEquals(emptyList(), dossier.list()!!.filter { it.contains("provisoire") })
    }

    /** Un faux port HTTP : une réponse par URL, et la liste des URL lues. Sans réseau, toute lecture échoue. */
    private class FauxHttp : PortHttp {
        val reponses = mutableMapOf<String, () -> ReponseHttp>()
        val lues = mutableListOf<String>()
        var reseau = true

        override fun lire(url: String): ReponseHttp {
            if (!reseau) throw IOException("pas de réseau")
            lues += url
            return reponses[url]?.invoke() ?: ReponseHttp(404, ByteArray(0).inputStream())
        }

        /** Publie la base [fichier] sous l'identifiant [identifiant] : sa description et son fichier compressé. */
        fun publier(fichier: File, identifiant: String, sha256: String? = null, tronquer: Boolean = false) {
            val octets = fichier.readBytes()
            val gz = ByteArrayOutputStream().also { s -> GZIPOutputStream(s).use { it.write(octets) } }.toByteArray()
            val servi = if (tronquer) gz.copyOf(gz.size / 2) else gz
            val empreinte = sha256 ?: MessageDigest.getInstance("SHA-256").digest(octets).joinToString("") { "%02x".format(it) }
            val description = """
                {
                    "identifiant": "$identifiant",
                    "versionSchema": ${SchemaBaseMedicaments.VERSION},
                    "dateDonnees": "2026-12-21",
                    "versionAnsm": "2026-12-21",
                    "sha256": "$empreinte",
                    "tailleCompressee": ${gz.size},
                    "empreinteContenu": "${"a".repeat(64)}",
                    "volumes": { "specialites": 1, "presentations": 0, "groupes": 0 }
                }
            """.trimIndent()
            reponses[URL_DESCRIPTION] = { ReponseHttp(200, description.byteInputStream()) }
            reponses[URL_BASE] = { ReponseHttp(200, servi.inputStream()) }
        }
    }

    private companion object {
        const val CIS = "60000001"
        const val EMBARQUEE = "base-v2-20261217-1945"
        const val NOUVELLE = "base-v2-20261221-0300"
        const val URL_DESCRIPTION = "https://github.com/arnaudbracchetti/mediplanner/releases/latest/download/medicaments-v2.json"
        const val URL_BASE = "https://github.com/arnaudbracchetti/mediplanner/releases/latest/download/medicaments-v2.sqlite.gz"
    }
}

/** La base embarquée de test : une petite base médicaments [identifiant] dont la seule spécialité s'appelle [denomination]. */
internal fun embarquee(identifiant: String, denomination: String): BaseEmbarquee {
    val octets = base(identifiant, denomination).readBytes()
    return BaseEmbarquee(identifiant) { octets.inputStream() }
}

/**
 * Une petite base médicaments au schéma [version], avec une seule spécialité (CIS 60000001) et sa publication,
 * éventuellement privée de la table [sansTable].
 */
internal fun base(
    identifiant: String,
    denomination: String,
    version: Int = SchemaBaseMedicaments.VERSION,
    dateDonnees: String = "2026-12-14",
    sansTable: String? = null,
): File {
    val fichier = File.createTempFile("base", ".sqlite").apply { delete(); deleteOnExit() }
    SQLiteDatabase.openOrCreateDatabase(fichier, null).use { db ->
        SchemaBaseMedicaments.CREATION.forEach(db::execSQL)
        db.execSQL("INSERT INTO specialite VALUES ('60000001', ?, 1, ?)", arrayOf(denomination, denomination.lowercase()))
        db.execSQL(
            "INSERT INTO publication VALUES (?, ?, ?, ?)",
            arrayOf(identifiant, dateDonnees, dateDonnees, SchemaBaseMedicaments.SOURCE),
        )
        if (sansTable != null) db.execSQL("DROP TABLE $sansTable")
        db.version = version
    }
    return fichier
}
