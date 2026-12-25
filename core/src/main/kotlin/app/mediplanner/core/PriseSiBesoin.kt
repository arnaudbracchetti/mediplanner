package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Une prise déclarée : des prescriptions « si besoin » notées au moment où on les prend, à l'[heureReelle], avec la dose
 * prise de chacune. Toujours effectuée. Elle n'a ni moment ni heure prévue : un type à part de [Prise], pour qu'aucun
 * rappel, aucune alarme ni l'accueil ne puisse la prendre pour une prise qui attend.
 */
data class PriseDeclaree(val id: PriseId, val heureReelle: LocalDateTime, val prescriptions: List<PrescriptionDePrise>) {
    val date: LocalDate get() = heureReelle.date

    /** La dose prise de chaque prescription. */
    val doses: Map<LigneId, Quantite> get() = prescriptions.associate { it.ligne to it.dose }

    /** Elle se modifie ou s'annule 24 h après son heure réelle ; au-delà, elle est figée. */
    val modifiableJusqua: LocalDateTime get() = LocalDateTime(date.plus(DatePeriod(days = 1)), heureReelle.time)

    fun estModifiable(maintenant: LocalDateTime): Boolean = maintenant < modifiableJusqua

    /**
     * L'heure la plus ancienne qu'on puisse régler dans « Modifier » : le début de la veille. Sans moment, rien ne rattache la
     * prise à son jour : prise à 23h50 et notée à 0h10, elle se remet au soir d'avant.
     */
    val heureReelleMin: LocalDateTime get() = LocalDateTime(date.minus(DatePeriod(days = 1)), LocalTime(0, 0))
}

/**
 * La liste « Si besoin » avant de maintenir : les prescriptions [cochees], et les doses ajustées. Une dose pas encore
 * ajustée est la dose prescrite. Ajuster une dose coche la prescription.
 */
data class BrouillonSiBesoin(val cochees: Set<LigneId> = emptySet(), private val doses: Map<LigneId, Quantite> = emptyMap()) {

    fun dose(ligne: LigneOrdonnance): Quantite = doses[ligne.id] ?: ligne.doseParPrise

    fun basculer(ligne: LigneId) = copy(cochees = if (ligne in cochees) cochees - ligne else cochees + ligne)

    fun plus(ligne: LigneOrdonnance) = ajuster(ligne, ligne.unite.plusUnPas(dose(ligne)))

    fun moins(ligne: LigneOrdonnance) = ajuster(ligne, ligne.unite.moinsUnPas(dose(ligne)))

    private fun ajuster(ligne: LigneOrdonnance, dose: Quantite) = copy(cochees = cochees + ligne.id, doses = doses + (ligne.id to dose))

    /** La dose de chaque prescription cochée encore au traitement, à donner à [Prises.declarer]. */
    fun choisies(ordonnances: Ordonnances): Map<LigneId, Quantite> =
        ordonnances.siBesoin.filter { it.id in cochees }.associate { it.id to dose(it) }

    private val LigneOrdonnance.doseParPrise: Quantite get() = (rythme as Rythme.SiBesoin).parPrise
}

/** La feuille « Modifier » d'une [prise] déclarée, avant « Enregistrer » : l'[heure] et les [doses]. Rien ne s'y décoche. */
data class BrouillonPriseDeclaree(val prise: PriseDeclaree, override val heure: LocalDateTime, val doses: Map<LigneId, Quantite>) : BrouillonDeModification {
    override val id: PriseId get() = prise.id
    override val heureMin: LocalDateTime get() = prise.heureReelleMin

    override fun estModifiable(maintenant: LocalDateTime) = prise.estModifiable(maintenant)
    override fun plusTot() = copy(heure = heurePlusTot())
    override fun plusTard(maintenant: LocalDateTime) = copy(heure = heurePlusTard(maintenant))

    fun plus(ligne: LigneOrdonnance) = copy(doses = doses + (ligne.id to ligne.unite.plusUnPas(doses.getValue(ligne.id))))
    fun moins(ligne: LigneOrdonnance) = copy(doses = doses + (ligne.id to ligne.unite.moinsUnPas(doses.getValue(ligne.id))))

    companion object {
        fun de(prise: PriseDeclaree) = BrouillonPriseDeclaree(prise, prise.heureReelle, prise.doses)
    }
}
