package app.mediplanner.ui.reglages

import app.mediplanner.core.FiabiliteRappels
import app.mediplanner.core.ReglagesTelephone

/** Un réglage du téléphone dont dépendent les rappels, dans l'ordre de la section. */
enum class ReglageRappel { NOTIFICATIONS, BATTERIE, VEILLE_SAMSUNG, PLEIN_ECRAN, VOLUME }

/**
 * Une ligne de la liste de contrôle : son [etat] en mots (« fait », « à faire », « à vérifier »), [fait] pour sa couleur, et
 * le [bouton] qui ouvre le dialogue ou l'écran d'Android. [aConfirmer] : l'appli ne peut pas lire ce réglage, l'utilisateur
 * dit lui-même « C'est vérifié ».
 */
data class LigneRappel(
    val reglage: ReglageRappel,
    val titre: String,
    val explication: String,
    val etat: String,
    val fait: Boolean,
    val bouton: String,
    val aConfirmer: Boolean = false,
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
 * La section « Rappels » d'après le [telephone], l'alarme en retard encore à vérifier ([retardAVerifier]) et l'état
 * de l'[essai]. Rien ne demande d'ajouter l'appli aux « Applis jamais en veille » de Samsung : une appli en batterie sans
 * restriction n'y figure pas.
 */
fun sectionRappels(telephone: ReglagesTelephone, retardAVerifier: Boolean, essai: EtatEssai): SectionRappels = SectionRappels(
    lignes = listOfNotNull(
        ligne(
            ReglageRappel.NOTIFICATIONS, "Notifications", "Pour les prises, et aussi le stock bas.",
            telephone.notifications, "Autoriser",
        ),
        ligne(
            ReglageRappel.BATTERIE, "Batterie sans restriction", "Pour sonner à l'heure, même en veille.",
            telephone.batterieSansRestriction, "Autoriser",
        ),
        if (telephone.samsung && retardAVerifier) LIGNE_APPLIS_EN_VEILLE else null,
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

private val LIGNE_APPLIS_EN_VEILLE = LigneRappel(
    ReglageRappel.VEILLE_SAMSUNG,
    "Applis en veille",
    "Une alarme est arrivée en retard. Si mediplanner est dans la liste, retire-le.",
    etat = "à vérifier",
    fait = false,
    bouton = "Ouvrir la liste",
    aConfirmer = true,
)
