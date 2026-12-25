package app.mediplanner.ui.accueil

import app.mediplanner.core.Aspect
import app.mediplanner.core.DelaiEntrePrises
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
import app.mediplanner.core.PriseDeclaree
import app.mediplanner.core.PriseId
import app.mediplanner.core.Prises
import app.mediplanner.core.Quantite
import app.mediplanner.core.Rythme
import app.mediplanner.core.Silhouette
import app.mediplanner.core.Stock
import app.mediplanner.core.StatutOrdonnance
import app.mediplanner.core.Teinte
import app.mediplanner.core.UniteDuree
import app.mediplanner.core.UniteLigne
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

    val DOLIPRANE = LigneId("doliprane")
    val SPASFON = LigneId("spasfon")
    val IBUPROFENE = LigneId("ibuprofene")
    val GAVISCON = LigneId("gaviscon")
    val TIORFAN = LigneId("tiorfan")

    /** Les cinq « si besoin » du prototype, dans l'ordre de la feuille : à donner à [avecDelais]. */
    val CINQ = listOf(DOLIPRANE, IBUPROFENE, SPASFON, GAVISCON, TIORFAN)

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

    /** Les mêmes, avec une ordonnance de Doliprane et de Spasfon « si besoin » : active, sauf autre [statut]. [seulement] : comme pour [avecDelais]. */
    fun avecSiBesoin(
        statut: StatutOrdonnance = StatutOrdonnance.ACTIVE, retireeLe: LocalDate? = null, seulement: Set<LigneId> = setOf(DOLIPRANE, SPASFON),
    ) = Ordonnances(
        ordonnances.liste + Ordonnance(
            OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Martin", Nature.Ponctuelle(null), statut,
            listOf(
                LigneOrdonnance(DOLIPRANE, "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(UN), retireeLe = retireeLe),
                LigneOrdonnance(SPASFON, "Spasfon 80 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(2)), retireeLe = retireeLe),
            ).filter { it.id in seulement },
        ),
    )

    /**
     * Trois « si besoin » : Doliprane espacé de 6 h, Ibuprofène de 8 h, Spasfon sans délai. Des délais d'exemple, pas des consignes.
     * [seulement] : ceux du traitement, ces trois d'office ; en plus, Gaviscon sans délai et Tiorfan espacé de 8 h.
     */
    fun avecDelais(doliprane: Int = 6, seulement: Set<LigneId> = setOf(DOLIPRANE, IBUPROFENE, SPASFON)) = Ordonnances(
        ordonnances.liste + Ordonnance(
            OrdonnanceId("o2"), LocalDate(2026, 12, 1), "Dr Martin", Nature.Ponctuelle(null), StatutOrdonnance.ACTIVE,
            listOf(
                LigneOrdonnance(DOLIPRANE, "Doliprane 1000 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(UN, DelaiEntrePrises(doliprane))),
                LigneOrdonnance(IBUPROFENE, "Ibuprofène 400 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(UN, DelaiEntrePrises(8))),
                LigneOrdonnance(SPASFON, "Spasfon 80 mg", UniteLigne.COMPRIME, Posologie.de(), Rythme.SiBesoin(Quantite.unites(2))),
                LigneOrdonnance(GAVISCON, "Gaviscon", UniteLigne.SACHET, Posologie.de(), Rythme.SiBesoin(UN)),
                LigneOrdonnance(TIORFAN, "Tiorfan 100 mg", UniteLigne.GELULE, Posologie.de(), Rythme.SiBesoin(UN, DelaiEntrePrises(8))),
            ).filter { it.id in seulement },
        ),
    )

    /** Une prise « si besoin », d'un Doliprane sauf autre [ligne]. */
    fun declaree(id: String, quand: LocalDateTime, ligne: LigneId = DOLIPRANE, dose: Quantite = UN) = PriseDeclaree(PriseId(id), quand, ligne, dose)

    private fun produit(nom: String, aspect: Aspect?, unite: UniteLigne = UniteLigne.COMPRIME, ratio: Quantite = UN) =
        ProduitDecompte(nom, unite, ratio, aspect)

    /** Le produit de la boîte que décompte chaque prescription, tous de ratio 1. */
    val produits: Map<LigneId, ProduitDecompte> = mapOf(
        ATORVASTATINE to produit("Atorvastatine Biogaran 20 mg", Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.ROSE)),
        METFORMINE to produit("Metformine Arrow 1000 mg", Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.BLANC)),
        RAMIPRIL to produit("Ramipril Biogaran 5 mg", Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ORANGE)),
        OMEPRAZOLE to produit("Oméprazole Mylan 20 mg", Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.JAUNE, Teinte.VIOLET), UniteLigne.GELULE),
        BISOPROLOL to produit("Bisoprolol Zentiva 2,5 mg", null),
        KARDEGIC to produit("Kardégic 75 mg", Aspect(Silhouette.DeForme(Forme.SACHET), Teinte.VERT), UniteLigne.SACHET),
        DOLIPRANE to produit("Doliprane 1000 mg", Aspect(Silhouette.DeForme(Forme.OVALE), Teinte.BLANC)),
        IBUPROFENE to produit("Ibuprofène Biogaran 400 mg", Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ROSE)),
        SPASFON to produit("Spasfon 80 mg", Aspect(Silhouette.DeForme(Forme.ROND), Teinte.JAUNE)),
        GAVISCON to produit("Gaviscon", Aspect(Silhouette.DeForme(Forme.SACHET), Teinte.VERT), UniteLigne.SACHET),
        TIORFAN to produit("Tiorfan 100 mg", Aspect(Silhouette.DeForme(Forme.GELULE), Teinte.BLANC), UniteLigne.GELULE),
    )

    /** Les mêmes, mais la boîte de Ramipril est du 10 mg pour une prescription de 5 mg. */
    val produitsRamipril10: Map<LigneId, ProduitDecompte> =
        produits + (RAMIPRIL to produit("Ramipril 10 mg", Aspect(Silhouette.DeForme(Forme.ROND), Teinte.ORANGE), ratio = Quantite.unites(2)))

    /** La même ordonnance, avec d'autres doses au midi. */
    fun avecDosesDuMidi(vararg doses: Pair<LigneId, Quantite>): Prises {
        val nouvelles = doses.toMap()
        return Prises(
            matinNote.liste.map { p ->
                if (p.id != prise(Moment.MIDI)) p
                else p.copy(prescriptions = p.prescriptions.map { it.copy(dose = nouvelles[it.ligne] ?: it.dose) })
            },
        )
    }

    /** Les prises générées mardi à 6h : les quatre moments de mardi et de mercredi. */
    val journee: Prises = run {
        var n = 0
        Prises().generer(ordonnances, HeuresReglees(), a(6), IdentifiantsDePrises { PriseId("p${++n}") }).prises
    }

    fun prise(moment: Moment) = journee.du(MARDI).single { it.moment == moment }.id

    /** Le matin noté à 8h04, sans rien décocher. */
    val matinNote: Prises = journee.noter(prise(Moment.MATIN), emptySet(), a(8, 4)).prises

    val LUNDI = LocalDate(2026, 12, 21)

    /**
     * Lundi 21 puis mardi 22 : lundi, matin noté à 8h10, midi à 12h45 sans Ramipril, soir et coucher oubliés ; mardi,
     * matin noté à 8h04.
     */
    val avecHier: Prises = run {
        var n = 0
        val ids = IdentifiantsDePrises { PriseId("h${++n}") }
        val lundi = Prises().generer(ordonnances, HeuresReglees(), LocalDateTime(LUNDI, LocalTime(6, 0)), ids).prises
        fun duLundi(p: Prises, m: Moment) = p.du(LUNDI).single { it.moment == m }.id
        val notes = lundi.noter(duLundi(lundi, Moment.MATIN), emptySet(), LocalDateTime(LUNDI, LocalTime(8, 10))).prises
            .let { it.noter(duLundi(it, Moment.MIDI), setOf(RAMIPRIL), LocalDateTime(LUNDI, LocalTime(12, 45))).prises }
        val mardi = notes.generer(ordonnances, HeuresReglees(), a(6), ids).prises
        mardi.noter(mardi.du(MARDI).single { it.moment == Moment.MATIN }.id, emptySet(), a(8, 4)).prises
    }

    /** À 22h00, mardi n'a plus que son midi et son soir, manqués ; la veille est modifiable. */
    val plusRienAPrendre: Prises = Prises(avecHier.liste.filter { it.date != MARDI || it.moment == Moment.MIDI || it.moment == Moment.SOIR })

    /**
     * Le téléphone éteint de jeudi 17 après la génération de 6h jusqu'à mardi 22 à 9h : jeudi et vendredi avaient été
     * générés à temps ; samedi, dimanche, lundi et le matin de mardi sont créés après coup à 9h, manqués, et l'annonce est
     * faite. Ils restent modifiables jusqu'à mercredi 9h.
     */
    val apresRattrapage: Prises = run {
        var n = 0
        val ids = IdentifiantsDePrises { PriseId("r${++n}") }
        Prises().generer(ordonnances, HeuresReglees(), LocalDateTime(LocalDate(2026, 12, 17), LocalTime(6, 0)), ids).prises
            .generer(ordonnances, HeuresReglees(), a(9), ids).prises.annonceFaite().prises
    }

    /**
     * Mardi, matin et midi notés, soir à 20h00 et coucher à 21h30 (comme dans le prototype de la frise) : à 21h40, les
     * deux attendent.
     */
    val soireeRapprochee: Prises = run {
        val heures = mapOf(Moment.SOIR to LocalTime(20, 0), Moment.COUCHER to LocalTime(21, 30))
        val avancees = Prises(journee.liste.map { p -> heures[p.moment]?.takeIf { p.date == MARDI }?.let { p.copy(heurePrevue = it) } ?: p })
        avancees.noter(prise(Moment.MATIN), emptySet(), a(8, 4)).prises.noter(prise(Moment.MIDI), emptySet(), a(12, 52)).prises
    }

    fun etat(
        prises: Prises,
        maintenant: LocalDateTime,
        decochees: Map<PriseId, Set<LigneId>> = emptyMap(),
        choisie: PriseId? = null,
        jourFrise: JourFrise? = null,
        ordonnances: Ordonnances = this.ordonnances,
        produits: Map<LigneId, ProduitDecompte> = this.produits,
    ) = accueilEtat(prises, ordonnances, { _, ligne -> produits[ligne.id] }, decochees, maintenant, choisie, jourFrise)
}
