package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import app.mediplanner.core.ProduitReconnu
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.ChoixRythme
import app.mediplanner.core.Presentation
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.BrouillonModification
import app.mediplanner.core.DelaiAlerteValidite
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.Identifiants
import app.mediplanner.core.Specialite
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.HeuresDesMoments
import app.mediplanner.core.Quantite
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.UniteSeuil
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val AUJOURDHUI = LocalDate(2026, 12, 13)

private fun ids() = object : Identifiants {
    var n = 0
    override fun ordonnance() = OrdonnanceId("o${++n}")
    override fun ligne() = LigneId("l${++n}")
    override fun boite() = error("Pas de boîte ici")
    override fun mouvement() = error("Pas de mouvement ici")
    override fun produit() = ProduitId("hors-base")
}

private fun unLeMatin(libelle: String) = BrouillonLigne.libre(libelle).plus(Moment.MATIN).plus(Moment.MATIN)

private fun brouillonDrMartin() = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
    .avecPrescripteur("Dr Martin")
    .avecDuree(12)
    .ajouterLigne(unLeMatin("Levothyrox 75"))
    .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN).plus(Moment.SOIR).plus(Moment.SOIR).plus(Moment.SOIR).plus(Moment.SOIR))

class PosologieEtatTest {
    @Test
    fun `l'écran de posologie montre les 4 moments côte à côte, tous à 0, et Ajouter la ligne désactivé`() {
        val e = posologieEtat(BrouillonLigne.libre("Levothyrox 75"))
        assertEquals("Levothyrox 75", e.libelle)
        assertEquals(listOf("Matin", "Midi", "Soir", "Coucher"), e.colonnes.map { it.nom })
        assertEquals(listOf("0", "0", "0", "0"), e.colonnes.map { it.valeur })
        assertTrue(e.colonnes.none { it.active || it.moinsActif })
        assertFalse(e.peutAjouter)
        assertEquals("Choisis au moins une dose.", e.resume)
    }

    @Test
    fun `une dose active la colonne, le bouton moins et Ajouter la ligne`() {
        val e = posologieEtat(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN).plus(Moment.SOIR).plus(Moment.SOIR))
        assertEquals(listOf("½", "0", "1", "0"), e.colonnes.map { it.valeur })
        assertEquals(listOf(true, false, true, false), e.colonnes.map { it.active })
        assertEquals(listOf(true, false, true, false), e.colonnes.map { it.moinsActif })
        assertTrue(e.peutAjouter)
        assertEquals("½ comprimé le matin, 1 le soir", e.resume)
        assertEquals("Matin : ½ comprimé", e.colonnes[0].description)
    }
}

class SaisieEtatTest {
    @Test
    fun `l'en-tête vide explique ce qui manque avant de valider`() {
        val e = saisieEtat(BrouillonOrdonnance.nouvelle(AUJOURDHUI))
        assertEquals("13 déc. 2026", e.date)
        assertEquals("Valable", e.libelleDuree)
        assertEquals("", e.duree)
        assertEquals("mois", e.uniteDuree)
        assertNull(e.echeance)
        assertFalse(e.peutValider)
        assertEquals("Indique le prescripteur.", e.aide)
    }

    @Test
    fun `l'aide suit les champs manquants dans l'ordre de l'écran`() {
        val b = BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Martin")
        assertEquals("Indique la durée de validité.", saisieEtat(b).aide)
        assertEquals("La durée ne peut pas être nulle.", saisieEtat(b.avecDuree(0)).aide)
        assertEquals("Ajoute au moins un médicament.", saisieEtat(b.avecDuree(3)).aide)
    }

    @Test
    fun `un brouillon complet liste ses lignes et se valide`() {
        val e = saisieEtat(brouillonDrMartin())
        assertEquals("12", e.duree)
        assertEquals("valable jusqu'au 12 déc. 2027", e.echeance)
        assertEquals(listOf("Levothyrox 75", "Ramipril 5 mg"), e.lignes.map { it.libelle })
        assertEquals(listOf("1 comprimé le matin", "½ comprimé le matin, 2 le soir"), e.lignes.map { it.posologie })
        assertTrue(e.peutValider)
        assertNull(e.aide)
    }
}

class ListeEtFicheTest {
    private val ordonnances = Ordonnances(emptyList()).creer(brouillonDrMartin(), ids()).ordonnances

    @Test
    fun `la liste des ordonnances affiche l'en-tête de chacune`() {
        val carte = listeOrdonnances(ordonnances, AUJOURDHUI).cartes.single()
        assertEquals(OrdonnanceId("o1"), carte.id)
        assertEquals("Dr Martin", carte.prescripteur)
        assertEquals("à renouveler du 13 déc. 2026 · 2 médicaments", carte.detail)
        assertEquals("valable 12 mois, jusqu'au 12 déc. 2027", carte.suite)
        assertEquals(Tampon.ACTIVE, carte.tampon)
        assertEquals("active", carte.texteTampon)
    }

    @Test
    fun `la fiche d'ordonnance affiche l'en-tête et les lignes avec leur posologie`() {
        val fiche = ficheOrdonnance(ordonnances.liste.single(), AUJOURDHUI)
        assertEquals("Dr Martin", fiche.prescripteur)
        assertEquals("Ordonnance à renouveler du 13 déc. 2026", fiche.detail)
        assertEquals("valable 12 mois, jusqu'au 12 déc. 2027", fiche.validite)
        assertEquals("active", fiche.statut)
        assertEquals(
            listOf(LigneEtat("Levothyrox 75", "1 comprimé le matin"), LigneEtat("Ramipril 5 mg", "½ comprimé le matin, 2 le soir")),
            fiche.lignes,
        )
    }

    @Test
    fun `une ligne retirée reste sur la fiche avec sa date de retrait, mais ne compte plus dans la liste`() {
        val o = ordonnances.liste.single()
        val retiree = o.copy(lignes = listOf(o.lignes[0], o.lignes[1].copy(retireeLe = LocalDate(2027, 2, 1))))
        assertEquals(LigneEtat("Ramipril 5 mg", "retiré le 1er févr. 2027"), ficheOrdonnance(retiree, AUJOURDHUI).lignes[1])
        assertEquals("à renouveler du 13 déc. 2026 · 1 médicament", listeOrdonnances(Ordonnances(listOf(retiree)), AUJOURDHUI).cartes.single().detail)
    }

    @Test
    fun `une ligne au coucher ou en plusieurs unités s'écrit au pluriel et au coucher`() {
        val b = BrouillonLigne.libre("Seresta").plus(Moment.COUCHER).plus(Moment.COUCHER).plus(Moment.COUCHER).plus(Moment.COUCHER)
        assertEquals("2 comprimés au coucher", posologieEtat(b).resume)
    }
}

class RechercheEtatTest {
    private val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")
    private val triatec = Specialite("69000001", "TRIATEC 5 mg, comprimé sécable")

    @Test
    fun `un groupe s'affiche par son libellé court, « générique de » sa spécialité de référence en petit, et tel quel vient en dernier`() {
        val e = rechercheEtat("rami ", listOf(ramipril, triatec))
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), e.resultats.map { it.affichage })
        assertEquals(listOf("générique de Triatec · comprimé sécable", "comprimé sécable"), e.resultats.map { it.detail })
        assertEquals("Utiliser \"rami\" tel quel", e.telQuel)
    }

    @Test
    fun `un groupe au libellé ANSM chargé s'affiche sans sel ni « équivalant à »`() {
        val tahor = GroupeGenerique("1", "ATORVASTATINE CALCIQUE TRIHYDRATEE équivalant à 10 mg ATORVASTATINE - TAHOR 10 mg, comprimé pelliculé")
        val r = rechercheEtat("ator", listOf(tahor)).resultats.single()
        assertEquals("Atorvastatine 10 mg", r.affichage)
        assertEquals("générique de Tahor · comprimé pelliculé", r.detail)
    }

    @Test
    fun `une dénomination commune s'affiche comme un groupe, avec sa forme en petit et sans marque`() {
        val gelule = DenominationCommune("paracetamol 1000 mg / gelule", "Paracétamol 1 g", UniteLigne.GELULE)
        val doliprane = Specialite("69309629", "DOLIPRANE 1000 mg, gélule")
        val e = rechercheEtat("paracétamol 1", listOf(gelule, doliprane))
        assertEquals(listOf("Paracétamol 1 g", "Doliprane 1000 mg"), e.resultats.map { it.affichage })
        assertEquals(listOf("gélule", "gélule"), e.resultats.map { it.detail })
        assertEquals("générique", posologieEtat(BrouillonLigne.depuis(gelule), gelule).rattachement)
        assertEquals("générique", posologieEtat(BrouillonLigne.depuis(gelule), null).rattachement)
    }

    @Test
    fun `une entrée trouvée par un synonyme garde son nom officiel et montre le synonyme en petit, devant la forme`() {
        val aspirine100 = DenominationCommune("acetylsalicylique acide 100 mg / comprime", "Acide acétylsalicylique 100 mg", UniteLigne.COMPRIME, "aspirine")
        val duoplavin = GroupeGenerique(
            "1708",
            "CLOPIDOGREL (HYDROGENOSULFATE DE) équivalant à CLOPIDOGREL 75 mg + ACIDE ACETYLSALICYLIQUE 75 mg - DUOPLAVIN 75 mg/75 mg, comprimé pelliculé",
            "aspirine",
        )
        val e = rechercheEtat("aspirine", listOf(aspirine100, duoplavin))
        assertEquals(listOf("Acide acétylsalicylique 100 mg", "Clopidogrel 75 mg + acide acetylsalicylique 75 mg"), e.resultats.map { it.affichage })
        assertEquals(
            listOf("aspirine · comprimé", "générique de Duoplavin · aspirine · comprimé pelliculé"),
            e.resultats.map { it.detail },
        )
        assertEquals("Acide acétylsalicylique 100 mg", BrouillonLigne.depuis(aspirine100).libelle)
    }

    @Test
    fun `le texte tapé est proposé tel quel, rien tant que le champ est vide`() {
        assertEquals("Utiliser \"Préparation magistrale\" tel quel", rechercheEtat("  Préparation magistrale ", emptyList()).telQuel)
    }

    @Test
    fun `sans texte, ni résultat ni option tel quel`() {
        val e = rechercheEtat("  ", emptyList())
        assertTrue(e.resultats.isEmpty())
        assertNull(e.telQuel)
    }

    @Test
    fun `la barre de posologie dit à quoi la ligne est rattachée`() {
        assertEquals("générique de Triatec", posologieEtat(BrouillonLigne.depuis(ramipril), ramipril).rattachement)
        assertEquals("spécialité", posologieEtat(BrouillonLigne.depuis(triatec), triatec).rattachement)
        assertEquals("tel que saisi", posologieEtat(BrouillonLigne.libre("Préparation"), null).rattachement)
    }
}

class PosologieCompleteEtatTest {
    private val demiMatinEtSoir = BrouillonLigne.libre("Levothyrox 75").plus(Moment.MATIN).plus(Moment.SOIR)

    @Test
    fun `chaque colonne montre l'heure du moment réglée, et le résumé ne dit pas d'heure`() {
        val reglees = HeuresDesMoments.PAR_DEFAUT.avec(Moment.MATIN, LocalTime(7, 0))!!
        val e = posologieEtat(demiMatinEtSoir, heures = reglees)
        assertEquals(listOf("7h00", "12h30", "19h30", "22h30"), e.colonnes.map { it.heure })
        assertEquals("½ comprimé le matin, ½ le soir", e.resume)
    }

    @Test
    fun `l'unité de ligne s'affiche en pilule et se choisit dans la liste courte`() {
        val e = posologieEtat(demiMatinEtSoir.avecUnite(UniteLigne.SACHET))
        assertEquals("sachet", e.unite)
        assertEquals(
            listOf("comprimé", "gélule", "sachet", "ml", "goutte", "pulvérisation", "dose", "application", "autre"),
            e.unites.map { it.libelle },
        )
        assertEquals(listOf(UniteLigne.SACHET), e.unites.filter { it.choisie }.map { it.unite })
    }

    @Test
    fun `le plus se grise à la valeur maximale de l'unité`() {
        val e = posologieEtat(BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.unites(4)))
        assertEquals(listOf(false, true, true, true), e.colonnes.map { it.plusActif })
    }

    @Test
    fun `le choix fin d'un comprimé propose les quarts et marque la dose du moment`() {
        val c = choixFin(BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.parse("0,75")), Moment.MATIN)
        assertEquals("Combien le matin ?", c.titre)
        assertEquals(listOf("0", "¼", "½", "¾", "1"), c.valeurs.take(5).map { it.texte })
        assertEquals(listOf("¾"), c.valeurs.filter { it.choisie }.map { it.texte })
    }

    @Test
    fun `les quarts s'écrivent aussi sur les lignes de l'en-tête`() {
        val b = BrouillonOrdonnance.nouvelle(AUJOURDHUI).ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").choisir(Moment.MATIN, Quantite.QUART))
        assertEquals("¼ comprimé le matin", saisieEtat(b).lignes.single().posologie)
    }
}

class SubstituablesEtatTest {
    private val ramipril = GroupeGenerique("9001", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable")
    private val triatec = Specialite("69000001", "TRIATEC 5 mg, comprimé sécable")
    private val biogaran = Specialite("69000003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable")
    private val arrow = Specialite("69000009", "RAMIPRIL ARROW 5 mg, comprimé sécable")

    private fun reconnu(scannee: Specialite) = ProduitReconnu(
        Presentation("3400930000038", scannee.cis, "plaquette(s) de 90 comprimé(s)", 90),
        scannee,
        ramipril,
        listOf(scannee) + listOf(triatec, arrow, biogaran).filter { it != scannee },
        listOf(triatec),
    )

    @Test
    fun `après le scan d'un générique, le nom sans laboratoire vient en tête, présélectionné, puis le princeps`() {
        val e = substituablesEtat(Etape.Substituables(reconnu(biogaran), ""))
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), e.options.map { it.libelle })
        assertEquals(listOf("générique de Triatec", "princeps"), e.options.map { it.detail })
        assertEquals(listOf(true, false), e.options.map { it.choisie })
        assertEquals("Choisir Ramipril 5 mg", e.bouton)
        assertTrue(e.peutChoisir)
        assertNull(e.siVide)
    }

    @Test
    fun `après le scan d'une marque, le nom sans laboratoire vient en tête mais la marque scannée est présélectionnée`() {
        val e = substituablesEtat(Etape.Substituables(reconnu(triatec), ""))
        assertEquals(listOf("Ramipril 5 mg", "Triatec 5 mg"), e.options.map { it.libelle })
        assertEquals("le produit scanné · princeps", e.options[1].detail)
        assertEquals(listOf(false, true), e.options.map { it.choisie })
        assertEquals("Choisir Triatec 5 mg", e.bouton)
    }

    @Test
    fun `les génériques de laboratoire, y compris la boîte scannée, n'apparaissent qu'en tapant le laboratoire`() {
        val e = substituablesEtat(Etape.Substituables(reconnu(biogaran), "", filtre = "biog"))
        assertEquals(listOf("Ramipril biogaran 5 mg"), e.options.map { it.libelle })
        assertEquals(listOf("le produit scanné"), e.options.map { it.detail })
        assertEquals(listOf(true), e.options.map { it.choisie })
    }

    @Test
    fun `un filtre sans résultat désactive le choix`() {
        val vide = substituablesEtat(Etape.Substituables(reconnu(triatec), "", filtre = "kardegic"))
        assertTrue(vide.options.isEmpty())
        assertFalse(vide.peutChoisir)
        assertEquals("Aucun médicament ne correspond à « kardegic ».", vide.siVide)
    }

    private val paracetamol1g = DenominationCommune("paracetamol 1000 mg / comprime", "Paracétamol 1 g", UniteLigne.COMPRIME)
    private val doliprane = Specialite("70001", "DOLIPRANE 1000 mg, comprimé")
    private val paracetamolBiogaran = Specialite("70003", "PARACETAMOL BIOGARAN 1 g, comprimé")

    private fun reconnuSansGroupe(scannee: Specialite) = ProduitReconnu(
        Presentation("3400930000113", scannee.cis, "plaquette(s) de 8 comprimé(s)", 8),
        scannee,
        null,
        listOf(scannee),
        emptyList(),
        paracetamol1g,
        listOf(doliprane, paracetamolBiogaran),
    )

    @Test
    fun `après le scan d'un générique sans groupe, la dénomination commune vient en tête, présélectionnée, puis les marques`() {
        val e = substituablesEtat(Etape.Substituables(reconnuSansGroupe(paracetamolBiogaran), ""))
        assertEquals(listOf("Paracétamol 1 g", "Doliprane 1000 mg"), e.options.map { it.libelle })
        assertEquals(listOf("comprimé", "marque"), e.options.map { it.detail })
        assertEquals(listOf(true, false), e.options.map { it.choisie })
        assertEquals("Choisir Paracétamol 1 g", e.bouton)
    }

    @Test
    fun `après le scan d'une marque sans groupe, la marque scannée est présélectionnée`() {
        val e = substituablesEtat(Etape.Substituables(reconnuSansGroupe(doliprane), ""))
        assertEquals(listOf("Paracétamol 1 g", "Doliprane 1000 mg"), e.options.map { it.libelle })
        assertEquals("le produit scanné · marque", e.options[1].detail)
        assertEquals(listOf(false, true), e.options.map { it.choisie })
    }

    @Test
    fun `le générique de laboratoire scanné sans groupe n'apparaît qu'en tapant le laboratoire`() {
        val e = substituablesEtat(Etape.Substituables(reconnuSansGroupe(paracetamolBiogaran), "", filtre = "biog"))
        assertEquals(listOf("Paracetamol biogaran 1 g"), e.options.map { it.libelle })
        assertEquals(listOf("le produit scanné"), e.options.map { it.detail })
    }

    @Test
    fun `après un scan non reconnu, la recherche affiche le message`() {
        assertEquals("Boîte non reconnue", rechercheEtat("rami", emptyList(), "Boîte non reconnue").message)
        assertNull(rechercheEtat("rami", emptyList()).message)
    }
}

private fun brouillonPonctuel(duree: Int?) = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
    .avecPrescripteur("Dr Durand")
    .ponctuelle()
    .avecDuree(duree)
    .ajouterLigne(unLeMatin("Amoxicilline 1 g"))

class OrdonnancePonctuelleEtatTest {
    @Test
    fun `la saisie propose la nature, à renouveler par défaut`() {
        val e = saisieEtat(BrouillonOrdonnance.nouvelle(AUJOURDHUI))
        assertFalse(e.ponctuelle)
        assertEquals("à renouveler", e.nature)
    }

    @Test
    fun `une saisie ponctuelle demande une durée de traitement facultative, en jours`() {
        val e = saisieEtat(brouillonPonctuel(null))
        assertTrue(e.ponctuelle)
        assertEquals("ponctuelle", e.nature)
        assertEquals("Durée", e.libelleDuree)
        assertEquals("", e.duree)
        assertNull(e.echeance)
        assertTrue(e.peutValider)
        assertNull(e.aide)
        val sept = saisieEtat(brouillonPonctuel(7))
        assertEquals("7", sept.duree)
        assertEquals("jours", sept.uniteDuree)
        assertEquals("jusqu'au 19 déc. 2026", sept.echeance)
        assertEquals("jour", saisieEtat(brouillonPonctuel(1)).uniteDuree)
        assertEquals("La durée ne peut pas être nulle.", saisieEtat(brouillonPonctuel(0)).aide)
    }

    @Test
    fun `l'unité de la durée se choisit entre jours et mois`() {
        val e = saisieEtat(brouillonPonctuel(2).avecUniteDuree(UniteDuree.MOIS))
        assertEquals("mois", e.uniteDuree)
        assertEquals(listOf("jours" to false, "mois" to true), e.unitesDuree.map { it.libelle to it.choisie })
        assertEquals("jusqu'au 12 févr. 2027", e.echeance)
    }

    @Test
    fun `une ordonnance ponctuelle dit sa durée et son dernier jour, ou qu'elle n'en a pas`() {
        val ordonnances = Ordonnances(emptyList()).creer(brouillonPonctuel(7), ids()).ordonnances
        val carte = listeOrdonnances(ordonnances, AUJOURDHUI).cartes.single()
        assertEquals("pendant 7 jours, jusqu'au 19 déc. 2026", carte.suite)
        val fiche = ficheOrdonnance(ordonnances.liste.single(), AUJOURDHUI)
        assertEquals("Ordonnance ponctuelle du 13 déc. 2026", fiche.detail)
        val sansDuree = Ordonnances(emptyList()).creer(brouillonPonctuel(null), ids()).ordonnances.liste.single()
        assertEquals("sans durée", ficheOrdonnance(sansDuree, AUJOURDHUI).validite)
        val unJour = Ordonnances(emptyList()).creer(brouillonPonctuel(1), ids()).ordonnances.liste.single()
        assertEquals("pendant 1 jour, jusqu'au 13 déc. 2026", ficheOrdonnance(unJour, AUJOURDHUI).validite)
        val unMois = Ordonnances(emptyList()).creer(brouillonPonctuel(1).avecUniteDuree(UniteDuree.MOIS), ids()).ordonnances.liste.single()
        assertEquals("pendant 1 mois, jusqu'au 12 janv. 2027", ficheOrdonnance(unMois, AUJOURDHUI).validite)
    }

    @Test
    fun `la fiche d'une ordonnance active propose de l'archiver, avec une confirmation`() {
        val fiche = ficheOrdonnance(Ordonnances(emptyList()).creer(brouillonDrMartin(), ids()).ordonnances.liste.single(), AUJOURDHUI)
        assertTrue(fiche.peutArchiver)
        assertEquals("Archiver l'ordonnance du Dr Martin du 13 déc. 2026 ?", fiche.confirmationArchivage)
        assertEquals("Ses médicaments sortent du traitement. Une ordonnance archivée ne se réactive pas.", fiche.consequenceArchivage)
    }

    @Test
    fun `la fiche d'une ordonnance archivée est en lecture seule et dit depuis quand`() {
        val ordonnances = Ordonnances(emptyList()).creer(brouillonDrMartin(), ids()).ordonnances
            .archiver(OrdonnanceId("o1"), LocalDate(2027, 2, 1)).ordonnances
        val fiche = ficheOrdonnance(ordonnances.liste.single(), AUJOURDHUI)
        assertFalse(fiche.peutArchiver)
        assertEquals("archivée le 1er févr. 2027", fiche.statut)
        assertEquals("archivée le 1er févr. 2027", archivesOrdonnances(ordonnances).single().lignes.single().fin)
    }
}

/** Ordonnance du Dr Martin du 13 décembre 2026, valable 12 mois : dernier jour le 12 décembre 2027. */
class AlerteFinDeValiditeEtatTest {
    private val ordonnances = Ordonnances(emptyList()).creer(brouillonDrMartin(), ids()).ordonnances

    private fun alerte(le: LocalDate) = ficheOrdonnance(ordonnances.liste.single(), le).alerte
    private fun carte(le: LocalDate) = listeOrdonnances(ordonnances, le).cartes.single()

    @Test
    fun `hors du délai, la carte n'a pas d'alerte`() {
        assertNull(alerte(LocalDate(2027, 11, 11)))
    }

    @Test
    fun `dans le délai, l'alerte nomme le prescripteur et dit dans combien de jours arrive son dernier jour de validité`() {
        assertEquals(AlerteEtat("Dr Martin", "ordonnance qui expire dans 30 jours"), alerte(LocalDate(2027, 11, 12)))
        assertEquals("ordonnance qui expire dans 2 jours", alerte(LocalDate(2027, 12, 10))?.texte)
        assertEquals("ordonnance qui expire demain", alerte(LocalDate(2027, 12, 11))?.texte)
        assertEquals("ordonnance qui expire aujourd'hui", alerte(LocalDate(2027, 12, 12))?.texte)
    }

    @Test
    fun `après le dernier jour, l'alerte dit que l'ordonnance est expirée et depuis quand`() {
        assertEquals("ordonnance expirée depuis le 13 déc. 2027", alerte(LocalDate(2027, 12, 13))?.texte)
        assertEquals("ordonnance expirée depuis le 13 déc. 2027", alerte(LocalDate(2028, 3, 1))?.texte)
        assertEquals(Tampon.EXPIREE, carte(LocalDate(2028, 3, 1)).tampon)
        assertEquals("expirée depuis le 13 déc. 2027", carte(LocalDate(2028, 3, 1)).suite)
    }

    @Test
    fun `la carte de la liste dit la même chose avec un tampon`() {
        val le = LocalDate(2027, 12, 1)
        assertEquals("ordonnance qui expire dans 11 jours", alerte(le)?.texte)
        assertEquals(Tampon.BIENTOT, carte(le).tampon)
        assertEquals("dans 11 j", carte(le).texteTampon)
        assertEquals("expire dans 11 jours", carte(le).suite)
        assertEquals("demain", carte(LocalDate(2027, 12, 11)).texteTampon)
        assertEquals("aujourd'hui", carte(LocalDate(2027, 12, 12)).texteTampon)
        assertEquals(Tampon.ACTIVE, carte(LocalDate(2027, 11, 11)).tampon)
    }

    @Test
    fun `le délai réglé décide quand l'alerte apparaît`() {
        val le = LocalDate(2027, 11, 20)
        assertEquals(Tampon.ACTIVE, listeOrdonnances(ordonnances, le, DelaiAlerteValidite(10)).cartes.single().tampon)
        assertNull(ficheOrdonnance(ordonnances.liste.single(), le, DelaiAlerteValidite(10)).alerte)
    }

    @Test
    fun `une ordonnance ponctuelle ou archivée n'a pas d'alerte`() {
        val ponctuelle = Ordonnances(emptyList()).creer(brouillonPonctuel(7), ids()).ordonnances
        assertEquals(Tampon.ACTIVE, listeOrdonnances(ponctuelle, LocalDate(2026, 12, 19)).cartes.single().tampon)
        val archivee = ordonnances.archiver(OrdonnanceId("o1"), LocalDate(2027, 12, 1)).ordonnances
        assertNull(ficheOrdonnance(archivee.liste.single(), LocalDate(2027, 12, 1)).alerte)
    }
}

class RythmeEtatTest {
    private val ramipril = BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.MATIN).plus(Moment.SOIR)
    private fun certainsJours(b: BrouillonLigne, vararg jours: DayOfWeek) =
        jours.fold(b.avecRythme(ChoixRythme.CERTAINS_JOURS)) { acc, j -> acc.basculerJour(j) }

    @Test
    fun `le rythme replié dit tous les jours, le jour unique, les jours abrégés ou si besoin`() {
        assertEquals("Tous les jours", posologieEtat(ramipril).rythme)
        assertEquals("Le lundi", posologieEtat(certainsJours(ramipril, DayOfWeek.MONDAY)).rythme)
        assertEquals("lun., jeu.", posologieEtat(certainsJours(ramipril, DayOfWeek.THURSDAY, DayOfWeek.MONDAY)).rythme)
        assertEquals("Choisis les jours", posologieEtat(certainsJours(ramipril)).rythme)
        assertEquals("Tous les jours", posologieEtat(certainsJours(ramipril, *DayOfWeek.entries.toTypedArray())).rythme)
        assertEquals("Si besoin", posologieEtat(ramipril.avecRythme(ChoixRythme.SI_BESOIN)).rythme)
    }

    @Test
    fun `la feuille propose les trois rythmes et les 7 jours à cocher`() {
        val e = posologieEtat(certainsJours(ramipril, DayOfWeek.MONDAY))
        assertEquals(listOf("Tous les jours", "Certains jours", "Si besoin"), e.rythmes.map { it.libelle })
        assertEquals(listOf(ChoixRythme.CERTAINS_JOURS), e.rythmes.filter { it.choisie }.map { it.choix })
        assertEquals(listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim."), e.jours.map { it.court })
        assertEquals(listOf("lundi"), e.jours.filter { it.coche }.map { it.nom })
    }

    @Test
    fun `en certains jours sans jour coché, Ajouter la ligne est désactivé et l'aide le dit`() {
        val e = posologieEtat(certainsJours(ramipril))
        assertFalse(e.peutAjouter)
        assertEquals("Coche au moins un jour.", e.resume)
    }

    @Test
    fun `le résumé manuscrit intègre le rythme`() {
        assertEquals("½ comprimé le matin, ½ le soir · le lundi", posologieEtat(certainsJours(ramipril, DayOfWeek.MONDAY)).resume)
        assertEquals("½ comprimé le matin, ½ le soir · lun., jeu.", posologieEtat(certainsJours(ramipril, DayOfWeek.MONDAY, DayOfWeek.THURSDAY)).resume)
        val siBesoin = ramipril.avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()
        assertEquals("1 comprimé par prise · si besoin", posologieEtat(siBesoin).resume)
    }

    @Test
    fun `en si besoin, un seul compteur par prise remplace les 4 colonnes`() {
        val e = posologieEtat(ramipril.avecRythme(ChoixRythme.SI_BESOIN).plusParPrise())
        assertTrue(e.siBesoin)
        assertEquals("½", e.parPrise.valeur)
        assertTrue(e.parPrise.active && e.parPrise.moinsActif && e.parPrise.plusActif)
        assertEquals("Par prise : ½ comprimé", e.parPrise.description)
        assertTrue(e.peutAjouter)
        assertFalse(posologieEtat(ramipril).siBesoin)
        assertEquals("Choisis au moins une dose.", posologieEtat(BrouillonLigne.libre("Doliprane").avecRythme(ChoixRythme.SI_BESOIN)).resume)
    }

    @Test
    fun `en si besoin, le seuil minimum facultatif se saisit en comprimés ou en boîtes, et entre dans le résumé`() {
        val siBesoin = ramipril.avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()

        val vide = posologieEtat(siBesoin).seuil
        assertEquals(SeuilEtat("", listOf(OptionSeuil(UniteSeuil.UNITES, "comprimés", true), OptionSeuil(UniteSeuil.BOITES, "boîtes", false))), vide)
        assertEquals("1 comprimé par prise · si besoin", posologieEtat(siBesoin).resume)

        val boites = posologieEtat(siBesoin.avecSeuilMinimum(2).avecUniteSeuil(UniteSeuil.BOITES))
        assertEquals("2", boites.seuil?.valeur)
        assertEquals(listOf(false, true), boites.seuil?.unites?.map { it.choisie })
        assertEquals("1 comprimé par prise · si besoin · seuil 2 boîtes", boites.resume)

        assertNull(posologieEtat(ramipril.avecSeuilMinimum(2)).seuil)
    }

    @Test
    fun `en si besoin, le délai entre deux prises part de pas de délai, va d'heure en heure et entre dans le résumé`() {
        val siBesoin = ramipril.avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()

        assertEquals(CompteurSiBesoin("pas de délai", active = false, plusActif = true, moinsActif = false, "Espacer d'au moins : pas de délai"), posologieEtat(siBesoin).delai)

        val sixHeures = siBesoin.plusDelai(6)
        assertEquals(CompteurSiBesoin("6 h", active = true, plusActif = true, moinsActif = true, "Espacer d'au moins : 6 h"), posologieEtat(sixHeures).delai)
        assertEquals("1 comprimé par prise · si besoin · 6 h entre deux prises", posologieEtat(sixHeures).resume)
        assertEquals("1 comprimé par prise · si besoin · 6 h entre deux prises · seuil 8 comprimés", posologieEtat(sixHeures.avecSeuilMinimum(8)).resume)

        assertFalse(posologieEtat(siBesoin.plusDelai(24)).delai!!.plusActif)
        assertNull(posologieEtat(ramipril).delai)
    }

    private fun BrouillonLigne.plusDelai(heures: Int) = (1..heures).fold(this) { b, _ -> b.plusDelai() }

    @Test
    fun `le choix fin par prise propose les mêmes valeurs que les moments`() {
        val c = choixFinParPrise(BrouillonLigne.libre("Doliprane").avecRythme(ChoixRythme.SI_BESOIN).choisirParPrise(Quantite.QUART))
        assertEquals("Combien par prise ?", c.titre)
        assertEquals(listOf("0", "¼", "½"), c.valeurs.take(3).map { it.texte })
        assertEquals(listOf("¼"), c.valeurs.filter { it.choisie }.map { it.texte })
    }

    @Test
    fun `le rythme est relu sur la fiche de l'ordonnance et sur l'en-tête`() {
        val brouillon = BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Martin").avecDuree(12)
            .ajouterLigne(certainsJours(ramipril, DayOfWeek.MONDAY))
            .ajouterLigne(BrouillonLigne.libre("Doliprane 1000 mg").avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise())
        val attendu = listOf(
            LigneEtat("Ramipril 5 mg", "½ comprimé le matin, ½ le soir · le lundi"),
            LigneEtat("Doliprane 1000 mg", "1 comprimé par prise · si besoin"),
        )
        assertEquals(attendu, saisieEtat(brouillon).lignes)
        val o = Ordonnances(emptyList()).creer(brouillon, ids()).ordonnances.liste.single()
        assertEquals(attendu, ficheOrdonnance(o, AUJOURDHUI).lignes)
    }
}

class RevueEtRecapitulatifTest {
    private val ordonnances = Ordonnances(emptyList()).creer(
        BrouillonOrdonnance.nouvelle(AUJOURDHUI)
            .avecPrescripteur("Dr Martin")
            .avecDuree(12)
            .ajouterLigne(unLeMatin("Levothyrox 75"))
            .ajouterLigne(BrouillonLigne.libre("Ramipril 5 mg").plus(Moment.SOIR))
            .ajouterLigne(BrouillonLigne.libre("Bisoprolol 2,5 mg").plus(Moment.MATIN).plus(Moment.MATIN)),
        ids(),
    ).ordonnances
    private val martin = ordonnances.liste.single()

    /** Levothyrox inchangée, Ramipril modifiée, Bisoprolol retirée, Kardégic nouvelle. */
    private fun quatreMentions() = BrouillonModification.de(martin)
        .modifierLigne(1, BrouillonLigne.depuisLigne(martin.lignes[1]).plus(Moment.SOIR))
        .retirerLigne(2)
        .ajouterLigne(BrouillonLigne.libre("Kardégic 75 mg").avecUnite(UniteLigne.SACHET).plus(Moment.MIDI).plus(Moment.MIDI))

    @Test
    fun `la revue porte une mention par ligne, l'ancien et le nouveau côte à côte pour une ligne modifiée`() {
        val revue = revueEtat(quatreMentions())
        assertEquals(
            listOf(
                LigneRevueEtat("Levothyrox 75", "1 comprimé le matin", "inchangé", null, barree = false),
                LigneRevueEtat("Ramipril 5 mg", "1 comprimé le soir", "modifié", "soir ½ → 1", barree = false),
                LigneRevueEtat("Bisoprolol 2,5 mg", "1 comprimé le matin", "retiré", null, barree = true),
                LigneRevueEtat("Kardégic 75 mg", "1 sachet le midi", "nouveau", null, barree = false),
            ),
            revue.lignes,
        )
        assertTrue(revue.peutContinuer)
        assertNull(revue.aide)
    }

    @Test
    fun `sans changement, la revue ne mène pas au récapitulatif`() {
        val revue = revueEtat(BrouillonModification.de(martin))
        assertFalse(revue.peutContinuer)
        assertEquals("Aucun changement pour l'instant.", revue.aide)
        assertEquals("Indique le prescripteur.", revueEtat(BrouillonModification.de(martin).avecEnTete { it.avecPrescripteur("") }).aide)
    }

    @Test
    fun `un changement de rythme ou de libellé se lit en clair`() {
        val m = BrouillonModification.de(martin)
            .modifierLigne(0, BrouillonLigne.depuisLigne(martin.lignes[0]).avecLibelle("Levothyrox 75 µg").avecRythme(ChoixRythme.CERTAINS_JOURS).basculerJour(DayOfWeek.MONDAY))
            .modifierLigne(1, BrouillonLigne.depuisLigne(martin.lignes[1]).avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise())
        val lignes = revueEtat(m).lignes
        assertEquals("Levothyrox 75 → Levothyrox 75 µg, tous les jours → le lundi", lignes[0].changements)
        assertEquals("soir ½ → 0, tous les jours → si besoin, 1 par prise", lignes[1].changements)
    }

    @Test
    fun `un seuil minimum posé puis changé se lit en clair`() {
        val siBesoin = BrouillonLigne.depuisLigne(martin.lignes[1]).avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()
        val pose = BrouillonModification.de(martin).modifierLigne(1, siBesoin.avecSeuilMinimum(8))
        assertEquals("soir ½ → 0, tous les jours → si besoin, 1 par prise, seuil aucun → 8 comprimés", revueEtat(pose).lignes[1].changements)

        val paracetamol = pose.revue.lignes[1].actuelle
        val change = BrouillonModification.de(martin.copy(lignes = listOf(paracetamol)))
            .modifierLigne(0, BrouillonLigne.depuisLigne(paracetamol).avecSeuilMinimum(1).avecUniteSeuil(UniteSeuil.BOITES))
        assertEquals("seuil 8 comprimés → 1 boîte", revueEtat(change).lignes[0].changements)
    }

    @Test
    fun `un délai entre deux prises posé, changé ou retiré se lit en clair, à côté de la dose par prise`() {
        val siBesoin = BrouillonLigne.depuisLigne(martin.lignes[1]).avecRythme(ChoixRythme.SI_BESOIN).plusParPrise().plusParPrise()
        fun changements(avant: BrouillonLigne, modifier: (BrouillonLigne) -> BrouillonLigne): String? {
            val ligne = avant.ligne(LigneId("l1"))
            return revueEtat(BrouillonModification.de(martin.copy(lignes = listOf(ligne))).modifierLigne(0, modifier(BrouillonLigne.depuisLigne(ligne)))).lignes[0].changements
        }

        val pose = BrouillonModification.de(martin).modifierLigne(1, siBesoin.plusDelai().plusDelai())
        assertEquals("soir ½ → 0, tous les jours → si besoin, 1 par prise, 2 h entre deux prises", revueEtat(pose).lignes[1].changements)
        assertEquals("pas de délai → délai 1 h", changements(siBesoin) { it.plusDelai() })
        assertEquals("délai 1 h → pas de délai", changements(siBesoin.plusDelai()) { it.moinsDelai() })
        assertEquals("par prise 1 → 1½, délai 1 h → 2 h", changements(siBesoin.plusDelai()) { it.plusParPrise().plusDelai() })
        assertEquals("par prise 1 → 1½", changements(siBesoin.plusDelai()) { it.plusParPrise() })
    }

    @Test
    fun `le récapitulatif liste seulement les changements, puis Valider les modifications`() {
        val m = quatreMentions().avecEnTete { it.avecPrescripteur("Dr Durand").avecDuree(6) }
        val r = recapitulatifEtat(m, LocalDate(2026, 12, 20))
        assertEquals(listOf("Prescripteur : Dr Martin → Dr Durand", "Validité : 12 mois → 6 mois"), r.enTete)
        assertEquals(
            listOf(
                LigneEtat("Ramipril 5 mg", "modifié : soir ½ → 1"),
                LigneEtat("Bisoprolol 2,5 mg", "retiré"),
                LigneEtat("Kardégic 75 mg", "nouveau : 1 sachet le midi"),
            ),
            r.lignes,
        )
        assertNull(r.avertissement)
        assertEquals("Valider les modifications", r.bouton)
    }

    @Test
    fun `toutes les lignes retirées, le récapitulatif propose Archiver l'ordonnance`() {
        val m = BrouillonModification.de(martin).retirerLigne(0).retirerLigne(1).retirerLigne(2)
        val r = recapitulatifEtat(m, LocalDate(2026, 12, 20))
        assertEquals("Archiver l'ordonnance", r.bouton)
        assertEquals("Tous les médicaments sont retirés. L'ordonnance sera archivée, ses médicaments sortiront du traitement.", r.avertissement)
    }

    @Test
    fun `une durée raccourcie déjà écoulée annonce l'archivage maintenant`() {
        val ponctuelle = Ordonnances(emptyList()).creer(
            BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Durand").ponctuelle().avecDuree(14).ajouterLigne(unLeMatin("Amoxicilline 1 g")),
            ids(),
        ).ordonnances.liste.single()
        val r = recapitulatifEtat(BrouillonModification.de(ponctuelle).avecEnTete { it.avecDuree(5) }, LocalDate(2026, 12, 20))
        assertEquals(listOf("Durée : 14 jours → 5 jours"), r.enTete)
        assertEquals("L'ordonnance sera archivée maintenant : sa durée de traitement s'est terminée le 17 déc. 2026.", r.avertissement)
        assertEquals("Valider et archiver", r.bouton)
    }

    @Test
    fun `seule une ordonnance active a Modifier sur sa fiche`() {
        assertTrue(ficheOrdonnance(martin, AUJOURDHUI).peutModifier)
        assertFalse(ficheOrdonnance(ordonnances.archiver(martin.id, AUJOURDHUI).ordonnances.liste.single(), AUJOURDHUI).peutModifier)
    }

    @Test
    fun `l'écran de posologie d'une ligne existante fige l'unité et nomme son bouton`() {
        val etat = posologieEtat(BrouillonLigne.depuisLigne(martin.lignes[0]), bouton = "Modifier la ligne")
        assertFalse(etat.uniteModifiable)
        assertEquals("Modifier la ligne", etat.bouton)
        assertTrue(posologieEtat(BrouillonLigne.libre("Kardégic")).uniteModifiable)
    }
}
