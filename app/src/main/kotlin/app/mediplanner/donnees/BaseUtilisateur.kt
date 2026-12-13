package app.mediplanner.donnees

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.mediplanner.core.Effet
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Rythme
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.util.UUID

/** Lit les ordonnances et exécute les effets rendus par le module métier. */
interface DepotOrdonnances {
    fun lire(): Ordonnances
    fun executer(effets: List<Effet>)
}

/** Identifiants uniques, pour que l'export et l'import ne mélangent jamais deux lignes. */
object IdentifiantsAleatoires : Identifiants {
    override fun ordonnance() = OrdonnanceId(UUID.randomUUID().toString())
    override fun ligne() = LigneId(UUID.randomUUID().toString())
}

/**
 * Base utilisateur (ADR 0005) : ordonnances et lignes, produits et équivalences.
 * Un produit copie les données de la base médicaments au scan et ne change plus ; un seul produit par CIP13. Aucune clé vers la base médicaments,
 * le rattachement n'en garde que l'identifiant (ADR 0012). Doses en millièmes (ADR 0009).
 * Une heure forcée par moment, null pour l'heure du moment.
 * [nom] null : base en mémoire, pour les tests.
 */
class BaseUtilisateur(context: Context, nom: String? = "utilisateur.db") :
    SQLiteOpenHelper(context, nom, null, VERSION), DepotOrdonnances {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE ordonnance (
                id TEXT PRIMARY KEY,
                date TEXT NOT NULL,
                prescripteur TEXT NOT NULL,
                nature TEXT NOT NULL,
                fin_validite TEXT,
                statut TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE ligne (
                id TEXT PRIMARY KEY,
                ordonnance_id TEXT NOT NULL REFERENCES ordonnance(id),
                position INTEGER NOT NULL,
                libelle TEXT NOT NULL,
                unite TEXT NOT NULL,
                rattachement_type TEXT,
                rattachement_code TEXT,
                dose_matin INTEGER NOT NULL,
                dose_midi INTEGER NOT NULL,
                dose_soir INTEGER NOT NULL,
                dose_coucher INTEGER NOT NULL,
                rythme TEXT NOT NULL,
                retiree_le TEXT,
                heure_matin TEXT,
                heure_midi TEXT,
                heure_soir TEXT,
                heure_coucher TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX ligne_ordonnance ON ligne(ordonnance_id, position)")
        creerProduits(db)
    }

    private fun creerProduits(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE produit (
                id TEXT PRIMARY KEY,
                cip13 TEXT UNIQUE,
                nom TEXT NOT NULL,
                conditionnement TEXT NOT NULL,
                unites_par_boite INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE equivalence (
                produit_id TEXT NOT NULL REFERENCES produit(id),
                ligne_id TEXT NOT NULL REFERENCES ligne(id),
                ratio INTEGER NOT NULL,
                PRIMARY KEY (produit_id, ligne_id)
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, ancienne: Int, nouvelle: Int) {
        // version 2 : heures forcées (ticket #15)
        if (ancienne < 2) COLONNES_HEURE.forEach { (_, colonne) -> db.execSQL("ALTER TABLE ligne ADD COLUMN $colonne TEXT") }
        // version 3 : produits et équivalences (ticket #18)
        if (ancienne < 3) creerProduits(db)
    }

    fun produits(): List<Produit> =
        readableDatabase.rawQuery("SELECT cip13, nom, conditionnement, unites_par_boite FROM produit ORDER BY rowid", null).use { c ->
            buildList { while (c.moveToNext()) add(Produit(c.getString(0), c.getString(1), c.getString(2), if (c.isNull(3)) null else c.getInt(3))) }
        }

    fun equivalences(): List<Equivalence> = readableDatabase.rawQuery(
        "SELECT p.cip13, e.ligne_id, e.ratio FROM equivalence e JOIN produit p ON p.id = e.produit_id ORDER BY e.rowid",
        null,
    ).use { c -> buildList { while (c.moveToNext()) add(Equivalence(c.getString(0), LigneId(c.getString(1)), Quantite.milliemes(c.getLong(2)))) } }

    override fun lire(): Ordonnances {
        val db = readableDatabase
        val lignes = db.query("ligne", null, null, null, null, null, "ordonnance_id, position").use { c ->
            buildList { while (c.moveToNext()) add(c.texte("ordonnance_id") to ligne(c)) }
        }.groupBy({ it.first }, { it.second })
        val ordonnances = db.query("ordonnance", null, null, null, null, null, "date, rowid").use { c ->
            buildList { while (c.moveToNext()) add(ordonnance(c, lignes[c.texte("id")].orEmpty())) }
        }
        return Ordonnances(ordonnances)
    }

    override fun executer(effets: List<Effet>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            effets.forEach { effet ->
                when (effet) {
                    is Effet.OrdonnanceCreee -> inserer(db, effet.ordonnance)
                    is Effet.ProduitCree -> inserer(db, effet.produit)
                    is Effet.EquivalenceCreee -> inserer(db, effet.equivalence)
                    // la génération des prises n'existe pas encore (ADR 0011) : rien à recalculer
                    Effet.PrisesARecalculer -> Unit
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun inserer(db: SQLiteDatabase, o: Ordonnance) {
        db.insertOrThrow(
            "ordonnance", null,
            ContentValues().apply {
                put("id", o.id.valeur)
                put("date", o.date.toString())
                put("prescripteur", o.prescripteur)
                when (val n = o.nature) {
                    is Nature.ARenouveler -> {
                        put("nature", NATURE_A_RENOUVELER)
                        put("fin_validite", n.finDeValidite.toString())
                    }
                }
                put("statut", o.statut.name)
            },
        )
        o.lignes.forEachIndexed { position, l ->
            db.insertOrThrow(
                "ligne", null,
                ContentValues().apply {
                    put("id", l.id.valeur)
                    put("ordonnance_id", o.id.valeur)
                    put("position", position)
                    put("libelle", l.libelle)
                    put("unite", l.unite.name)
                    put(
                        "rattachement_type",
                        when (l.rattachement) {
                            is Rattachement.Specialite -> RATTACHEMENT_CIS
                            is Rattachement.GroupeGenerique -> RATTACHEMENT_GROUPE
                            null -> null
                        },
                    )
                    put("rattachement_code", l.rattachement?.code)
                    COLONNES_DOSE.forEach { (moment, colonne) -> put(colonne, l.posologie.dose(moment).milliemes) }
                    put("rythme", when (l.rythme) { Rythme.TousLesJours -> RYTHME_TOUS_LES_JOURS })
                    put("retiree_le", l.retireeLe?.toString())
                    COLONNES_HEURE.forEach { (moment, colonne) -> put(colonne, l.heuresForcees[moment]?.toString()) }
                },
            )
        }
    }

    /** Un produit déjà connu par son CIP13 garde sa première copie (ADR 0005). */
    private fun inserer(db: SQLiteDatabase, p: Produit) {
        val valeurs = ContentValues().apply {
            put("id", UUID.randomUUID().toString())
            put("cip13", p.cip13)
            put("nom", p.nom)
            put("conditionnement", p.conditionnement)
            put("unites_par_boite", p.unitesParBoite)
        }
        db.insertWithOnConflict("produit", null, valeurs, SQLiteDatabase.CONFLICT_IGNORE)
    }

    /** Une équivalence déjà mémorisée entre ce produit et cette ligne n'est pas recréée. */
    private fun inserer(db: SQLiteDatabase, e: Equivalence) {
        val produit = db.rawQuery("SELECT id FROM produit WHERE cip13 = ?", arrayOf(e.cip13)).use { c ->
            check(c.moveToFirst()) { "Équivalence sans produit : ${e.cip13}" }
            c.getString(0)
        }
        val valeurs = ContentValues().apply {
            put("produit_id", produit)
            put("ligne_id", e.ligne.valeur)
            put("ratio", e.ratio.milliemes)
        }
        db.insertWithOnConflict("equivalence", null, valeurs, SQLiteDatabase.CONFLICT_IGNORE)
    }

    private fun ordonnance(c: Cursor, lignes: List<LigneOrdonnance>) = Ordonnance(
        id = OrdonnanceId(c.texte("id")),
        date = LocalDate.parse(c.texte("date")),
        prescripteur = c.texte("prescripteur"),
        nature = when (val n = c.texte("nature")) {
            NATURE_A_RENOUVELER -> Nature.ARenouveler(LocalDate.parse(c.texte("fin_validite")))
            else -> error("Nature inconnue : $n")
        },
        statut = StatutOrdonnance.valueOf(c.texte("statut")),
        lignes = lignes,
    )

    private fun ligne(c: Cursor) = LigneOrdonnance(
        id = LigneId(c.texte("id")),
        libelle = c.texte("libelle"),
        unite = UniteLigne.valueOf(c.texte("unite")),
        posologie = Posologie(
            COLONNES_DOSE.associate { (moment, colonne) -> moment to Quantite.milliemes(c.getLong(c.getColumnIndexOrThrow(colonne))) }
                .filterValues { !it.estZero },
        ),
        rythme = when (val r = c.texte("rythme")) {
            RYTHME_TOUS_LES_JOURS -> Rythme.TousLesJours
            else -> error("Rythme inconnu : $r")
        },
        rattachement = c.texteOuNull("rattachement_code")?.let { code ->
            when (val type = c.texte("rattachement_type")) {
                RATTACHEMENT_CIS -> Rattachement.Specialite(code)
                RATTACHEMENT_GROUPE -> Rattachement.GroupeGenerique(code)
                else -> error("Rattachement inconnu : $type")
            }
        },
        retireeLe = c.texteOuNull("retiree_le")?.let(LocalDate::parse),
        heuresForcees = COLONNES_HEURE.mapNotNull { (moment, colonne) -> c.texteOuNull(colonne)?.let { moment to LocalTime.parse(it) } }.toMap(),
    )

    private fun Cursor.texte(colonne: String): String = getString(getColumnIndexOrThrow(colonne))
    private fun Cursor.texteOuNull(colonne: String): String? =
        getColumnIndexOrThrow(colonne).let { if (isNull(it)) null else getString(it) }

    private companion object {
        const val VERSION = 3
        const val NATURE_A_RENOUVELER = "A_RENOUVELER"
        const val RYTHME_TOUS_LES_JOURS = "TOUS_LES_JOURS"
        const val RATTACHEMENT_CIS = "CIS"
        const val RATTACHEMENT_GROUPE = "GROUPE"
        val COLONNES_DOSE = listOf(
            Moment.MATIN to "dose_matin",
            Moment.MIDI to "dose_midi",
            Moment.SOIR to "dose_soir",
            Moment.COUCHER to "dose_coucher",
        )
        val COLONNES_HEURE = listOf(
            Moment.MATIN to "heure_matin",
            Moment.MIDI to "heure_midi",
            Moment.SOIR to "heure_soir",
            Moment.COUCHER to "heure_coucher",
        )
    }
}
