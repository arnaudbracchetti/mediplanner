package app.mediplanner.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

@JvmInline
value class OrdonnanceId(val valeur: String)

sealed interface Nature {
    /** Traitement au long cours, [validite] écrite par le médecin (« valable 3 mois »). */
    data class ARenouveler(val validite: Duree) : Nature

    /** Utilisée une seule fois. [duree] de traitement facultative ; avec elle, l'ordonnance s'archive à la fin. */
    data class Ponctuelle(val duree: Duree?) : Nature
}

enum class StatutOrdonnance { EN_ATTENTE, ACTIVE, ARCHIVEE }

/**
 * Prescription d'un médecin : date, prescripteur, nature, statut et lignes. [archiveeLe] : date d'archivage.
 * [remplace] : l'ordonnance qu'elle a remplacée au renouvellement.
 */
data class Ordonnance(
    val id: OrdonnanceId,
    val date: LocalDate,
    val prescripteur: String,
    val nature: Nature,
    val statut: StatutOrdonnance,
    val lignes: List<LigneOrdonnance>,
    val archiveeLe: LocalDate? = null,
    val remplace: OrdonnanceId? = null,
) {
    /** Dernier jour de validité d'une ordonnance à renouveler, la date de l'ordonnance comptant comme premier jour. */
    val finDeValidite: LocalDate?
        get() = (nature as? Nature.ARenouveler)?.validite?.dernierJour(date)

    /** Dernier jour de traitement d'une ordonnance ponctuelle avec une durée. */
    val finDeTraitement: LocalDate?
        get() = (nature as? Nature.Ponctuelle)?.duree?.dernierJour(date)
}

/** Fabrique les identifiants des ordonnances, des lignes, des boîtes et des mouvements créés. Passée en paramètre, comme l'horloge. */
interface Identifiants {
    fun ordonnance(): OrdonnanceId
    fun ligne(): LigneId
    fun boite(): BoiteId
    fun mouvement(): MouvementId

    /** L'identifiant interne d'un produit hors base, qui n'a pas de CIP13. */
    fun produit(): ProduitId
}

/** Lien mémorisé entre un [produit] et une ligne d'ordonnance, avec son ratio. */
data class Equivalence(val produit: ProduitId, val ligne: LigneId, val ratio: Quantite)

/** Ce que la persistance et la planification doivent exécuter après une commande. */
sealed interface Effet {
    data class OrdonnanceCreee(val ordonnance: Ordonnance) : Effet

    /** L'ordonnance en attente passe au statut active : ses lignes entrent dans le traitement. */
    data class OrdonnanceDemarree(val ordonnance: OrdonnanceId) : Effet

    /** L'en-tête et les lignes de l'ordonnance sont remplacés en place ; les lignes ajoutées sont créées, aucune n'est supprimée. */
    data class OrdonnanceModifiee(val ordonnance: Ordonnance) : Effet

    /** Produit copié depuis la base médicaments, ou saisi par le patient ; sans effet si ce produit existe déjà. */
    data class ProduitCree(val produit: Produit) : Effet
    data class EquivalenceCreee(val equivalence: Equivalence) : Effet

    /** Le ratio de l'équivalence entre ce produit et cette ligne est remplacé ; le stock de la ligne se recalcule, sans mouvement. */
    data class EquivalenceModifiee(val equivalence: Equivalence) : Effet

    /** L'équivalence entre ce produit et cette ligne disparaît ; les boîtes vides et le journal gardent leur affectation. */
    data class EquivalenceSupprimee(val produit: ProduitId, val ligne: LigneId) : Effet

    /** L'ordonnance en attente disparaît avec ses lignes, et les équivalences de ses lignes. */
    data class OrdonnanceSupprimee(val ordonnance: OrdonnanceId) : Effet

    /** L'ordonnance passe au statut archivée, à la date [archiveeLe] ; ses lignes sortent du traitement. */
    data class OrdonnanceArchivee(val ordonnance: OrdonnanceId, val archiveeLe: LocalDate) : Effet

    /** L'ordonnance archivée redevient active, sans date d'archivage : un archivage annulé (ADR 0019). */
    data class OrdonnanceReactivee(val ordonnance: OrdonnanceId) : Effet

    /** L'ordonnance active repasse en attente : un démarrage annulé (ADR 0019). */
    data class OrdonnanceRemiseEnAttente(val ordonnance: OrdonnanceId) : Effet

    /** Le dernier geste annulable sur son ordonnance est gardé, à la place du précédent (ADR 0019). */
    data class GesteEnregistre(val geste: GesteOrdonnance) : Effet

    /** Le geste annulable sur l'ordonnance est oublié : il vient d'être défait. */
    data class GesteOublie(val ordonnance: OrdonnanceId) : Effet

    /** Les équivalences de la ligne [de] sont recopiées sur sa ligne reprise [vers], avec leur ratio : son stock la suit. */
    data class EquivalencesRecopiees(val de: LigneId, val vers: LigneId) : Effet

    /** La cible de chaque contenant pour la ligne [de] passe à sa ligne reprise [vers]. */
    data class CiblesAReporter(val de: LigneId, val vers: LigneId) : Effet
    data object PrisesARecalculer : Effet

    /** Une prise est créée, avec ses prescriptions. */
    data class PriseCreee(val prise: Prise) : Effet

    /** L'heure, l'heure réelle et les prescriptions d'une prise sont remplacées. */
    data class PriseModifiee(val prise: Prise) : Effet

    /** Une prise « si besoin » est notée. */
    data class PriseDeclareeCreee(val prise: PriseDeclaree) : Effet

    /** L'heure réelle et la dose d'une prise « si besoin » sont remplacées. */
    data class PriseDeclareeModifiee(val prise: PriseDeclaree) : Effet

    /** La prise disparaît avec ses prescriptions. */
    data class PriseSupprimee(val prise: PriseId) : Effet

    /** Les prises sont générées jusqu'au lendemain de [le] : les jours suivants seront rattrapés à partir de là. */
    data class PrisesGenerees(val le: LocalDate) : Effet

    /** Le [nombre] de prises créées après coup que l'accueil n'a pas encore annoncées. */
    data class PrisesAAnnoncer(val nombre: Int) : Effet

    /** Une boîte entre en stock, affectée à sa ligne (ADR 0017). Toujours accompagnée de son mouvement d'entrée. */
    data class BoiteEntree(val boite: Boite) : Effet

    /** La ligne, les unités restantes, le statut et la date où elle s'est vidée d'une boîte déjà en stock sont remplacés. */
    data class BoiteModifiee(val boite: Boite) : Effet

    /** Un mouvement s'ajoute au journal, dans la même transaction que l'état qu'il accompagne (ADR 0001). */
    data class MouvementAjoute(val mouvement: Mouvement) : Effet

    /** Le mouvement quitte le journal : seulement par « Annuler » dans les 5 secondes qui suivent un ajustement. */
    data class MouvementEfface(val mouvement: MouvementId) : Effet
}

/** Ce qui fait d'une ligne qu'on ajoute un doublon : la [ligne] d'une autre ordonnance active qui porte déjà ce médicament, et son [ordonnance]. */
data class Doublon(val ordonnance: Ordonnance, val ligne: LigneOrdonnance) {
    val prescripteur: String get() = ordonnance.prescripteur
}

/** Nouvel état des ordonnances et effets à exécuter. */
data class Resultat(val ordonnances: Ordonnances, val effets: List<Effet>)

/**
 * Toutes les ordonnances de l'utilisateur. Valeur immuable : chaque commande rend un [Resultat].
 */
data class Ordonnances(val liste: List<Ordonnance>) {

    /** Ensemble des lignes non retirées des ordonnances actives (ADR 0013). */
    val traitement: List<LigneOrdonnance>
        get() = liste.filter { it.statut == StatutOrdonnance.ACTIVE }.flatMap { o -> o.lignes.filter { !it.estRetiree } }

    /** Les prescriptions « si besoin » du [traitement] : celles qu'on peut noter à tout moment ([Prises.declarer]). */
    val siBesoin: List<LigneOrdonnance> get() = traitement.filter { it.rythme is Rythme.SiBesoin }

    /** Les autres prescriptions du [traitement] : celles dont les prises se créent d'elles-mêmes, et se rappellent ([Prises.generer]). */
    val planifiees: List<LigneOrdonnance> get() = traitement.filter { it.rythme !is Rythme.SiBesoin }

    /** La ligne [id] et celles qu'elle reprend, de renouvellement en renouvellement (ADR 0014). */
    internal fun lignee(id: LigneId): Set<LigneId> {
        val reprises = liste.flatMap { it.lignes }.associate { it.id to it.reprend }
        val lignee = linkedSetOf<LigneId>()
        var ligne: LigneId? = id
        while (ligne != null && lignee.add(ligne)) ligne = reprises[ligne]
        return lignee
    }

    /** La ligne du [traitement] qui a repris la ligne [id] après un renouvellement, et ses boîtes avec ; [id] elle-même sinon. */
    fun repriseDe(id: LigneId): LigneId = traitement.firstOrNull { id in lignee(it.id) }?.id ?: id

    fun ordonnance(id: OrdonnanceId): Ordonnance? = liste.firstOrNull { it.id == id }

    /** La ligne [id] du traitement, null si elle n'y est plus (retirée, ordonnance archivée). */
    fun ligneDuTraitement(id: LigneId): LigneOrdonnance? = traitement.firstOrNull { it.id == id }

    /**
     * Les réponses à « Elle remplace laquelle ? » pour une nouvelle ordonnance à renouveler de ce [prescripteur] :
     * les ordonnances à renouveler actives, celles du même prescripteur d'abord, la plus récente d'abord dans chaque groupe.
     * Vide : la question ne se pose pas. Une ordonnance archivée, ou déjà remplacée par une ordonnance en attente, n'est jamais proposée.
     */
    fun remplacables(prescripteur: String): List<Ordonnance> = liste
        .filter { it.statut == StatutOrdonnance.ACTIVE && it.nature is Nature.ARenouveler && remplacanteEnAttente(it.id) == null }
        .sortedWith(compareBy<Ordonnance> { !memeLibelle(it.prescripteur, prescripteur) }.thenByDescending { it.date })

    /**
     * La ligne du traitement qui porte déjà le médicament de [ligne], sur une ordonnance active hors de [sauf] :
     * deux rattachements qui désignent le même médicament dans la [base] (voir [memeMedicament]),
     * ou même libellé (casse et espaces ignorés) quand l'une des deux lignes est libre. Sans [base] (illisible), seul
     * le même rattachement compte. La [base] est interrogée : à appeler hors du thread principal.
     * Les ordonnances en attente et archivées, et les lignes retirées, ne comptent pas.
     */
    fun doublon(base: BaseMedicaments?, ligne: BrouillonLigne, sauf: Set<OrdonnanceId> = emptySet()): Doublon? = liste.asSequence()
        .filter { it.statut == StatutOrdonnance.ACTIVE && it.id !in sauf }
        .flatMap { o -> o.lignes.asSequence().filter { !it.estRetiree }.map { Doublon(o, it) } }
        .firstOrNull { (_, l) ->
            val a = l.rattachement
            val b = ligne.rattachement
            if (a != null && b != null) a == b || base?.memeMedicament(a, b) == true else memeLibelle(l.libelle, ligne.libelle)
        }

    /**
     * Valide un brouillon de première saisie : l'ordonnance démarre tout de suite.
     * Chaque produit scanné pendant la saisie est créé, avec une équivalence de ratio 1 avec sa ligne.
     */
    fun creer(brouillon: BrouillonOrdonnance, identifiants: Identifiants): Resultat {
        check(brouillon.peutValider) { "Brouillon d'ordonnance incomplet" }
        val id = identifiants.ordonnance()
        val lignes = brouillon.lignes.map { it to it.ligne(identifiants.ligne()) }
        val scannees = lignes.mapNotNull { (b, ligne) -> b.produitScanne?.let { it to ligne.id } }
        val ordonnance = Ordonnance(
            id = id,
            date = brouillon.date,
            prescripteur = brouillon.prescripteur.trim(),
            nature = brouillon.nature(),
            statut = StatutOrdonnance.ACTIVE,
            lignes = lignes.map { it.second },
        )
        val effets = listOf(Effet.OrdonnanceCreee(ordonnance)) +
            scannees.map { it.first }.distinct().map { Effet.ProduitCree(it) } +
            scannees.map { (produit, ligne) -> Effet.EquivalenceCreee(Equivalence(produit.id, ligne, Quantite.unites(1))) } +
            Effet.PrisesARecalculer
        return Resultat(Ordonnances(liste + ordonnance), effets)
    }

    /**
     * Valide une modification d'une ordonnance active, avec effet immédiat : les prises passées ne sont jamais réécrites,
     * les prises à venir sont recalculées. Une ligne retirée reste sur l'ordonnance, retirée [aujourdhui].
     * Selon le [Recapitulatif.issue], l'ordonnance est archivée à la place, ou modifiée puis archivée.
     * Une ordonnance en attente se modifie de même, sans prises à recalculer ; elle reste en attente.
     * L'ordonnance qu'une ordonnance en attente remplace ne passe pas à ponctuelle.
     */
    fun modifier(brouillon: BrouillonModification, aujourdhui: LocalDate, identifiants: Identifiants): Resultat {
        val id = brouillon.ordonnance.id
        val statut = ordonnance(id)?.statut
        check(statut == StatutOrdonnance.ACTIVE || statut == StatutOrdonnance.EN_ATTENTE) { "Une ordonnance archivée ne se modifie pas" }
        check(brouillon.peutValider) { "Modification incomplète ou sans changement" }
        check(!brouillon.enTete.estPonctuelle || remplacanteEnAttente(id) == null) { "Une ordonnance en attente remplace celle-ci : elle reste à renouveler" }
        val issue = brouillon.recapitulatif(aujourdhui).issue
        if (issue == IssueValidation.ARCHIVAGE) return archivage(id, aujourdhui)

        val existantes = brouillon.revue.lignes.filterIsInstance<LigneRevue.Existante>().associateBy { it.origine.id }
        val gardees = brouillon.ordonnance.lignes.map { l ->
            val revue = existantes[l.id]
            when {
                revue == null -> l
                revue.retiree -> l.copy(retireeLe = aujourdhui)
                else -> revue.actuelle
            }
        }
        val ajoutees = brouillon.revue.lignes.filterIsInstance<LigneRevue.Nouvelle>().map { it.brouillon to it.brouillon.ligne(identifiants.ligne()) }
        val enTete = brouillon.enTete
        val modifiee = brouillon.ordonnance.copy(
            date = enTete.date,
            prescripteur = enTete.prescripteur.trim(),
            nature = enTete.nature(),
            lignes = gardees + ajoutees.map { it.second },
        )
        val editees = existantes.values.filter { !it.retiree }.mapNotNull { e -> e.edition?.let { it to e.origine.id } }
        val scannees = (editees + ajoutees.map { (b, l) -> b to l.id }).mapNotNull { (b, ligne) -> b.produitScanne?.let { it to ligne } }
        val archivage = if (issue == IssueValidation.ARCHIVAGE_FIN_DE_DUREE) listOf(Effet.OrdonnanceArchivee(id, aujourdhui)) else emptyList()
        val finale = if (archivage.isEmpty()) modifiee else modifiee.archivee(aujourdhui)
        val effets = listOf(Effet.OrdonnanceModifiee(modifiee)) +
            scannees.map { it.first }.distinct().map { Effet.ProduitCree(it) } +
            scannees.map { (produit, ligne) -> Effet.EquivalenceCreee(Equivalence(produit.id, ligne, Quantite.unites(1))) } +
            archivage +
            listOfNotNull(Effet.PrisesARecalculer.takeIf { statut == StatutOrdonnance.ACTIVE })
        return Resultat(Ordonnances(liste.map { if (it.id == id) finale else it }), effets)
    }

    /**
     * Valide un renouvellement. Avec [Demarrage.DES_MAINTENANT], la nouvelle ordonnance démarre tout de suite (voir [demarrer]).
     * Avec [Demarrage.PLUS_TARD], elle est enregistrée en attente : l'ordonnance remplacée reste active et les prises ne changent pas.
     * Chaque ligne gardée devient une ligne reprise : une nouvelle ligne reliée à la ligne qu'elle reprend, qui en hérite
     * au démarrage les équivalences et la cible des contenants. Les lignes retirées ne sont pas reprises.
     * Un produit scanné pendant la revue est créé dès la validation, avec son équivalence sur la nouvelle ligne.
     */
    fun renouveler(brouillon: BrouillonRenouvellement, demarrage: Demarrage, aujourdhui: LocalDate, identifiants: Identifiants): Resultat {
        val remplacee = brouillon.remplacee.id
        check(ordonnance(remplacee)?.let { it.statut == StatutOrdonnance.ACTIVE && it.nature is Nature.ARenouveler } == true) {
            "Seule une ordonnance à renouveler active se remplace"
        }
        check(brouillon.peutValider) { "Renouvellement incomplet" }
        check(remplacanteEnAttente(remplacee) == null) { "Une ordonnance en attente remplace déjà celle-ci" }
        val lignes = brouillon.revue.restantes.map { revue ->
            val id = identifiants.ligne()
            val ligne = when (revue) {
                is LigneRevue.Existante -> revue.actuelle.copy(id = id, reprend = revue.origine.id)
                is LigneRevue.Nouvelle -> revue.brouillon.ligne(id)
            }
            revue to ligne
        }
        val enTete = brouillon.enTete
        val nouvelle = Ordonnance(
            id = identifiants.ordonnance(),
            date = enTete.date,
            prescripteur = enTete.prescripteur.trim(),
            nature = enTete.nature(),
            statut = StatutOrdonnance.EN_ATTENTE,
            lignes = lignes.map { it.second },
            remplace = remplacee,
        )
        val scannees = lignes.mapNotNull { (revue, ligne) ->
            val saisie = when (revue) {
                is LigneRevue.Existante -> revue.edition
                is LigneRevue.Nouvelle -> revue.brouillon
            }
            saisie?.produitScanne?.let { it to ligne.id }
        }
        val creee = if (demarrage == Demarrage.DES_MAINTENANT) nouvelle.copy(statut = StatutOrdonnance.ACTIVE) else nouvelle
        val creation = listOf(Effet.OrdonnanceCreee(creee)) +
            scannees.map { it.first }.distinct().map { Effet.ProduitCree(it) } +
            scannees.map { (produit, ligne) -> Effet.EquivalenceCreee(Equivalence(produit.id, ligne, Quantite.unites(1))) }
        val avecNouvelle = Ordonnances(liste + creee)
        if (demarrage == Demarrage.PLUS_TARD) return Resultat(avecNouvelle, creation)
        val (ordonnances, effets) = avecNouvelle.demarrage(creee, aujourdhui)
        return Resultat(ordonnances, creation + effets)
    }

    /** L'ordonnance en attente qui remplace l'ordonnance [id], null s'il n'y en a pas. */
    fun remplacanteEnAttente(id: OrdonnanceId): Ordonnance? = liste.firstOrNull { it.statut == StatutOrdonnance.EN_ATTENTE && it.remplace == id }

    /**
     * L'ordonnance en attente à proposer de commencer quand on scanne la boîte [reconnu] : la première dont une ligne
     * non retirée est rattachée au groupe générique de la boîte, ou à l'une de ses spécialités substituables. Null sinon.
     */
    fun aCommencerAuScan(reconnu: ProduitReconnu): Ordonnance? {
        val rattachements = reconnu.substituables.map { it.rattachement } + listOfNotNull(reconnu.groupe?.rattachement)
        return liste.firstOrNull { o ->
            o.statut == StatutOrdonnance.EN_ATTENTE && o.lignes.any { !it.estRetiree && it.rattachement in rattachements }
        }
    }

    /**
     * « Commencer » sur la fiche d'une ordonnance en attente : elle devient active, et l'ordonnance qu'elle remplace est archivée
     * [aujourdhui], si elle est encore active. Chaque ligne reprise non retirée hérite des équivalences et de la cible des contenants
     * de la ligne qu'elle reprend, même retirée entre-temps. L'historique des prises reste sur les lignes de l'ordonnance archivée.
     * Une ordonnance passée à ponctuelle ne remplace rien : elle gardait son lien au cas où elle repasserait à renouveler,
     * il est cassé au démarrage (ordonnance et lignes reprises), et l'ancienne ordonnance reste active avec son stock.
     * Il s'annule pendant 24 h (voir [annuler]).
     */
    fun demarrer(id: OrdonnanceId, aujourdhui: LocalDate): Resultat {
        val o = checkNotNull(ordonnance(id)) { "Ordonnance inconnue : ${id.valeur}" }
        check(o.statut == StatutOrdonnance.EN_ATTENTE) { "Seule une ordonnance en attente démarre" }
        val sansLien = o.copy(remplace = null, lignes = o.lignes.map { it.copy(reprend = null) })
            .takeIf { o.nature is Nature.Ponctuelle && o.remplace != null }
        val active = (sansLien ?: o).copy(statut = StatutOrdonnance.ACTIVE)
        val (ordonnances, effets) = Ordonnances(liste.map { if (it.id == id) active else it }).demarrage(active, aujourdhui)
        return Resultat(ordonnances, listOfNotNull(sansLien?.let { Effet.OrdonnanceModifiee(it) }) + Effet.OrdonnanceDemarree(id) + effets)
    }

    /** L'ordonnance [active] vient de démarrer : archivage de celle qu'elle remplace, héritage des lignes reprises, prises à recalculer. */
    private fun demarrage(active: Ordonnance, aujourdhui: LocalDate): Resultat {
        val remplacee = active.remplace?.let(::ordonnance)?.takeIf { it.statut == StatutOrdonnance.ACTIVE }
        val reprises = active.lignes.filter { !it.estRetiree }.mapNotNull { l -> l.reprend?.let { it to l.id } }
        val effets = listOfNotNull(remplacee?.let { Effet.OrdonnanceArchivee(it.id, aujourdhui) }) +
            reprises.flatMap { (de, vers) -> listOf(Effet.EquivalencesRecopiees(de, vers), Effet.CiblesAReporter(de, vers)) } +
            Effet.PrisesARecalculer
        return Resultat(Ordonnances(liste.map { if (it.id == remplacee?.id) it.archivee(aujourdhui) else it }), effets)
    }

    /**
     * « Supprimer » sur la fiche d'une ordonnance en attente, après confirmation : elle disparaît avec ses lignes,
     * et l'ordonnance qu'elle remplaçait reste telle quelle, alerte de fin de validité comprise.
     */
    fun supprimer(id: OrdonnanceId): Resultat {
        check(ordonnance(id)?.statut == StatutOrdonnance.EN_ATTENTE) { "Seule une ordonnance en attente se supprime" }
        return Resultat(Ordonnances(liste.filter { it.id != id }), listOf(Effet.OrdonnanceSupprimee(id)))
    }

    /** « Archiver » sur la fiche d'une ordonnance active, sans confirmation : il s'annule pendant 24 h (voir [annuler]). */
    fun archiver(id: OrdonnanceId, aujourdhui: LocalDate): Resultat {
        check(ordonnance(id)?.statut == StatutOrdonnance.ACTIVE) { "Seule une ordonnance active s'archive depuis sa fiche" }
        return archivage(id, aujourdhui)
    }

    /**
     * Archive l'ordonnance [id] [aujourdhui]. Une ordonnance en attente, qui n'a jamais compté dans le traitement,
     * s'archive sans prises à recalculer ; l'ordonnance qu'elle remplaçait retrouve son alerte de fin de validité.
     */
    private fun archivage(id: OrdonnanceId, aujourdhui: LocalDate): Resultat {
        val o = checkNotNull(ordonnance(id)) { "Ordonnance inconnue : ${id.valeur}" }
        return Resultat(
            Ordonnances(liste.map { if (it.id == id) it.archivee(aujourdhui) else it }),
            listOf(Effet.OrdonnanceArchivee(id, aujourdhui)) + listOfNotNull(Effet.PrisesARecalculer.takeIf { o.statut == StatutOrdonnance.ACTIVE }),
        )
    }

    /** Comme [archiverEnFinDeDuree], le geste daté du début du jour. */
    fun archiverEnFinDeDuree(aujourdhui: LocalDate): Resultat = archiverEnFinDeDuree(LocalDateTime(aujourdhui, LocalTime(0, 0)))

    /**
     * Archive chaque ordonnance ponctuelle active dont la durée est écoulée, au lendemain de son dernier jour,
     * même vérifiée plus tard. À appeler aux mêmes occasions que la régénération des prises (ADR 0011).
     * Chaque archivage est un geste fait [maintenant], que « Prolonger » défait pendant 24 h (ADR 0019).
     * Sans rien à archiver, rend le même état et aucun effet.
     */
    fun archiverEnFinDeDuree(maintenant: LocalDateTime): Resultat {
        val aujourdhui = maintenant.date
        val lendemains = liste.mapNotNull { o ->
            val fin = o.finDeTraitement ?: return@mapNotNull null
            val lendemain = fin.plus(DatePeriod(days = 1))
            if (o.statut == StatutOrdonnance.ACTIVE && aujourdhui >= lendemain) o.id to lendemain else null
        }.toMap()
        if (lendemains.isEmpty()) return Resultat(this, emptyList())
        return Resultat(
            Ordonnances(liste.map { o -> lendemains[o.id]?.let { o.archivee(it) } ?: o }),
            lendemains.map { (id, le) -> Effet.OrdonnanceArchivee(id, le) } +
                lendemains.keys.map { Effet.GesteEnregistre(GesteOrdonnance(TypeGeste.FIN_DE_DUREE, it, maintenant)) } +
                Effet.PrisesARecalculer,
        )
    }

    /**
     * « Annuler » un archivage ou un démarrage dans les 24 h (ADR 0019). Un archivage annulé rend l'ordonnance active.
     * Un démarrage annulé remet l'ordonnance en attente, et rend active celle qu'il avait archivée. Les boîtes déplacées
     * reviennent à part, par [Stock.annulerDeplacements] ; les prises à venir sont recalculées.
     */
    fun annuler(geste: GesteOrdonnance, maintenant: LocalDateTime): Resultat {
        check(geste.annulable(maintenant)) { "Ce geste ne s'annule plus" }
        val o = checkNotNull(ordonnance(geste.ordonnance)) { "Ordonnance inconnue : ${geste.ordonnance.valeur}" }
        return when (geste.type) {
            TypeGeste.ARCHIVAGE -> {
                check(o.statut == StatutOrdonnance.ARCHIVEE) { "L'ordonnance n'est plus archivée" }
                Resultat(
                    Ordonnances(liste.map { if (it.id == o.id) it.reactivee() else it }),
                    listOf(Effet.OrdonnanceReactivee(o.id), Effet.GesteOublie(o.id), Effet.PrisesARecalculer),
                )
            }
            TypeGeste.DEMARRAGE -> {
                check(o.statut == StatutOrdonnance.ACTIVE) { "L'ordonnance n'est plus active" }
                val remplacee = geste.remplacee?.let(::ordonnance)?.takeIf { it.statut == StatutOrdonnance.ARCHIVEE }
                Resultat(
                    Ordonnances(
                        liste.map {
                            when (it.id) {
                                o.id -> it.copy(statut = StatutOrdonnance.EN_ATTENTE)
                                remplacee?.id -> it.reactivee()
                                else -> it
                            }
                        },
                    ),
                    listOfNotNull(
                        Effet.OrdonnanceRemiseEnAttente(o.id),
                        remplacee?.let { Effet.OrdonnanceReactivee(it.id) },
                        Effet.GesteOublie(o.id),
                        Effet.PrisesARecalculer,
                    ),
                )
            }
            TypeGeste.FIN_DE_DUREE -> error("Une fin de durée se défait en prolongeant l'ordonnance")
        }
    }

    /**
     * « Prolonger » une ponctuelle archivée à la fin de sa durée, dans les 24 h (ADR 0019) : avec la [duree] donnée,
     * qui doit aller au moins jusqu'à aujourd'hui, elle redevient active et les prises à venir sont recalculées.
     */
    fun prolonger(geste: GesteOrdonnance, duree: Duree, maintenant: LocalDateTime): Resultat {
        check(geste.type == TypeGeste.FIN_DE_DUREE && geste.annulable(maintenant)) { "Cette ordonnance ne se prolonge plus" }
        val o = checkNotNull(ordonnance(geste.ordonnance)) { "Ordonnance inconnue : ${geste.ordonnance.valeur}" }
        check(o.statut == StatutOrdonnance.ARCHIVEE && o.nature is Nature.Ponctuelle) { "Seule une ponctuelle archivée se prolonge" }
        check(o.prolongeableAvec(duree, maintenant.date)) { "La durée doit aller au moins jusqu'à aujourd'hui" }
        val prolongee = o.copy(nature = Nature.Ponctuelle(duree)).reactivee()
        return Resultat(
            Ordonnances(liste.map { if (it.id == o.id) prolongee else it }),
            listOf(Effet.OrdonnanceModifiee(prolongee), Effet.OrdonnanceReactivee(o.id), Effet.GesteOublie(o.id), Effet.PrisesARecalculer),
        )
    }
}

/** Avec la [duree] donnée, comptée depuis sa date, l'ordonnance va au moins jusqu'à [aujourdhui]. */
fun Ordonnance.prolongeableAvec(duree: Duree, aujourdhui: LocalDate): Boolean = duree.dernierJour(date) >= aujourdhui

private fun Ordonnance.reactivee() = copy(statut = StatutOrdonnance.ACTIVE, archiveeLe = null)

private fun Ordonnance.archivee(le: LocalDate) = copy(statut = StatutOrdonnance.ARCHIVEE, archiveeLe = le)
