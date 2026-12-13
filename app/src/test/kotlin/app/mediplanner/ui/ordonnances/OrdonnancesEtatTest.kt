package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import kotlinx.datetime.LocalDate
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
}

private fun unLeMatin(libelle: String) = BrouillonLigne.libre(libelle).plus(Moment.MATIN).plus(Moment.MATIN)

private fun brouillonDrMartin() = BrouillonOrdonnance.nouvelle(AUJOURDHUI)
    .avecPrescripteur("Dr Martin")
    .avecFinDeValidite(LocalDate(2027, 12, 13))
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

class RechercheEtatTest {
    @Test
    fun `le texte tapé est proposé tel quel, rien tant que le champ est vide`() {
        assertEquals("Utiliser \"Préparation magistrale\" tel quel", optionTelQuel("  Préparation magistrale "))
        assertNull(optionTelQuel("   "))
    }
}

class SaisieEtatTest {
    @Test
    fun `l'en-tête vide explique ce qui manque avant de valider`() {
        val e = saisieEtat(BrouillonOrdonnance.nouvelle(AUJOURDHUI))
        assertEquals("13 déc. 2026", e.date)
        assertEquals("", e.finDeValidite)
        assertFalse(e.peutValider)
        assertEquals("Indique le prescripteur.", e.aide)
    }

    @Test
    fun `l'aide suit les champs manquants dans l'ordre de l'écran`() {
        val b = BrouillonOrdonnance.nouvelle(AUJOURDHUI).avecPrescripteur("Dr Martin")
        assertEquals("Indique la date de fin de validité.", saisieEtat(b).aide)
        assertEquals(
            "La fin de validité ne peut pas précéder la date de l'ordonnance.",
            saisieEtat(b.avecFinDeValidite(LocalDate(2026, 1, 1))).aide,
        )
        assertEquals("Ajoute au moins une ligne.", saisieEtat(b.avecFinDeValidite(LocalDate(2027, 12, 13))).aide)
    }

    @Test
    fun `un brouillon complet liste ses lignes et se valide`() {
        val e = saisieEtat(brouillonDrMartin())
        assertEquals("13 déc. 2027", e.finDeValidite)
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
        val carte = listeOrdonnances(ordonnances).single()
        assertEquals(OrdonnanceId("o1"), carte.id)
        assertEquals("Dr Martin", carte.prescripteur)
        assertEquals("du 13 déc. 2026 · 2 lignes", carte.detail)
        assertEquals("valable jusqu'au 13 déc. 2027", carte.validite)
        assertEquals("active", carte.statut)
    }

    @Test
    fun `la fiche d'ordonnance affiche l'en-tête et les lignes avec leur posologie`() {
        val fiche = ficheOrdonnance(ordonnances.liste.single())
        assertEquals("Dr Martin", fiche.prescripteur)
        assertEquals("Ordonnance à renouveler du 13 déc. 2026", fiche.detail)
        assertEquals("valable jusqu'au 13 déc. 2027", fiche.validite)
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
        assertEquals(LigneEtat("Ramipril 5 mg", "retirée le 1 févr. 2027"), ficheOrdonnance(retiree).lignes[1])
        assertEquals("du 13 déc. 2026 · 1 ligne", listeOrdonnances(Ordonnances(listOf(retiree))).single().detail)
    }

    @Test
    fun `une ligne au coucher ou en plusieurs unités s'écrit au pluriel et au coucher`() {
        val b = BrouillonLigne.libre("Seresta").plus(Moment.COUCHER).plus(Moment.COUCHER).plus(Moment.COUCHER).plus(Moment.COUCHER)
        assertEquals("2 comprimés au coucher", posologieEtat(b).resume)
    }
}
