package app.mediplanner.donnees

import android.database.sqlite.SQLiteDatabase
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Specialite
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.Produit
import app.mediplanner.core.lire
import app.mediplanner.core.lireBoite
import app.mediplanner.core.rechercher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La base médicaments de démonstration, construite depuis son script et lue comme la vraie. */
@RunWith(RobolectricTestRunner::class)
class BaseMedicamentsSqliteTest {
    private val context = RuntimeEnvironment.getApplication()
    private val base = BaseMedicamentsSqlite { BaseMedicamentsDemo.installer(context) }

    @Test
    fun `ramipril propose ses groupes en premier, affichés avec leur spécialité de référence`() {
        val r = base.rechercher("ramip")
        val premier = assertIs<GroupeGenerique>(r.first())
        assertEquals("Ramipril 2,5 mg", premier.libelleCourt)
        assertEquals("Triatec", premier.princeps)
        assertTrue(r.any { it is Specialite })
    }

    @Test
    fun `un nom commercial propose les spécialités, et le Kardégic se présente en sachet`() {
        val triatec = base.rechercher("triatec")
        assertTrue(triatec.isNotEmpty() && triatec.all { it is Specialite })
        val kardegic = base.rechercher("kardégic").first()
        assertEquals(UniteLigne.SACHET, kardegic.unite)
    }

    @Test
    fun `une substance sans groupe propose les spécialités qui la contiennent`() {
        assertEquals(listOf("Levothyrox 100 microgrammes", "Levothyrox 75 microgrammes"), base.rechercher("lévothyroxine").map { it.libelleCourt })
    }

    @Test
    fun `un rattachement absent de la base se relit comme une ligne libre`() {
        val groupe = base.rechercher("ramipril").first().rattachement
        assertEquals(groupe, base.lire(groupe)?.rattachement)
        assertNull(base.lire(Rattachement.Specialite("00000000")))
    }

    @Test
    fun `le fichier de démonstration contient un CIP13 à scanner`() {
        val fichier = BaseMedicamentsDemo.installer(context)
        SQLiteDatabase.openDatabase(fichier.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT cis FROM presentation WHERE cip = ?", arrayOf(CIP_DEMO)).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Triatec 5 mg", base.specialite(c.getString(0))?.libelleCourt)
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class LectureBoiteSqliteTest {
    private val context = RuntimeEnvironment.getApplication()
    private val base = BaseMedicamentsSqlite { BaseMedicamentsDemo.installer(context) }

    @Test
    fun `une boîte de générique propose la boîte, le princeps, puis les autres membres du groupe`() {
        val boite = base.lireBoite("3400930000038")!!
        assertEquals(listOf("Ramipril biogaran 5 mg", "Triatec 5 mg"), boite.substituables.map { it.libelleCourt })
        assertEquals("Triatec 5 mg", boite.princeps?.libelleCourt)
        assertEquals(Produit("3400930000038", "Ramipril biogaran 5 mg", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90), boite.produit)
    }

    @Test
    fun `une boîte sans groupe n'a qu'elle-même, et des unités inconnues restent inconnues`() {
        val boite = base.lireBoite("3400930000083")!!
        assertNull(boite.groupe)
        assertEquals(listOf("Levothyrox 100 microgrammes"), boite.substituables.map { it.libelleCourt })
        assertNull(boite.produit.unitesParBoite)
    }

    @Test
    fun `un CIP13 absent de la base n'est pas reconnu`() {
        assertNull(base.lireBoite("3400930000090"))
    }
}

/** CIP13 fictif mais valide (clé de contrôle EAN-13), d'une boîte de Triatec 5 mg. */
private const val CIP_DEMO = "3400930000014"
