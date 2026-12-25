package app.mediplanner.core

import kotlinx.datetime.LocalDateTime

/** Ce que le téléphone laisse faire aux rappels, relu à chaque retour dans l'appli. */
data class ReglagesTelephone(
    val notifications: Boolean,
    val batterieSansRestriction: Boolean,
    /** Samsung met en veille les applis peu ouvertes ; les autres marques n'ont pas ce réglage. */
    val samsung: Boolean,
    val pleinEcran: Boolean,
    val volumeAlarmesNul: Boolean,
)

/** Le réglage « Jamais en veille » de Samsung : l'appli ne peut pas le lire, l'utilisateur le coche lui-même. */
enum class VeilleSamsung {
    A_FAIRE,
    FAIT,

    /** Coché, mais une alarme est arrivée en retard depuis : la mise en veille a peut-être repris. */
    A_VERIFIER;

    /** « C'est fait » : coche la ligne, ou la décoche. */
    fun basculer(): VeilleSamsung = if (this == FAIT) A_FAIRE else FAIT

    fun apresAlarmeEnRetard(): VeilleSamsung = if (this == FAIT) A_VERIFIER else this
}

/** Ce qu'on peut attendre des rappels. */
enum class FiabiliteRappels {
    /** Tout est réglé, ou aucune prise n'est programmée : rien à signaler. */
    SURE,

    /** Ils sonnent, mais pourraient arriver en retard ou sans son. */
    FRAGILE,

    /** Ils ne peuvent pas sonner. */
    BLOQUEE,
}

/**
 * Ce qu'on peut attendre des rappels de ces ordonnances. Sans prescription planifiée, rien à signaler, quels que soient les
 * réglages. Une prescription d'un jour par semaine compte tous les jours, même si sa prochaine prise n'est pas encore créée.
 */
fun Ordonnances.fiabiliteRappels(telephone: ReglagesTelephone, veille: VeilleSamsung): FiabiliteRappels = when {
    planifiees.isEmpty() -> FiabiliteRappels.SURE
    !telephone.notifications || !telephone.pleinEcran -> FiabiliteRappels.BLOQUEE
    !telephone.batterieSansRestriction || telephone.volumeAlarmesNul -> FiabiliteRappels.FRAGILE
    telephone.samsung && veille != VeilleSamsung.FAIT -> FiabiliteRappels.FRAGILE
    else -> FiabiliteRappels.SURE
}

/** Au-delà, une alarme est en retard. Android décale lui-même les relances de 9 min au plus. */
private const val TOLERANCE_ALARME_MIN = 10

/**
 * L'alarme posée pour l'[echeance] et arrivée [maintenant] a plus de 10 min de retard. [alarmesReposeesLe] : quand le dernier
 * redémarrage du téléphone a fait reposer les alarmes, null s'il n'y en a pas eu ; celles qui suivent de près n'accusent
 * pas la mise en veille, le téléphone finissait de démarrer.
 */
fun alarmeEnRetard(echeance: LocalDateTime, maintenant: LocalDateTime, alarmesReposeesLe: LocalDateTime?): Boolean {
    val vientDeRedemarrer = alarmesReposeesLe != null && alarmesReposeesLe <= maintenant && echeance < alarmesReposeesLe.plusMinutes(TOLERANCE_ALARME_MIN)
    return maintenant > echeance.plusMinutes(TOLERANCE_ALARME_MIN) && !vientDeRedemarrer
}

/** L'identifiant de la prise d'essai : celui d'aucune prise enregistrée, donc rien ne peut être noté ni décompté par elle. */
val ID_ESSAI = PriseId("essai")

/**
 * La prise que montre « Essayer l'alarme » : les médicaments de la prochaine prise à venir, à défaut de la dernière, comme si
 * sa première alarme sonnait [maintenant]. Null sans aucune prise, ou quand une vraie alarme est en cours : elle passe avant.
 */
fun List<Prise>.priseDEssai(maintenant: LocalDateTime): Prise? {
    if (enAlarme(maintenant).isNotEmpty()) return null
    val modele = filter { it.prevue > maintenant }.minByOrNull { it.prevue } ?: maxByOrNull { it.prevue } ?: return null
    val prevue = maintenant.plusMinutes(-ALARME_MIN)
    return Prise(ID_ESSAI, prevue.date, modele.moment, prevue.time, modele.prescriptions.map { it.copy(etat = null) })
}
