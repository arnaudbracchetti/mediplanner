package app.mediplanner.ui.ordonnances

import app.mediplanner.core.ProduitId
import app.mediplanner.core.BrouillonLigne
import app.mediplanner.core.BrouillonOrdonnance
import app.mediplanner.core.Identifiants
import app.mediplanner.core.LigneId
import app.mediplanner.core.Moment
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.StatutOrdonnance
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Le mardi 15 décembre 2026 : Dr Leroy expirée, Dr Bernard qui expire dans 20 jours, Dr Martin renouvelée par une
 * ordonnance en attente, Dr Durand (ponctuelle) et Dr Nguyen sans souci, et deux archivées.
 */
private val ANCIENNE_MARTIN = LocalDate(2025, 12, 20)
private val NOUVELLE_MARTIN = LocalDate(2026, 12, 14)
private val ANCIENNE_LEROY = LocalDate(2026, 6, 1)
private val PETIT = LocalDate(2025, 7, 18)

class ListeOrdonnancesEtatTest {
    private val aujourdhui = LocalDate(2026, 12, 15)
    private val ids = object : Identifiants {
        var n = 0
        override fun ordonnance() = OrdonnanceId("o${++n}")
        override fun ligne() = LigneId("l${++n}")
        override fun boite() = error("Pas de boîte ici")
        override fun mouvement() = error("Pas de mouvement ici")
        override fun produit() = ProduitId("hors-base")
    }

    private fun renouveler(prescripteur: String, date: LocalDate, mois: Int, vararg lignes: String) =
        lignes.fold(BrouillonOrdonnance.nouvelle(date).avecPrescripteur(prescripteur).avecDuree(mois)) { b, l ->
            b.ajouterLigne(BrouillonLigne.libre(l).plus(Moment.MATIN))
        }

    private val ordonnances: Ordonnances = run {
        var o = Ordonnances(emptyList())
        fun creer(b: BrouillonOrdonnance) { o = o.creer(b, ids).ordonnances }
        creer(renouveler("Dr Leroy", LocalDate(2026, 9, 1), 3, "Metformine 500 mg"))
        creer(renouveler("Dr Bernard", LocalDate(2026, 1, 5), 12, "Bisoprolol 2,5 mg", "Kardégic 75 mg"))
        creer(renouveler("Dr Martin", LocalDate(2025, 12, 20), 12, "Levothyrox 75"))
        creer(renouveler("Dr Nguyen", LocalDate(2026, 6, 2), 12, "Doxycycline 100 mg"))
        creer(
            BrouillonOrdonnance.nouvelle(LocalDate(2026, 12, 10)).avecPrescripteur("Dr Durand").ponctuelle().avecDuree(7)
                .ajouterLigne(BrouillonLigne.libre("Amoxicilline 1 g").plus(Moment.MATIN)),
        )
        creer(renouveler("Dr Martin", LocalDate(2026, 12, 14), 12, "Levothyrox 88"))
        creer(renouveler("Dr Leroy", LocalDate(2026, 6, 1), 3, "Metformine 850 mg"))
        creer(renouveler("Dr Petit", LocalDate(2025, 7, 18), 1, "Ibuprofène 400 mg"))
        o = Ordonnances(o.liste.map {
            if (it.id == idDe(o, NOUVELLE_MARTIN)) it.copy(statut = StatutOrdonnance.EN_ATTENTE, remplace = idDe(o, ANCIENNE_MARTIN)) else it
        })
        o = o.archiver(idDe(o, ANCIENNE_LEROY), LocalDate(2026, 9, 1)).ordonnances
        o.archiver(idDe(o, PETIT), LocalDate(2025, 7, 25)).ordonnances
    }

    private fun idDe(o: Ordonnances, date: LocalDate) = o.liste.single { it.date == date }.id
    private fun id(date: LocalDate) = idDe(ordonnances, date)

    private val liste = listeOrdonnances(ordonnances, aujourdhui)

    @Test
    fun `ce qui demande une action vient d'abord, puis les plus récentes`() {
        assertEquals(
            listOf(
                "Dr Leroy" to Tampon.EXPIREE,
                "Dr Bernard" to Tampon.BIENTOT,
                "Dr Martin" to Tampon.RENOUVELEE,
                "Dr Durand" to Tampon.ACTIVE,
                "Dr Nguyen" to Tampon.ACTIVE,
            ),
            liste.cartes.map { it.prescripteur to it.tampon },
        )
    }

    @Test
    fun `le tampon et la ligne manuscrite disent l'état en mots`() {
        val (leroy, bernard, martin, durand, nguyen) = liste.cartes
        assertEquals("expirée" to "expirée depuis le 1er déc. 2026", leroy.texteTampon to leroy.suite)
        assertEquals("dans 20 j" to "expire dans 20 jours", bernard.texteTampon to bernard.suite)
        assertEquals("renouvelée" to "remplacée par celle du 14 déc. 2026", martin.texteTampon to martin.suite)
        assertEquals("active" to "pendant 7 jours, jusqu'au 16 déc. 2026", durand.texteTampon to durand.suite)
        assertEquals("active" to "valable 12 mois, jusqu'au 1er juin 2027", nguyen.texteTampon to nguyen.suite)
        assertEquals("à renouveler du 5 janv. 2026 · 2 médicaments", bernard.detail)
        assertEquals("ponctuelle du 10 déc. 2026 · 1 médicament", durand.detail)
    }

    @Test
    fun `l'ordonnance en attente est empilée sous celle qu'elle remplace, sans carte à elle`() {
        val martin = liste.cartes.single { it.tampon == Tampon.RENOUVELEE }
        assertEquals(CarteSuivante(id(NOUVELLE_MARTIN), "Nouvelle, du 14 déc. 2026", "1 médicament · démarre après la pharmacie"), martin.suivante)
        assertEquals(5, liste.cartes.size)
    }

    @Test
    fun `une ordonnance en attente qui ne remplace rien a sa propre carte`() {
        val seule = Ordonnances(ordonnances.liste.map { if (it.date == NOUVELLE_MARTIN) it.copy(remplace = null) else it })
        val cartes = listeOrdonnances(seule, aujourdhui).cartes
        val enAttente = cartes.single { it.id == id(NOUVELLE_MARTIN) }
        assertEquals(Tampon.EN_ATTENTE, enAttente.tampon)
        assertEquals("en attente" to "démarre après la pharmacie", enAttente.texteTampon to enAttente.suite)
        // l'ancienne Dr Martin n'est plus renouvelée : elle expire dans 4 jours
        assertEquals("dans 4 j", cartes.single { it.id == id(ANCIENNE_MARTIN) }.texteTampon)
        assertNull(cartes.single { it.id == id(ANCIENNE_MARTIN) }.suivante)
        assertEquals(listOf(Tampon.EXPIREE, Tampon.BIENTOT, Tampon.BIENTOT, Tampon.EN_ATTENTE), cartes.take(4).map { it.tampon })
    }

    @Test
    fun `les archivées ne sont que comptées dans la liste`() {
        assertEquals(2, liste.archivees)
    }

    @Test
    fun `les archives se rangent par année, les plus récentes en premier`() {
        assertEquals(
            listOf(
                AnneeArchives(2026, listOf(LigneArchive(id(ANCIENNE_LEROY), "Dr Leroy", "à renouveler du 1er juin 2026 · 1 médicament", "archivée le 1er sept. 2026"))),
                AnneeArchives(2025, listOf(LigneArchive(id(PETIT), "Dr Petit", "à renouveler du 18 juil. 2025 · 1 médicament", "archivée le 25 juil. 2025"))),
            ),
            archivesOrdonnances(ordonnances),
        )
    }

    @Test
    fun `la recherche porte sur le médecin et les lignes, sans majuscules ni accents`() {
        fun trouve(texte: String) = archivesOrdonnances(ordonnances, texte).flatMap { it.lignes }.map { it.prescripteur }
        assertEquals(listOf("Dr Leroy"), trouve("leroy"))
        assertEquals(listOf("Dr Petit"), trouve("IBUPROFENE"))
        assertEquals(listOf("Dr Leroy", "Dr Petit"), trouve("  "))
        assertEquals(emptyList(), trouve("Kardégic"))
    }
}
