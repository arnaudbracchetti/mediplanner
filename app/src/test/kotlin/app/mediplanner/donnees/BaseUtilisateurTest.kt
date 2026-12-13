package app.mediplanner.donnees

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Produit
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertEquals

/** La base utilisateur relit ce qu'elle a enregistré, y compris une base créée par une version précédente. */
@RunWith(RobolectricTestRunner::class)
class BaseUtilisateurTest {
    private val context = RuntimeEnvironment.getApplication()

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
    }

    @Test
    fun `une ligne relue garde son unité de ligne, ses quarts et ses heures forcées`() {
        val kardegic = BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET).plus(Moment.MATIN).plus(Moment.SOIR)
            .avecHeure(Moment.MATIN, LocalTime(7, 0), HeuresDesMoments.PAR_DEFAUT)
        val ramipril = BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.SOIR, Quantite.parse("0,75"))
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13))
            .avecPrescripteur("Dr Martin")
            .avecFinDeValidite(LocalDate(2027, 12, 13))
            .ajouterLigne(kardegic)
            .ajouterLigne(ramipril)
        val resultat = Ordonnances(emptyList()).creer(brouillon, ids)
        val base = BaseUtilisateur(context, nom = null)

        base.executer(resultat.effets)

        assertEquals(resultat.ordonnances, base.lire())
    }

    @Test
    fun `une base de la version 1 s'ouvre sans perdre ses lignes, sans heure forcée`() {
        val nom = "utilisateur-v1.db"
        context.deleteDatabase(nom)
        context.openOrCreateDatabase(nom, 0, null).use { db ->
            db.execSQL("CREATE TABLE ordonnance (id TEXT PRIMARY KEY, date TEXT NOT NULL, prescripteur TEXT NOT NULL, nature TEXT NOT NULL, fin_validite TEXT, statut TEXT NOT NULL)")
            db.execSQL(
                "CREATE TABLE ligne (id TEXT PRIMARY KEY, ordonnance_id TEXT NOT NULL REFERENCES ordonnance(id), position INTEGER NOT NULL, " +
                    "libelle TEXT NOT NULL, unite TEXT NOT NULL, rattachement_type TEXT, rattachement_code TEXT, dose_matin INTEGER NOT NULL, " +
                    "dose_midi INTEGER NOT NULL, dose_soir INTEGER NOT NULL, dose_coucher INTEGER NOT NULL, rythme TEXT NOT NULL, retiree_le TEXT)",
            )
            db.execSQL("INSERT INTO ordonnance VALUES ('o1', '2026-12-13', 'Dr Martin', 'A_RENOUVELER', '2027-12-13', 'ACTIVE')")
            db.execSQL("INSERT INTO ligne VALUES ('l1', 'o1', 0, 'Levothyrox 75', 'COMPRIME', NULL, NULL, 1000, 0, 0, 0, 'TOUS_LES_JOURS', NULL)")
            db.version = 1
        }

        val ligne = BaseUtilisateur(context, nom).lire().liste.single().lignes.single()

        assertEquals("Levothyrox 75", ligne.libelle)
        assertEquals(Quantite.unites(1), ligne.posologie.dose(Moment.MATIN))
        assertEquals(emptyMap(), ligne.heuresForcees)
    }

    private val produit = Produit("3400930000038", "Ramipril biogaran 5 mg", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90)

    private fun brouillonScanne(vararg libelles: String) = libelles.fold(
        BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecFinDeValidite(LocalDate(2027, 12, 13)),
    ) { b, libelle -> b.ajouterLigne(BrouillonLigne(libelle, produitScanne = produit).plus(Moment.SOIR)) }

    @Test
    fun `la boîte scannée est enregistrée une seule fois, avec une équivalence de ratio 1 par ligne`() {
        val base = BaseUtilisateur(context, nom = null)
        val premiere = Ordonnances(emptyList()).creer(brouillonScanne("Triatec 5 mg"), ids)
        base.executer(premiere.effets)
        val seconde = premiere.ordonnances.creer(brouillonScanne("Ramipril 5 mg"), ids)
        base.executer(seconde.effets)

        assertEquals(listOf(produit), base.produits())
        val lignes = seconde.ordonnances.liste.flatMap { it.lignes }.map { it.id }
        assertEquals(lignes.map { Equivalence(produit.cip13, it, Quantite.unites(1)) }, base.equivalences())
    }

    @Test
    fun `une base de la version 2 reçoit les produits et les équivalences sans perdre ses ordonnances`() {
        val nom = "utilisateur-v2.db"
        context.deleteDatabase(nom)
        val ancienne = Ordonnances(emptyList()).creer(brouillonScanne("Triatec 5 mg"), ids)
        context.openOrCreateDatabase(nom, 0, null).use { db ->
            db.execSQL("CREATE TABLE ordonnance (id TEXT PRIMARY KEY, date TEXT NOT NULL, prescripteur TEXT NOT NULL, nature TEXT NOT NULL, fin_validite TEXT, statut TEXT NOT NULL)")
            db.execSQL(
                "CREATE TABLE ligne (id TEXT PRIMARY KEY, ordonnance_id TEXT NOT NULL REFERENCES ordonnance(id), position INTEGER NOT NULL, " +
                    "libelle TEXT NOT NULL, unite TEXT NOT NULL, rattachement_type TEXT, rattachement_code TEXT, dose_matin INTEGER NOT NULL, " +
                    "dose_midi INTEGER NOT NULL, dose_soir INTEGER NOT NULL, dose_coucher INTEGER NOT NULL, rythme TEXT NOT NULL, retiree_le TEXT, " +
                    "heure_matin TEXT, heure_midi TEXT, heure_soir TEXT, heure_coucher TEXT)",
            )
            db.version = 2
        }
        val base = BaseUtilisateur(context, nom)

        base.executer(ancienne.effets)

        assertEquals(ancienne.ordonnances, base.lire())
        assertEquals(listOf(produit), base.produits())
    }
}
