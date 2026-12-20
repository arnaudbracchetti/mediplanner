package app.mediplanner.ui.pharmacie

import app.mediplanner.core.Boite
import app.mediplanner.core.BoiteId
import app.mediplanner.core.Duree
import app.mediplanner.core.Equivalence
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.Produit
import app.mediplanner.core.ProduitId
import app.mediplanner.core.Quantite
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.StatutBoite
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Stock
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private val AUJOURDHUI = LocalDate(2026, 12, 19)

private val RAMIPRIL = LigneOrdonnance(LigneId("l1"), "Ramipril 5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.SOIR to Quantite.unites(1)))
private val METFORMINE = LigneOrdonnance(
    LigneId("l2"), "Metformine 500 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1), Moment.SOIR to Quantite.unites(1)),
)
private val KARDEGIC = LigneOrdonnance(LigneId("l3"), "Kardégic 75 mg", UniteLigne.SACHET, Posologie.de(Moment.MIDI to Quantite.unites(1)))
private val BISOPROLOL = LigneOrdonnance(LigneId("l4"), "Bisoprolol 2,5 mg", UniteLigne.COMPRIME, Posologie.de(Moment.MATIN to Quantite.unites(1)))

private fun ordonnance(id: String, medecin: String, date: LocalDate, vararg lignes: LigneOrdonnance, statut: StatutOrdonnance = StatutOrdonnance.ACTIVE, remplace: OrdonnanceId? = null) =
    Ordonnance(OrdonnanceId(id), date, medecin, Nature.ARenouveler(Duree(12, UniteDuree.MOIS)), statut, lignes.toList(), remplace = remplace)

private val P_RAMIPRIL = Produit("3400930000038", "Ramipril Biogaran 5 mg", "30 comprimé(s)", 30)
private val P_METFORMINE = Produit("3400930000014", "Metformine Arrow 500 mg", "60 comprimé(s)", 60)

private fun boite(id: String, ligne: LigneId, produit: Produit, restantes: Int, initiales: Int = 30) =
    Boite(BoiteId(id), produit.id, ligne, Quantite.unites(initiales), Quantite.unites(restantes), StatutBoite.ENTAMEE, LocalDate(2026, 12, 1))

private fun stock(vararg boites: Boite) = Stock(
    listOf(P_RAMIPRIL, P_METFORMINE),
    boites.map { b -> Equivalence(b.produit, b.ligne, Quantite.unites(1)) }.distinct(),
    boites.toList(),
)

private fun onglet(ordonnances: Ordonnances, stock: Stock) =
    ongletPharmacie(ordonnances, stock, AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, HorizonPharmacie.PAR_DEFAUT)

class OngletPharmacieEtatTest {
    @Test
    fun `l'en-tête compte les boîtes et les médicaments à demander, et chaque prescription à demander a sa rangée`() {
        // Ramipril : 30 à couvrir, 4 en stock, 1 boîte ; Metformine : 60 à couvrir, 22 en stock, boîtes de 60 : 1 boîte ;
        // Kardégic : jamais reçu, environ 30 sachets ; Bisoprolol : 40 en stock, pas besoin
        val ordonnances = Ordonnances(listOf(ordonnance("o1", "Dr Bernard", LocalDate(2026, 1, 5), RAMIPRIL, METFORMINE, KARDEGIC, BISOPROLOL)))
        val stock = stock(
            boite("b1", RAMIPRIL.id, P_RAMIPRIL, 4),
            boite("b2", METFORMINE.id, P_METFORMINE, 22, initiales = 60),
            boite("b3", BISOPROLOL.id, P_RAMIPRIL, 30),
            boite("b4", BISOPROLOL.id, P_RAMIPRIL, 10),
        )

        val etat = onglet(ordonnances, stock)

        assertEquals("À demander : 2 boîtes, 3 médicaments", etat.entete)
        val groupe = etat.aDemander.single()
        assertEquals("Dr Bernard · ordonnance du 05/01", groupe.titre)
        assertEquals(
            listOf(
                RangeePharmacie("Ramipril 5 mg", "1 boîte", "boîtes de 30 · dernière reçue : Ramipril Biogaran 5 mg", stockBas = true),
                RangeePharmacie("Metformine 500 mg", "1 boîte", "boîtes de 60 · dernière reçue : Metformine Arrow 500 mg", stockBas = false),
                RangeePharmacie("Kardégic 75 mg", "environ 30 sachets", "aucune boîte reçue", stockBas = true),
            ),
            groupe.rangees,
        )
        assertEquals("pas besoin : Bisoprolol 2,5 mg", groupe.pasBesoin)
    }

    @Test
    fun `les ordonnances à demander d'abord, puis « Rien à demander », et les expirées en fin de liste`() {
        // Dr Leroy : expirée depuis le 2 déc. ; Dr Nguyen : tout est couvert ; Dr Bernard : Ramipril à demander
        val expiree = Ordonnance(
            OrdonnanceId("o1"), LocalDate(2026, 9, 3), "Dr Leroy", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(BISOPROLOL),
        )
        val ordonnances = Ordonnances(
            listOf(
                expiree,
                ordonnance("o2", "Dr Nguyen", LocalDate(2026, 6, 2), METFORMINE),
                ordonnance("o3", "Dr Bernard", LocalDate(2026, 1, 5), RAMIPRIL),
            ),
        )
        val stock = stock(boite("b1", METFORMINE.id, P_METFORMINE, 60, initiales = 60), boite("b2", METFORMINE.id, P_METFORMINE, 10, initiales = 60))

        val etat = onglet(ordonnances, stock)

        assertEquals(listOf("Dr Bernard · ordonnance du 05/01"), etat.aDemander.map { it.titre })
        assertEquals("Rien à demander", etat.titreRien)
        assertEquals(listOf("Dr Nguyen · ordonnance du 02/06"), etat.rienADemander.map { it.titre })
        assertEquals("pas besoin : Metformine 500 mg", etat.rienADemander.single().pasBesoin)
        assertEquals(listOf("Dr Leroy · ordonnance du 03/09"), etat.expirees.map { it.titre })
        assertEquals(listOf("ordonnance expirée"), etat.expirees.single().mentions.map { it.texte })
        assertEquals(listOf("Bisoprolol 2,5 mg"), etat.expirees.single().rangees.map { it.libelle })
    }

    @Test
    fun `une ordonnance dont le renouvellement attend dit de prendre la nouvelle, qui n'est pas dans la liste`() {
        val ordonnances = Ordonnances(
            listOf(
                ordonnance("o1", "Dr Bernard", LocalDate(2026, 1, 5), RAMIPRIL),
                ordonnance("o2", "Dr Bernard", LocalDate(2026, 12, 18), RAMIPRIL.copy(id = LigneId("l9")), statut = StatutOrdonnance.EN_ATTENTE, remplace = OrdonnanceId("o1")),
            ),
        )

        val etat = onglet(ordonnances, stock())

        assertEquals(listOf("Dr Bernard · ordonnance du 05/01"), etat.aDemander.map { it.titre })
        assertEquals(listOf("renouvelée : prends la nouvelle (du 18/12)"), etat.aDemander.single().mentions.map { it.texte })
    }

    @Test
    fun `sans rien à demander, l'en-tête le dit, et sans ordonnance active, un message remplace la liste`() {
        val ordonnances = Ordonnances(listOf(ordonnance("o1", "Dr Bernard", LocalDate(2026, 1, 5), RAMIPRIL)))
        val couvert = onglet(ordonnances, stock(boite("b1", RAMIPRIL.id, P_RAMIPRIL, 30)))
        assertEquals("Rien à demander", couvert.entete)
        assertEquals(null, couvert.vide)

        val vide = onglet(Ordonnances(emptyList()), stock())
        assertEquals("Aucune ordonnance en cours : ajoute d'abord tes ordonnances.", vide.vide)
        assertEquals(emptyList(), vide.aDemander + vide.rienADemander + vide.expirees)
    }

    @Test
    fun `l'étiquette dit ce que contient la boîte reçue, même convertie par un ratio`() {
        // Ramipril 10 mg en boîtes de 30, compté 2 comprimés de 5 mg : la boîte contient 30 comprimés, pas 60
        val ordonnances = Ordonnances(listOf(ordonnance("o1", "Dr Bernard", LocalDate(2026, 1, 5), RAMIPRIL)))
        val stock = Stock(listOf(P_RAMIPRIL), listOf(Equivalence(P_RAMIPRIL.id, RAMIPRIL.id, Quantite.unites(2))), listOf(boite("b1", RAMIPRIL.id, P_RAMIPRIL, 1)))

        assertEquals("boîtes de 30 · dernière reçue : Ramipril Biogaran 5 mg", onglet(ordonnances, stock).aDemander.single().rangees.single().detail)
    }

    @Test
    fun `une ordonnance expirée dont le renouvellement attend porte les deux mentions, en fin de liste`() {
        val expiree = Ordonnance(
            OrdonnanceId("o1"), LocalDate(2026, 9, 3), "Dr Leroy", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE, listOf(BISOPROLOL),
        )
        val ordonnances = Ordonnances(
            listOf(expiree, ordonnance("o2", "Dr Leroy", LocalDate(2026, 12, 16), BISOPROLOL.copy(id = LigneId("l9")), statut = StatutOrdonnance.EN_ATTENTE, remplace = OrdonnanceId("o1"))),
        )

        val etat = onglet(ordonnances, stock())

        assertEquals(emptyList(), etat.aDemander)
        assertEquals(
            listOf(MentionOrdonnance("ordonnance expirée", expiree = true), MentionOrdonnance("renouvelée : prends la nouvelle (du 16/12)", expiree = false)),
            etat.expirees.single().mentions,
        )
    }

    @Test
    fun `la ligne de contexte donne la date et l'horizon réglé`() {
        val ordonnances = Ordonnances(listOf(ordonnance("o1", "Dr Bernard", LocalDate(2026, 1, 5), RAMIPRIL)))
        val etat = ongletPharmacie(ordonnances, stock(), AUJOURDHUI, SeuilCouverture.PAR_DEFAUT, HorizonPharmacie(60))
        assertEquals("Sam. 19 déc.", etat.contexte)
        assertEquals("pour les 60 prochains jours", etat.horizon)
    }

    @Test
    fun `une demande en unités seulement compte comme médicament, sans boîte`() {
        val ordonnances = Ordonnances(listOf(ordonnance("o1", "Dr Bernard", LocalDate(2026, 1, 5), KARDEGIC)))
        assertEquals("À demander : 1 médicament", onglet(ordonnances, stock()).entete)
    }
}
