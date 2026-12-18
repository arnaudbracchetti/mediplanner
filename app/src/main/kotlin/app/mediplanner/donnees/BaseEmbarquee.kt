package app.mediplanner.donnees

import android.content.res.AssetManager
import app.mediplanner.core.SchemaBaseMedicaments
import java.io.InputStream

/**
 * La base médicaments incluse dans l'APK (ADR 0003) : l'identifiant de sa publication (le tag
 * `base-v<schéma>-AAAAMMJJ-HHMM`) et son contenu SQLite, ouvert seulement s'il faut l'installer. Dans l'APK,
 * la base est compressée par l'empaquetage : l'asset se lit décompressé.
 */
class BaseEmbarquee(val identifiant: String, val ouvrir: () -> InputStream) {
    companion object {
        /** Assets générés au build par la tâche `baseMedicaments<Variante>` (voir app/build.gradle.kts). */
        const val ASSET_BASE = "medicaments-v${SchemaBaseMedicaments.VERSION}.sqlite"
        const val ASSET_IDENTIFIANT = "medicaments-v${SchemaBaseMedicaments.VERSION}.identifiant"

        fun depuisAssets(assets: AssetManager) = BaseEmbarquee(
            assets.open(ASSET_IDENTIFIANT).bufferedReader().use { it.readText().trim() },
        ) { assets.open(ASSET_BASE) }
    }
}
