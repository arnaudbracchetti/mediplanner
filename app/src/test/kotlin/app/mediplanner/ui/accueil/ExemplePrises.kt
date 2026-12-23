package app.mediplanner.ui.accueil

import app.mediplanner.core.Aspect
import app.mediplanner.core.Duree
import app.mediplanner.core.Forme
import app.mediplanner.core.HeuresReglees
import app.mediplanner.core.Identifiants
import app.mediplanner.core.IdentifiantsDePrises
import app.mediplanner.core.LigneId
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.Moment
import app.mediplanner.core.Nature
import app.mediplanner.core.Ordonnance
import app.mediplanner.core.OrdonnanceId
import app.mediplanner.core.Ordonnances
import app.mediplanner.core.Posologie
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Stock
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Teinte
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
import app.mediplanner.ui.stock.DessinPrescription
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Noter sans boîte en stock : l'accueil ne lit que l'état de la prise. */
fun Prises.noter(id: PriseId, nonPrises: Set<LigneId>, maintenant: LocalDateTime) =
    noter(id, nonPrises, Stock(emptyList(), emptyList(), emptyList()), maintenant, object : Identifiants {
        override fun ordonnance() = error("inutile")
        override fun ligne() = error("inutile")
        override fun boite() = error("inutile")
        override fun mouvement() = error("aucune boîte à décompter")
        override fun produit() = error("inutile")
    })

/**
 * Exemple du prototype de l'écran de prise : mardi 22 décembre, six médicaments au midi (12h30), deux au matin, un au soir
 * et un au coucher. Le Bisoprolol n'a pas d'aspect connu.
 */
object ExemplePrises {
    val MARDI = LocalDate(2026, 12, 22)
    fun a(h: Int, m: Int = 0) = LocalDateTime(MARDI, LocalTime(h, m))

    val ATORVASTATINE = LigneId("atorvastatine")
    val METFORMINE = LigneId("metformine")
    val RAMIPRIL = LigneId("ramipril")
    val OMEPRAZOLE = LigneId("omeprazole")
    val BISOPROLOL = LigneId("bisoprolol")
    val KARDEGIC = LigneId("kardegic")

    private val UN = Quantite.unites(1)

    private fun ligne(id: LigneId, libelle: String, unite: UniteLigne, vararg doses: Pair<Moment, Quantite>) =
        LigneOrdonnance(id, libelle, unite, Posologie.de(*doses))

    val ordonnances = Ordonnances(
        listOf(
            Ordonnance(
                OrdonnanceId("o1"), LocalDate(2026, 12, 1), "Dr Martin", Nature.ARenouveler(Duree(3, UniteDuree.MOIS)), StatutOrdonnance.ACTIVE,
                listOf(
                    ligne(ATORVASTATINE, "Atorvastatine 20 mg", UniteLigne.COMPRIME, Moment.MIDI to UN, Moment.COUCHER to UN),
                    ligne(METFORMINE, "Metformine 1000 mg", UniteLigne.COMPRIME, Moment.MATIN to UN, Moment.MIDI to Quantite.unites(2), Moment.SOIR to UN),
                    ligne(RAMIPRIL, "Ramipril 5 mg", UniteLigne.COMPRIME, Moment.MATIN to UN, Moment.MIDI to Quantite.DEMI),
                    ligne(OMEPRAZOLE, "Oméprazole 20 mg", UniteLigne.GELULE, Moment.MIDI to UN),
                    ligne(BISOPROLOL, "Bisoprolol 2,5 mg", UniteLigne.COMPRIME, Moment.MIDI to UN),
                    ligne(KARDEGIC, "Kardégic 75 mg", UniteLigne.SACHET, Moment.MIDI to UN),
                ),
            ),
        ),
    )

    val dessins: Map<LigneId, DessinPrescription> = mapOf(
        ATORVASTATINE to aspect(Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.ROSE)),
        METFORMINE to aspect(Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.BLANC)),
        RAMIPRIL to aspect(Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ORANGE)),
        OMEPRAZOLE to aspect(Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.JAUNE, Teinte.VIOLET)),
        BISOPROLOL to DessinPrescription(Silhouette.DeForme(Forme.ROND), null),
        KARDEGIC to aspect(Aspect(Silhouette.DeForme(Forme.SACHET), Teinte.VERT)),
    )

    private fun aspect(a: Aspect) = DessinPrescription(a.silhouette, a)

    /** Les prises générées mardi à 6h : les quatre moments de mardi et de mercredi. */
    val journee: Prises = run {
        var n = 0
        Prises().generer(ordonnances, HeuresReglees(), a(6), IdentifiantsDePrises { PriseId("p${++n}") }).prises
    }

    fun prise(moment: Moment) = journee.du(MARDI).single { it.moment == moment }.id

    /** Le matin noté à 8h04, sans rien décocher. */
    val matinNote: Prises = journee.noter(prise(Moment.MATIN), emptySet(), a(8, 4)).prises

    fun etat(prises: Prises, maintenant: LocalDateTime, decochees: Map<PriseId, Set<LigneId>> = emptyMap()) =
        accueilEtat(prises, ordonnances, { dessins[it.id] }, decochees, maintenant)
}
