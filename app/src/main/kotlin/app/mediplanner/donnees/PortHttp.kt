package app.mediplanner.donnees

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

/** Le seul accès au réseau de l'appli (ADR 0003) : lire une URL. Lève [IOException] quand le réseau manque. */
fun interface PortHttp {
    @Throws(IOException::class)
    fun lire(url: String): ReponseHttp
}

/** Le code HTTP d'une réponse et son corps, à fermer après lecture. */
class ReponseHttp(val code: Int, val corps: InputStream, private val liberer: () -> Unit = {}) : Closeable {
    override fun close() {
        try {
            corps.close()
        } finally {
            liberer()
        }
    }
}

/** [PortHttp] par `HttpURLConnection`, redirections suivies (GitHub Releases renvoie vers son stockage). */
object HttpReel : PortHttp {
    private const val DELAI_CONNEXION_MS = 15_000
    private const val DELAI_LECTURE_MS = 30_000

    override fun lire(url: String): ReponseHttp {
        val connexion = URI(url).toURL().openConnection() as HttpURLConnection
        connexion.connectTimeout = DELAI_CONNEXION_MS
        connexion.readTimeout = DELAI_LECTURE_MS
        connexion.instanceFollowRedirects = true
        try {
            val code = connexion.responseCode
            val corps = if (code in 200..299) connexion.inputStream else (connexion.errorStream ?: InputStream.nullInputStream())
            return ReponseHttp(code, corps, connexion::disconnect)
        } catch (e: IOException) {
            connexion.disconnect()
            throw e
        }
    }
}
