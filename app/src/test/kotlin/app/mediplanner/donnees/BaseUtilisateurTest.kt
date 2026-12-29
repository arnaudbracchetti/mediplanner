package app.mediplanner.donnees

import app.mediplanner.core.Affectation
import app.mediplanner.core.Aspect
import app.mediplanner.core.Aspects
import app.mediplanner.core.CleAspect
import app.mediplanner.core.CorrectionAspect
import app.mediplanner.core.Forme
import app.mediplanner.core.Pictogramme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Teinte
import app.mediplanner.core.BoiteId
import app.mediplanner.core.BrouillonEntree
import app.mediplanner.core.CodeBoite
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.Effet
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.Proposition
import app.mediplanner.core.Reponse
import app.mediplanner.core.MouvementId
import app.mediplanner.core.Stock
import app.mediplanner.core.apresGeste
import app.mediplanner.core.queDeviennentCesBoites
import kotlinx.datetime.LocalDateTime
import app.mediplanner.core.BrouillonModification
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.BrouillonRenouvellement
import app.mediplanner.core.Demarrage
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Rattachement
import app.mediplanner.core.Specialite
import app.mediplanner.core.Equivalence
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.RaisonAjustement
import app.mediplanner.core.ReglementBoite
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Nature
import app.mediplanner.core.Duree
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.core.MemoireRappelStockBas
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import app.mediplanner.core.PrescriptionDePrise
import app.mediplanner.core.ResultatPrises
import app.mediplanner.core.Prises
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.BrouillonPriseDeclaree
import app.mediplanner.core.BrouillonDernieresPrises
import app.mediplanner.core.PriseId
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutPrise
import app.mediplanner.core.TypeMouvement
import org.robolectric.RuntimeEnvironment
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val PRODUIT_SPASFON = Produit("3400930000045", "Spasfon 80 mg", "plaquette(s) de 30 comprimé(s)", 30)

/** La base utilisateur relit ce qu'elle a enregistré, y compris une base créée par une version précédente. */
@RunWith(RobolectricTestRunner::class)
class BaseUtilisateurTest {
    private val context = RuntimeEnvironment.getApplication()

    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = BoiteId("b${++n}")
        override fun mouvement() = MouvementId("m${++n}")
        override fun produit() = ProduitId("hors-base")
    }

    @Test
    fun `une ligne relue garde son unité de ligne et ses quarts`() {
        val kardegic = BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET).plus(Moment.MATIN).plus(Moment.SOIR)
        val ramipril = BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.SOIR, Quantite.parse("0,75"))
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13))
            .avecPrescripteur("Dr Martin")
            .avecDuree(12)
            .ajouterLigne(kardegic)
            .ajouterLigne(ramipril)
        val resultat = Ordonnances(emptyList()).creer(brouillon, ids)
        val base = BaseUtilisateur(context, nom = null)

        base.executer(resultat.effets)

        assertEquals(resultat.ordonnances, base.lire())
    }

    @Test
    fun `une ligne rattachée à une dénomination commune, à un groupe ou à une spécialité relit son rattachement`() {
        val paracetamol = BrouillonLigne.depuis(DenominationCommune("paracetamol 1000 mg / comprime", "Paracétamol 1 g", UniteLigne.COMPRIME))
        val ramipril = BrouillonLigne.depuis(GroupeGenerique("1110", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable"))
        val doliprane = BrouillonLigne.depuis(Specialite("60234100", "DOLIPRANE 1000 mg, comprimé"))
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13))
            .avecPrescripteur("Dr Martin")
            .avecDuree(12)
            .ajouterLigne(paracetamol.plus(Moment.MATIN))
            .ajouterLigne(ramipril.plus(Moment.SOIR))
            .ajouterLigne(doliprane.plus(Moment.MIDI))
        val resultat = Ordonnances(emptyList()).creer(brouillon, ids)
        val base = BaseUtilisateur(context, nom = null)

        base.executer(resultat.effets)

        assertEquals(
            listOf(
                Rattachement.DenominationCommune("paracetamol 1000 mg / comprime"),
                Rattachement.GroupeGenerique("1110"),
                Rattachement.Specialite("60234100"),
            ),
            base.lire().liste.single().lignes.map { it.rattachement },
        )
    }

    @Test
    fun `une ordonnance modifiée se relit en place, avec sa ligne retirée et sa ligne ajoutée, sans perdre les équivalences`() {
        val ramipril = BrouillonLigne("Ramipril 5 mg", produitScanne = produit).plus(Moment.SOIR)
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13))
            .avecPrescripteur("Dr Martin")
            .avecDuree(12)
            .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
            .ajouterLigne(ramipril)
        val creee = Ordonnances(emptyList()).creer(brouillon, ids)
        val base = BaseUtilisateur(context, nom = null)
        base.executer(creee.effets)
        val o = creee.ordonnances.liste.single()
        val modification = BrouillonModification.de(o)
            .avecEnTete { it.ponctuelle().avecDuree(null).avecPrescripteur("Dr Durand") }
            .modifierLigne(0, BrouillonLigne.depuisLigne(o.lignes[0]).plus(Moment.MATIN).avecLibelle("Levothyrox 75 µg"))
            .retirerLigne(1)
            .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET).plus(Moment.MIDI).plus(Moment.MIDI))
        val modifiee = creee.ordonnances.modifier(modification, LocalDate(2026, 12, 20), ids)

        base.executer(modifiee.effets)

        assertEquals(modifiee.ordonnances, base.lire())
        assertEquals(listOf(o.lignes[1].id), base.equivalences().map { it.ligne })
    }

    @Test
    fun `une base de la version 1 s'ouvre sans perdre ses lignes`() {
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
    }

    @Test
    fun `une ordonnance saisie avec une date de fin de validité garde ce dernier jour, en durée de jours`() {
        val nom = "utilisateur-v3.db"
        context.deleteDatabase(nom)
        context.openOrCreateDatabase(nom, 0, null).use { db ->
            db.execSQL("CREATE TABLE ordonnance (id TEXT PRIMARY KEY, date TEXT NOT NULL, prescripteur TEXT NOT NULL, nature TEXT NOT NULL, fin_validite TEXT, statut TEXT NOT NULL)")
            db.execSQL(
                "CREATE TABLE ligne (id TEXT PRIMARY KEY, ordonnance_id TEXT NOT NULL REFERENCES ordonnance(id), position INTEGER NOT NULL, " +
                    "libelle TEXT NOT NULL, unite TEXT NOT NULL, rattachement_type TEXT, rattachement_code TEXT, dose_matin INTEGER NOT NULL, " +
                    "dose_midi INTEGER NOT NULL, dose_soir INTEGER NOT NULL, dose_coucher INTEGER NOT NULL, rythme TEXT NOT NULL, retiree_le TEXT, " +
                    "heure_matin TEXT, heure_midi TEXT, heure_soir TEXT, heure_coucher TEXT)",
            )
            db.execSQL("INSERT INTO ordonnance VALUES ('o1', '2026-12-13', 'Dr Martin', 'A_RENOUVELER', '2027-03-12', 'ACTIVE')")
            db.execSQL("INSERT INTO ligne VALUES ('l1', 'o1', 0, 'Levothyrox 75', 'COMPRIME', NULL, NULL, 1000, 0, 0, 0, 'TOUS_LES_JOURS', NULL, NULL, NULL, NULL, NULL)")
            db.version = 3
        }

        val o = BaseUtilisateur(context, nom).lire().liste.single()

        assertEquals(Nature.ARenouveler(Duree(90, UniteDuree.JOURS)), o.nature)
        assertEquals(LocalDate(2027, 3, 12), o.finDeValidite)
    }

    private val produit = Produit("3400930000038", "Ramipril biogaran 5 mg", "plaquette(s) PVC aluminium de 90 comprimé(s)", 90)

    private fun brouillonScanne(vararg libelles: String) = libelles.fold(
        BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(12),
    ) { b, libelle -> b.ajouterLigne(BrouillonLigne(libelle, produitScanne = produit).plus(Moment.SOIR)) }

    @Test
    fun `le produit scanné est enregistré une seule fois, avec une équivalence de ratio 1 par ligne`() {
        val base = BaseUtilisateur(context, nom = null)
        val premiere = Ordonnances(emptyList()).creer(brouillonScanne("Triatec 5 mg"), ids)
        base.executer(premiere.effets)
        val seconde = premiere.ordonnances.creer(brouillonScanne("Ramipril 5 mg"), ids)
        base.executer(seconde.effets)

        assertEquals(listOf(produit), base.produits())
        val lignes = seconde.ordonnances.liste.flatMap { it.lignes }.map { it.id }
        assertEquals(lignes.map { Equivalence(produit.id, it, Quantite.unites(1)) }, base.equivalences())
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

    @Test
    fun `une ordonnance ponctuelle relue garde sa durée, puis son archivage et sa date`() {
        val sept = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Durand").ponctuelle().avecDuree(7)
            .ajouterLigne(BrouillonLigne.libre("Amoxicilline 1 g").plus(Moment.MATIN).plus(Moment.MATIN))
        val base = BaseUtilisateur(context, nom = null)
        val premiere = Ordonnances(emptyList()).creer(sept, ids)
        base.executer(premiere.effets)
        val seconde = premiere.ordonnances.creer(sept.avecDuree(null), ids)
        base.executer(seconde.effets)
        assertEquals(seconde.ordonnances, base.lire())

        val archivees = seconde.ordonnances.archiverEnFinDeDuree(LocalDate(2026, 12, 20))
        base.executer(archivees.effets)

        assertEquals(archivees.ordonnances, base.lire())
    }

    @Test
    fun `à l'ouverture, une ordonnance ponctuelle dont la durée est écoulée est relue archivée`() {
        val sept = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Durand").ponctuelle().avecDuree(7)
            .ajouterLigne(BrouillonLigne.libre("Amoxicilline 1 g").plus(Moment.MATIN).plus(Moment.MATIN))
        val base = BaseUtilisateur(context, nom = null)
        base.executer(Ordonnances(emptyList()).creer(sept, ids).effets)

        assertEquals(StatutOrdonnance.ACTIVE, base.lireAJour(LocalDateTime(2026, 12, 19, 9, 0)).liste.single().statut)
        val ouverte = base.lireAJour(LocalDateTime(2026, 12, 20, 9, 0))

        assertEquals(LocalDate(2026, 12, 20), ouverte.liste.single().archiveeLe)
        assertEquals(ouverte, base.lire())
    }

    private fun brouillonRythmes() = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
        .ajouterLigne(
            BrouillonLigne.libre("Méthotrexate 2,5 mg").plus(Moment.MATIN).avecRythme(ChoixRythme.CERTAINS_JOURS)
                .basculerJour(DayOfWeek.MONDAY).basculerJour(DayOfWeek.THURSDAY),
        )
        .ajouterLigne(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.parse("1,5")))
        .ajouterLigne(
            BrouillonLigne.libre("Spasfon").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusDelai().plusDelai().avecSeuilMinimum(2).avecUniteSeuil(UniteSeuil.BOITES),
        )

    @Test
    fun `une ligne relue garde son rythme, ses jours, sa dose par prise, son délai entre deux prises et son seuil minimum`() {
        val resultat = Ordonnances(emptyList()).creer(brouillonRythmes(), ids)
        val base = BaseUtilisateur(context, nom = null)

        base.executer(resultat.effets)

        assertEquals(resultat.ordonnances, base.lire())
    }

    @Test
    fun `une base de la version 4 reçoit les rythmes sans perdre ses lignes`() {
        val nom = "utilisateur-v4.db"
        context.deleteDatabase(nom)
        val ancienne = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)),
            ids,
        )
        BaseUtilisateur(context, nom).use { v4 ->
            v4.executer(ancienne.effets)
            v4.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN jours")
            v4.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN dose_par_prise")
            v4.writableDatabase.execSQL("ALTER TABLE ordonnance DROP COLUMN remplace_id")
            v4.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN reprend_id")
            v4.writableDatabase.execSQL("DROP TABLE mouvement")
            v4.writableDatabase.execSQL("DROP TABLE boite")
            v4.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_valeur")
            v4.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_unite")
            v4.writableDatabase.execSQL("DROP TABLE reglage")
            v4.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v4.writableDatabase.version = 4
        }
        val base = BaseUtilisateur(context, nom)
        val nouvelle = ancienne.ordonnances.creer(brouillonRythmes(), ids)

        base.executer(nouvelle.effets)

        assertEquals(nouvelle.ordonnances, base.lire())
    }

    @Test
    fun `un renouvellement se relit avec ses liens, et l'équivalence créée au scan suit la ligne reprise avec son ratio`() {
        val creee = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
                .ajouterLigne(BrouillonLigne("Ramipril 5 mg", produitScanne = produit).plus(Moment.SOIR)),
            ids,
        )
        val base = BaseUtilisateur(context, nom = null)
        base.executer(creee.effets)
        val martin = creee.ordonnances.liste.single()
        val renouvellement = BrouillonRenouvellement.de(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3),
            martin,
        ).modifierLigne(1, BrouillonLigne.depuisLigne(martin.lignes[1]).plus(Moment.SOIR))
        val renouvelee = creee.ordonnances.renouveler(renouvellement, Demarrage.DES_MAINTENANT, LocalDate(2026, 12, 20), ids)

        base.executer(renouvelee.effets)

        assertEquals(renouvelee.ordonnances, base.lire())
        val reprise = renouvelee.ordonnances.liste.last().lignes[1]
        assertEquals(
            listOf(
                Equivalence(produit.id, martin.lignes[1].id, Quantite.unites(1)),
                Equivalence(produit.id, reprise.id, Quantite.unites(1)),
            ),
            base.equivalences(),
        )
    }

    @Test
    fun `une ordonnance en attente se relit, puis démarre en héritant des équivalences, même d'une ligne retirée entre-temps`() {
        val creee = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne("Ramipril 5 mg", produitScanne = produit).plus(Moment.SOIR)),
            ids,
        )
        val base = BaseUtilisateur(context, nom = null)
        base.executer(creee.effets)
        val martin = creee.ordonnances.liste.single()
        val enAttente = creee.ordonnances.renouveler(
            BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3), martin),
            Demarrage.PLUS_TARD,
            LocalDate(2026, 12, 14),
            ids,
        )
        base.executer(enAttente.effets)
        assertEquals(enAttente.ordonnances, base.lire())

        val retrait = enAttente.ordonnances.modifier(
            BrouillonModification.de(martin).ajouterLigne(BrouillonLigne.libre("Doliprane").plus(Moment.MATIN)).retirerLigne(0),
            LocalDate(2026, 12, 15),
            ids,
        )
        base.executer(retrait.effets)
        val nouvelle = enAttente.ordonnances.liste.last()
        val demarree = retrait.ordonnances.demarrer(nouvelle.id, LocalDate(2026, 12, 18))
        base.executer(demarree.effets)

        assertEquals(demarree.ordonnances, base.lire())
        assertEquals(
            listOf(
                Equivalence(produit.id, martin.lignes[0].id, Quantite.unites(1)),
                Equivalence(produit.id, nouvelle.lignes[0].id, Quantite.unites(1)),
            ),
            base.equivalences(),
        )
    }

    @Test
    fun `une ponctuelle en attente démarrée se relit sans lien, et l'ancienne reste active`() {
        val creee = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)),
            ids,
        )
        val base = BaseUtilisateur(context, nom = null)
        base.executer(creee.effets)
        val martin = creee.ordonnances.liste.single()
        val enAttente = creee.ordonnances.renouveler(
            BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3), martin),
            Demarrage.PLUS_TARD,
            LocalDate(2026, 12, 14),
            ids,
        )
        base.executer(enAttente.effets)
        val nouvelle = enAttente.ordonnances.liste.last()
        val ponctuelle = enAttente.ordonnances.modifier(
            BrouillonModification.de(nouvelle, enAttente.ordonnances).avecEnTete { it.ponctuelle() },
            LocalDate(2026, 12, 15),
            ids,
        )
        base.executer(ponctuelle.effets)
        assertEquals(ponctuelle.ordonnances, base.lire())

        val demarree = ponctuelle.ordonnances.demarrer(nouvelle.id, LocalDate(2026, 12, 18))
        base.executer(demarree.effets)

        assertEquals(demarree.ordonnances, base.lire())
        assertEquals(StatutOrdonnance.ACTIVE, base.lire().ordonnance(martin.id)!!.statut)
    }

    @Test
    fun `supprimer une ordonnance en attente efface ses lignes et leurs équivalences, et garde l'ancienne`() {
        val creee = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)),
            ids,
        )
        val base = BaseUtilisateur(context, nom = null)
        base.executer(creee.effets)
        val martin = creee.ordonnances.liste.single()
        val renouvellement = BrouillonRenouvellement.de(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3),
            martin,
        ).ajouterLigne(BrouillonLigne("Ramipril 5 mg", produitScanne = produit).plus(Moment.SOIR))
        val enAttente = creee.ordonnances.renouveler(renouvellement, Demarrage.PLUS_TARD, LocalDate(2026, 12, 14), ids)
        base.executer(enAttente.effets)
        assertEquals(1, base.equivalences().size)

        val supprimee = enAttente.ordonnances.supprimer(enAttente.ordonnances.liste.last().id)
        base.executer(supprimee.effets)

        assertEquals(creee.ordonnances, base.lire())
        assertEquals(emptyList(), base.equivalences())
        // le produit copié au scan reste connu
        assertEquals(listOf(produit), base.produits())
    }

    @Test
    fun `une base de la version 5 reçoit les liens du renouvellement sans perdre ses ordonnances`() {
        val nom = "utilisateur-v5.db"
        context.deleteDatabase(nom)
        val ancienne = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 9, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN)),
            ids,
        )
        BaseUtilisateur(context, nom).use { v5 ->
            v5.executer(ancienne.effets)
            v5.writableDatabase.execSQL("ALTER TABLE ordonnance DROP COLUMN remplace_id")
            v5.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN reprend_id")
            v5.writableDatabase.execSQL("DROP TABLE mouvement")
            v5.writableDatabase.execSQL("DROP TABLE boite")
            v5.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_valeur")
            v5.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_unite")
            v5.writableDatabase.execSQL("DROP TABLE reglage")
            v5.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v5.writableDatabase.version = 5
        }
        val base = BaseUtilisateur(context, nom)
        assertEquals(ancienne.ordonnances, base.lire())
        val martin = ancienne.ordonnances.liste.single()
        val renouvelee = ancienne.ordonnances.renouveler(
            BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3), martin),
            Demarrage.DES_MAINTENANT,
            LocalDate(2026, 12, 20),
            ids,
        )

        base.executer(renouvelee.effets)

        assertEquals(renouvelee.ordonnances, base.lire())
    }

    /** Une ordonnance active avec Ramipril scanné à la saisie, enregistrée dans [base] ; rend ses ordonnances. */
    private fun ordonnanceAvecRamipril(base: BaseUtilisateur): Ordonnances {
        val creee = Ordonnances(emptyList()).creer(brouillonScanne("Ramipril 5 mg"), ids)
        base.executer(creee.effets)
        return creee.ordonnances
    }

    @Test
    fun `les boîtes entrées et leurs mouvements se relisent après exécution des effets`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        val brouillon = BrouillonEntree().ajouter(produit, ligne).ajouter(produit, ligne).avecUnitesParBoite(0, 28)
        val entree = base.lireStock().entrer(brouillon, ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)

        base.executer(entree.effets)

        assertEquals(entree.stock, base.lireStock())
        assertEquals(entree.effets.filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }, base.mouvements())
    }

    @Test
    fun `le journal d'une prescription se relit seul, dans l'ordre où il a été écrit`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        val premiere = base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(premiere.effets)
        val seconde = premiere.stock.entrer(BrouillonEntree().ajouter(produit, ligne), ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids)
        base.executer(seconde.effets)

        val journal = (premiere.effets + seconde.effets).filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
        assertEquals(journal, base.mouvements(ligne))
        assertEquals(emptyList(), base.mouvements(LigneId("autre")))
    }

    @Test
    fun `une entrée qui rattache un nouveau produit mémorise produit, équivalence et boîtes, qui se relisent`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single()
        val zentiva = Produit("3400930000069", "Ramipril Zentiva 10 mg", "plaquette(s) de 30 comprimé(s)", 30)
        val brouillon = BrouillonEntree().ajouter(zentiva, Affectation.Manuelle(ligne.id, Quantite.parse("1,5")))
        val entree = base.lireStock().entrer(brouillon, ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)

        base.executer(entree.effets)

        assertEquals(entree.stock, base.lireStock())
        assertEquals(Quantite.parse("45"), base.lireStock().stockLigne(ligne.id))
    }

    @Test
    fun `une base de la version 6 reçoit les boîtes et les mouvements sans perdre ses ordonnances ni ses équivalences`() {
        val nom = "utilisateur-v6.db"
        context.deleteDatabase(nom)
        val ordonnances = BaseUtilisateur(context, nom).use { v6 ->
            val o = ordonnanceAvecRamipril(v6)
            v6.writableDatabase.execSQL("DROP TABLE mouvement")
            v6.writableDatabase.execSQL("DROP TABLE boite")
            v6.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_valeur")
            v6.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_unite")
            v6.writableDatabase.execSQL("DROP TABLE reglage")
            v6.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v6.writableDatabase.version = 6
            o
        }
        val base = BaseUtilisateur(context, nom)
        assertEquals(ordonnances, base.lire())
        assertEquals(Stock(listOf(produit), listOf(Equivalence(produit.id, ordonnances.traitement.single().id, Quantite.unites(1))), emptyList()), base.lireStock())

        val ligne = ordonnances.traitement.single().id
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)

        assertEquals(entree.stock, base.lireStock())
    }

    @Test
    fun `le seuil de couverture vaut 7 jours tant qu'il n'est pas réglé, puis se relit tel qu'enregistré`() {
        val base = BaseUtilisateur(context, nom = null)
        assertEquals(SeuilCouverture.PAR_DEFAUT, base.lireSeuilCouverture())

        base.enregistrer(SeuilCouverture(10))
        base.enregistrer(SeuilCouverture(12))

        assertEquals(SeuilCouverture(12), base.lireSeuilCouverture())
    }

    @Test
    fun `l'horizon de la liste pharmacie vaut 30 jours tant qu'il n'est pas réglé, puis se relit tel qu'enregistré, à côté du seuil`() {
        val base = BaseUtilisateur(context, nom = null)
        assertEquals(HorizonPharmacie.PAR_DEFAUT, base.lireHorizonPharmacie())

        base.enregistrer(SeuilCouverture(10))
        base.enregistrer(HorizonPharmacie(60))

        assertEquals(HorizonPharmacie(60), base.lireHorizonPharmacie())
        assertEquals(SeuilCouverture(10), base.lireSeuilCouverture())
    }

    @Test
    fun `les rappels de stock bas sont activés tant qu'ils ne sont pas réglés, puis se relisent tels qu'enregistrés`() {
        val base = BaseUtilisateur(context, nom = null)
        assertTrue(base.lireRappelsStockBas())

        base.enregistrerRappelsStockBas(false)

        assertFalse(base.lireRappelsStockBas())
    }

    @Test
    fun `aucun retard n'est à vérifier au départ, puis il le reste jusqu'à ce qu'on l'efface`() {
        val base = BaseUtilisateur(context, nom = null)
        assertFalse(base.lireRetardAVerifier())

        base.enregistrerRetardAVerifier(true)
        assertTrue(base.lireRetardAVerifier())

        base.enregistrerRetardAVerifier(false)
        assertFalse(base.lireRetardAVerifier())
    }

    @Test
    fun `les alarmes reposées après un redémarrage se relisent à leur heure`() {
        val base = BaseUtilisateur(context, nom = null)
        assertNull(base.lireAlarmesReposeesLe())

        base.enregistrerAlarmesReposees(LocalDateTime(2026, 12, 22, 7, 4, 30))

        assertEquals(LocalDateTime(2026, 12, 22, 7, 4, 30), base.lireAlarmesReposeesLe())
    }

    @Test
    fun `la mémoire du rappel de stock bas est vide au départ, puis se relit telle qu'enregistrée`() {
        val base = BaseUtilisateur(context, nom = null)
        assertEquals(MemoireRappelStockBas(), base.lireMemoireRappelStockBas())
        val memoire = MemoireRappelStockBas(
            setOf(LigneId("l1"), LigneId("l2")), LocalDateTime(2026, 12, 20, 8, 0), LocalDateTime(2026, 12, 19, 15, 30),
        )

        base.enregistrer(memoire)

        assertEquals(memoire, base.lireMemoireRappelStockBas())
        base.enregistrer(MemoireRappelStockBas())
        assertEquals(MemoireRappelStockBas(), base.lireMemoireRappelStockBas())
    }

    @Test
    fun `les heures des moments valent celles par défaut sans heures alternatives tant qu'elles ne sont pas réglées, puis se relisent`() {
        val base = BaseUtilisateur(context, nom = null)
        assertEquals(HeuresReglees(), base.lireHeuresReglees())
        val reglees = HeuresReglees().avecHabituelle(Moment.MATIN, LocalTime(7, 15))!!
            .avecAlternatives(true).avecAlternative(Moment.MATIN, LocalTime(9, 45))!!
            .avecJour(DayOfWeek.SUNDAY, false).avecJour(DayOfWeek.WEDNESDAY, true)

        base.enregistrer(reglees)

        assertEquals(reglees, base.lireHeuresReglees())
        base.enregistrer(reglees.avecAlternatives(false))
        assertEquals(reglees.avecAlternatives(false), base.lireHeuresReglees())
    }

    @Test
    fun `une base de la version 17 reçoit la table des heures des moments sans perdre ses réglages`() {
        val nom = "utilisateur-v17.db"
        context.deleteDatabase(nom)
        BaseUtilisateur(context, nom).use { v17 ->
            v17.enregistrer(SeuilCouverture(10))
            v17.writableDatabase.execSQL("DROP TABLE heure_moment")
            v17.writableDatabase.version = 17
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(SeuilCouverture(10), base.lireSeuilCouverture())
        assertEquals(HeuresReglees(), base.lireHeuresReglees())
        val reglees = HeuresReglees().avecAlternatives(true)
        base.enregistrer(reglees)
        assertEquals(reglees, base.lireHeuresReglees())
    }

    @Test
    fun `une base de la version 7 reçoit le seuil minimum et les réglages sans perdre ses ordonnances ni son stock`() {
        val nom = "utilisateur-v7.db"
        context.deleteDatabase(nom)
        val (ordonnances, stock) = BaseUtilisateur(context, nom).use { v7 ->
            val o = ordonnanceAvecRamipril(v7)
            val ligne = o.traitement.single().id
            v7.executer(v7.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne), o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
            v7.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_valeur")
            v7.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN seuil_min_unite")
            v7.writableDatabase.execSQL("DROP TABLE reglage")
            v7.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN raison")
            v7.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN note")
            v7.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN vers_ligne_id")
            v7.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v7.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v7.writableDatabase.version = 7
            o to v7.lireStock()
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(ordonnances, base.lire())
        assertEquals(stock, base.lireStock())
        assertEquals(SeuilCouverture.PAR_DEFAUT, base.lireSeuilCouverture())
        val nouvelle = ordonnances.creer(brouillonRythmes(), ids)
        base.executer(nouvelle.effets)
        assertEquals(nouvelle.ordonnances, base.lire())
    }

    @Test
    fun `un ajustement se relit avec sa raison et sa note, puis « Annuler » rend la boîte d'avant et efface son mouvement`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)
        val boite = entree.stock.boites.single().id

        val jetee = entree.stock.ajuster(boite, RaisonAjustement.AUTRE, Quantite.ZERO, "tombée dans l'évier", LocalDateTime(2026, 12, 20, 8, 0), ids)
        base.executer(jetee.effets)

        assertEquals(jetee.stock, base.lireStock())
        val journal = (entree.effets + jetee.effets).filterIsInstance<Effet.MouvementAjoute>().map { it.mouvement }
        assertEquals(journal, base.mouvements(ligne))

        val annule = jetee.stock.annuler(checkNotNull(jetee.annulation))
        base.executer(annule.effets)

        assertEquals(entree.stock, base.lireStock())
        assertEquals(journal.take(1), base.mouvements(ligne))
    }

    @Test
    fun `des boîtes hors traitement rapportées en pharmacie se relisent vides, avec leur cause, puis « Annuler » les rend`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne).ajouter(produit, ligne), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)
        val archivage = ordonnances.archiver(ordonnances.liste.single().id, LocalDate(2026, 12, 20))
        base.executer(archivage.effets)

        val rapportees = entree.stock.sortirHorsTraitement(
            entree.stock.boites.map { it.id }, RaisonAjustement.RAPPORTEE, archivage.ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids,
        )
        base.executer(rapportees.effets)

        assertEquals(rapportees.stock, base.lireStock())
        assertEquals(listOf(RaisonAjustement.RAPPORTEE, RaisonAjustement.RAPPORTEE), base.lireStock().boites.map { it.videePar })
        assertEquals(listOf(RaisonAjustement.RAPPORTEE, RaisonAjustement.RAPPORTEE), base.mouvements(ligne).mapNotNull { it.raison })

        base.executer(rapportees.stock.annuler(checkNotNull(rapportees.annulation)).effets)

        assertEquals(entree.stock, base.lireStock())
        assertEquals(entree.stock.boites, base.lireStock().horsTraitement(base.lire()))
    }

    @Test
    fun `une base de la version 14 reçoit la cause d'une boîte vidée sans perdre ses boîtes`() {
        val nom = "utilisateur-v14.db"
        context.deleteDatabase(nom)
        val stock = BaseUtilisateur(context, nom).use { v14 ->
            val o = ordonnanceAvecRamipril(v14)
            val entree = v14.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids)
            v14.executer(entree.effets)
            v14.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v14.writableDatabase.version = 14
            entree.stock
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(stock, base.lireStock())
        val archivee = base.lire().archiver(base.lire().liste.single().id, LocalDate(2026, 12, 20))
        base.executer(archivee.effets)
        val sortie = stock.sortirHorsTraitement(stock.boites.map { it.id }, RaisonAjustement.SORTIE_DU_SUIVI, archivee.ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids)
        base.executer(sortie.effets)
        assertEquals(sortie.stock, base.lireStock())
    }

    @Test
    fun `une base de la version 8 reçoit la raison et la note des mouvements sans perdre son journal`() {
        val nom = "utilisateur-v8.db"
        context.deleteDatabase(nom)
        val journal = BaseUtilisateur(context, nom).use { v8 ->
            val o = ordonnanceAvecRamipril(v8)
            v8.executer(v8.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
            val journal = v8.mouvements()
            v8.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN raison")
            v8.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN note")
            v8.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN vers_ligne_id")
            v8.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v8.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v8.writableDatabase.version = 8
            journal
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(journal, base.mouvements())
        val stock = base.lireStock()
        val ajuste = stock.ajuster(stock.boites.single().id, RaisonAjustement.PERTE, Quantite.unites(2), null, LocalDateTime(2026, 12, 20, 8, 0), ids)
        base.executer(ajuste.effets)
        assertEquals(ajuste.stock, base.lireStock())
    }

    @Test
    fun `une boîte réaffectée se relit sur sa nouvelle prescription, et son rattachement figure dans les deux journaux`() {
        val base = BaseUtilisateur(context, nom = null)
        val creee = Ordonnances(emptyList()).creer(brouillonScanne("Ramipril 5 mg", "Ramipril 5 mg bis"), ids)
        base.executer(creee.effets)
        val (l1, l2) = creee.ordonnances.traitement.map { it.id }
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, l1), creee.ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)

        val reaffectee = entree.stock.reaffecter(entree.stock.boites.single().id, Affectation.Memorisee(l2), creee.ordonnances, LocalDateTime(2026, 12, 20, 8, 0), ids)
        base.executer(reaffectee.effets)

        assertEquals(reaffectee.stock, base.lireStock())
        val rattachement = reaffectee.effets.filterIsInstance<Effet.MouvementAjoute>().single().mouvement
        assertEquals(rattachement, base.mouvements(l1).last())
        assertEquals(listOf(rattachement), base.mouvements(l2))
    }

    @Test
    fun `un renouvellement qui commence et les boîtes qui passent sur la nouvelle ordonnance s'écrivent ensemble, et se relisent`() {
        val base = BaseUtilisateur(context, nom = null)
        val creee = Ordonnances(emptyList()).creer(brouillonScanne("Ramipril 5 mg", "Kardégic 75 mg"), ids)
        base.executer(creee.effets)
        val martin = creee.ordonnances.liste.single()
        val (ramipril, kardegic) = martin.lignes.map { it.id }
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, ramipril).ajouter(produit, kardegic), creee.ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)

        val geste = creee.ordonnances.renouveler(
            BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 20)).avecPrescripteur("Dr Martin").avecDuree(3), martin).retirerLigne(1),
            Demarrage.DES_MAINTENANT,
            LocalDate(2026, 12, 20),
            ids,
        )
        val stock = base.lireStock()
        val devenir = stock.queDeviennentCesBoites(creee.ordonnances, geste)
        val apres = stock.apresGeste(geste, devenir, LocalDateTime(2026, 12, 20, 9, 0), ids)
        base.executer(geste.effets + apres.effets)

        assertEquals(geste.ordonnances, base.lire())
        assertEquals(apres.stock, base.lireStock())
        val reprise = geste.ordonnances.traitement.single()
        // la ligne non reprise a le même produit : ses boîtes passent sans question sur la ligne reprise
        assertEquals(2, base.lireStock().boitesEnStock(reprise.id).size)
        assertEquals(emptyList(), base.lireStock().horsTraitement(geste.ordonnances))
    }

    @Test
    fun `un ratio modifié et une équivalence supprimée se relisent, la boîte sortie du stock aussi`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)

        val ratio = entree.stock.modifierRatio(produit.id, ligne, Quantite.parse("0,5"))
        base.executer(ratio.effets)
        assertEquals(ratio.stock, base.lireStock())

        val sortie = ratio.stock.reglerPasCeMedicament(
            ratio.stock.boites.single().id, ReglementBoite.SortirDuStock, ordonnances, LocalDateTime(2026, 12, 20, 8, 0), ids,
        )
        base.executer(sortie.effets)
        assertEquals(sortie.stock, base.lireStock())
        assertEquals(emptyList(), base.lireStock().equivalences)
    }

    @Test
    fun `une base de la version 9 reçoit la ligne d'arrivée des mouvements sans perdre son journal`() {
        val nom = "utilisateur-v9.db"
        context.deleteDatabase(nom)
        val journal = BaseUtilisateur(context, nom).use { v9 ->
            val o = ordonnanceAvecRamipril(v9)
            v9.executer(v9.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
            val journal = v9.mouvements()
            v9.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN vers_ligne_id")
            v9.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v9.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v9.writableDatabase.version = 9
            journal
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(journal, base.mouvements())
    }

    @Test
    fun `annuler le changement de prescription de la dernière boîte « pas ce médicament » rétablit tout dans la base`() {
        val base = BaseUtilisateur(context, nom = null)
        val creee = Ordonnances(emptyList()).creer(brouillonScanne("Ramipril 5 mg", "Ramipril 5 mg bis"), ids)
        base.executer(creee.effets)
        val (l1, l2) = creee.ordonnances.traitement.map { it.id }
        val entree = base.lireStock().entrer(BrouillonEntree().ajouter(produit, l1), creee.ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)
        base.executer(entree.effets)
        val sansL2 = entree.stock.copy(equivalences = entree.stock.equivalences.filter { it.ligne == l1 })
        base.executer(entree.stock.equivalences.filter { it.ligne == l2 }.map { Effet.EquivalenceSupprimee(it.produit, it.ligne) })
        val journal = base.mouvements()

        val reglee = sansL2.reglerPasCeMedicament(
            sansL2.boites.single().id, ReglementBoite.ChangerDePrescription(Affectation.Manuelle(l2, Quantite.parse("1,5"))),
            creee.ordonnances, LocalDateTime(2026, 12, 20, 8, 0), ids,
        )
        base.executer(reglee.effets)
        val annulee = reglee.stock.annuler(checkNotNull(reglee.annulation))
        base.executer(annulee.effets)

        assertEquals(sansL2, base.lireStock())
        assertEquals(journal, base.mouvements())
    }

    @Test
    fun `l'entrée en cours se relit telle qu'elle a été laissée, rangée par rangée`() {
        val base = BaseUtilisateur(context, nom = null)
        val creee = Ordonnances(emptyList()).creer(brouillonScanne("Ramipril 5 mg", "Ramipril 5 mg bis"), ids)
        base.executer(creee.effets)
        val (l1, l2) = creee.ordonnances.traitement.map { it.id }
        val kardegic = Produit("3400934998331", "Kardégic 75 mg", "30 sachet(s)", null)
        val brouillon = BrouillonEntree()
            .ajouter(produit, Affectation.AChoisir(listOf(l1, l2)))
            .ajouter(produit, Affectation.AChoisir(listOf(l1, l2)))
            .ajouter(produit, Affectation.AChoisir(listOf(l1, l2)))
            .choisir(0, l1, base.lireStock())
            .repartir(0, 1)
            .entamer(0)
            .avecUnitesRestantes(1, 12)
            .ajouter(kardegic, Affectation.Manuelle(l2, Quantite.parse("0,5")))
            .ajouter(Produit("3400930000014", "Triatec 5 mg", "30 comprimé(s)", 30), Affectation.Aucune(prescriptionProbable = false))
            .avecUnitesParBoite(3, null)

        assertEquals(null, base.lireEntree())
        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
        base.enregistrer(brouillon.retirerRangee(4))
        assertEquals(brouillon.retirerRangee(4), base.lireEntree())
        base.enregistrer(BrouillonEntree())
        assertEquals(null, base.lireEntree())
    }

    @Test
    fun `les réponses aux bandeaux des ordonnances en attente se relisent avec l'entrée en cours, et une base de la version 15 reçoit leur table`() {
        val nom = "utilisateur-v15.db"
        context.deleteDatabase(nom)
        val brouillon = BrouillonEntree(
            BrouillonEntree().ajouter(produit, Affectation.Aucune(prescriptionProbable = true)).rangees,
            listOf(Proposition(OrdonnanceId("o9"), Reponse.COMMENCER), Proposition(OrdonnanceId("o7")), Proposition(OrdonnanceId("o8"), Reponse.PAS_MAINTENANT)),
        )
        BaseUtilisateur(context, nom).use { v15 ->
            v15.enregistrer(BrouillonEntree(brouillon.rangees))
            v15.writableDatabase.execSQL("DROP TABLE proposition_entree")
            v15.writableDatabase.version = 15
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(BrouillonEntree(brouillon.rangees), base.lireEntree())
        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
        base.terminerEntree(emptyList())
        assertEquals(null, base.lireEntree())
    }

    @Test
    fun `« Entrer en stock » qui commence un renouvellement en attente écrit le démarrage, les boîtes passées et les boîtes entrées ensemble`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ancienne = ordonnances.liste.single()
        val l1 = ordonnances.traitement.single().id
        val avant = base.lireStock().entrer(BrouillonEntree().ajouter(produit, l1), ordonnances, LocalDateTime(2026, 12, 1, 9, 0), ids)
        base.executer(avant.effets)
        val enAttente = Ordonnance(
            OrdonnanceId("attente"), LocalDate(2026, 12, 18), ancienne.prescripteur, ancienne.nature, StatutOrdonnance.EN_ATTENTE,
            listOf(ordonnances.traitement.single().copy(id = LigneId("reprise"), reprend = l1)), remplace = ancienne.id,
        )
        base.executer(listOf(Effet.OrdonnanceCreee(enAttente)))
        val lues = base.lire()
        // « Commencer » a déjà été répondu : la boîte reçue est sur la prescription reprise
        val brouillon = BrouillonEntree(BrouillonEntree().ajouter(produit, LigneId("reprise")).rangees, listOf(Proposition(enAttente.id, Reponse.COMMENCER)))
        val monde = brouillon.monde(lues, avant.stock, LocalDate(2026, 12, 20))
        val entree = avant.stock.entrer(brouillon, monde, avant.stock.queDeviennentCesBoites(monde.avant, monde.geste), LocalDateTime(2026, 12, 20, 9, 0), ids)
        base.enregistrer(brouillon)

        base.terminerEntree(entree.effets)

        assertEquals(monde.ordonnances, base.lire())
        assertEquals(entree.stock, base.lireStock())
        assertEquals(listOf(LigneId("reprise"), LigneId("reprise")), base.lireStock().boites.map { it.ligne })
        assertEquals(null, base.lireEntree())
    }

    @Test
    fun `« Entrer en stock » efface l'entrée en cours dans la même transaction que les boîtes`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val brouillon = BrouillonEntree().ajouter(produit, ordonnances.traitement.single().id)
        base.enregistrer(brouillon)
        val entree = base.lireStock().entrer(brouillon, ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids)

        base.terminerEntree(entree.effets)

        assertEquals(entree.stock, base.lireStock())
        assertEquals(null, base.lireEntree())
    }

    @Test
    fun `une base de la version 10 reçoit l'entrée en cours sans perdre son stock`() {
        val nom = "utilisateur-v10.db"
        context.deleteDatabase(nom)
        val (ordonnances, stock) = BaseUtilisateur(context, nom).use { v10 ->
            val o = ordonnanceAvecRamipril(v10)
            v10.executer(v10.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
            v10.writableDatabase.execSQL("DROP TABLE rangee_entree")
            v10.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v10.writableDatabase.version = 10
            o to v10.lireStock()
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(stock, base.lireStock())
        assertEquals(null, base.lireEntree())
        val brouillon = BrouillonEntree().ajouter(produit, ordonnances.traitement.single().id)
        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
    }

    @Test
    fun `les codes lus de l'entrée en cours se relisent boîte par boîte, puis chaque boîte entre avec les siens`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        val s1 = CodeBoite(checkNotNull(produit.cip13), serie = "S1", lot = "K2271", peremption = LocalDate(2028, 4, 30))
        val brouillon = BrouillonEntree()
            .ajouter(produit, Affectation.Memorisee(ligne), s1)
            .ajouter(produit, Affectation.Memorisee(ligne))
            .ajouter(produit, Affectation.Memorisee(ligne), CodeBoite(checkNotNull(produit.cip13), serie = "S2"))
            .entamer(0)
            .avecUnitesRestantes(1, 12)

        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
        val entree = base.lireStock().entrer(checkNotNull(base.lireEntree()), ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids)
        base.terminerEntree(entree.effets)

        assertEquals(listOf("S1", null, "S2"), base.lireStock().boites.map { it.serie })
        assertEquals(listOf("K2271", null, null), base.lireStock().boites.map { it.lot })
        assertEquals(listOf(LocalDate(2028, 4, 30), null, null), base.lireStock().boites.map { it.peremption })
        assertEquals(null, base.lireEntree())
    }

    @Test
    fun `une base de la version 11 reçoit les codes de l'entrée en cours, et les colonnes de la boîte qui manquent`() {
        val nom = "utilisateur-v11.db"
        context.deleteDatabase(nom)
        val ordonnances = BaseUtilisateur(context, nom).use { v11 ->
            val o = ordonnanceAvecRamipril(v11)
            v11.writableDatabase.execSQL("DROP TABLE code_entree")
            v11.writableDatabase.execSQL("ALTER TABLE rangee_entree DROP COLUMN remise_boite_id")
            v11.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN serie")
            v11.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN lot")
            v11.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN peremption")
            v11.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v11.writableDatabase.version = 11
            o
        }
        val base = BaseUtilisateur(context, nom)
        val brouillon = BrouillonEntree().ajouter(produit, Affectation.Memorisee(ordonnances.traitement.single().id), CodeBoite(checkNotNull(produit.cip13), serie = "S1"))

        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
        base.terminerEntree(base.lireStock().entrer(brouillon, ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids).effets)
        assertEquals("S1", base.lireStock().boites.single().serie)
    }

    @Test
    fun `une boîte remise dans l'entrée en cours se relit, et une base de la version 12 reçoit sa colonne`() {
        val nom = "utilisateur-v12.db"
        context.deleteDatabase(nom)
        val (ordonnances, vide) = BaseUtilisateur(context, nom).use { v12 ->
            val o = ordonnanceAvecRamipril(v12)
            val entree = v12.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids)
            v12.executer(entree.effets)
            val jetee = entree.stock.ajuster(entree.stock.boites.single().id, RaisonAjustement.JETE, null, null, LocalDateTime(2026, 12, 19, 11, 0), ids)
            v12.executer(jetee.effets)
            v12.writableDatabase.execSQL("ALTER TABLE rangee_entree DROP COLUMN remise_boite_id")
            v12.writableDatabase.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            v12.writableDatabase.version = 12
            o to jetee.stock.boites.single()
        }
        val base = BaseUtilisateur(context, nom)
        val brouillon = BrouillonEntree().remettre(vide, produit).avecUnitesRestantes(0, 40)

        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
        base.terminerEntree(base.lireStock().entrer(brouillon, ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids).effets)
        assertEquals(listOf(vide.id to Quantite.unites(40)), base.lireStock().boites.map { it.id to it.unitesRestantes })
    }

    @Test
    fun `une base de la version 13 désigne ses produits par leur CIP13 sans perdre stock, équivalences ni entrée en cours`() {
        val nom = "utilisateur-v13.db"
        context.deleteDatabase(nom)
        val (ordonnances, stock, brouillon) = BaseUtilisateur(context, nom).use { v13 ->
            val o = ordonnanceAvecRamipril(v13)
            val ligne = o.traitement.single().id
            v13.executer(v13.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne), o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
            val enCours = BrouillonEntree().ajouter(produit, Affectation.Memorisee(ligne), CodeBoite(checkNotNull(produit.cip13), serie = "S1"))
            v13.enregistrer(enCours)
            // la version 13 tirait au hasard l'identifiant d'un produit, et ses rangées en cours ne gardaient que le CIP13
            val db = v13.writableDatabase
            db.beginTransaction()
            db.execSQL("PRAGMA defer_foreign_keys = ON")
            listOf("produit SET id", "equivalence SET produit_id", "boite SET produit_id").forEach { db.execSQL("UPDATE $it = 'aleatoire-1'") }
            db.setTransactionSuccessful()
            db.endTransaction()
            db.execSQL("ALTER TABLE rangee_entree DROP COLUMN produit_id")
            db.execSQL("ALTER TABLE rangee_entree DROP COLUMN a_completer")
            db.execSQL("ALTER TABLE boite DROP COLUMN videe_par")
            db.version = 13
            Triple(o, v13.lireStock().copy(produits = listOf(produit)).let { it.copy(equivalences = it.equivalences.map { e -> e.copy(produit = produit.id) }, boites = it.boites.map { b -> b.copy(produit = produit.id) }) }, enCours)
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(stock, base.lireStock())
        assertEquals(brouillon, base.lireEntree())
        base.terminerEntree(base.lireStock().entrer(brouillon, ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids).effets)
        assertEquals(listOf(produit.id, produit.id), base.lireStock().boites.map { it.produit })
    }

    @Test
    fun `un produit inconnu et un produit hors base se relisent dans l'entrée en cours, puis en stock avec leur identifiant`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single()
        val inconnu = Produit("3400930000090", "", "", null)
        val arnica = Produit(ProduitId("interne-1"), null, "Arnica montana 9 CH", "", 80)
        val brouillon = BrouillonEntree()
            .ajouter(inconnu, Affectation.Aucune(prescriptionProbable = false), CodeBoite("3400930000090", serie = "S1"), aCompleter = true)
            .ajouter(arnica, Affectation.Aucune(prescriptionProbable = false))
            .avecNom(0, "Ramipril Zentiva 10 mg")
            .avecUnitesParBoite(0, 28)
            .let { b -> b.copy(rangees = b.rangees.map { it.copy(affectation = Affectation.Manuelle(ligne.id, Quantite.unites(2))) }) }

        base.enregistrer(brouillon)
        assertEquals(brouillon, base.lireEntree())
        val entree = base.lireStock().entrer(checkNotNull(base.lireEntree()), ordonnances, LocalDateTime(2026, 12, 20, 9, 0), ids)
        base.terminerEntree(entree.effets)

        assertEquals(entree.stock, base.lireStock())
        assertEquals(
            listOf(produit, Produit("3400930000090", "Ramipril Zentiva 10 mg", "", 28), arnica),
            base.lireStock().produits,
        )
        assertEquals(listOf(inconnu.id, arnica.id), base.lireStock().boites.map { it.produit })
    }

    private val geluleJauneRouge = CorrectionAspect(CleAspect.DeSpecialite("60001111"), Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.JAUNE, Teinte.ROUGE))
    private val flaconBleu = CorrectionAspect(CleAspect.DeProduit(ProduitId("hb-1")), Aspect(Silhouette.DePictogramme(Pictogramme.FLACON), Teinte.BLEU))

    @Test
    fun `les aspects corrigés se relisent par spécialité et par produit hors base, une nouvelle correction remplace l'ancienne`() {
        val base = BaseUtilisateur(context, nom = null)
        assertEquals(Aspects(), base.lireAspects())

        base.enregistrer(geluleJauneRouge)
        base.enregistrer(flaconBleu)
        val rond = CorrectionAspect(geluleJauneRouge.cle, Aspect(Silhouette.DeForme(Forme.ROND), Teinte.BLANC))
        base.enregistrer(rond)

        assertEquals(Aspects(mapOf(rond.cle to rond.aspect, flaconBleu.cle to flaconBleu.aspect)), base.lireAspects())
    }

    @Test
    fun `une base de la version 18 reçoit la table des aspects sans perdre son stock`() {
        val nom = "utilisateur-v18.db"
        context.deleteDatabase(nom)
        val stock = BaseUtilisateur(context, nom).use { v18 ->
            val o = ordonnanceAvecRamipril(v18)
            val entree = v18.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids)
            v18.executer(entree.effets)
            v18.writableDatabase.execSQL("DROP TABLE aspect")
            v18.writableDatabase.version = 18
            entree.stock
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(stock, base.lireStock())
        base.enregistrer(flaconBleu)
        assertEquals(Aspects(mapOf(flaconBleu.cle to flaconBleu.aspect)), base.lireAspects())
    }

    @Test
    fun `une base de la version 16 perd ses heures forcées sans perdre ses ordonnances`() {
        val nom = "utilisateur-v16.db"
        context.deleteDatabase(nom)
        val ordonnances = BaseUtilisateur(context, nom).use { v16 ->
            val o = ordonnanceAvecRamipril(v16)
            // la version 16 gardait une heure forcée par moment sur la ligne
            val db = v16.writableDatabase
            listOf("matin", "midi", "soir", "coucher").forEach { db.execSQL("ALTER TABLE ligne ADD COLUMN heure_$it TEXT") }
            db.execSQL("UPDATE ligne SET heure_matin = '07:00'")
            db.version = 16
            o
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(ordonnances, base.lire())
        val colonnes = base.readableDatabase.rawQuery("PRAGMA table_info(ligne)", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
        assertTrue(colonnes.none { it.startsWith("heure_") }, "Colonnes restantes : $colonnes")
    }

    @Test
    fun `les prises générées se relisent avec leurs prescriptions, une prise notée aussi, et une seconde génération ne les double pas`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single()
        val mardi = LocalDateTime(2026, 12, 22, 7, 0)

        val generees = base.genererPrises(mardi)

        assertEquals(LocalDate(2026, 12, 22), generees.derniereGeneration)
        assertEquals(2, generees.liste.size)
        assertEquals(generees, base.lirePrises(LocalDate(2026, 12, 21)))
        val premiere = generees.aAfficher(mardi)!!
        assertEquals(listOf(PrescriptionDePrise(ligne.id, ligne.posologie.dose(premiere.moment))), premiere.prescriptions)

        val notee = generees.noter(premiere.id, setOf(ligne.id), base.lireStock(), LocalDateTime(premiere.date, premiere.heurePrevue), ids)
        base.executerPrises(notee.effets)
        assertEquals(notee.prises.prise(premiere.id), base.lirePrises(LocalDate(2026, 12, 21)).prise(premiere.id))
        assertEquals(StatutPrise.SAUTEE, base.genererPrises(mardi).prise(premiere.id)!!.statut(mardi))
        assertEquals(2, base.genererPrises(mardi).liste.size)
    }

    @Test
    fun `les jours rattrapés se relisent en prises créées après coup, avec la dernière génération et le nombre à annoncer, remis à zéro une fois annoncé`() {
        val base = BaseUtilisateur(context, nom = null)
        ordonnanceAvecRamipril(base)
        base.genererPrises(LocalDateTime(2026, 12, 22, 7, 0))

        // le téléphone revient jeudi à 21h : mardi et mercredi étaient couverts, le soir de jeudi est rattrapé
        val jeudi = LocalDateTime(2026, 12, 24, 21, 0)
        val generees = base.genererPrises(jeudi)

        val relues = base.lirePrises(LocalDate(2026, 12, 22))
        assertEquals(LocalDate(2026, 12, 24), relues.derniereGeneration)
        assertEquals(1, relues.aAnnoncer)
        assertEquals(listOf(jeudi), relues.liste.mapNotNull { it.creeeApresCoupLe })
        assertEquals(generees, base.lirePrises(LocalDate(2026, 12, 23)))

        base.executerPrises(relues.annonceFaite().effets)
        assertEquals(0, base.genererPrises(jeudi).aAnnoncer)
    }

    @Test
    fun `une ordonnance archivée retire ses prises à venir à la génération suivante`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val mardi = LocalDateTime(2026, 12, 22, 7, 0)
        base.genererPrises(mardi)

        base.executer(ordonnances.archiver(ordonnances.liste.single().id, mardi.date).effets)

        assertEquals(emptyList(), base.genererPrises(mardi).liste)
    }

    @Test
    fun `une base de la version 19 reçoit les tables des prises sans perdre ses ordonnances`() {
        val nom = "utilisateur-v19.db"
        context.deleteDatabase(nom)
        val ordonnances = BaseUtilisateur(context, nom).use { v19 ->
            val o = ordonnanceAvecRamipril(v19)
            v19.writableDatabase.execSQL("DROP TABLE prescription_prise")
            v19.writableDatabase.execSQL("DROP TABLE prise")
            v19.writableDatabase.version = 19
            o
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(ordonnances, base.lire())
        assertEquals(2, base.genererPrises(LocalDateTime(2026, 12, 22, 7, 0)).liste.size)
    }

    @Test
    fun `une prise notée décompte sa boîte, boîte et mouvement lié à la prise se relisent, et le stock bas est réévalué`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        base.executer(base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne).avecUnitesParBoite(0, 28), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
        val mardi = LocalDateTime(2026, 12, 22, 7, 0)
        val prises = base.genererPrises(mardi)
        val premiere = prises.aAfficher(mardi)!!
        var changements = 0
        base.apresChangement = { changements++ }

        val notee = prises.noter(premiere.id, emptySet(), base.lireStock(), mardi, ids)
        base.executerPrises(notee.effets)

        assertEquals(notee.stock, base.lireStock())
        val prise = base.mouvements(ligne).last()
        assertEquals(TypeMouvement.PRISE, prise.type)
        assertEquals(premiere.id, prise.prise)
        assertEquals(listOf(notee.prises.prise(premiere.id)), base.prisesDuJournal(ligne).liste)
        assertEquals(1, changements)
    }

    @Test
    fun `une base de la version 20 reçoit le lien des mouvements vers leur prise sans perdre son journal`() {
        val nom = "utilisateur-v20.db"
        context.deleteDatabase(nom)
        val journal = BaseUtilisateur(context, nom).use { v20 ->
            val o = ordonnanceAvecRamipril(v20)
            v20.executer(v20.lireStock().entrer(BrouillonEntree().ajouter(produit, o.traitement.single().id), o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
            val journal = v20.mouvements()
            v20.writableDatabase.execSQL("DROP INDEX mouvement_prise")
            v20.writableDatabase.execSQL("ALTER TABLE mouvement DROP COLUMN prise_id")
            v20.writableDatabase.version = 20
            journal
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(journal, base.mouvements())
        assertEquals(null, base.mouvements().single().prise)
    }

    @Test
    fun `une base de la version 21 reçoit le report des rappels sans perdre ses prises`() {
        val nom = "utilisateur-v21.db"
        context.deleteDatabase(nom)
        val mardi = LocalDateTime(2026, 12, 22, 7, 0)
        val prises = BaseUtilisateur(context, nom).use { v21 ->
            ordonnanceAvecRamipril(v21)
            val prises = v21.genererPrises(mardi)
            v21.writableDatabase.execSQL("ALTER TABLE prise DROP COLUMN reportee_jusqua")
            v21.writableDatabase.version = 21
            prises
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(prises, base.lirePrises(mardi.date))
    }

    @Test
    fun `une base de la version 22 reçoit le délai entre deux prises, vide pour les « si besoin » déjà là`() {
        val nom = "utilisateur-v22.db"
        context.deleteDatabase(nom)
        val ancienne = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Martin").avecDuree(3)
                .ajouterLigne(BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN))
                .ajouterLigne(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise()),
            ids,
        )
        BaseUtilisateur(context, nom).use { v22 ->
            v22.executer(ancienne.effets)
            v22.writableDatabase.execSQL("ALTER TABLE ligne DROP COLUMN delai_heures")
            v22.writableDatabase.version = 22
        }
        val base = BaseUtilisateur(context, nom)

        assertEquals(ancienne.ordonnances, base.lire())
        assertEquals(Rythme.SiBesoin(Quantite.DEMI, delai = null), base.lire().siBesoin.single().rythme)
        val nouvelle = ancienne.ordonnances.creer(brouillonRythmes(), ids)
        base.executer(nouvelle.effets)
        assertEquals(nouvelle.ordonnances, base.lire())
    }

    @Test
    fun `un « si besoin » modifié en rythme planifié se relit sans délai`() {
        val base = BaseUtilisateur(context, nom = null)
        val creee = Ordonnances(emptyList()).creer(brouillonRythmes(), ids)
        base.executer(creee.effets)
        val o = creee.ordonnances.liste.single()
        val index = o.lignes.indexOfFirst { (it.rythme as? Rythme.SiBesoin)?.delai != null }
        val planifiee = BrouillonLigne.depuisLigne(o.lignes[index]).avecRythme(ChoixRythme.TOUS_LES_JOURS).plus(Moment.MATIN)
        val modifiee = creee.ordonnances.modifier(BrouillonModification.de(o).modifierLigne(index, planifiee), LocalDate(2026, 12, 13), ids)

        base.executer(modifiee.effets)

        assertEquals(modifiee.ordonnances, base.lire())
        assertEquals(Rythme.TousLesJours, base.lire().liste.single().lignes[index].rythme)
    }

    @Test
    fun `la génération qui archive une ordonnance finie prévient l'appli sans tenir le verrou de la base`() {
        val base = BaseUtilisateur(context, nom = null)
        val sept = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 13)).avecPrescripteur("Dr Durand").ponctuelle().avecDuree(7)
            .ajouterLigne(BrouillonLigne("Amoxicilline 1 g").plus(Moment.MATIN))
        base.executer(Ordonnances(emptyList()).creer(sept, ids).effets)
        val sousVerrou = mutableListOf<Boolean>()
        base.apresChangement = { sousVerrou += Thread.holdsLock(base) }

        base.genererPrises(LocalDateTime(2026, 12, 20, 7, 0))

        assertEquals(StatutOrdonnance.ARCHIVEE, base.lire().liste.single().statut)
        assertEquals(listOf(false), sousVerrou)
    }

    @Test
    fun `une prise reportée garde la fin de son report, et chaque commande sur une prise prévient des prises changées`() {
        val base = BaseUtilisateur(context, nom = null)
        ordonnanceAvecRamipril(base)
        val avant = base.genererPrises(LocalDateTime(2026, 12, 22, 7, 0))
        val prise = avant.liste.first()
        val changees = mutableListOf<List<PriseId>>()
        base.apresCommandePrises = { changees += it }

        val reportee = avant.reporter(prise.id, prise.prevue)
        base.executerPrises(reportee.effets)

        val relue = base.genererPrises(prise.prevue).prise(prise.id)!!
        assertEquals(reportee.prises.prise(prise.id), relue)
        assertEquals(LocalTime(prise.heurePrevue.hour, prise.heurePrevue.minute + 15), relue.reporteeJusqua?.time)
        assertEquals(listOf(listOf(prise.id)), changees)
    }

    @Test
    fun `les prises rattrapées restent lues tant qu'elles sont modifiables, même après une seconde génération`() {
        val base = BaseUtilisateur(context, nom = null)
        ordonnanceAvecRamipril(base)
        base.genererPrises(LocalDateTime(2026, 12, 17, 7, 0))

        // le téléphone revient mardi 22 : samedi 19 est rattrapé, modifiable jusqu'à mercredi 9h
        val generees = base.genererPrises(LocalDateTime(2026, 12, 22, 9, 0))
        val samedi = generees.du(LocalDate(2026, 12, 19)).single()

        assertEquals(samedi, base.genererPrises(LocalDateTime(2026, 12, 22, 9, 5)).prise(samedi.id))
        assertEquals(samedi, base.genererPrises(LocalDateTime(2026, 12, 23, 8, 0)).prise(samedi.id))
        assertEquals(null, base.genererPrises(LocalDateTime(2026, 12, 24, 9, 0)).prise(samedi.id))
    }

    @Test
    fun `une prise modifiée puis annulée rend ses unités à sa boîte, d'après son journal relu en base`() {
        val base = BaseUtilisateur(context, nom = null)
        val ordonnances = ordonnanceAvecRamipril(base)
        val ligne = ordonnances.traitement.single().id
        base.executer(base.lireStock().entrer(BrouillonEntree().ajouter(produit, ligne).avecUnitesParBoite(0, 28), ordonnances, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
        val mardi = LocalDateTime(2026, 12, 22, 7, 0)
        val prises = base.genererPrises(mardi)
        val id = prises.aAfficher(mardi)!!.id
        val notee = prises.noter(id, emptySet(), base.lireStock(), mardi, ids)
        base.executerPrises(notee.effets)

        val sautee = notee.prises.modifier(id, setOf(ligne), mardi, ordonnances, base.mouvementsDeLaPrise(id), base.lireStock(), mardi, ids)
        base.executerPrises(sautee.effets)
        assertEquals(sautee.stock, base.lireStock())
        assertEquals(Quantite.unites(28), base.lireStock().stockLigne(ligne))
        assertEquals(StatutBoite.ENTAMEE, base.lireStock().boites.single().statut)

        val annulee = sautee.prises.annuler(id, base.mouvementsDeLaPrise(id), base.lireStock(), mardi, ids)
        base.executerPrises(annulee.effets)
        assertEquals(Quantite.unites(28), base.lireStock().stockLigne(ligne))
        assertEquals(StatutPrise.A_VENIR, base.genererPrises(mardi).prise(id)!!.statut(mardi))
        assertEquals(
            listOf(TypeMouvement.OUVERTURE, TypeMouvement.PRISE, TypeMouvement.PRISE_ANNULEE),
            base.mouvementsDeLaPrise(id).map { it.type },
        )
    }

    @Test
    fun `des prises « si besoin » notées ensemble, modifiées puis annulées se relisent, suivent leur boîte, et ne préviennent pas les rappels`() {
        val base = BaseUtilisateur(context, nom = null)
        val o = ordonnanceSiBesoin(base)
        val (doliprane, spasfon) = o.siBesoin.map { it.id }
        entrerDolipraneEtSpasfon(base, o)
        val a = LocalDateTime(2026, 12, 22, 14, 10)
        val rappels = mutableListOf<List<PriseId>>()
        base.apresCommandePrises = { rappels += it }

        val notees = noterEnsemble(base, o, a)
        assertEquals(notees.prises, base.genererPrises(a))
        assertEquals(notees.stock, base.lireStock())
        val (dolipranePris, spasfonPris) = notees.prises.declarees
        assertEquals(listOf(dolipranePris), base.prisesDuJournal(doliprane).declarees)
        assertEquals(listOf(spasfonPris), base.prisesDuJournal(spasfon).declarees)

        val corrigees = enregistrer(base, o, a) { (d, s) ->
            listOf(d.copy(heure = LocalDateTime(2026, 12, 22, 13, 0), dose = Quantite.unites(1)), s.basculerAnnulation())
        }
        assertEquals(listOf(dolipranePris.copy(heureReelle = LocalDateTime(2026, 12, 22, 13, 0), dose = Quantite.unites(1))), corrigees.prises.declarees)
        assertEquals(corrigees.prises, base.genererPrises(a))
        assertEquals(corrigees.stock, base.lireStock())
        assertEquals(Quantite.unites(7), base.lireStock().stockLigne(doliprane))
        assertEquals(Quantite.unites(30), base.lireStock().stockLigne(spasfon))
        assertEquals(emptyList(), rappels)
    }

    @Test
    fun `une base de la version 23 découpe ses prises « si besoin » à plusieurs médicaments, une par médicament, à la même heure`() {
        val a = LocalDateTime(2026, 12, 22, 14, 10)
        lateinit var avant: Prises
        val base = baseV23("utilisateur-v23.db") { v23 ->
            val o = ordonnanceSiBesoin(v23)
            entrerDolipraneEtSpasfon(v23, o)
            noterEnsemble(v23, o, LocalDateTime(2026, 12, 22, 9, 0), Quantite.unites(1))
            avant = noterEnsemble(v23, o, a).prises
            reunir(v23)
        }
        val o = base.lire()
        val (doliprane, spasfon) = o.siBesoin.map { it.id }
        val stock = base.lireStock()

        val prises = base.genererPrises(a)

        assertEquals(avant.declarees.map { Triple(it.heureReelle, it.ligne, it.dose) }, prises.declarees.map { Triple(it.heureReelle, it.ligne, it.dose) })
        assertEquals(4, prises.declarees.map { it.id }.toSet().size)
        prises.declarees.forEach { p -> assertEquals(setOf(p.ligne), base.mouvementsDeLaPrise(p.id).map { it.ligne }.toSet()) }
        assertEquals(stock, base.lireStock())

        // annuler le dernier Doliprane rend ses 2 unités, et celles-là seulement
        enregistrer(base, o, a) { cartes -> cartes.takeLast(2).map { if (it.prise.ligne == doliprane) it.basculerAnnulation() else it } }
        assertEquals(Quantite.unites(7), base.lireStock().stockLigne(doliprane))
        assertEquals(Quantite.unites(27), base.lireStock().stockLigne(spasfon))
        assertEquals(3, base.genererPrises(a).declarees.size)
    }

    @Test
    fun `une prise à un seul médicament passe la version 24 telle quelle`() {
        val a = LocalDateTime(2026, 12, 22, 14, 10)
        lateinit var avant: Prises
        val base = baseV23("utilisateur-v23-seule.db") { v23 ->
            val o = ordonnanceSiBesoin(v23)
            avant = v23.genererPrises(a).declarer(mapOf(o.siBesoin.first().id to Quantite.unites(1)), o, v23.lireStock(), a, ids, IdentifiantsAleatoires)
                .also { v23.executerPrises(it.effets) }.prises
        }
        assertEquals(avant, base.genererPrises(a))
    }

    @Test
    fun `corrigée après un renouvellement puis découpée, une prise annulée rend les bonnes unités à la ligne reprise`() {
        val a = LocalDateTime(2026, 12, 22, 14, 10)
        val base = baseV23("utilisateur-v23-renouvelee.db") { v23 ->
            val o = ordonnanceSiBesoin(v23)
            entrerDolipraneEtSpasfon(v23, o)
            noterEnsemble(v23, o, a)
            val renouvelees = renouveler(v23, o)
            // la dose des deux change : rendues, puis décomptées sur les lignes reprises
            enregistrer(v23, renouvelees, a) { (d, s) -> listOf(d.copy(dose = Quantite.unites(3)), s.copy(dose = Quantite.unites(4))) }
            reunir(v23)
        }
        val o = base.lire()
        val (doliprane, spasfon) = o.siBesoin.map { it.id }
        val (dolipranePris, spasfonPris) = base.genererPrises(a).declarees
        fun journal(prise: PriseDeclaree) = base.mouvementsDeLaPrise(prise.id).map { Triple(it.type, it.ligne, it.variation) }
        assertEquals(
            listOf(
                Triple(TypeMouvement.OUVERTURE, dolipranePris.ligne, Quantite.ZERO),
                Triple(TypeMouvement.PRISE, dolipranePris.ligne, Quantite.unites(-2)),
                Triple(TypeMouvement.PRISE_ANNULEE, doliprane, Quantite.unites(2)),
                Triple(TypeMouvement.PRISE, doliprane, Quantite.unites(-3)),
            ),
            journal(dolipranePris),
        )
        assertEquals(listOf(-2, 2, -4).map { Quantite.unites(it) }, journal(spasfonPris).drop(1).map { it.third })

        enregistrer(base, o, a) { (d, s) -> listOf(d, s.basculerAnnulation()) }
        assertEquals(Quantite.unites(5), base.lireStock().stockLigne(doliprane))
        assertEquals(Quantite.unites(30), base.lireStock().stockLigne(spasfon))

        enregistrer(base, o, a) { (d) -> listOf(d.basculerAnnulation()) }
        assertEquals(Quantite.unites(8), base.lireStock().stockLigne(doliprane))
        assertEquals(emptyList(), base.genererPrises(a).declarees)
    }

    @Test
    fun `une boîte déplacée vers l'autre médicament garde, une fois la prise découpée, l'annulation de celui qu'elle avait servi`() {
        val a = LocalDateTime(2026, 12, 22, 14, 10)
        val base = baseV23("utilisateur-v23-deplacee.db") { v23 ->
            val o = ordonnanceSiBesoin(v23)
            val (doliprane) = o.siBesoin.map { it.id }
            entrerDolipraneEtSpasfon(v23, o)
            noterEnsemble(v23, o, a)
            val boite = v23.lireStock().boites.single { it.produit == PRODUIT_SPASFON.id }
            v23.executer(v23.lireStock().reaffecter(boite.id, Affectation.Manuelle(doliprane, Quantite.unites(1)), o, a, ids).effets)
            // rendues à la boîte, passée sur le Doliprane ; le Spasfon n'a plus de boîte à décompter
            enregistrer(v23, o, a) { (d, s) -> listOf(d, s.copy(dose = Quantite.unites(1))) }
            reunir(v23)
        }
        val o = base.lire()
        val (dolipranePris, spasfonPris) = base.genererPrises(a).declarees
        assertEquals(listOf(TypeMouvement.OUVERTURE, TypeMouvement.PRISE), base.mouvementsDeLaPrise(dolipranePris.id).map { it.type })
        assertEquals(TypeMouvement.PRISE_ANNULEE, base.mouvementsDeLaPrise(spasfonPris.id).last().type)

        enregistrer(base, o, a) { cartes -> cartes.map { it.basculerAnnulation() } }
        assertEquals(listOf(8, 30).map { Quantite.unites(it) }.toSet(), base.lireStock().boites.map { it.unitesRestantes }.toSet())
    }

    /** Une base remplie par [remplir], puis ramenée à la version 23 ; rendue mise à jour. */
    private fun baseV23(nom: String, remplir: (BaseUtilisateur) -> Unit): BaseUtilisateur {
        context.deleteDatabase(nom)
        BaseUtilisateur(context, nom).use { v23 ->
            remplir(v23)
            v23.writableDatabase.version = 23
        }
        return BaseUtilisateur(context, nom)
    }

    /** Réunit les prises « si besoin » de la même heure en une seule à plusieurs médicaments, comme jusqu'à la version 23. */
    private fun reunir(base: BaseUtilisateur) {
        val db = base.writableDatabase
        base.lirePrises(LocalDate(2026, 12, 1)).declarees.groupBy { it.heureReelle }.values.forEach { ensemble ->
            val premiere = ensemble.first().id.valeur
            ensemble.drop(1).forEachIndexed { i, p ->
                db.execSQL("UPDATE prescription_prise SET prise_id = ?, position = ? WHERE prise_id = ?", arrayOf<Any>(premiere, i + 1, p.id.valeur))
                db.execSQL("UPDATE mouvement SET prise_id = ? WHERE prise_id = ?", arrayOf(premiere, p.id.valeur))
                db.execSQL("DELETE FROM prise WHERE id = ?", arrayOf(p.id.valeur))
            }
        }
    }

    /** Une boîte de 8 pour le Doliprane, une de 30 pour le Spasfon. */
    private fun entrerDolipraneEtSpasfon(base: BaseUtilisateur, o: Ordonnances) {
        val (doliprane, spasfon) = o.siBesoin.map { it.id }
        base.executer(listOf(produit to doliprane, PRODUIT_SPASFON to spasfon).flatMap { (p, l) -> listOf(Effet.ProduitCree(p), Effet.EquivalenceCreee(Equivalence(p.id, l, Quantite.unites(1)))) })
        val entree = BrouillonEntree().ajouter(produit, doliprane).avecUnitesParBoite(0, 8).ajouter(PRODUIT_SPASFON, spasfon)
        base.executer(base.lireStock().entrer(entree, o, LocalDateTime(2026, 12, 19, 10, 30), ids).effets)
    }

    /** Note à l'heure [a] du Doliprane et du Spasfon, [dose] de chacun. */
    private fun noterEnsemble(base: BaseUtilisateur, o: Ordonnances, a: LocalDateTime, dose: Quantite = Quantite.unites(2)): ResultatPrises =
        base.genererPrises(a).declarer(o.siBesoin.associate { it.id to dose }, o, base.lireStock(), a, ids, IdentifiantsAleatoires)
            .also { base.executerPrises(it.effets) }

    /** « Enregistrer » dans « Dernières prises », sur les cartes de toutes les prises « si besoin » que [regler] a réglées. */
    private fun enregistrer(base: BaseUtilisateur, o: Ordonnances, a: LocalDateTime, regler: (List<BrouillonPriseDeclaree>) -> List<BrouillonPriseDeclaree>): ResultatPrises {
        val prises = base.genererPrises(a)
        val mouvements = prises.declarees.flatMap { base.mouvementsDeLaPrise(it.id) }
        return prises.enregistrer(BrouillonDernieresPrises(regler(prises.declarees.map(BrouillonPriseDeclaree::de))), o, mouvements, base.lireStock(), a, ids)
            .also { base.executerPrises(it.effets) }
    }

    /** Renouvelle l'ordonnance à l'identique, dès maintenant : ses boîtes passent aux lignes reprises. */
    private fun renouveler(base: BaseUtilisateur, o: Ordonnances): Ordonnances {
        val jour = LocalDate(2026, 12, 22)
        val brouillon = BrouillonRenouvellement.de(BrouillonOrdonnance.nouvelle(jour).avecPrescripteur("Dr Martin").avecDuree(3), o.liste.single())
        val geste = o.renouveler(brouillon, Demarrage.DES_MAINTENANT, jour, ids)
        val stock = base.lireStock()
        base.executer(geste.effets + stock.apresGeste(geste, stock.queDeviennentCesBoites(o, geste), LocalDateTime(2026, 12, 22, 14, 30), ids).effets)
        return base.lire()
    }

    @Test
    fun `la dernière prise « si besoin » de chaque prescription se relit même des semaines plus tard, pas les précédentes`() {
        val base = BaseUtilisateur(context, nom = null)
        val o = ordonnanceSiBesoin(base)
        val (doliprane, spasfon) = o.siBesoin
        fun noter(jour: Int, heure: Int, lignes: List<LigneId>) {
            val a = LocalDateTime(2026, 12, jour, heure, 0)
            base.executerPrises(base.genererPrises(a).declarer(lignes.associateWith { Quantite.unites(1) }, o, base.lireStock(), a, ids, IdentifiantsAleatoires).effets)
        }
        noter(2, 9, listOf(doliprane.id, spasfon.id))
        noter(2, 18, listOf(doliprane.id))
        noter(3, 18, listOf(doliprane.id))

        val relues = base.genererPrises(LocalDateTime(2026, 12, 22, 9, 0))

        assertEquals(LocalDateTime(2026, 12, 3, 18, 0), relues.situation(doliprane, o).derniere?.heureReelle)
        assertEquals(LocalDateTime(2026, 12, 2, 9, 0), relues.situation(spasfon, o).derniere?.heureReelle)
        assertEquals(2, relues.declarees.size)
    }

    @Test
    fun `une prise de la veille reculée au jour d'avant ne cache pas celle qui y était déjà, avant comme après l'enregistrement`() {
        val base = BaseUtilisateur(context, nom = null)
        val o = ordonnanceSiBesoin(base)
        val doliprane = o.siBesoin.first()
        for (a in listOf(LocalDateTime(2026, 12, 20, 12, 0), LocalDateTime(2026, 12, 21, 20, 0))) {
            base.executerPrises(base.genererPrises(a).declarer(mapOf(doliprane.id to Quantite.unites(1)), o, base.lireStock(), a, ids, IdentifiantsAleatoires).effets)
        }
        val mardi = LocalDateTime(2026, 12, 22, 9, 0)
        val reculee = LocalDateTime(2026, 12, 20, 8, 0)

        val r = enregistrer(base, o, mardi) { cartes -> cartes.map { if (it.heure.date == reculee.date) it else it.copy(heure = reculee) } }

        val avant = listOf(reculee, LocalDateTime(2026, 12, 20, 12, 0))
        assertEquals(avant, r.prises.situation(doliprane, o).prises.map { it.heureReelle })
        assertEquals(avant.last(), base.genererPrises(mardi).situation(doliprane, o).derniere?.heureReelle)
    }

    private fun ordonnanceSiBesoin(base: BaseUtilisateur): Ordonnances {
        val brouillon = BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 1)).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.unites(1)))
            .ajouterLigne(BrouillonLigne.libre("Spasfon").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.unites(2)))
        base.executer(Ordonnances(emptyList()).creer(brouillon, ids).effets)
        return base.lire()
    }
}
