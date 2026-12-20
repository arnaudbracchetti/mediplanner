package app.mediplanner.ui.reglages

import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.donnees.EtatBaseMedicaments
import app.mediplanner.donnees.PublicationBase
import app.mediplanner.donnees.ResultatMiseAJour
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La section « Base médicaments » des réglages, mise en mots depuis l'état de la base et de sa mise à jour. */
class ReglagesEtatTest {
    private val publication = PublicationBase(
        identifiant = "base-v1-20261217-1945",
        dateDonnees = LocalDate(2026, 12, 14),
        source = "ANSM Open Data (data.gouv.fr), extrait transformé",
    )
    private val base = EtatBaseMedicaments(publication, LocalDateTime(2026, 12, 17, 21, 3), ResultatMiseAJour.AJour, appliTropAncienne = false)

    private fun section(
        etat: EtatBaseMedicaments = base,
        enCours: Boolean = false,
        resultat: ResultatMiseAJour? = null,
    ) = reglagesEtat(etat, enCours, resultat).baseMedicaments

    @Test
    fun `la section dit la date des données de la base installée`() {
        assertEquals("Données du 14 décembre 2026", section().donnees)
    }

    @Test
    fun `le crédit nomme la source avec la date de ses données, et la licence ODbL`() {
        assertEquals("Source : ANSM Open Data (data.gouv.fr), données du 14 décembre 2026, extrait transformé", section().credit)
        assertEquals("Licence : Open Database License (ODbL)", section().licence)
    }

    @Test
    fun `le premier du mois s'écrit 1er`() {
        val etat = base.copy(publication = publication.copy(dateDonnees = LocalDate(2027, 3, 1)))
        assertEquals("Données du 1er mars 2027", section(etat).donnees)
    }

    @Test
    fun `une source sans précision reçoit la date à la fin`() {
        val etat = base.copy(publication = publication.copy(source = "ANSM Open Data"))
        assertEquals("Source : ANSM Open Data, données du 14 décembre 2026", section(etat).credit)
    }

    @Test
    fun `sans base lisible, la section le dit au lieu d'une date`() {
        val s = section(base.copy(publication = null))
        assertEquals("Date des données inconnue", s.donnees)
        assertEquals("Source : ANSM Open Data (data.gouv.fr), extrait transformé", s.credit)
    }

    @Test
    fun `la dernière vérification réussie est datée`() {
        assertEquals("Dernière vérification : 17 décembre 2026", section().derniereVerification)
    }

    @Test
    fun `sans vérification réussie, la section le dit`() {
        assertEquals("Dernière vérification : aucune", section(base.copy(derniereVerification = null)).derniereVerification)
    }

    @Test
    fun `au repos, le bouton propose de mettre à jour, sans message`() {
        val s = section()
        assertEquals("Mettre à jour maintenant", s.bouton)
        assertTrue(s.boutonActif)
        assertNull(s.message)
    }

    @Test
    fun `pendant la vérification, le bouton dit qu'elle est en cours et ne se touche plus`() {
        val s = section(enCours = true, resultat = ResultatMiseAJour.PasDeReseau)
        assertEquals("Vérification en cours…", s.bouton)
        assertFalse(s.boutonActif)
        assertNull(s.message)
    }

    @Test
    fun `une base déjà à jour le dit`() {
        assertEquals("La base est à jour.", section(resultat = ResultatMiseAJour.AJour).message)
    }

    @Test
    fun `une base mise à jour donne la date de ses nouvelles données`() {
        val resultat = ResultatMiseAJour.MiseAJour(LocalDate(2026, 12, 21))
        assertEquals("Base mise à jour : données du 21 décembre 2026.", section(resultat = resultat).message)
    }

    @Test
    fun `sans réseau, le message dit qu'il n'y a pas de connexion`() {
        assertEquals("Pas de connexion.", section(resultat = ResultatMiseAJour.PasDeReseau).message)
    }

    @Test
    fun `un téléchargement raté invite à réessayer plus tard`() {
        assertEquals("Le téléchargement a échoué, réessayez plus tard.", section(resultat = ResultatMiseAJour.EchecTelechargement).message)
    }

    @Test
    fun `un fichier rejeté est signalé, la base installée étant conservée`() {
        assertEquals("Le fichier reçu est abîmé, votre base est conservée.", section(resultat = ResultatMiseAJour.FichierRejete).message)
    }

    @Test
    fun `quand l'appli est trop ancienne, la mention durable remplace le message ponctuel`() {
        val etat = base.copy(dernierResultat = ResultatMiseAJour.AppliTropAncienne, appliTropAncienne = true)
        val s = section(etat, resultat = ResultatMiseAJour.AppliTropAncienne)
        assertEquals("Mettez l'appli à jour pour recevoir les nouvelles bases médicaments.", s.appliTropAncienne)
        assertNull(s.message)
    }

    @Test
    fun `la mention reste après un échec d'une autre nature, avec le message de cet échec`() {
        val etat = base.copy(dernierResultat = ResultatMiseAJour.PasDeReseau, appliTropAncienne = true)
        val s = section(etat, resultat = ResultatMiseAJour.PasDeReseau)
        assertEquals("Mettez l'appli à jour pour recevoir les nouvelles bases médicaments.", s.appliTropAncienne)
        assertEquals("Pas de connexion.", s.message)
    }

    @Test
    fun `sans appli trop ancienne notée, aucune mention`() {
        assertNull(section().appliTropAncienne)
        assertNull(section(base.copy(dernierResultat = null)).appliTropAncienne)
    }
}

/** La section « Stock » des réglages : le seuil de couverture, réglé par − et +. */
class SectionStockEtatTest {
    private val base = EtatBaseMedicaments(null, null, null, appliTropAncienne = false)

    @Test
    fun `la section dit le seuil de couverture et ce qu'il déclenche`() {
        val s = reglagesEtat(base, seuil = SeuilCouverture(7)).stock
        assertEquals("7 jours", s.seuil)
        assertEquals("Une prescription passe en stock bas quand il lui reste moins de 7 jours de traitement.", s.explication)
        assertTrue(s.moinsActif && s.plusActif)
    }

    @Test
    fun `le seuil ne descend pas sous 1 jour et ne dépasse pas 30 jours`() {
        val un = reglagesEtat(base, seuil = SeuilCouverture(1)).stock
        assertEquals("1 jour", un.seuil)
        assertFalse(un.moinsActif)
        assertFalse(reglagesEtat(base, seuil = SeuilCouverture(30)).stock.plusActif)
    }

    @Test
    fun `la section dit l'horizon de la liste pharmacie, de 10 à 90 jours`() {
        val s = reglagesEtat(base, horizon = HorizonPharmacie(30)).stock
        assertEquals("30 jours", s.horizon)
        assertEquals("La liste pharmacie demande de quoi tenir 30 jours.", s.explicationHorizon)
        assertTrue(s.moinsHorizonActif && s.plusHorizonActif)
        assertFalse(reglagesEtat(base, horizon = HorizonPharmacie(10)).stock.moinsHorizonActif)
        assertFalse(reglagesEtat(base, horizon = HorizonPharmacie(90)).stock.plusHorizonActif)
    }

    @Test
    fun `les rappels de stock bas sont activés par défaut et disent quand ils arrivent`() {
        val s = reglagesEtat(base).stock
        assertTrue(s.rappels)
        assertEquals("Le matin, une notification liste les prescriptions en stock bas, puis tous les deux jours tant qu'elles y restent.", s.explicationRappels)
    }

    @Test
    fun `rappels coupés, la section dit que l'onglet Stock signale toujours le stock bas`() {
        val s = reglagesEtat(base, rappels = false).stock
        assertFalse(s.rappels)
        assertEquals("Aucune notification : l'onglet Stock signale toujours les prescriptions en stock bas.", s.explicationRappels)
    }
}
