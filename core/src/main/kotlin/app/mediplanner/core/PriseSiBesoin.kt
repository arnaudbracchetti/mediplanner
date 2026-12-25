package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Une prise déclarée : une seule prescription « si besoin », sa [ligne], notée au moment où on la prend, à l'[heureReelle],
 * avec la [dose] prise. Plusieurs médicaments pris ensemble font une prise chacun, à la même heure : chacune se règle ou
 * s'annule sans toucher aux autres. Toujours effectuée. Elle n'a ni moment ni heure prévue : un type à part de [Prise], pour
 * qu'aucun rappel, aucune alarme ni l'accueil ne puisse la prendre pour une prise qui attend.
 */
data class PriseDeclaree(val id: PriseId, val heureReelle: LocalDateTime, val ligne: LigneId, val dose: Quantite) {
    val date: LocalDate get() = heureReelle.date

    /** Elle se modifie ou s'annule 24 h après son heure réelle ; au-delà, elle est figée. */
    val modifiableJusqua: LocalDateTime get() = LocalDateTime(date.plus(DatePeriod(days = 1)), heureReelle.time)

    fun estModifiable(maintenant: LocalDateTime): Boolean = maintenant < modifiableJusqua

    /**
     * L'heure la plus ancienne qu'on puisse régler dans « Dernières prises » : le début de la veille. Sans moment, rien ne rattache la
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

/**
 * La carte d'une [prise] déclarée dans « Dernières prises », avant « Enregistrer » : l'[heure], la [dose], et [annulee] pour
 * une prise à supprimer. Annuler garde l'heure et la dose réglées : « Garder » les retrouve.
 */
data class BrouillonPriseDeclaree(
    val prise: PriseDeclaree,
    override val heure: LocalDateTime,
    val dose: Quantite,
    val annulee: Boolean = false,
) : BrouillonDeModification {
    override val heureMin: LocalDateTime get() = prise.heureReelleMin

    /** Quelque chose a été réglé. */
    val changee: Boolean get() = this != de(prise)

    override fun plusTot() = copy(heure = heurePlusTot())
    override fun plusTard(maintenant: LocalDateTime) = copy(heure = heurePlusTard(maintenant))

    fun plus(ligne: LigneOrdonnance) = copy(dose = ligne.unite.plusUnPas(dose))
    fun moins(ligne: LigneOrdonnance) = copy(dose = ligne.unite.moinsUnPas(dose))

    /** « Annuler », puis « Garder ». */
    fun basculerAnnulation() = copy(annulee = !annulee)

    companion object {
        fun de(prise: PriseDeclaree) = BrouillonPriseDeclaree(prise, prise.heureReelle, prise.dose)
    }
}

/** La feuille « Dernières prises » : une carte par prise « si besoin », enregistrées ensemble ([Prises.enregistrer]). */
data class BrouillonDernieresPrises(val cartes: List<BrouillonPriseDeclaree>) {

    fun surCarte(prise: PriseId, action: (BrouillonPriseDeclaree) -> BrouillonPriseDeclaree) =
        copy(cartes = cartes.map { if (it.prise.id == prise) action(it) else it })

    /** Au moins une prise se règle encore : figées toutes, il n'y a plus rien à enregistrer. */
    fun estModifiable(maintenant: LocalDateTime): Boolean = cartes.any { it.prise.estModifiable(maintenant) }
}
