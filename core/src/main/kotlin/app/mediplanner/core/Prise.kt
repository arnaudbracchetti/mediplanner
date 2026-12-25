package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

@JvmInline
value class PriseId(val valeur: String)

/** Fabrique les identifiants des prises créées. Passée en paramètre, comme l'horloge. */
fun interface IdentifiantsDePrises {
    fun prise(): PriseId
}

/** Ce qu'il est advenu d'une prescription dans une prise réglée. */
enum class EtatPrescription { PRISE, NON_PRISE }

/**
 * Une prescription dans une prise : sa [ligne], une copie de la [dose] en unités de ligne (la ligne peut changer après coup,
 * ADR 0011) et son [etat], null tant que la prise n'est pas réglée. Le libellé se relit sur la ligne, jamais copié.
 */
data class PrescriptionDePrise(val ligne: LigneId, val dose: Quantite, val etat: EtatPrescription? = null)

/** Statut d'une prise, déduit, jamais stocké (ADR 0011). */
enum class StatutPrise {
    /** Pas encore réglée, jusqu'à 15 min après l'heure prévue (« à l'heure » à l'écran dès l'heure prévue). */
    A_VENIR,

    /** Pas réglée, de 15 min à 2 h après l'heure prévue. */
    EN_RETARD,

    /** Pas réglée 2 h après l'heure prévue, ou créée après coup. */
    MANQUEE,
    EFFECTUEE,
    EFFECTUEE_EN_PARTIE,

    /** Réglée sans rien prendre, par choix. */
    SAUTEE,
}

/**
 * Une prise planifiée : l'occurrence d'un [moment] le jour [date], à l'[heurePrevue] de ce jour-là, avec ses [prescriptions].
 * [heureReelle] : l'heure où elle a été notée, null tant qu'elle n'est pas réglée. [creeeApresCoupLe] : pour une prise
 * créée alors que son heure était déjà passée (jours rattrapés), l'heure de sa création. [reporteeJusqua] : la fin du
 * dernier report de ses rappels, seul état gardé de l'escalade ([escalade]). Heures locales (ADR 0010).
 */
data class Prise(
    val id: PriseId,
    val date: LocalDate,
    val moment: Moment,
    val heurePrevue: LocalTime,
    val prescriptions: List<PrescriptionDePrise>,
    val heureReelle: LocalDateTime? = null,
    val creeeApresCoupLe: LocalDateTime? = null,
    val reporteeJusqua: LocalDateTime? = null,
) {
    val prevue: LocalDateTime get() = LocalDateTime(date, heurePrevue)

    /** Les lignes des prescriptions non prises d'une prise réglée ; vide tant qu'elle ne l'est pas. */
    val nonPrises: Set<LigneId> get() = prescriptions.filter { it.etat == EtatPrescription.NON_PRISE }.map { it.ligne }.toSet()

    /** Notée, prise en tout, en partie ou sautée. */
    val estReglee: Boolean get() = heureReelle != null

    /** L'heure prévue est arrivée. */
    fun estArrivee(maintenant: LocalDateTime): Boolean = prevue <= maintenant

    /** Minutes jusqu'à l'heure prévue, négatives une fois l'heure passée. */
    fun minutesAvant(maintenant: LocalDateTime): Int = (minutes(prevue) - minutes(maintenant)).toInt()

    /** Minutes écoulées depuis l'heure prévue, 0 avant. */
    fun retardMinutes(maintenant: LocalDateTime): Int = (minutes(maintenant) - minutes(prevue)).coerceAtLeast(0).toInt()

    fun statut(maintenant: LocalDateTime): StatutPrise {
        if (heureReelle != null) {
            val prises = prescriptions.count { it.etat == EtatPrescription.PRISE }
            return when (prises) {
                0 -> StatutPrise.SAUTEE
                prescriptions.size -> StatutPrise.EFFECTUEE
                else -> StatutPrise.EFFECTUEE_EN_PARTIE
            }
        }
        if (creeeApresCoupLe != null) return StatutPrise.MANQUEE
        val retard = minutes(maintenant) - minutes(prevue)
        return when {
            retard < RETARD_MIN -> StatutPrise.A_VENIR
            retard < MANQUEE_MIN -> StatutPrise.EN_RETARD
            else -> StatutPrise.MANQUEE
        }
    }

    /**
     * Jusqu'où elle se modifie : 24 h après son heure prévue, ou après sa création pour une prise créée après coup, pour
     * qu'on puisse noter ce qu'on a pris pendant que le téléphone était éteint (ADR 0011). Au-delà, elle est figée.
     */
    val modifiableJusqua: LocalDateTime
        get() = (creeeApresCoupLe ?: prevue).let { LocalDateTime(it.date.plus(UN_JOUR), it.time) }

    /**
     * L'heure réelle la plus ancienne qu'on puisse régler dans « Modifier » : le début du jour de la prise. Ça laisse noter
     * une prise faite bien avant l'heure, sans la faire passer sur le jour d'avant.
     */
    val heureReelleMin: LocalDateTime get() = LocalDateTime(date, LocalTime(0, 0))

    fun estModifiable(maintenant: LocalDateTime): Boolean = maintenant < modifiableJusqua

    /** Ni réglée ni manquée : elle attend d'être notée. */
    fun enAttente(maintenant: LocalDateTime): Boolean = statut(maintenant).let { it == StatutPrise.A_VENIR || it == StatutPrise.EN_RETARD }

    /** Son heure est arrivée et elle attend d'être notée : ses rappels se reportent. */
    fun seReporte(maintenant: LocalDateTime): Boolean = estArrivee(maintenant) && enAttente(maintenant)

    companion object {
        /** La prise passe en retard 15 min après l'heure prévue. */
        const val RETARD_MIN = 15

        /** La prise est manquée 2 h après l'heure prévue. */
        const val MANQUEE_MIN = 120

        private val UN_JOUR = DatePeriod(days = 1)
    }
}

/** Nouvel état des prises et effets à exécuter ; [stock], le nouvel état du stock quand la commande l'a décompté. */
data class ResultatPrises(val prises: Prises, val effets: List<Effet>, val stock: Stock? = null)

/**
 * Les prises de l'utilisateur, le jour de leur [derniereGeneration] (null avant la première) et le nombre de prises créées
 * après coup que l'accueil n'a pas encore annoncées ([aAnnoncer]). [liste] : les prises planifiées ; [declarees] : les prises
 * « si besoin », dont au moins la dernière de chaque prescription. Valeur immuable sur le modèle d'[Ordonnances] : chaque
 * commande prend l'heure courante en paramètre et rend un [ResultatPrises].
 */
data class Prises(
    val liste: List<Prise> = emptyList(),
    val derniereGeneration: LocalDate? = null,
    val aAnnoncer: Int = 0,
    val declarees: List<PriseDeclaree> = emptyList(),
) {

    fun prise(id: PriseId): Prise? = liste.firstOrNull { it.id == id }

    fun declaree(id: PriseId): PriseDeclaree? = declarees.firstOrNull { it.id == id }

    /** Les prises « si besoin » du jour [date], dans l'ordre des heures. */
    fun declareesLe(date: LocalDate): List<PriseDeclaree> = declarees.filter { it.date == date }.sortedBy { it.heureReelle }

    /** La dernière prise « si besoin » de la [ligne], ou de celle qu'elle reprend après un renouvellement ; null si aucune. */
    fun derniereDeclaree(ligne: LigneId, ordonnances: Ordonnances): PriseDeclaree? = declareesDe(ligne, ordonnances).lastOrNull()

    /** Où en est le délai de cette [ligne] « si besoin », prises d'avant un renouvellement comprises. */
    fun situation(ligne: LigneOrdonnance, ordonnances: Ordonnances) =
        SituationSiBesoin((ligne.rythme as? Rythme.SiBesoin)?.delai, declareesDe(ligne.id, ordonnances))

    /** Les prises « si besoin » de la [ligne] et de celles qu'elle reprend, dans l'ordre des heures. */
    private fun declareesDe(ligne: LigneId, ordonnances: Ordonnances): List<PriseDeclaree> {
        val lignee = ordonnances.lignee(ligne)
        return declarees.filter { it.ligne in lignee }.sortedBy { it.heureReelle }
    }

    /** Les prises planifiées du jour [date], dans l'ordre de la journée. */
    fun du(date: LocalDate): List<Prise> = liste.filter { it.date == date }.sortedBy { it.moment }

    /**
     * Le jour [date] a au moins une prise encore modifiable : la frise n'y mène que dans ce cas. En temps normal, seuls
     * aujourd'hui et la veille en ont ; après un rattrapage, les jours rattrapés aussi, 24 h durant.
     */
    fun aUnePriseModifiableLe(date: LocalDate, maintenant: LocalDateTime): Boolean =
        du(date).any { it.estModifiable(maintenant) } || declareesLe(date).any { it.estModifiable(maintenant) }

    /**
     * Génère les prises d'aujourd'hui et de demain (ADR 0011) : une par moment qui a au moins une prescription du traitement
     * (ordonnances actives, lignes non retirées), hors « si besoin », selon le rythme et l'heure du moment ce jour-là.
     * À l'ouverture de l'appli, à minuit, au démarrage du téléphone et après tout changement d'ordonnance, de posologie ou d'heure.
     *
     * - Une prise réglée ou manquée n'est jamais touchée ; une prise dont l'heure, ancienne ou nouvelle, est passée garde son
     *   heure et ses prescriptions.
     * - Les autres sont recalculées : une prise sans prescription disparaît.
     * - Une prise manquante dont l'heure est passée n'est pas créée (une nouvelle prescription commence à la prochaine prise
     *   non passée), sauf pour un jour que la génération précédente n'avait pas couvert : elle est alors créée après coup,
     *   manquée d'office, et compte dans [aAnnoncer]. La première génération ne rattrape rien.
     */
    fun generer(ordonnances: Ordonnances, heures: HeuresReglees, maintenant: LocalDateTime, identifiants: IdentifiantsDePrises): ResultatPrises {
        val aujourdhui = maintenant.date
        val demain = aujourdhui.plus(UN_JOUR)
        val couvertJusquau = derniereGeneration?.plus(UN_JOUR)
        val debut = couvertJusquau?.plus(UN_JOUR)?.let { minOf(it, aujourdhui) } ?: aujourdhui
        val planifiees = ordonnances.traitement.filter { it.rythme !is Rythme.SiBesoin }
        val liste = liste.toMutableList()
        val effets = mutableListOf<Effet>()
        var jour = debut
        while (jour <= demain) {
            for (moment in Moment.entries) {
                val voulues = planifiees.filter { it.sePrendLe(jour) && !it.posologie.dose(moment).estZero }
                    .map { PrescriptionDePrise(it.id, it.posologie.dose(moment)) }
                val heure = heures.heure(moment, jour)
                val prevue = LocalDateTime(jour, heure)
                val i = liste.indexOfFirst { it.date == jour && it.moment == moment }
                val existante = liste.getOrNull(i)
                when {
                    existante == null -> {
                        if (voulues.isEmpty()) continue
                        val creee = when {
                            prevue > maintenant -> Prise(identifiants.prise(), jour, moment, heure, voulues)
                            couvertJusquau != null && jour > couvertJusquau ->
                                Prise(identifiants.prise(), jour, moment, heure, voulues, creeeApresCoupLe = maintenant)
                            else -> continue
                        }
                        liste += creee
                        effets += Effet.PriseCreee(creee)
                    }
                    existante.estReglee || existante.estArrivee(maintenant) || prevue <= maintenant -> Unit
                    voulues.isEmpty() -> {
                        liste.removeAt(i)
                        effets += Effet.PriseSupprimee(existante.id)
                    }
                    existante.heurePrevue != heure || existante.prescriptions != voulues -> {
                        val modifiee = existante.copy(heurePrevue = heure, prescriptions = voulues)
                        liste[i] = modifiee
                        effets += Effet.PriseModifiee(modifiee)
                    }
                }
            }
            jour = jour.plus(UN_JOUR)
        }
        val rattrapees = effets.count { it is Effet.PriseCreee && it.prise.creeeApresCoupLe != null }
        if (derniereGeneration != aujourdhui) effets += Effet.PrisesGenerees(aujourdhui)
        if (rattrapees > 0) effets += Effet.PrisesAAnnoncer(aAnnoncer + rattrapees)
        return ResultatPrises(copy(liste = liste, derniereGeneration = aujourdhui, aAnnoncer = aAnnoncer + rattrapees), effets)
    }

    /** L'accueil a annoncé les prises créées après coup : il ne les annonce qu'une fois. */
    fun annonceFaite(): ResultatPrises =
        if (aAnnoncer == 0) ResultatPrises(this, emptyList()) else ResultatPrises(copy(aAnnoncer = 0), listOf(Effet.PrisesAAnnoncer(0)))

    /**
     * La prise à montrer sur l'accueil :
     * 0. la prise [choisie] dans la frise, tant qu'elle attend d'être notée (avant l'heure comprise) ;
     * 1. la plus ancienne dont l'heure est arrivée, ni réglée ni manquée ;
     * 2. sinon la dernière réglée du jour, jusqu'à l'heure de la suivante ;
     * 3. sinon la prochaine du jour à venir ;
     * 4. sinon la dernière réglée du jour. Jamais une prise manquée : null quand il ne reste que des prises manquées, ou
     *    sans prise aujourd'hui.
     */
    fun aAfficher(maintenant: LocalDateTime, choisie: PriseId? = null): Prise? {
        choisie?.let(::prise)?.takeIf { it.enAttente(maintenant) }?.let { return it }
        val triees = liste.sortedBy { it.prevue }
        triees.firstOrNull { it.estArrivee(maintenant) && it.enAttente(maintenant) }?.let { return it }
        val duJour = triees.filter { it.date == maintenant.date }
        val reglee = duJour.lastOrNull { it.estReglee }
        if (reglee != null) {
            val suivante = duJour.firstOrNull { it.prevue > reglee.prevue }
            if (suivante == null || !suivante.estArrivee(maintenant)) return reglee
        }
        return duJour.firstOrNull { !it.estReglee && !it.estArrivee(maintenant) } ?: reglee
    }

    /**
     * L'autre prise qui attend, après la prise [affichee] sur l'accueil : la plus ancienne dont l'heure est arrivée, ni
     * réglée ni manquée (« puis Coucher 22h30 »). Une prise à venir n'attend pas encore : null s'il n'y en a pas d'autre.
     */
    fun suivanteEnAttente(affichee: PriseId, maintenant: LocalDateTime): Prise? =
        liste.sortedBy { it.prevue }.firstOrNull { it.id != affichee && it.estArrivee(maintenant) && it.enAttente(maintenant) }

    /**
     * Note la prise [id] à l'heure [maintenant] : les prescriptions des lignes [nonPrises] ne sont pas prises, les autres
     * le sont. Tout décoché, la prise est sautée. Seule une prise en attente (à venir ou en retard) se note ainsi.
     * Chaque prescription prise décompte sa dose du [stock] par [Stock.prendre], avec le lien vers la prise ; une prise
     * n'est jamais bloquée : sans boîte, ou boîtes vides, elle est notée quand même et le stock reste à 0.
     */
    fun noter(id: PriseId, nonPrises: Set<LigneId>, stock: Stock, maintenant: LocalDateTime, identifiants: Identifiants): ResultatPrises {
        val prise = checkNotNull(prise(id)) { "Prise inconnue : ${id.valeur}" }
        check(prise.enAttente(maintenant)) { "Seule une prise en attente se note" }
        val notee = prise.copy(
            heureReelle = maintenant,
            prescriptions = prise.prescriptions.reglees(nonPrises),
            // annulée, elle reprend son escalade sans le report d'avant
            reporteeJusqua = null,
        )
        val r = decompter(id, notee.prescriptions, stock, maintenant, identifiants)
        return remplacer(notee, r.effets, r.stock)
    }

    /**
     * « Reporter » : coupe les rappels de la prise [id] pendant [REPORT_MIN] minutes, sans repousser le passage en manquée
     * ([Prise.escalade]). Seule une prise dont l'heure est arrivée, ni réglée ni manquée, se reporte ; autant de fois qu'on veut.
     */
    fun reporter(id: PriseId, maintenant: LocalDateTime): ResultatPrises {
        val prise = checkNotNull(prise(id)) { "Prise inconnue : ${id.valeur}" }
        check(prise.seReporte(maintenant)) { "Seule une prise en cours se reporte" }
        val reportee = prise.copy(reporteeJusqua = prise.finDeReport(maintenant))
        return ResultatPrises(avec(reportee), listOf(Effet.PriseModifiee(reportee)))
    }

    /** « Reporter » sur l'alarme : reporte ensemble toutes les prises qu'elle regroupe ([enAlarme]). */
    fun reporterAlarme(maintenant: LocalDateTime): ResultatPrises =
        liste.enAlarme(maintenant).fold(ResultatPrises(this, emptyList())) { r, prise ->
            val suivant = r.prises.reporter(prise.id, maintenant)
            ResultatPrises(suivant.prises, r.effets + suivant.effets)
        }

    /**
     * « Enregistrer » dans la feuille « Modifier » : écrase la prise [id], réglée ou manquée, avec sa nouvelle [heure] réelle
     * et ses prescriptions [nonPrises]. L'heure va de [Prise.heureReelleMin] à [maintenant]. Refusé une fois la prise figée.
     *
     * - Tout décoché : une prise effectuée devient sautée ; une prise manquée ou déjà sautée reste telle quelle.
     * - Quand ce qui a été pris change, les unités de la prise retournent d'abord dans leurs boîtes ([Stock.rendre], d'après
     *   ses [mouvements] au journal), puis le décompte repart selon le nouvel état, dans les boîtes de la ligne reprise si un
     *   renouvellement est passé entre-temps. Un changement d'heure seul ne touche pas au stock.
     */
    fun modifier(
        id: PriseId,
        nonPrises: Set<LigneId>,
        heure: LocalDateTime,
        ordonnances: Ordonnances,
        mouvements: List<Mouvement>,
        stock: Stock,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatPrises {
        val prise = checkNotNull(prise(id)) { "Prise inconnue : ${id.valeur}" }
        check(prise.estModifiable(maintenant)) { "La prise est figée" }
        check(!prise.enAttente(maintenant)) { "Une prise en attente se note, elle ne se modifie pas" }
        check(heure >= prise.heureReelleMin && heure <= maintenant) { "Heure réelle hors bornes : $heure" }
        val modifiee = prise.copy(heureReelle = heure, prescriptions = prise.prescriptions.reglees(nonPrises))
        val rienDePris = modifiee.statut(maintenant) == StatutPrise.SAUTEE
        val resteTelleQuelle = rienDePris && prise.statut(maintenant).let { it == StatutPrise.MANQUEE || it == StatutPrise.SAUTEE }
        if (resteTelleQuelle || modifiee == prise) return ResultatPrises(this, emptyList(), stock)
        if (modifiee.prescriptions == prise.prescriptions) return remplacer(modifiee, emptyList(), stock)
        val repris = redecompter(id, modifiee.prescriptions, ordonnances, mouvements, stock, maintenant, identifiants)
        return remplacer(modifiee, repris.effets, repris.stock)
    }

    /**
     * « Annuler la prise » : la prise réglée [id] perd son heure réelle et l'état de ses prescriptions, et redevient à venir,
     * en retard ou manquée selon l'heure. Ses unités retournent dans leurs boîtes. Refusé une fois la prise figée.
     */
    fun annuler(id: PriseId, mouvements: List<Mouvement>, stock: Stock, maintenant: LocalDateTime, identifiants: Identifiants): ResultatPrises {
        val prise = checkNotNull(prise(id)) { "Prise inconnue : ${id.valeur}" }
        check(prise.estReglee) { "Seule une prise réglée s'annule" }
        check(prise.estModifiable(maintenant)) { "La prise est figée" }
        val annulee = prise.copy(heureReelle = null, prescriptions = prise.prescriptions.map { it.copy(etat = null) })
        val rendu = stock.rendre(id, mouvements, maintenant, identifiants)
        return remplacer(annulee, rendu.effets, rendu.stock)
    }

    /**
     * Note une prise « si besoin » par prescription de [doses], avec la dose prise, toutes à l'heure [maintenant] : elles sont
     * « si besoin » et au traitement des [ordonnances]. Même décompte que [noter], jamais bloqué : le délai entre deux
     * prises informe seulement, et il n'y a pas de maximum par jour.
     */
    fun declarer(
        doses: Map<LigneId, Quantite>,
        ordonnances: Ordonnances,
        stock: Stock,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
        identifiantsDePrises: IdentifiantsDePrises,
    ): ResultatPrises {
        val permises = ordonnances.siBesoin.map { it.id }.toSet()
        check(doses.keys.all { it in permises }) { "Seule une prescription « si besoin » du traitement se déclare" }
        check(doses.isNotEmpty()) { "Aucune prescription à noter" }
        return doses.entries.fold(ResultatPrises(this, emptyList(), stock)) { r, (ligne, dose) ->
            check(dose > Quantite.ZERO) { "Une dose prise n'est jamais nulle" }
            val prise = PriseDeclaree(identifiantsDePrises.prise(), maintenant, ligne, dose)
            val decompte = r.stock!!.prendre(ligne, dose, maintenant, identifiants, prise.id)
            ResultatPrises(
                r.prises.copy(declarees = r.prises.declarees + prise),
                r.effets + Effet.PriseDeclareeCreee(prise) + decompte.effets,
                decompte.stock,
            )
        }
    }

    /**
     * « Enregistrer » dans « Dernières prises » : applique d'un coup les cartes du [brouillon], heures, doses et annulations,
     * et le stock suit comme pour [modifier], d'après les [mouvements] de ces prises au journal. Une heure réglée va de
     * [PriseDeclaree.heureReelleMin] à [maintenant]. Une carte laissée telle quelle ne change rien ; une prise disparue ou
     * figée depuis l'ouverture de la feuille n'est pas touchée, et n'empêche pas les autres.
     */
    fun enregistrer(
        brouillon: BrouillonDernieresPrises,
        ordonnances: Ordonnances,
        mouvements: List<Mouvement>,
        stock: Stock,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatPrises = brouillon.cartes.filter { it.changee }.fold(ResultatPrises(this, emptyList(), stock)) { r, carte ->
        val prise = r.prises.declaree(carte.prise.id)
        // avant la veille de la prise, l'horloge du téléphone a reculé : plus aucune heure n'est possible
        if (prise == null || !prise.estModifiable(maintenant) || maintenant < carte.heureMin) return@fold r
        val suite = if (carte.annulee) {
            r.prises.annulerDeclaree(prise, mouvements, r.stock!!, maintenant, identifiants)
        } else {
            r.prises.modifierDeclaree(prise, carte.dose, minOf(carte.heure, maintenant), ordonnances, mouvements, r.stock!!, maintenant, identifiants)
        }
        ResultatPrises(suite.prises, r.effets + suite.effets, suite.stock)
    }

    private fun modifierDeclaree(
        prise: PriseDeclaree,
        dose: Quantite,
        heure: LocalDateTime,
        ordonnances: Ordonnances,
        mouvements: List<Mouvement>,
        stock: Stock,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatPrises {
        check(heure >= prise.heureReelleMin && heure <= maintenant) { "Heure réelle hors bornes : $heure" }
        check(dose > Quantite.ZERO) { "Une dose prise n'est jamais nulle" }
        val modifiee = prise.copy(heureReelle = heure, dose = dose)
        if (modifiee == prise) return ResultatPrises(this, emptyList(), stock)
        val suivantes = copy(declarees = declarees.map { if (it.id == prise.id) modifiee else it })
        val effet = Effet.PriseDeclareeModifiee(modifiee)
        if (dose == prise.dose) return ResultatPrises(suivantes, listOf(effet), stock)
        val prescription = PrescriptionDePrise(prise.ligne, dose, EtatPrescription.PRISE)
        val repris = redecompter(prise.id, listOf(prescription), ordonnances, mouvements, stock, maintenant, identifiants)
        return ResultatPrises(suivantes, listOf(effet) + repris.effets, repris.stock)
    }

    /** La [prise] « si besoin » disparaît et ses unités retournent dans leurs boîtes. */
    private fun annulerDeclaree(prise: PriseDeclaree, mouvements: List<Mouvement>, stock: Stock, maintenant: LocalDateTime, identifiants: Identifiants): ResultatPrises {
        val rendu = stock.rendre(prise.id, mouvements, maintenant, identifiants)
        return ResultatPrises(copy(declarees = declarees - prise), listOf(Effet.PriseSupprimee(prise.id)) + rendu.effets, rendu.stock)
    }

    /** Décompte du [stock] la dose de chacune des [prescriptions] prises de la [prise]. */
    private fun decompter(prise: PriseId, prescriptions: List<PrescriptionDePrise>, stock: Stock, maintenant: LocalDateTime, identifiants: Identifiants): ResultatStock {
        var apres = stock
        val effets = mutableListOf<Effet>()
        prescriptions.filter { it.etat == EtatPrescription.PRISE }.forEach { p ->
            val r = apres.prendre(p.ligne, p.dose, maintenant, identifiants, prise)
            apres = r.stock
            effets += r.effets
        }
        return ResultatStock(apres, effets)
    }

    /**
     * Rend les unités de la [prise] à leurs boîtes, puis décompte ses [prescriptions] corrigées. La prise garde ses lignes
     * d'origine, mais un renouvellement a pu passer leurs boîtes aux lignes des [ordonnances] qui les reprennent.
     */
    private fun redecompter(
        prise: PriseId,
        prescriptions: List<PrescriptionDePrise>,
        ordonnances: Ordonnances,
        mouvements: List<Mouvement>,
        stock: Stock,
        maintenant: LocalDateTime,
        identifiants: Identifiants,
    ): ResultatStock {
        val rendu = stock.rendre(prise, mouvements, maintenant, identifiants)
        val aDecompter = prescriptions.map { it.copy(ligne = ordonnances.repriseDe(it.ligne)) }
        val repris = decompter(prise, aDecompter, rendu.stock, maintenant, identifiants)
        return ResultatStock(repris.stock, rendu.effets + repris.effets)
    }

    private fun remplacer(prise: Prise, effetsDuStock: List<Effet>, stock: Stock) =
        ResultatPrises(avec(prise), listOf(Effet.PriseModifiee(prise)) + effetsDuStock, stock)

    private fun avec(prise: Prise) = copy(liste = liste.map { if (it.id == prise.id) prise else it })

    private companion object {
        val UN_JOUR = DatePeriod(days = 1)
    }
}

/** Ces prescriptions une fois la prise réglée : toutes prises, sauf celles des lignes [nonPrises]. */
private fun List<PrescriptionDePrise>.reglees(nonPrises: Set<LigneId>) =
    map { it.copy(etat = if (it.ligne in nonPrises) EtatPrescription.NON_PRISE else EtatPrescription.PRISE) }

/** La ligne se prend le jour [date] selon son rythme ; jamais pour un « si besoin ». */
private fun LigneOrdonnance.sePrendLe(date: LocalDate): Boolean = when (val r = rythme) {
    Rythme.TousLesJours -> true
    is Rythme.CertainsJours -> date.dayOfWeek in r.jours
    is Rythme.SiBesoin -> false
}

internal fun minutes(t: LocalDateTime): Long = t.date.toEpochDays().toLong() * 24 * 60 + t.hour * 60 + t.minute
