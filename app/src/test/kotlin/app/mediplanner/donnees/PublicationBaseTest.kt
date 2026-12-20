package app.mediplanner.donnees

import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** La base médicaments installée dit sa publication : date de ses données et crédit de la source. */
@RunWith(RobolectricTestRunner::class)
class PublicationBaseTest {
    @Test
    fun `la publication se lit dans la base installée`() {
        assertEquals(
            PublicationBase("base-v2-20261220-1441", LocalDate(2026, 12, 14), "ANSM Open Data (data.gouv.fr), extrait transformé"),
            lirePublication(extraitDeLaVraieBase()),
        )
    }

    @Test
    fun `une base absente ou illisible n'a pas de publication`() {
        assertNull(lirePublication(File("/nulle/part/medicaments.db")))
        val abimee = File.createTempFile("abimee", ".sqlite").apply { deleteOnExit(); writeText("pas une base") }
        assertNull(lirePublication(abimee))
    }
}
