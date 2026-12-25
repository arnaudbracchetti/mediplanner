package app.mediplanner.ui.reglages

import app.mediplanner.core.FiabiliteRappels
import app.mediplanner.core.ReglagesTelephone
import app.mediplanner.core.VeilleSamsung

/** Un réglage du téléphone dont dépendent les rappels, dans l'ordre de la section. */
enum class ReglageRappel { NOTIFICATIONS, BATTERIE, VEILLE_SAMSUNG, PLEIN_ECRAN, VOLUME }

/**
 * Une ligne de la liste de contrôle : son [etat] en mots (« fait », « à faire », « à vérifier »), [fait] pour sa couleur, et
 * le [bouton] qui ouvre le dialogue ou l'écran d'Android. [cochee] : la case « C'est fait », null si l'appli lit le réglage
 * elle-même.
 */
data class LigneRappel(
    val reglage: ReglageRappel,
    val titre: String,
    val explication: String,
    val etat: String,
    val fait: Boolean,
    val bouton: String,
    val cochee: Boolean? = null,
)

/** Où en est « Essayer l'alarme ». */
enum class EtatEssai {
    POSSIBLE,

    /** L'alarme d'essai est posée et n'a pas encore sonné. */
    LANCE,

    /** Aucune prise à montrer. */
    SANS_PRISE,

    /** Une vraie alarme passe avant l'essai. */
    ALARME_EN_COURS,
}

/** La section « Rappels » : ses [lignes], puis « Essayer l'alarme », avec ce qu'il fait, ou quoi faire une fois lancé. */
data class SectionRappels(val lignes: List<LigneRappel>, val essaiActif: Boolean, val texteEssai: String)

/** La [section] des Réglages, et ce que l'accueil doit signaler des rappels. */
data class RappelsEtat(val section: SectionRappels, val fiabilite: FiabiliteRappels)

/**
 * La section « Rappels » d'après le [telephone], la ligne Samsung ([veille]) et l'état de l'[essai].
 */
fun sectionRappels(telephone: ReglagesTelephone, veille: VeilleSamsung, essai: EtatEssai): SectionRappels = SectionRappels(
    lignes = listOfNotNull(
        ligne(
            ReglageRappel.NOTIFICATIONS, "Notifications", "Pour les prises, et aussi le stock bas.",
            telephone.notifications, "Autoriser",
        ),
        ligne(
            ReglageRappel.BATTERIE, "Batterie sans restriction", "Pour sonner à l'heure, même en veille.",
            telephone.batterieSansRestriction, "Autoriser",
        ),
        if (telephone.samsung) ligneSamsung(veille) else null,
        if (telephone.pleinEcran) null else ligne(
            ReglageRappel.PLEIN_ECRAN, "Plein écran", "Pour voir l'alarme sur l'écran verrouillé.", fait = false, "Autoriser",
        ),
        if (telephone.volumeAlarmesNul) ligne(
            ReglageRappel.VOLUME, "Volume des alarmes", "Il est à zéro : l'alarme s'affiche, mais sans son.", fait = false, "Régler",
        ) else null,
    ),
    essaiActif = essai == EtatEssai.POSSIBLE || essai == EtatEssai.LANCE,
    texteEssai = when (essai) {
        EtatEssai.SANS_PRISE -> "Il faut une prise prévue aujourd'hui ou demain pour l'essayer."
        EtatEssai.ALARME_EN_COURS -> "Pas pendant la vraie alarme d'une prise en retard."
        EtatEssai.LANCE -> "L'alarme sonne dans 1 minute. Verrouille ton téléphone et attends."
        EtatEssai.POSSIBLE -> "Une vraie alarme dans 1 minute, sans rien noter ni décompter."
    },
)

private fun ligne(reglage: ReglageRappel, titre: String, explication: String, fait: Boolean, bouton: String) =
    LigneRappel(reglage, titre, explication, if (fait) "fait" else "à faire", fait, if (fait) "Ouvrir" else bouton)

private fun ligneSamsung(veille: VeilleSamsung) = LigneRappel(
    ReglageRappel.VEILLE_SAMSUNG,
    "Jamais en veille",
    if (veille == VeilleSamsung.A_VERIFIER) {
        "Une alarme est arrivée en retard. Vérifie que mediplanner est toujours dans la liste."
    } else {
        "Samsung endort les applis peu ouvertes. Ajoute mediplanner à la liste, puis coche."
    },
    etat = when (veille) {
        VeilleSamsung.A_FAIRE -> "à faire"
        VeilleSamsung.FAIT -> "fait"
        VeilleSamsung.A_VERIFIER -> "à vérifier"
    },
    fait = veille == VeilleSamsung.FAIT,
    bouton = "Ouvrir la liste",
    cochee = veille == VeilleSamsung.FAIT,
)
