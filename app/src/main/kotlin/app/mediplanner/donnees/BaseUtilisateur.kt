package app.mediplanner.donnees

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.mediplanner.core.Affectation
import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.CleAspect
import app.mediplanner.core.CorrectionAspect
import app.mediplanner.core.Forme
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Teinte
import app.mediplanner.core.Boite
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.CodeBoite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Deplacement
import app.mediplanner.core.GesteOrdonnance
import app.mediplanner.core.TypeGeste
import app.mediplanner.core.DelaiEntrePrises
import app.mediplanner.core.Duree
import app.mediplanner.core.EtatPrescription
import app.mediplanner.core.IdentifiantsDePrises
import app.mediplanner.core.PrescriptionDePrise
import app.mediplanner.core.Prise
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Effet
import app.mediplanner.core.Equivalence
import app.mediplanner.core.HeuresAlternatives
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Mouvement
import app.mediplanner.core.MouvementId
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Proposition
import app.mediplanner.core.Reponse
import app.mediplanner.core.Quantite
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.Rangee
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Rythme
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.core.MemoireRappelStockBas
import app.mediplanner.core.SeuilMinimum
import app.mediplanner.core.UniteSeuil
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.TypeMouvement
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import java.util.UUID

/** Lit les ordonnances et exécute les effets rendus par le module métier. */
interface DepotOrdonnances {
    fun lire(): Ordonnances
    fun executer(effets: List<Effet>)

    /**
     * Le dernier geste annulable de chaque ordonnance qui en a un, même figé (ADR 0019). Celui d'un démarrage dit
     * si une prise a été notée depuis sur une ligne de l'ordonnance démarrée.
     */
    fun gestes(): List<GesteOrdonnance>
}

/**
 * Lit les ordonnances après avoir archivé les ordonnances ponctuelles dont la durée est écoulée.
 * À appeler aux mêmes occasions que la régénération des prises (ADR 0011) : [DepotPrises.genererPrises] fait de même.
 */
fun DepotOrdonnances.lireAJour(maintenant: LocalDateTime): Ordonnances {
    val resultat = lire().archiverEnFinDeDuree(maintenant)
    if (resultat.effets.isNotEmpty()) executer(resultat.effets)
    return resultat.ordonnances
}

/** Lit le stock et exécute les effets rendus par le module métier, avec ceux des ordonnances d'un même geste. */
/** Le stock, et l'aspect de ses produits. */
interface DepotStock : DepotAspects {
    fun lireStock(): Stock

    /** Les mouvements de la [ligne], dans l'ordre où ils ont été ajoutés au journal. */
    fun mouvements(ligne: LigneId): List<Mouvement>

    /** Les prises qui ont causé des mouvements de la [ligne], pour dire au journal laquelle ; une prise disparue n'y est plus. */
    fun prisesDuJournal(ligne: LigneId): Prises

    /** Les mouvements causés par la [prise], dans l'ordre du journal : de quoi rendre ses unités quand on la modifie ou l'annule. */
    fun mouvementsDeLaPrise(prise: PriseId): List<Mouvement>
    fun executer(effets: List<Effet>)

    /** L'entrée de boîtes laissée en cours, pour la reprendre après une interruption ; null s'il n'y en a pas. */
    fun lireEntree(): BrouillonEntree?

    /** Garde l'entrée en cours telle quelle ; une entrée sans rangée l'efface. */
    fun enregistrer(entree: BrouillonEntree)

    /** « Entrer en stock » : exécute les [effets] et efface l'entrée en cours, dans une seule transaction. */
    fun terminerEntree(effets: List<Effet>)
}

/** Lit et écrit les corrections d'aspect de l'utilisateur, par spécialité ou par produit hors base. */
interface DepotAspects {
    fun lireAspects(): Aspects

    /** Une correction remplace la précédente de la même spécialité ou du même produit. */
    fun enregistrer(correction: CorrectionAspect)
}

/** Lit et enregistre les réglages de l'utilisateur. */
interface DepotReglages {
    /** Le seuil de couverture réglé, 7 jours tant qu'il ne l'a jamais été. */
    fun lireSeuilCouverture(): SeuilCouverture
    fun enregistrer(seuil: SeuilCouverture)

    /** L'horizon de la liste pharmacie réglé, 30 jours tant qu'il ne l'a jamais été. */
    fun lireHorizonPharmacie(): HorizonPharmacie
    fun enregistrer(horizon: HorizonPharmacie)

    /** L'interrupteur « rappels de stock bas », activé tant qu'il n'a jamais été réglé. */
    fun lireRappelsStockBas(): Boolean
    fun enregistrerRappelsStockBas(actifs: Boolean)

    /** Le bip à chaque boîte prise en compte au scan, coupé tant qu'il n'a jamais été réglé. */
    fun lireBipScan(): Boolean
    fun enregistrerBipScan(actif: Boolean)
}

/** Les heures des moments réglées dans Réglages. */
interface DepotHeuresDesMoments {
    /** Les heures réglées : celles par défaut, sans heures alternatives, tant que rien n'est réglé. */
    fun lireHeuresReglees(): HeuresReglees
    fun enregistrer(heures: HeuresReglees)
}

/** Les prises du jour, générées d'après les ordonnances et les heures des moments (ADR 0011). */
interface DepotPrises {
    /**
     * Archive les ordonnances ponctuelles dont la durée est écoulée, régénère les prises d'aujourd'hui et de demain, et rend
     * les prises depuis la veille, et les prises rattrapées encore modifiables : assez pour l'accueil et pour la génération.
     * À l'ouverture de l'appli, à minuit, au démarrage du téléphone et après tout changement d'ordonnance, de posologie ou d'heure.
     */
    fun genererPrises(maintenant: LocalDateTime): Prises

    /** Écrit les effets d'une commande sur les prises (noter, modifier, annuler). */
    fun executerPrises(effets: List<Effet>)
}

/** Ce que le rappel de stock bas retient d'une évaluation à l'autre. */
interface DepotRappelStockBas {
    /** La mémoire enregistrée, vide tant qu'aucune évaluation n'a eu lieu. */
    fun lireMemoireRappelStockBas(): MemoireRappelStockBas
    fun enregistrer(memoire: MemoireRappelStockBas)
}

/** Ce que la section « Rappels » des Réglages retient, faute de pouvoir le lire sur le téléphone. */
interface DepotRappels {
    /** Une alarme est arrivée en retard, et l'utilisateur n'a pas encore dit l'avoir vérifié. */
    fun lireRetardAVerifier(): Boolean
    fun enregistrerRetardAVerifier(aVerifier: Boolean)

    /** Quand le dernier redémarrage du téléphone a fait reposer les alarmes, null s'il n'y en a pas eu. */
    fun lireAlarmesReposeesLe(): LocalDateTime?
    fun enregistrerAlarmesReposees(quand: LocalDateTime)
}

/** Identifiants uniques, pour que l'export et l'import ne mélangent jamais deux lignes. */
object IdentifiantsAleatoires : Identifiants, IdentifiantsDePrises {
    override fun ordonnance() = OrdonnanceId(UUID.randomUUID().toString())
    override fun ligne() = LigneId(UUID.randomUUID().toString())
    override fun boite() = BoiteId(UUID.randomUUID().toString())
    override fun mouvement() = MouvementId(UUID.randomUUID().toString())
    override fun produit() = ProduitId(UUID.randomUUID().toString())
    override fun prise() = PriseId(UUID.randomUUID().toString())
}

/**
 * Base utilisateur (ADR 0005) : ordonnances et lignes, produits et équivalences, boîtes et journal des mouvements.
 * Une ordonnance garde l'ordonnance qu'elle remplace, une ligne reprise la ligne qu'elle reprend.
 * Un produit copie les données de la base médicaments au scan, ou celles saisies par le patient, et ne change plus ; un seul produit par CIP13.
 * Son identifiant est celui du domaine : son CIP13, ou l'identifiant interne d'un produit hors base. Aucune clé vers la base médicaments,
 * le rattachement n'en garde que l'identifiant (ADR 0012). Doses en millièmes (ADR 0009).
 * Les réglages de l'utilisateur, une valeur par clé, et les heures des moments, une par jeu et par moment.
 * Les prises et leurs prescriptions, gardées indéfiniment.
 * [nom] null : base en mémoire, pour les tests.
 */
class BaseUtilisateur(context: Context, nom: String? = "utilisateur.db") :
    SQLiteOpenHelper(context, nom, null, VERSION), DepotOrdonnances, DepotStock, DepotReglages, DepotRappelStockBas, DepotHeuresDesMoments, DepotPrises, DepotRappels {

    /**
     * Appelé après chaque écriture qui peut changer le stock bas, une fois la transaction validée : mouvements et changements
     * d'ordonnance (effets exécutés), et chaque réglage enregistré. L'appli y régénère les prises (ADR 0011) et réévalue le rappel
     * de stock bas.
     */
    @Volatile var apresChangement: (() -> Unit)? = null

    /**
     * Appelé avec les prises changées par une commande (noter, reporter, modifier, annuler), une fois la transaction validée
     * et après [apresChangement] : l'appli reprend leur escalade. La génération n'appelle pas : qui la demande repose les alarmes.
     */
    @Volatile var apresCommandePrises: ((List<PriseId>) -> Unit)? = null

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
                retiree_le TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX ligne_ordonnance ON ligne(ordonnance_id, position)")
        creerProduits(db)
        ajouterDureeEtArchivage(db)
        ajouterRythmes(db)
        ajouterDelaiEntrePrises(db)
        ajouterRemplacement(db)
        creerBoites(db)
        ajouterSeuilsEtReglages(db)
        ajouterRaisonsAjustement(db)
        ajouterLigneArrivee(db)
        creerEntreeEnCours(db)
        ajouterCodesEntree(db)
        ajouterRemisesEntree(db)
        refaireRangeesEntree(db)
        ajouterCauseVide(db)
        creerPropositionsEntree(db)
        creerHeuresDesMoments(db)
        creerAspects(db)
        creerPrises(db)
        ajouterPriseDesMouvements(db)
        creerGestes(db)
    }

    /**
     * Version 14 : le produit est désigné par l'identifiant du domaine, son CIP13 quand il en a un, au lieu d'un identifiant
     * tiré au hasard. Équivalences et boîtes suivent dans la même transaction ; les clés étrangères ne sont vérifiées qu'à la fin.
     */
    private fun designerProduitsParIdentifiant(db: SQLiteDatabase) {
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        if ("produit" !in tables) return
        db.execSQL("PRAGMA defer_foreign_keys = ON")
        listOf("equivalence", "boite").filter { it in tables }.forEach { table ->
            db.execSQL(
                "UPDATE $table SET produit_id = (SELECT p.cip13 FROM produit p WHERE p.id = $table.produit_id) " +
                    "WHERE produit_id IN (SELECT id FROM produit WHERE cip13 IS NOT NULL)",
            )
        }
        db.execSQL("UPDATE produit SET id = cip13 WHERE cip13 IS NOT NULL")
    }

    /**
     * Les rangées de l'entrée en cours désignent leur produit par son identifiant ; un produit hors base n'a pas de CIP13, et
     * [Rangee.aCompleter] marque un produit inconnu de la base dont le patient saisit le nom. SQLite ne relâche pas un NOT NULL :
     * la table est refaite, avec ses rangées.
     */
    private fun refaireRangeesEntree(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE rangee_entree_v14 (
                position INTEGER PRIMARY KEY,
                produit_id TEXT NOT NULL,
                cip13 TEXT,
                nom TEXT NOT NULL,
                conditionnement TEXT NOT NULL,
                unites_produit INTEGER,
                a_completer INTEGER NOT NULL DEFAULT 0,
                affectation TEXT NOT NULL,
                ligne_id TEXT,
                ratio INTEGER,
                prescription_probable INTEGER NOT NULL DEFAULT 0,
                a_choisir TEXT NOT NULL DEFAULT '',
                candidates TEXT NOT NULL DEFAULT '',
                nombre INTEGER NOT NULL,
                unites_par_boite INTEGER,
                entamee INTEGER NOT NULL DEFAULT 0,
                unites_restantes INTEGER,
                remise_boite_id TEXT
            )
            """.trimIndent(),
        )
        val colonnes = "nom, conditionnement, unites_produit, affectation, ligne_id, ratio, prescription_probable, a_choisir, " +
            "candidates, nombre, unites_par_boite, entamee, unites_restantes, remise_boite_id"
        db.execSQL("INSERT INTO rangee_entree_v14 (position, produit_id, cip13, $colonnes) SELECT position, cip13, cip13, $colonnes FROM rangee_entree")
        db.execSQL("DROP TABLE rangee_entree")
        db.execSQL("ALTER TABLE rangee_entree_v14 RENAME TO rangee_entree")
    }

    /** La boîte vide qu'une rangée de l'entrée en cours remet en stock ; null pour les autres rangées. */
    private fun ajouterRemisesEntree(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE rangee_entree ADD COLUMN remise_boite_id TEXT")
    }

    /**
     * Les codes lus des boîtes de l'entrée en cours, au rang de leur boîte dans sa rangée (une boîte sans code n'y a pas de
     * ligne), pour le contrôle du double scan et pour
     * que chaque boîte entre avec son numéro de série, son lot et sa péremption. Les colonnes de la boîte qui les gardent sont
     * ajoutées si elles manquent.
     */
    private fun ajouterCodesEntree(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS code_entree (
                position_rangee INTEGER NOT NULL,
                rang INTEGER NOT NULL,
                cip13 TEXT NOT NULL,
                serie TEXT,
                lot TEXT,
                peremption TEXT,
                PRIMARY KEY (position_rangee, rang)
            )
            """.trimIndent(),
        )
        val colonnes = db.rawQuery("PRAGMA table_info(boite)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
        listOf("serie", "lot", "peremption").filter { it !in colonnes }.forEach { db.execSQL("ALTER TABLE boite ADD COLUMN $it TEXT") }
    }

    /**
     * L'entrée de boîtes en cours, une rangée par ligne de table dans l'ordre du récapitulatif. Le produit y est copié : il
     * n'est mémorisé qu'à « Entrer en stock ». Aucune clé vers les lignes, qui peuvent sortir du traitement entre-temps ;
     * les prescriptions possibles sont des identifiants séparés par des espaces. Ratio en millièmes (ADR 0009).
     */
    private fun creerEntreeEnCours(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE rangee_entree (
                position INTEGER PRIMARY KEY,
                cip13 TEXT NOT NULL,
                nom TEXT NOT NULL,
                conditionnement TEXT NOT NULL,
                unites_produit INTEGER,
                affectation TEXT NOT NULL,
                ligne_id TEXT,
                ratio INTEGER,
                prescription_probable INTEGER NOT NULL DEFAULT 0,
                a_choisir TEXT NOT NULL DEFAULT '',
                candidates TEXT NOT NULL DEFAULT '',
                nombre INTEGER NOT NULL,
                unites_par_boite INTEGER,
                entamee INTEGER NOT NULL DEFAULT 0,
                unites_restantes INTEGER
            )
            """.trimIndent(),
        )
    }

    /** La ligne d'arrivée d'une réaffectation ; null pour les autres mouvements. */
    private fun ajouterLigneArrivee(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE mouvement ADD COLUMN vers_ligne_id TEXT")
    }

    /** La raison d'un ajustement et sa note facultative ; null pour les autres mouvements. */
    private fun ajouterRaisonsAjustement(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE mouvement ADD COLUMN raison TEXT")
        db.execSQL("ALTER TABLE mouvement ADD COLUMN note TEXT")
    }

    /** Seuil minimum d'une ligne « si besoin » (valeur, et UNITES ou BOITES), null sans seuil ; réglages, une valeur par clé. */
    private fun ajouterSeuilsEtReglages(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE ligne ADD COLUMN seuil_min_valeur INTEGER")
        db.execSQL("ALTER TABLE ligne ADD COLUMN seuil_min_unite TEXT")
        db.execSQL("CREATE TABLE reglage (cle TEXT PRIMARY KEY, valeur TEXT NOT NULL)")
    }

    /**
     * Boîtes et journal des mouvements (ADR 0001). Une boîte désigne son produit et sa ligne (ADR 0017) ; unités et
     * variations en millièmes (ADR 0009) ; dates ISO. Un mouvement garde la ligne de la boîte au moment où il a eu lieu.
     */
    private fun creerBoites(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE boite (
                id TEXT PRIMARY KEY,
                produit_id TEXT NOT NULL REFERENCES produit(id),
                ligne_id TEXT NOT NULL REFERENCES ligne(id),
                unites_initiales INTEGER NOT NULL,
                unites_restantes INTEGER NOT NULL,
                statut TEXT NOT NULL,
                entree_le TEXT NOT NULL,
                videe_le TEXT,
                serie TEXT,
                lot TEXT,
                peremption TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE mouvement (
                id TEXT PRIMARY KEY,
                boite_id TEXT NOT NULL REFERENCES boite(id),
                ligne_id TEXT NOT NULL REFERENCES ligne(id),
                le TEXT NOT NULL,
                type TEXT NOT NULL,
                variation INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX boite_ligne ON boite(ligne_id)")
        db.execSQL("CREATE INDEX mouvement_boite ON mouvement(boite_id)")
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
        // version 2 : heures forcées (ticket #15), retirées en version 17
        // version 3 : produits et équivalences (ticket #18)
        if (ancienne < 3) creerProduits(db)
        // version 4 : durée de validité ou de traitement, ordonnance ponctuelle et archivage (ticket #19)
        if (ancienne < 4) {
            ajouterDureeEtArchivage(db)
            // une fin de validité saisie en date devient une durée en jours, qui garde le même dernier jour
            db.execSQL(
                "UPDATE ordonnance SET duree_nombre = CAST(julianday(fin_validite) - julianday(date) AS INTEGER) + 1, " +
                    "duree_unite = '${UniteDuree.JOURS.name}' WHERE nature = '$NATURE_A_RENOUVELER'",
            )
        }
        // version 5 : certains jours et si besoin (ticket #16) ; les lignes déjà là restent prises tous les jours
        if (ancienne < 5) ajouterRythmes(db)
        // version 6 : renouvellement (ticket #23)
        if (ancienne < 6) ajouterRemplacement(db)
        // version 7 : boîtes et mouvements (ticket #53)
        if (ancienne < 7) creerBoites(db)
        // version 8 : seuil minimum d'un « si besoin » et réglages (ticket #54)
        if (ancienne < 8) ajouterSeuilsEtReglages(db)
        // version 9 : raison et note des ajustements (ticket #56)
        if (ancienne < 9) ajouterRaisonsAjustement(db)
        // version 10 : ligne d'arrivée d'une réaffectation (ticket #58)
        if (ancienne < 10) ajouterLigneArrivee(db)
        // version 11 : entrée de boîtes en cours (ticket #60)
        if (ancienne < 11) creerEntreeEnCours(db)
        // version 12 : numéro de série, lot et péremption lus au scan (ticket #59)
        if (ancienne < 12) ajouterCodesEntree(db)
        // version 13 : boîte vidée remise en stock depuis le scan (ticket #59)
        if (ancienne < 13) ajouterRemisesEntree(db)
        // version 14 : produit inconnu et produit hors base, désignés par leur identifiant (ticket #61)
        if (ancienne < 14) {
            designerProduitsParIdentifiant(db)
            refaireRangeesEntree(db)
        }
        // version 15 : boîte rapportée en pharmacie ou sortie du suivi (ticket #64)
        if (ancienne < 15) ajouterCauseVide(db)
        // version 16 : ordonnance en attente commencée depuis l'entrée de boîtes (ticket #63)
        if (ancienne < 16) creerPropositionsEntree(db)
        // version 17 : plus d'heure forcée, chaque prescription se prend à l'heure de son moment (ticket #95)
        if (ancienne < 17) retirerHeuresForcees(db)
        // version 18 : heures des moments réglables, habituelles et alternatives (ticket #96)
        if (ancienne < 18) creerHeuresDesMoments(db)
        // version 19 : aspect d'un produit, par spécialité ou par produit hors base (ticket #97)
        if (ancienne < 19) creerAspects(db)
        // version 20 : prises du jour (ticket #98)
        if (ancienne < 20) creerPrises(db)
        // version 21 : la prise qui a causé un mouvement (ticket #99)
        if (ancienne < 21) ajouterPriseDesMouvements(db)
        // version 22 : fin du report des rappels d'une prise (ticket #105)
        if (ancienne < 22) ajouterReportDesPrises(db)
        // version 23 : délai entre deux prises d'un « si besoin » (ticket #108) ; les lignes déjà là n'en ont pas
        if (ancienne < 23) ajouterDelaiEntrePrises(db)
        // version 24 : une prise « si besoin » par médicament (ticket #109)
        if (ancienne < 24) decouperPrisesDeclarees(db)
        // version 25 : archiver et commencer s'annulent pendant 24 h (ADR 0019)
        if (ancienne < 25) creerGestes(db)
    }

    /**
     * Le dernier geste annulable de chaque ordonnance, et les boîtes qu'il a déplacées, dans l'ordre. Ils disparaissent
     * avec l'ordonnance (suppression d'une ordonnance en attente).
     */
    private fun creerGestes(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS geste (
                ordonnance_id TEXT PRIMARY KEY REFERENCES ordonnance(id) ON DELETE CASCADE,
                type TEXT NOT NULL,
                le TEXT NOT NULL,
                remplacee_id TEXT REFERENCES ordonnance(id) ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS deplacement (
                ordonnance_id TEXT NOT NULL REFERENCES geste(ordonnance_id) ON DELETE CASCADE,
                position INTEGER NOT NULL,
                boite_id TEXT NOT NULL,
                de_ligne_id TEXT NOT NULL,
                vers_ligne_id TEXT NOT NULL,
                PRIMARY KEY (ordonnance_id, position)
            )
            """.trimIndent(),
        )
    }

    /**
     * Découpe chaque prise « si besoin » à plusieurs médicaments en une prise par médicament, à la même heure : la première
     * prescription garde la prise, les autres en reçoivent une nouvelle, avec leurs mouvements de stock, pour qu'annuler
     * chacune rende ses unités.
     *
     * Un mouvement « prise » ou « ouverture » est sur la ligne de la prescription, ou sur une ligne qui l'a reprise si la
     * prise a été corrigée après un renouvellement. Une « prise annulée » est sur la ligne où la boîte se trouvait alors, qui
     * peut être celle d'un autre médicament : elle suit la dernière « prise » de la même boîte, qu'elle a rendue.
     */
    private fun decouperPrisesDeclarees(db: SQLiteDatabase) {
        val reprises = lignes(db, "SELECT id, reprend_id FROM ligne WHERE reprend_id IS NOT NULL").associate { (id, reprend) -> id to reprend }
        fun lignee(ligne: String) = generateSequence(ligne) { reprises[it] }.take(reprises.size + 1)
        lignes(
            db,
            "SELECT pp.prise_id, pp.ligne_id FROM prescription_prise pp JOIN prise p ON p.id = pp.prise_id " +
                "WHERE p.nature = '$NATURE_PRISE_DECLAREE' ORDER BY p.rowid, pp.position",
        ).groupBy({ it[0] }, { it[1] }).filterValues { it.size > 1 }.forEach { (prise, prescriptions) ->
            val nouvelles = prescriptions.drop(1).associateWith { IdentifiantsAleatoires.prise().valeur }
            nouvelles.forEach { (ligne, nouvelle) ->
                db.execSQL("INSERT INTO prise (id, nature, date, heure_reelle) SELECT ?, nature, date, heure_reelle FROM prise WHERE id = ?", arrayOf(nouvelle, prise))
                db.execSQL("UPDATE prescription_prise SET prise_id = ?, position = 0 WHERE prise_id = ? AND ligne_id = ?", arrayOf(nouvelle, prise, ligne))
            }
            val servie = mutableMapOf<String, String>()
            lignes(db, "SELECT id, boite_id, ligne_id, type FROM mouvement WHERE prise_id = ? ORDER BY rowid", prise).forEach { (mouvement, boite, ligne, type) ->
                val rendue = if (type == TypeMouvement.PRISE_ANNULEE.name) servie[boite] else null
                val prescription = rendue ?: lignee(ligne).firstOrNull { it in prescriptions } ?: return@forEach
                servie[boite] = prescription
                nouvelles[prescription]?.let { db.execSQL("UPDATE mouvement SET prise_id = ? WHERE id = ?", arrayOf(it, mouvement)) }
            }
        }
    }

    /** Les lignes que rend cette requête, toutes leurs colonnes en texte et jamais nulles. */
    private fun lignes(db: SQLiteDatabase, requete: String, vararg arguments: String): List<List<String>> =
        db.rawQuery(requete, arguments).use { c -> buildList { while (c.moveToNext()) add(List(c.columnCount, c::getString)) } }

    /** Délai entre deux prises d'une ligne « si besoin », en heures ; null sans délai. Sans effet sur une base qui l'a déjà. */
    private fun ajouterDelaiEntrePrises(db: SQLiteDatabase) {
        if ("delai_heures" !in colonnes(db, "ligne")) db.execSQL("ALTER TABLE ligne ADD COLUMN delai_heures INTEGER")
    }

    /** La fin du dernier report des rappels d'une prise, seul état gardé de l'escalade. Sans effet sur une base qui l'a déjà. */
    private fun ajouterReportDesPrises(db: SQLiteDatabase) {
        if ("reportee_jusqua" !in colonnes(db, "prise")) db.execSQL("ALTER TABLE prise ADD COLUMN reportee_jusqua TEXT")
    }

    private fun colonnes(db: SQLiteDatabase, table: String): List<String> =
        db.rawQuery("PRAGMA table_info($table)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }

    /**
     * La prise qui a causé un mouvement « prise », ou l'ouverture d'office qui l'accompagne ; null pour les autres. Sans clé
     * étrangère : le journal ne se réécrit jamais, il garde le lien même quand la prise disparaît. Sans effet sur une base
     * qui l'a déjà.
     */
    private fun ajouterPriseDesMouvements(db: SQLiteDatabase) {
        if ("prise_id" !in colonnes(db, "mouvement")) db.execSQL("ALTER TABLE mouvement ADD COLUMN prise_id TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS mouvement_prise ON mouvement(prise_id)")
    }

    /**
     * Les prises (ADR 0011). [nature] PLANIFIEE (date, moment, heure prévue, uniques par date et moment) ou
     * DECLAREE (« si besoin » : date et heure réelle seulement, une seule prescription). Heures locales (ADR 0010) ; creee_apres_coup_le pour une prise rattrapée,
     * reportee_jusqua pour des rappels reportés.
     * Les prescriptions d'une prise : la ligne, la dose copiée en millièmes (ADR 0009), l'état PRISE ou NON_PRISE, null
     * tant que la prise n'est pas réglée.
     */
    private fun creerPrises(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS prise (
                id TEXT PRIMARY KEY,
                nature TEXT NOT NULL,
                date TEXT,
                moment TEXT,
                heure_prevue TEXT,
                heure_reelle TEXT,
                creee_apres_coup_le TEXT,
                reportee_jusqua TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS prise_planifiee ON prise(date, moment) WHERE nature = '$NATURE_PRISE_PLANIFIEE'")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS prescription_prise (
                prise_id TEXT NOT NULL REFERENCES prise(id) ON DELETE CASCADE,
                ligne_id TEXT NOT NULL REFERENCES ligne(id),
                position INTEGER NOT NULL,
                dose INTEGER NOT NULL,
                etat TEXT,
                PRIMARY KEY (prise_id, ligne_id)
            )
            """.trimIndent(),
        )
    }

    /**
     * Sous verrou : l'activité, l'accueil et le récepteur peuvent générer en même temps, une prise ne doit pas naître deux fois.
     * Une ordonnance archivée au passage n'appelle [apresChangement] qu'une fois le verrou rendu : l'appli y prend le sien.
     */
    override fun genererPrises(maintenant: LocalDateTime): Prises {
        val (prises, archivage) = synchronized(this) {
            val aJour = lire().archiverEnFinDeDuree(maintenant)
            if (aJour.effets.isNotEmpty()) enTransaction { db -> executer(db, aJour.effets) }
            genererPrises(aJour.ordonnances, maintenant) to aJour.effets.isNotEmpty()
        }
        if (archivage) apresChangement?.invoke()
        return prises
    }

    private fun genererPrises(ordonnances: Ordonnances, maintenant: LocalDateTime): Prises {
        // depuis la veille, et depuis le lendemain de la dernière génération si l'horloge a reculé : la génération doit voir
        // toutes les prises qu'elle pourrait recréer, sinon l'index unique bloquerait chaque génération suivante
        val hier = maintenant.date.minus(DatePeriod(days = 1))
        val derniere = lireReglage(REGLAGE_DERNIERE_GENERATION)?.let(LocalDate::parse)?.plus(DatePeriod(days = 1))
        val r = lirePrises(if (derniere != null && derniere < hier) derniere else hier).generer(ordonnances, lireHeuresReglees(), maintenant, IdentifiantsAleatoires)
        if (r.effets.isNotEmpty()) enTransaction { db -> executer(db, r.effets) }
        return r.prises
    }

    /**
     * Sous le même verrou que la génération, pour qu'une génération qui a lu avant ne réécrive pas une prise qu'on vient de
     * noter. Hors du verrou, une prise qui a décompté le stock appelle ensuite [apresChangement] (le stock bas est réévalué),
     * et toute prise changée [apresCommandePrises].
     */
    override fun executerPrises(effets: List<Effet>) {
        synchronized(this) { enTransaction { db -> executer(db, effets) } }
        if (effets.any { it is Effet.MouvementAjoute }) apresChangement?.invoke()
        val changees = effets.filterIsInstance<Effet.PriseModifiee>().map { it.prise.id }
        if (changees.isNotEmpty()) apresCommandePrises?.invoke(changees)
    }

    /**
     * Les prises planifiées depuis le jour [depuis], et celles d'avant créées après coup depuis ce jour, encore modifiables
     * 24 h après leur création ; les prises « si besoin » depuis le jour d'avant [depuis], où une prise encore
     * modifiable peut reculer ([PriseDeclaree.heureReelleMin]), et la dernière de chaque prescription, si ancienne soit-elle ;
     * le jour de la dernière génération et le nombre de prises rattrapées à annoncer.
     */
    internal fun lirePrises(depuis: LocalDate): Prises = Prises(
        lirePrises(
            "p.nature = ? AND (p.date >= ? OR p.creee_apres_coup_le >= ?)",
            arrayOf(NATURE_PRISE_PLANIFIEE, depuis.toString(), depuis.toString()),
        ),
        lireReglage(REGLAGE_DERNIERE_GENERATION)?.let(LocalDate::parse),
        lireReglage(REGLAGE_PRISES_A_ANNONCER)?.toInt() ?: 0,
        // avec MAX, SQLite prend les autres colonnes sur la ligne du maximum : la dernière prise de chaque prescription
        lireDeclarees(
            """
            p.nature = ? AND (p.date >= ? OR p.id IN (
                SELECT id FROM (
                    SELECT d.id AS id, MAX(d.heure_reelle) FROM prise d JOIN prescription_prise dp ON dp.prise_id = d.id
                    WHERE d.nature = ? GROUP BY dp.ligne_id
                )
            ))
            """.trimIndent(),
            arrayOf(NATURE_PRISE_DECLAREE, depuis.minus(DatePeriod(days = 1)).toString(), NATURE_PRISE_DECLAREE),
        ),
    )

    override fun prisesDuJournal(ligne: LigneId): Prises {
        val condition = "p.nature = ? AND p.id IN (SELECT prise_id FROM mouvement WHERE prise_id IS NOT NULL AND (ligne_id = ? OR vers_ligne_id = ?))"
        return Prises(
            liste = lirePrises(condition, arrayOf(NATURE_PRISE_PLANIFIEE, ligne.valeur, ligne.valeur)),
            declarees = lireDeclarees(condition, arrayOf(NATURE_PRISE_DECLAREE, ligne.valeur, ligne.valeur)),
        )
    }

    /** Les prises planifiées qui remplissent la [condition] sur la table prise, alias p, avec leurs prescriptions. */
    private fun lirePrises(condition: String, arguments: Array<String>): List<Prise> {
        val prescriptions = lirePrescriptions(condition, arguments)
        return readableDatabase.rawQuery("SELECT p.* FROM prise p WHERE $condition ORDER BY p.date, p.moment", arguments).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.texte("id")
                    add(
                        Prise(
                            id = PriseId(id),
                            date = LocalDate.parse(c.texte("date")),
                            moment = Moment.valueOf(c.texte("moment")),
                            heurePrevue = LocalTime.parse(c.texte("heure_prevue")),
                            prescriptions = prescriptions[id].orEmpty(),
                            heureReelle = c.texteOuNull("heure_reelle")?.let(LocalDateTime::parse),
                            creeeApresCoupLe = c.texteOuNull("creee_apres_coup_le")?.let(LocalDateTime::parse),
                            reporteeJusqua = c.texteOuNull("reportee_jusqua")?.let(LocalDateTime::parse),
                        ),
                    )
                }
            }
        }
    }

    /** Les prises « si besoin » qui remplissent la [condition], de la plus ancienne à la plus récente ; à la même heure, dans l'ordre où elles ont été notées. */
    private fun lireDeclarees(condition: String, arguments: Array<String>): List<PriseDeclaree> {
        val prescriptions = lirePrescriptions(condition, arguments)
        return readableDatabase.rawQuery("SELECT p.* FROM prise p WHERE $condition ORDER BY p.heure_reelle, p.rowid", arguments).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.texte("id")
                    val prescription = prescriptions.getValue(id).single()
                    add(PriseDeclaree(PriseId(id), LocalDateTime.parse(c.texte("heure_reelle")), prescription.ligne, prescription.dose))
                }
            }
        }
    }

    /** Les prescriptions, par prise, des prises qui remplissent la [condition] sur la table prise, alias p. */
    private fun lirePrescriptions(condition: String, arguments: Array<String>): Map<String, List<PrescriptionDePrise>> =
        readableDatabase.rawQuery(
            "SELECT pp.* FROM prescription_prise pp JOIN prise p ON p.id = pp.prise_id WHERE $condition ORDER BY pp.prise_id, pp.position",
            arguments,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val p = PrescriptionDePrise(
                        LigneId(c.texte("ligne_id")),
                        Quantite.milliemes(c.getLong(c.getColumnIndexOrThrow("dose"))),
                        c.texteOuNull("etat")?.let(EtatPrescription::valueOf),
                    )
                    add(c.texte("prise_id") to p)
                }
            }
        }.groupBy({ it.first }, { it.second })

    private fun inserer(db: SQLiteDatabase, id: PriseId, valeurs: ContentValues, prescriptions: List<PrescriptionDePrise>) {
        db.insertOrThrow("prise", null, valeurs.apply { put("id", id.valeur) })
        inserer(db, id, prescriptions)
    }

    private fun modifier(db: SQLiteDatabase, id: PriseId, valeurs: ContentValues, prescriptions: List<PrescriptionDePrise>) {
        db.update("prise", valeurs, "id = ?", arrayOf(id.valeur))
        db.delete("prescription_prise", "prise_id = ?", arrayOf(id.valeur))
        inserer(db, id, prescriptions)
    }

    private fun inserer(db: SQLiteDatabase, prise: PriseId, prescriptions: List<PrescriptionDePrise>) =
        prescriptions.forEachIndexed { position, pp ->
            db.insertOrThrow(
                "prescription_prise",
                null,
                ContentValues().apply {
                    put("prise_id", prise.valeur)
                    put("ligne_id", pp.ligne.valeur)
                    put("position", position)
                    put("dose", pp.dose.milliemes)
                    put("etat", pp.etat?.name)
                },
            )
        }

    private fun valeurs(p: Prise) = ContentValues().apply {
        put("nature", NATURE_PRISE_PLANIFIEE)
        put("date", p.date.toString())
        put("moment", p.moment.name)
        put("heure_prevue", p.heurePrevue.toString())
        put("heure_reelle", p.heureReelle?.toString())
        put("creee_apres_coup_le", p.creeeApresCoupLe?.toString())
        put("reportee_jusqua", p.reporteeJusqua?.toString())
    }

    private fun valeurs(p: PriseDeclaree) = ContentValues().apply {
        put("nature", NATURE_PRISE_DECLAREE)
        put("date", p.date.toString())
        put("heure_reelle", p.heureReelle.toString())
    }

    /** La seule prescription d'une prise « si besoin », toujours prise. */
    private fun prescription(p: PriseDeclaree) = PrescriptionDePrise(p.ligne, p.dose, EtatPrescription.PRISE)

    /** Les colonnes des heures forcées, ajoutées en version 2 ; une base passée de la version 1 à 17 d'un coup ne les a pas. */
    private fun retirerHeuresForcees(db: SQLiteDatabase) {
        val colonnes = db.rawQuery("PRAGMA table_info(ligne)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
        listOf("heure_matin", "heure_midi", "heure_soir", "heure_coucher").filter { it in colonnes }
            .forEach { db.execSQL("ALTER TABLE ligne DROP COLUMN $it") }
    }

    /**
     * Les heures des moments réglées, en heure murale (« 08:00 », ADR 0010) : le jeu HABITUELLES, et le jeu ALTERNATIVES
     * tant que l'interrupteur est activé. Les jours des heures alternatives vont dans les réglages. Aucune ligne : heures
     * par défaut.
     */
    private fun creerHeuresDesMoments(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS heure_moment (jeu TEXT NOT NULL, moment TEXT NOT NULL, heure TEXT NOT NULL, PRIMARY KEY (jeu, moment))")
    }

    /** Un jeu incomplet ou dans le désordre (base abîmée) vaut celui par défaut, ou pas d'heures alternatives. */
    override fun lireHeuresReglees(): HeuresReglees {
        val jeux = readableDatabase.rawQuery("SELECT jeu, moment, heure FROM heure_moment", null).use { c ->
            buildMap<String, MutableMap<Moment, LocalTime>> {
                while (c.moveToNext()) getOrPut(c.getString(0)) { mutableMapOf() }[Moment.valueOf(c.getString(1))] = LocalTime.parse(c.getString(2))
            }
        }
        val habituelles = jeux[JEU_HABITUELLES]?.let(HeuresDesMoments::de) ?: HeuresDesMoments.PAR_DEFAUT
        val alternatives = jeux[JEU_ALTERNATIVES]?.let(HeuresDesMoments::de)?.let { heures ->
            val jours = lireReglage(REGLAGE_JOURS_ALTERNATIFS)?.split(',')?.filter { it.isNotEmpty() }?.map(DayOfWeek::valueOf)?.toSet()
            HeuresAlternatives(heures, jours ?: HeuresReglees.JOURS_PAR_DEFAUT)
        }
        return HeuresReglees(habituelles, alternatives)
    }

    override fun enregistrer(heures: HeuresReglees) {
        enTransaction { db ->
            db.delete("heure_moment", null, null)
            ecrireJeu(db, JEU_HABITUELLES, heures.habituelles)
            val alternatives = heures.alternatives
            if (alternatives == null) {
                db.delete("reglage", "cle = ?", arrayOf(REGLAGE_JOURS_ALTERNATIFS))
            } else {
                ecrireJeu(db, JEU_ALTERNATIVES, alternatives.heures)
                ecrireReglage(db, REGLAGE_JOURS_ALTERNATIFS, alternatives.jours.sorted().joinToString(",") { it.name })
            }
        }
        apresChangement?.invoke()
    }

    private fun ecrireJeu(db: SQLiteDatabase, jeu: String, heures: HeuresDesMoments) = Moment.entries.forEach { moment ->
        db.insert(
            "heure_moment",
            null,
            ContentValues().apply {
                put("jeu", jeu)
                put("moment", moment.name)
                put("heure", heures.heure(moment).toString())
            },
        )
    }

    /**
     * Les corrections d'aspect : cle_type SPECIALITE (cle : le CIS) ou PRODUIT (cle : l'identifiant du produit hors base) ;
     * la silhouette est le nom d'une forme ou d'un pictogramme, les couleurs des noms de teinte. Pas de clé vers le produit :
     * une spécialité vaut aussi pour des produits pas encore entrés.
     */
    private fun creerAspects(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS aspect (
                cle_type TEXT NOT NULL,
                cle TEXT NOT NULL,
                silhouette TEXT NOT NULL,
                couleur TEXT NOT NULL,
                couleur_secondaire TEXT,
                PRIMARY KEY (cle_type, cle)
            )
            """.trimIndent(),
        )
    }

    override fun lireAspects(): Aspects = readableDatabase.rawQuery("SELECT * FROM aspect ORDER BY rowid", null).use { c ->
        Aspects(
            buildMap {
                while (c.moveToNext()) {
                    val cle = when (c.texte("cle_type")) {
                        ASPECT_SPECIALITE -> CleAspect.DeSpecialite(c.texte("cle"))
                        else -> CleAspect.DeProduit(ProduitId(c.texte("cle")))
                    }
                    val nom = c.texte("silhouette")
                    val silhouette = Forme.entries.firstOrNull { it.name == nom }?.let { Silhouette.DeForme(it) }
                        ?: Silhouette.DePictogramme(Pictogramme.valueOf(nom))
                    put(cle, Aspect(silhouette, Teinte.valueOf(c.texte("couleur")), c.texteOuNull("couleur_secondaire")?.let(Teinte::valueOf)))
                }
            },
        )
    }

    override fun enregistrer(correction: CorrectionAspect) {
        val (type, cle) = when (val k = correction.cle) {
            is CleAspect.DeSpecialite -> ASPECT_SPECIALITE to k.cis
            is CleAspect.DeProduit -> ASPECT_PRODUIT to k.produit.valeur
        }
        val a = correction.aspect
        val valeurs = ContentValues().apply {
            put("cle_type", type)
            put("cle", cle)
            put(
                "silhouette",
                when (val s = a.silhouette) {
                    is Silhouette.DeForme -> s.forme.name
                    is Silhouette.DePictogramme -> s.pictogramme.name
                },
            )
            put("couleur", a.couleur.name)
            put("couleur_secondaire", a.couleurSecondaire?.name)
        }
        writableDatabase.insertWithOnConflict("aspect", null, valeurs, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Les ordonnances en attente proposées par l'entrée en cours, dans l'ordre de leur bandeau, avec la réponse (COMMENCER ou
     * PAS_MAINTENANT), null tant qu'il est affiché. Pas de clé vers l'ordonnance, qui peut être supprimée entre-temps.
     */
    private fun creerPropositionsEntree(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS proposition_entree (position INTEGER PRIMARY KEY, ordonnance_id TEXT NOT NULL, reponse TEXT)")
    }

    /** Rapportée en pharmacie ou sortie du suivi, quand c'est ce qui a vidé la boîte ; null sinon. */
    private fun ajouterCauseVide(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE boite ADD COLUMN videe_par TEXT")
    }

    override fun lireSeuilCouverture(): SeuilCouverture =
        lireReglage(REGLAGE_SEUIL_COUVERTURE)?.let { SeuilCouverture(it.toInt()) } ?: SeuilCouverture.PAR_DEFAUT

    override fun enregistrer(seuil: SeuilCouverture) = enregistrerReglage(REGLAGE_SEUIL_COUVERTURE, seuil.jours.toString())

    override fun lireHorizonPharmacie(): HorizonPharmacie =
        lireReglage(REGLAGE_HORIZON_PHARMACIE)?.let { HorizonPharmacie(it.toInt()) } ?: HorizonPharmacie.PAR_DEFAUT

    override fun enregistrer(horizon: HorizonPharmacie) = enregistrerReglage(REGLAGE_HORIZON_PHARMACIE, horizon.jours.toString())

    override fun lireRappelsStockBas(): Boolean = lireReglage(REGLAGE_RAPPELS_STOCK_BAS)?.toBoolean() ?: true

    override fun enregistrerRappelsStockBas(actifs: Boolean) = enregistrerReglage(REGLAGE_RAPPELS_STOCK_BAS, actifs.toString())

    override fun lireBipScan(): Boolean = lireReglage(REGLAGE_BIP_SCAN)?.toBoolean() ?: false

    override fun enregistrerBipScan(actif: Boolean) = enregistrerReglage(REGLAGE_BIP_SCAN, actif.toString())

    override fun lireMemoireRappelStockBas() = MemoireRappelStockBas(
        lireReglage(MEMOIRE_LIGNES_SIGNALEES)?.split(' ')?.filter { it.isNotEmpty() }?.map(::LigneId)?.toSet() ?: emptySet(),
        lireReglage(MEMOIRE_DERNIERE_NOTIFICATION)?.let(LocalDateTime::parse),
        lireReglage(MEMOIRE_DERNIER_PASSAGE)?.let(LocalDateTime::parse),
    )

    /** Gardée dans la table des réglages, une valeur par clé ; une valeur absente efface sa clé. */
    override fun enregistrer(memoire: MemoireRappelStockBas) = enTransaction { db ->
        val valeurs = listOf(
            MEMOIRE_LIGNES_SIGNALEES to memoire.lignesSignalees.joinToString(" ") { it.valeur },
            MEMOIRE_DERNIERE_NOTIFICATION to memoire.derniereNotification?.toString(),
            MEMOIRE_DERNIER_PASSAGE to memoire.dernierPassage?.toString(),
        )
        valeurs.forEach { (cle, valeur) ->
            if (valeur == null) db.delete("reglage", "cle = ?", arrayOf(cle)) else ecrireReglage(db, cle, valeur)
        }
    }

    override fun lireRetardAVerifier(): Boolean = lireReglage(REGLAGE_RETARD_A_VERIFIER).toBoolean()

    /** Sans [apresChangement] : ni le stock bas ni les prises n'en dépendent. */
    override fun enregistrerRetardAVerifier(aVerifier: Boolean) = ecrireReglage(writableDatabase, REGLAGE_RETARD_A_VERIFIER, aVerifier.toString())

    override fun lireAlarmesReposeesLe(): LocalDateTime? = lireReglage(REGLAGE_ALARMES_REPOSEES)?.let(LocalDateTime::parse)

    override fun enregistrerAlarmesReposees(quand: LocalDateTime) = ecrireReglage(writableDatabase, REGLAGE_ALARMES_REPOSEES, quand.toString())

    private fun lireReglage(cle: String): String? =
        readableDatabase.rawQuery("SELECT valeur FROM reglage WHERE cle = ?", arrayOf(cle)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun enregistrerReglage(cle: String, valeur: String) {
        ecrireReglage(writableDatabase, cle, valeur)
        apresChangement?.invoke()
    }

    private fun ecrireReglage(db: SQLiteDatabase, cle: String, valeur: String) {
        val valeurs = ContentValues().apply {
            put("cle", cle)
            put("valeur", valeur)
        }
        db.insertWithOnConflict("reglage", null, valeurs, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** L'ordonnance remplacée par une ordonnance au renouvellement, et la ligne que reprend une ligne reprise ; null sinon. */
    private fun ajouterRemplacement(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE ordonnance ADD COLUMN remplace_id TEXT")
        db.execSQL("ALTER TABLE ligne ADD COLUMN reprend_id TEXT")
    }

    /** Jours d'une ligne « certains jours » (noms anglais, séparés par des virgules) ; dose d'une ligne « si besoin », en millièmes. */
    private fun ajouterRythmes(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE ligne ADD COLUMN jours TEXT")
        db.execSQL("ALTER TABLE ligne ADD COLUMN dose_par_prise INTEGER")
    }

    /**
     * Durée de validité (à renouveler) ou de traitement (ponctuelle, null sans durée), en jours ou en mois ;
     * date d'archivage, null si l'ordonnance n'est pas archivée. fin_validite ne se lit plus, elle reste pour mémoire.
     */
    private fun ajouterDureeEtArchivage(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE ordonnance ADD COLUMN duree_nombre INTEGER")
        db.execSQL("ALTER TABLE ordonnance ADD COLUMN duree_unite TEXT")
        db.execSQL("ALTER TABLE ordonnance ADD COLUMN archivee_le TEXT")
    }

    fun produits(): List<Produit> =
        readableDatabase.rawQuery("SELECT id, cip13, nom, conditionnement, unites_par_boite FROM produit ORDER BY rowid", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Produit(ProduitId(c.getString(0)), c.getString(1), c.getString(2), c.getString(3), if (c.isNull(4)) null else c.getInt(4)))
                }
            }
        }

    fun equivalences(): List<Equivalence> = readableDatabase.rawQuery("SELECT produit_id, ligne_id, ratio FROM equivalence ORDER BY rowid", null)
        .use { c -> buildList { while (c.moveToNext()) add(Equivalence(ProduitId(c.getString(0)), LigneId(c.getString(1)), Quantite.milliemes(c.getLong(2)))) } }

    override fun lireStock(): Stock {
        val boites = readableDatabase.rawQuery("SELECT * FROM boite ORDER BY rowid", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Boite(
                            id = BoiteId(c.texte("id")),
                            produit = ProduitId(c.texte("produit_id")),
                            ligne = LigneId(c.texte("ligne_id")),
                            unitesInitiales = Quantite.milliemes(c.getLong(c.getColumnIndexOrThrow("unites_initiales"))),
                            unitesRestantes = Quantite.milliemes(c.getLong(c.getColumnIndexOrThrow("unites_restantes"))),
                            statut = StatutBoite.valueOf(c.texte("statut")),
                            entreeLe = LocalDate.parse(c.texte("entree_le")),
                            videeLe = c.texteOuNull("videe_le")?.let(LocalDate::parse),
                            serie = c.texteOuNull("serie"),
                            lot = c.texteOuNull("lot"),
                            peremption = c.texteOuNull("peremption")?.let(LocalDate::parse),
                            videePar = c.texteOuNull("videe_par")?.let(RaisonAjustement::valueOf),
                        ),
                    )
                }
            }
        }
        return Stock(produits(), equivalences(), boites)
    }

    /** Le journal, dans l'ordre où les mouvements ont été ajoutés. */
    fun mouvements(): List<Mouvement> = lireMouvements(null, null)

    /** Une réaffectation figure dans le journal de la ligne qu'elle quitte et dans celui de la ligne où elle arrive. */
    override fun mouvements(ligne: LigneId): List<Mouvement> =
        lireMouvements("ligne_id = ? OR vers_ligne_id = ?", arrayOf(ligne.valeur, ligne.valeur))

    override fun mouvementsDeLaPrise(prise: PriseId): List<Mouvement> = lireMouvements("prise_id = ?", arrayOf(prise.valeur))

    private fun lireMouvements(selection: String?, arguments: Array<String>?): List<Mouvement> =
        readableDatabase.query("mouvement", null, selection, arguments, null, null, "rowid").use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Mouvement(
                            id = MouvementId(c.texte("id")),
                            boite = BoiteId(c.texte("boite_id")),
                            ligne = LigneId(c.texte("ligne_id")),
                            le = LocalDateTime.parse(c.texte("le")),
                            type = TypeMouvement.valueOf(c.texte("type")),
                            variation = Quantite.milliemes(c.getLong(c.getColumnIndexOrThrow("variation"))),
                            raison = c.texteOuNull("raison")?.let(RaisonAjustement::valueOf),
                            note = c.texteOuNull("note"),
                            vers = c.texteOuNull("vers_ligne_id")?.let(::LigneId),
                            prise = c.texteOuNull("prise_id")?.let(::PriseId),
                        ),
                    )
                }
            }
        }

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
        enTransaction { db -> executer(db, effets) }
        apresChangement?.invoke()
    }

    override fun terminerEntree(effets: List<Effet>) {
        enTransaction { db ->
            executer(db, effets)
            effacerEntree(db)
        }
        apresChangement?.invoke()
    }

    override fun lireEntree(): BrouillonEntree? {
        val db = readableDatabase
        val codes = db.query("code_entree", null, null, null, null, null, "position_rangee, rang").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val code = CodeBoite(c.texte("cip13"), c.texteOuNull("serie"), c.texteOuNull("lot"), c.texteOuNull("peremption")?.let(LocalDate::parse))
                    add(c.getInt(c.getColumnIndexOrThrow("position_rangee")) to (c.getInt(c.getColumnIndexOrThrow("rang")) to code))
                }
            }
        }.groupBy({ it.first }, { it.second })
        return db.query("rangee_entree", null, null, null, null, null, "position").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val rangee = rangeeEntree(c)
                    val parRang = codes[c.getInt(c.getColumnIndexOrThrow("position"))].orEmpty().toMap()
                    add(rangee.copy(codes = List(rangee.nombre) { parRang[it] }))
                }
            }
        }.takeIf { it.isNotEmpty() }?.let { rangees ->
            val propositions = db.query("proposition_entree", null, null, null, null, null, "position").use { c ->
                buildList {
                    while (c.moveToNext()) add(Proposition(OrdonnanceId(c.texte("ordonnance_id")), c.texteOuNull("reponse")?.let(Reponse::valueOf)))
                }
            }
            BrouillonEntree(rangees, propositions)
        }
    }

    private fun effacerEntree(db: SQLiteDatabase) {
        db.delete("rangee_entree", null, null)
        db.delete("code_entree", null, null)
        db.delete("proposition_entree", null, null)
    }

    override fun enregistrer(entree: BrouillonEntree) = enTransaction { db ->
        effacerEntree(db)
        // une entrée sans rangée est effacée, ses propositions avec
        if (entree.rangees.isNotEmpty()) {
            entree.propositions.forEachIndexed { i, p ->
                db.insertOrThrow(
                    "proposition_entree",
                    null,
                    ContentValues().apply {
                        put("position", i)
                        put("ordonnance_id", p.ordonnance.valeur)
                        put("reponse", p.reponse?.name)
                    },
                )
            }
        }
        entree.rangees.forEachIndexed { i, r ->
            db.insertOrThrow("rangee_entree", null, valeurs(i, r))
            r.codes.forEachIndexed { rang, code ->
                if (code == null) return@forEachIndexed
                db.insertOrThrow(
                    "code_entree",
                    null,
                    ContentValues().apply {
                        put("position_rangee", i)
                        put("rang", rang)
                        put("cip13", code.cip13)
                        put("serie", code.serie)
                        put("lot", code.lot)
                        put("peremption", code.peremption?.toString())
                    },
                )
            }
        }
    }

    private fun valeurs(position: Int, r: Rangee) = ContentValues().apply {
        val a = r.affectation
        put("position", position)
        put("produit_id", r.produit.id.valeur)
        put("cip13", r.produit.cip13)
        put("a_completer", if (r.aCompleter) 1 else 0)
        put("nom", r.produit.nom)
        put("conditionnement", r.produit.conditionnement)
        put("unites_produit", r.produit.unitesParBoite)
        put("affectation", when (a) {
            is Affectation.Memorisee -> AFFECTATION_MEMORISEE
            is Affectation.Generique -> AFFECTATION_GENERIQUE
            is Affectation.Manuelle -> AFFECTATION_MANUELLE
            is Affectation.Aucune -> AFFECTATION_AUCUNE
            is Affectation.AChoisir -> AFFECTATION_A_CHOISIR
        })
        put("ligne_id", a.ligne?.valeur)
        put("ratio", (a as? Affectation.Manuelle)?.ratio?.milliemes)
        put("prescription_probable", if ((a as? Affectation.Aucune)?.prescriptionProbable == true) 1 else 0)
        put("a_choisir", (a as? Affectation.AChoisir)?.candidates.orEmpty().joinToString(" ") { it.valeur })
        put("candidates", r.candidates.joinToString(" ") { it.valeur })
        put("nombre", r.nombre)
        put("unites_par_boite", r.unitesParBoite)
        put("entamee", if (r.entamee) 1 else 0)
        put("unites_restantes", r.unitesRestantes)
        put("remise_boite_id", r.remise?.valeur)
    }

    private fun rangeeEntree(c: Cursor): Rangee {
        fun entier(colonne: String) = c.texteOuNull(colonne)?.toInt()
        fun lignes(colonne: String) = c.texte(colonne).split(' ').filter { it.isNotEmpty() }.map(::LigneId)
        val ligne = c.texteOuNull("ligne_id")?.let(::LigneId)
        val affectation = when (c.texte("affectation")) {
            AFFECTATION_MEMORISEE -> Affectation.Memorisee(checkNotNull(ligne))
            AFFECTATION_GENERIQUE -> Affectation.Generique(checkNotNull(ligne))
            AFFECTATION_MANUELLE -> Affectation.Manuelle(checkNotNull(ligne), c.texteOuNull("ratio")?.let { Quantite.milliemes(it.toLong()) })
            AFFECTATION_AUCUNE -> Affectation.Aucune(entier("prescription_probable") == 1)
            else -> Affectation.AChoisir(lignes("a_choisir"))
        }
        return Rangee(
            produit = Produit(ProduitId(c.texte("produit_id")), c.texteOuNull("cip13"), c.texte("nom"), c.texte("conditionnement"), entier("unites_produit")),
            aCompleter = entier("a_completer") == 1,
            affectation = affectation,
            nombre = entier("nombre") ?: 0,
            unitesParBoite = entier("unites_par_boite"),
            candidates = lignes("candidates"),
            entamee = entier("entamee") == 1,
            unitesRestantes = entier("unites_restantes"),
            remise = c.texteOuNull("remise_boite_id")?.let(::BoiteId),
        )
    }

    private fun enTransaction(bloc: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            bloc(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun executer(db: SQLiteDatabase, effets: List<Effet>) {
        effets.forEach { effet ->
            when (effet) {
                is Effet.OrdonnanceCreee -> inserer(db, effet.ordonnance)
                is Effet.OrdonnanceModifiee -> modifier(db, effet.ordonnance)
                is Effet.ProduitCree -> inserer(db, effet.produit)
                is Effet.EquivalenceCreee -> inserer(db, effet.equivalence)
                is Effet.EquivalenceModifiee -> modifier(db, effet.equivalence)
                is Effet.EquivalenceSupprimee -> supprimerEquivalence(db, effet)
                is Effet.OrdonnanceDemarree -> demarrer(db, effet.ordonnance)
                is Effet.OrdonnanceSupprimee -> supprimer(db, effet.ordonnance)
                is Effet.OrdonnanceArchivee -> archiver(db, effet)
                is Effet.OrdonnanceReactivee -> changerStatut(db, effet.ordonnance, StatutOrdonnance.ACTIVE)
                is Effet.OrdonnanceRemiseEnAttente -> changerStatut(db, effet.ordonnance, StatutOrdonnance.EN_ATTENTE)
                is Effet.GesteEnregistre -> enregistrer(db, effet.geste)
                is Effet.GesteOublie -> db.delete("geste", "ordonnance_id = ?", arrayOf(effet.ordonnance.valeur))
                is Effet.EquivalencesRecopiees -> recopier(db, effet)
                // les contenants n'existent pas encore : aucune cible à reporter
                is Effet.CiblesAReporter -> Unit
                // la régénération suit l'écriture, par apresChangement (ADR 0011)
                Effet.PrisesARecalculer -> Unit
                is Effet.PriseCreee -> inserer(db, effet.prise.id, valeurs(effet.prise), effet.prise.prescriptions)
                is Effet.PriseModifiee -> modifier(db, effet.prise.id, valeurs(effet.prise), effet.prise.prescriptions)
                is Effet.PriseDeclareeCreee -> inserer(db, effet.prise.id, valeurs(effet.prise), listOf(prescription(effet.prise)))
                is Effet.PriseDeclareeModifiee -> modifier(db, effet.prise.id, valeurs(effet.prise), listOf(prescription(effet.prise)))
                is Effet.PriseSupprimee -> db.delete("prise", "id = ?", arrayOf(effet.prise.valeur))
                is Effet.PrisesGenerees -> ecrireReglage(db, REGLAGE_DERNIERE_GENERATION, effet.le.toString())
                is Effet.PrisesAAnnoncer -> ecrireReglage(db, REGLAGE_PRISES_A_ANNONCER, effet.nombre.toString())
                is Effet.BoiteEntree -> inserer(db, effet.boite)
                is Effet.BoiteModifiee -> modifier(db, effet.boite)
                is Effet.MouvementAjoute -> inserer(db, effet.mouvement)
                is Effet.MouvementEfface -> effacer(db, effet.mouvement)
            }
        }
    }

    private fun inserer(db: SQLiteDatabase, o: Ordonnance) {
        db.insertOrThrow("ordonnance", null, valeurs(o).apply { put("id", o.id.valeur) })
        o.lignes.forEachIndexed { position, l -> db.insertOrThrow("ligne", null, valeurs(o.id, position, l)) }
    }

    /**
     * Modification en place : l'en-tête et les lignes existantes sont mis à jour, les lignes ajoutées sont créées.
     * Aucune ligne n'est supprimée : l'historique des prises et les équivalences pointent vers elles.
     */
    private fun modifier(db: SQLiteDatabase, o: Ordonnance) {
        check(db.update("ordonnance", valeurs(o), "id = ?", arrayOf(o.id.valeur)) == 1) { "Ordonnance inconnue : ${o.id.valeur}" }
        o.lignes.forEachIndexed { position, l ->
            val valeurs = valeurs(o.id, position, l)
            if (db.update("ligne", valeurs, "id = ?", arrayOf(l.id.valeur)) == 0) db.insertOrThrow("ligne", null, valeurs)
        }
    }

    private fun valeurs(o: Ordonnance) = ContentValues().apply {
        put("date", o.date.toString())
        put("prescripteur", o.prescripteur)
        val duree = when (val n = o.nature) {
            is Nature.ARenouveler -> n.validite.also { put("nature", NATURE_A_RENOUVELER) }
            is Nature.Ponctuelle -> n.duree.also { put("nature", NATURE_PONCTUELLE) }
        }
        put("duree_nombre", duree?.nombre)
        put("duree_unite", duree?.unite?.name)
        put("fin_validite", o.finDeValidite?.toString())
        put("statut", o.statut.name)
        put("archivee_le", o.archiveeLe?.toString())
        put("remplace_id", o.remplace?.valeur)
    }

    /** Toutes les colonnes d'une ligne : celles d'un rythme qu'elle n'a pas sont remises à null. */
    private fun valeurs(ordonnance: OrdonnanceId, position: Int, l: LigneOrdonnance) = ContentValues().apply {
        put("id", l.id.valeur)
        put("ordonnance_id", ordonnance.valeur)
        put("position", position)
        put("libelle", l.libelle)
        put("unite", l.unite.name)
        put(
            "rattachement_type",
            when (l.rattachement) {
                is Rattachement.Specialite -> RATTACHEMENT_CIS
                is Rattachement.GroupeGenerique -> RATTACHEMENT_GROUPE
                is Rattachement.DenominationCommune -> RATTACHEMENT_DENOMINATION_COMMUNE
                null -> null
            },
        )
        put("rattachement_code", l.rattachement?.code)
        COLONNES_DOSE.forEach { (moment, colonne) -> put(colonne, l.posologie.dose(moment).milliemes) }
        putNull("jours")
        putNull("dose_par_prise")
        putNull("delai_heures")
        when (val r = l.rythme) {
            Rythme.TousLesJours -> put("rythme", RYTHME_TOUS_LES_JOURS)
            is Rythme.CertainsJours -> {
                put("rythme", RYTHME_CERTAINS_JOURS)
                put("jours", r.jours.sorted().joinToString(",") { it.name })
            }
            is Rythme.SiBesoin -> {
                put("rythme", RYTHME_SI_BESOIN)
                put("dose_par_prise", r.parPrise.milliemes)
                put("delai_heures", r.delai?.heures)
            }
        }
        put("retiree_le", l.retireeLe?.toString())
        put("reprend_id", l.reprend?.valeur)
        put("seuil_min_valeur", l.seuilMinimum?.valeur)
        put("seuil_min_unite", l.seuilMinimum?.unite?.name)
    }

    private fun demarrer(db: SQLiteDatabase, id: OrdonnanceId) {
        val valeurs = ContentValues().apply { put("statut", StatutOrdonnance.ACTIVE.name) }
        check(db.update("ordonnance", valeurs, "id = ?", arrayOf(id.valeur)) == 1) { "Ordonnance inconnue : ${id.valeur}" }
    }

    /**
     * Une ordonnance en attente n'a ni prises ni historique : elle part avec ses lignes et leurs équivalences.
     * Les produits copiés au scan restent, un produit ne change plus une fois connu (ADR 0005).
     */
    private fun supprimer(db: SQLiteDatabase, id: OrdonnanceId) {
        val ordonnance = arrayOf(id.valeur)
        db.delete("equivalence", "ligne_id IN (SELECT id FROM ligne WHERE ordonnance_id = ?)", ordonnance)
        db.delete("ligne", "ordonnance_id = ?", ordonnance)
        check(db.delete("ordonnance", "id = ?", ordonnance) == 1) { "Ordonnance inconnue : ${id.valeur}" }
    }

    /** Active ou en attente, l'ordonnance n'a plus de date d'archivage. */
    private fun changerStatut(db: SQLiteDatabase, id: OrdonnanceId, statut: StatutOrdonnance) {
        val valeurs = ContentValues().apply {
            put("statut", statut.name)
            putNull("archivee_le")
        }
        check(db.update("ordonnance", valeurs, "id = ?", arrayOf(id.valeur)) == 1) { "Ordonnance inconnue : ${id.valeur}" }
    }

    /** Remplace le geste précédent de l'ordonnance ; ceux de plus de 24 h avant celui-ci ne servent plus. */
    private fun enregistrer(db: SQLiteDatabase, g: GesteOrdonnance) {
        db.delete("geste", "ordonnance_id = ? OR le < ?", arrayOf(g.ordonnance.valeur, LocalDateTime(g.le.date.minus(DatePeriod(days = 1)), g.le.time).toString()))
        db.insertOrThrow(
            "geste",
            null,
            ContentValues().apply {
                put("ordonnance_id", g.ordonnance.valeur)
                put("type", g.type.name)
                put("le", g.le.toString())
                put("remplacee_id", g.remplacee?.valeur)
            },
        )
        g.deplacements.forEachIndexed { position, d ->
            db.insertOrThrow(
                "deplacement",
                null,
                ContentValues().apply {
                    put("ordonnance_id", g.ordonnance.valeur)
                    put("position", position)
                    put("boite_id", d.boite.valeur)
                    put("de_ligne_id", d.de.valeur)
                    put("vers_ligne_id", d.vers.valeur)
                },
            )
        }
    }

    override fun gestes(): List<GesteOrdonnance> {
        val db = readableDatabase
        val deplacements = db.rawQuery("SELECT * FROM deplacement ORDER BY ordonnance_id, position", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(c.texte("ordonnance_id") to Deplacement(BoiteId(c.texte("boite_id")), LigneId(c.texte("de_ligne_id")), LigneId(c.texte("vers_ligne_id"))))
                }
            }
        }.groupBy({ it.first }, { it.second })
        // une prise réglée (prise ou non prise) ou « si besoin » notée sur une ligne de l'ordonnance démarrée
        val notees = """
            EXISTS (SELECT 1 FROM prescription_prise pp JOIN prise p ON p.id = pp.prise_id JOIN ligne l ON l.id = pp.ligne_id
            WHERE l.ordonnance_id = g.ordonnance_id AND (pp.etat IS NOT NULL OR p.nature = '$NATURE_PRISE_DECLAREE'))
        """.trimIndent()
        return db.rawQuery("SELECT g.*, $notees AS notees FROM geste g ORDER BY g.le", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val type = TypeGeste.valueOf(c.texte("type"))
                    val ordonnance = c.texte("ordonnance_id")
                    add(
                        GesteOrdonnance(
                            type = type,
                            ordonnance = OrdonnanceId(ordonnance),
                            le = LocalDateTime.parse(c.texte("le")),
                            remplacee = c.texteOuNull("remplacee_id")?.let(::OrdonnanceId),
                            deplacements = deplacements[ordonnance].orEmpty(),
                            prisesNotees = type == TypeGeste.DEMARRAGE && c.getInt(c.getColumnIndexOrThrow("notees")) == 1,
                        ),
                    )
                }
            }
        }
    }

    private fun archiver(db: SQLiteDatabase, a: Effet.OrdonnanceArchivee) {
        val valeurs = ContentValues().apply {
            put("statut", StatutOrdonnance.ARCHIVEE.name)
            put("archivee_le", a.archiveeLe.toString())
        }
        check(db.update("ordonnance", valeurs, "id = ?", arrayOf(a.ordonnance.valeur)) == 1) { "Ordonnance inconnue : ${a.ordonnance.valeur}" }
    }

    /** Les équivalences de la ligne reprise gardent leur ratio ; une équivalence déjà sur la nouvelle ligne n'est pas remplacée. */
    private fun recopier(db: SQLiteDatabase, e: Effet.EquivalencesRecopiees) {
        db.execSQL(
            "INSERT OR IGNORE INTO equivalence (produit_id, ligne_id, ratio) SELECT produit_id, ?, ratio FROM equivalence WHERE ligne_id = ? ORDER BY rowid",
            arrayOf(e.vers.valeur, e.de.valeur),
        )
    }

    /** Un produit déjà connu, par son identifiant ou son CIP13, garde sa première copie (ADR 0005). */
    private fun inserer(db: SQLiteDatabase, p: Produit) {
        val valeurs = ContentValues().apply {
            put("id", p.id.valeur)
            put("cip13", p.cip13)
            put("nom", p.nom)
            put("conditionnement", p.conditionnement)
            put("unites_par_boite", p.unitesParBoite)
        }
        db.insertWithOnConflict("produit", null, valeurs, SQLiteDatabase.CONFLICT_IGNORE)
    }

    /** Une équivalence déjà mémorisée entre ce produit et cette ligne n'est pas recréée. */
    private fun inserer(db: SQLiteDatabase, e: Equivalence) {
        val valeurs = ContentValues().apply {
            put("produit_id", e.produit.valeur)
            put("ligne_id", e.ligne.valeur)
            put("ratio", e.ratio.milliemes)
        }
        db.insertWithOnConflict("equivalence", null, valeurs, SQLiteDatabase.CONFLICT_IGNORE)
    }

    private fun modifier(db: SQLiteDatabase, e: Equivalence) {
        val valeurs = ContentValues().apply { put("ratio", e.ratio.milliemes) }
        check(db.update("equivalence", valeurs, "produit_id = ? AND ligne_id = ?", arrayOf(e.produit.valeur, e.ligne.valeur)) == 1) {
            "Équivalence inconnue : ${e.produit.valeur} / ${e.ligne.valeur}"
        }
    }

    private fun supprimerEquivalence(db: SQLiteDatabase, e: Effet.EquivalenceSupprimee) {
        check(db.delete("equivalence", "produit_id = ? AND ligne_id = ?", arrayOf(e.produit.valeur, e.ligne.valeur)) == 1) {
            "Équivalence inconnue : ${e.produit.valeur} / ${e.ligne.valeur}"
        }
    }

    private fun inserer(db: SQLiteDatabase, b: Boite) {
        val valeurs = ContentValues().apply {
            put("id", b.id.valeur)
            put("produit_id", b.produit.valeur)
            put("ligne_id", b.ligne.valeur)
            put("unites_initiales", b.unitesInitiales.milliemes)
            put("unites_restantes", b.unitesRestantes.milliemes)
            put("statut", b.statut.name)
            put("entree_le", b.entreeLe.toString())
            put("videe_le", b.videeLe?.toString())
            put("serie", b.serie)
            put("lot", b.lot)
            put("peremption", b.peremption?.toString())
            put("videe_par", b.videePar?.name)
        }
        db.insertOrThrow("boite", null, valeurs)
    }

    /** Seuls la ligne, les unités restantes, le statut, la date où elle s'est vidée et sa cause changent ; le reste d'une boîte ne bouge plus. */
    private fun modifier(db: SQLiteDatabase, b: Boite) {
        val valeurs = ContentValues().apply {
            put("ligne_id", b.ligne.valeur)
            put("unites_restantes", b.unitesRestantes.milliemes)
            put("statut", b.statut.name)
            put("videe_le", b.videeLe?.toString())
            put("videe_par", b.videePar?.name)
        }
        check(db.update("boite", valeurs, "id = ?", arrayOf(b.id.valeur)) == 1) { "Boîte inconnue : ${b.id.valeur}" }
    }

    /** Seule exception au journal jamais réécrit : « Annuler » juste après un ajustement. */
    private fun effacer(db: SQLiteDatabase, id: MouvementId) {
        check(db.delete("mouvement", "id = ?", arrayOf(id.valeur)) == 1) { "Mouvement inconnu : ${id.valeur}" }
    }

    /** Le journal ne se réécrit jamais : un mouvement s'ajoute. */
    private fun inserer(db: SQLiteDatabase, m: Mouvement) {
        val valeurs = ContentValues().apply {
            put("id", m.id.valeur)
            put("boite_id", m.boite.valeur)
            put("ligne_id", m.ligne.valeur)
            put("le", m.le.toString())
            put("type", m.type.name)
            put("variation", m.variation.milliemes)
            put("raison", m.raison?.name)
            put("note", m.note)
            put("vers_ligne_id", m.vers?.valeur)
            put("prise_id", m.prise?.valeur)
        }
        db.insertOrThrow("mouvement", null, valeurs)
    }

    private fun ordonnance(c: Cursor, lignes: List<LigneOrdonnance>) = Ordonnance(
        id = OrdonnanceId(c.texte("id")),
        date = LocalDate.parse(c.texte("date")),
        prescripteur = c.texte("prescripteur"),
        nature = when (val n = c.texte("nature")) {
            NATURE_A_RENOUVELER -> Nature.ARenouveler(checkNotNull(duree(c)) { "Ordonnance à renouveler sans durée de validité" })
            NATURE_PONCTUELLE -> Nature.Ponctuelle(duree(c))
            else -> error("Nature inconnue : $n")
        },
        statut = StatutOrdonnance.valueOf(c.texte("statut")),
        lignes = lignes,
        archiveeLe = c.texteOuNull("archivee_le")?.let(LocalDate::parse),
        remplace = c.texteOuNull("remplace_id")?.let(::OrdonnanceId),
    )

    private fun duree(c: Cursor): Duree? = c.texteOuNull("duree_nombre")?.let { Duree(it.toInt(), UniteDuree.valueOf(c.texte("duree_unite"))) }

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
            RYTHME_CERTAINS_JOURS -> Rythme.CertainsJours(c.texte("jours").split(",").map(DayOfWeek::valueOf).toSet())
            RYTHME_SI_BESOIN -> Rythme.SiBesoin(
                parPrise = Quantite.milliemes(c.getLong(c.getColumnIndexOrThrow("dose_par_prise"))),
                delai = c.texteOuNull("delai_heures")?.let { DelaiEntrePrises(it.toInt()) },
            )
            else -> error("Rythme inconnu : $r")
        },
        rattachement = c.texteOuNull("rattachement_code")?.let { code ->
            when (val type = c.texte("rattachement_type")) {
                RATTACHEMENT_CIS -> Rattachement.Specialite(code)
                RATTACHEMENT_GROUPE -> Rattachement.GroupeGenerique(code)
                RATTACHEMENT_DENOMINATION_COMMUNE -> Rattachement.DenominationCommune(code)
                else -> error("Rattachement inconnu : $type")
            }
        },
        retireeLe = c.texteOuNull("retiree_le")?.let(LocalDate::parse),
        reprend = c.texteOuNull("reprend_id")?.let(::LigneId),
        seuilMinimum = c.texteOuNull("seuil_min_valeur")?.let { SeuilMinimum(it.toInt(), UniteSeuil.valueOf(c.texte("seuil_min_unite"))) },
    )

    private fun Cursor.texte(colonne: String): String = getString(getColumnIndexOrThrow(colonne))
    private fun Cursor.texteOuNull(colonne: String): String? =
        getColumnIndexOrThrow(colonne).let { if (isNull(it)) null else getString(it) }

    companion object {
        @Volatile private var partagee: BaseUtilisateur? = null

        /** Une seule base ouverte pour toute l'appli : l'activité et les écrans écrivent dans la même connexion. */
        fun de(context: Context): BaseUtilisateur =
            partagee ?: synchronized(this) { partagee ?: BaseUtilisateur(context.applicationContext).also { partagee = it } }

        private const val VERSION = 25
        private const val NATURE_PRISE_PLANIFIEE = "PLANIFIEE"
        private const val NATURE_PRISE_DECLAREE = "DECLAREE"
        private const val REGLAGE_DERNIERE_GENERATION = "prises_derniere_generation"
        private const val REGLAGE_PRISES_A_ANNONCER = "prises_a_annoncer"
        private const val ASPECT_SPECIALITE = "SPECIALITE"
        private const val ASPECT_PRODUIT = "PRODUIT"
        private const val AFFECTATION_MEMORISEE = "MEMORISEE"
        private const val AFFECTATION_GENERIQUE = "GENERIQUE"
        private const val AFFECTATION_MANUELLE = "MANUELLE"
        private const val AFFECTATION_AUCUNE = "AUCUNE"
        private const val AFFECTATION_A_CHOISIR = "A_CHOISIR"
        private const val REGLAGE_SEUIL_COUVERTURE = "seuil_couverture"
        private const val REGLAGE_HORIZON_PHARMACIE = "horizon_pharmacie"
        private const val REGLAGE_RAPPELS_STOCK_BAS = "rappels_stock_bas"
        private const val REGLAGE_BIP_SCAN = "bip_scan"
        private const val REGLAGE_RETARD_A_VERIFIER = "retard_alarme_a_verifier"
        private const val REGLAGE_ALARMES_REPOSEES = "alarmes_reposees_au_demarrage"
        private const val REGLAGE_JOURS_ALTERNATIFS = "heures_alternatives_jours"
        private const val JEU_HABITUELLES = "HABITUELLES"
        private const val JEU_ALTERNATIVES = "ALTERNATIVES"
        private const val MEMOIRE_LIGNES_SIGNALEES = "rappel_stock_bas_lignes"
        private const val MEMOIRE_DERNIERE_NOTIFICATION = "rappel_stock_bas_notification"
        private const val MEMOIRE_DERNIER_PASSAGE = "rappel_stock_bas_passage"
        private const val NATURE_A_RENOUVELER = "A_RENOUVELER"
        private const val NATURE_PONCTUELLE = "PONCTUELLE"
        private const val RYTHME_TOUS_LES_JOURS = "TOUS_LES_JOURS"
        private const val RYTHME_CERTAINS_JOURS = "CERTAINS_JOURS"
        private const val RYTHME_SI_BESOIN = "SI_BESOIN"
        private const val RATTACHEMENT_CIS = "CIS"
        private const val RATTACHEMENT_GROUPE = "GROUPE"
        private const val RATTACHEMENT_DENOMINATION_COMMUNE = "DENOMINATION_COMMUNE"
        private val COLONNES_DOSE = listOf(
            Moment.MATIN to "dose_matin",
            Moment.MIDI to "dose_midi",
            Moment.SOIR to "dose_soir",
            Moment.COUCHER to "dose_coucher",
        )
    }
}
