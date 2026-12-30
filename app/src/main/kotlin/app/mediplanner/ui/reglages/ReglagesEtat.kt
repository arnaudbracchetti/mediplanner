package app.mediplanner.ui.reglages

import app.mediplanner.core.SchemaBaseMedicaments
import app.mediplanner.core.SeuilCouverture
import app.mediplanner.core.HorizonPharmacie
import app.mediplanner.donnees.EtatBaseMedicaments
import app.mediplanner.donnees.ResultatMiseAJour
import app.mediplanner.ui.dateLongue
import app.mediplanner.ui.jours

/** Tout ce que l'écran Réglages affiche, déjà mis en mots. Une section par réglage. */
data class ReglagesEtat(
    val stock: SectionStock,
    val baseMedicaments: SectionBaseMedicaments,
)

/**
 * La section « Stock » : le [seuil] de couverture (« 7 jours »), ce qu'il déclenche, et les boutons − et + permis ; puis
 * l'[horizon] de la liste pharmacie (« 30 jours »), de même ; puis l'interrupteur des [rappels] de stock bas et ce qu'il fait ;
 * enfin l'interrupteur du [bip] au scan des boîtes.
 */
data class SectionStock(
    val seuil: String,
    val explication: String,
    val moinsActif: Boolean,
    val plusActif: Boolean,
    val horizon: String,
    val explicationHorizon: String,
    val moinsHorizonActif: Boolean,
    val plusHorizonActif: Boolean,
    val rappels: Boolean,
    val explicationRappels: String,
    val bip: Boolean = false,
    val explicationBip: String = "",
)

/**
 * La section « Base médicaments » : date des données de la base installée, d'où elles viennent et sous quelle licence,
 * dernière vérification réussie, bouton « Mettre à jour maintenant » et ce qu'a donné son dernier appui.
 */
data class SectionBaseMedicaments(
    val donnees: String,
    val credit: String,
    val licence: String,
    val derniereVerification: String,
    /** Mention durable tant que l'appli est notée trop ancienne (jusqu'à une vérification réussie) ; null sinon. */
    val appliTropAncienne: String?,
    val bouton: String,
    val boutonActif: Boolean,
    /** Ce qu'a donné le dernier appui sur le bouton ; null avant tout appui et pendant la vérification. */
    val message: String?,
)

/** Licence des données de la source, appliquée à la base (ADR 0016). */
private const val LICENCE = "Licence : Open Database License (ODbL)"

/**
 * L'état de l'écran Réglages, depuis le [seuil] de couverture, l'[horizon] de la liste pharmacie et les [rappels] de stock bas réglés et l'état [base] de la base installée et de sa mise à
 * jour, conservés entre deux lancements. [enCours] : une vérification lancée par le bouton tourne. [resultat] : ce qu'a donné le dernier appui
 * sur le bouton depuis l'ouverture de l'écran.
 */
fun reglagesEtat(
    base: EtatBaseMedicaments,
    enCours: Boolean = false,
    resultat: ResultatMiseAJour? = null,
    seuil: SeuilCouverture = SeuilCouverture.PAR_DEFAUT,
    horizon: HorizonPharmacie = HorizonPharmacie.PAR_DEFAUT,
    rappels: Boolean = true,
    bip: Boolean = false,
): ReglagesEtat {
    val publication = base.publication
    val (donnees, credit) = if (publication == null) {
        "Date des données inconnue" to "Source : ${SchemaBaseMedicaments.SOURCE}"
    } else {
        val date = dateLongue(publication.dateDonnees)
        "Données du $date" to "Source : ${avecDate(publication.source, "données du $date")}"
    }
    val jours = jours(seuil.jours)
    return ReglagesEtat(
        SectionStock(
            seuil = jours,
            explication = "Une prescription passe en stock bas quand il lui reste moins de $jours de traitement.",
            moinsActif = seuil.jours > SeuilCouverture.BORNES.first,
            plusActif = seuil.jours < SeuilCouverture.BORNES.last,
            horizon = jours(horizon.jours),
            explicationHorizon = "La liste pharmacie demande de quoi tenir ${jours(horizon.jours)}.",
            moinsHorizonActif = horizon.jours > HorizonPharmacie.BORNES.first,
            plusHorizonActif = horizon.jours < HorizonPharmacie.BORNES.last,
            rappels = rappels,
            explicationRappels = if (rappels) {
                "Le matin, une notification liste les prescriptions en stock bas, puis tous les deux jours tant qu'elles y restent."
            } else {
                "Aucune notification : l'onglet Stock signale toujours les prescriptions en stock bas."
            },
            bip = bip,
            explicationBip = if (bip) {
                "Un bip, en plus de la vibration, à chaque boîte prise en compte au scan."
            } else {
                "Seule la vibration signale chaque boîte prise en compte au scan."
            },
        ),
        SectionBaseMedicaments(
            donnees = donnees,
            credit = credit,
            licence = LICENCE,
            derniereVerification = "Dernière vérification : " + (base.derniereVerification?.let { dateLongue(it.date) } ?: "aucune"),
            appliTropAncienne = if (base.appliTropAncienne) {
                "Mettez l'appli à jour pour recevoir les nouvelles bases médicaments."
            } else {
                null
            },
            bouton = if (enCours) "Vérification en cours…" else "Mettre à jour maintenant",
            boutonActif = !enCours,
            message = if (enCours) null else resultat?.let(::message),
        ),
    )
}

/** Le message d'un appui sur « Mettre à jour maintenant » ; l'appli trop ancienne a sa mention durable à la place. */
private fun message(resultat: ResultatMiseAJour): String? = when (resultat) {
    ResultatMiseAJour.AJour -> "La base est à jour."
    is ResultatMiseAJour.MiseAJour -> "Base mise à jour : données du ${dateLongue(resultat.dateDonnees)}."
    ResultatMiseAJour.PasDeReseau -> "Pas de connexion."
    ResultatMiseAJour.EchecTelechargement -> "Le téléchargement a échoué, réessayez plus tard."
    ResultatMiseAJour.FichierRejete -> "Le fichier reçu est abîmé, votre base est conservée."
    ResultatMiseAJour.AppliTropAncienne -> null
}

/** Glisse [date] avant la dernière précision de [source] (« ANSM …, extrait transformé »), à défaut à la fin. */
private fun avecDate(source: String, date: String): String {
    val virgule = source.lastIndexOf(", ")
    return if (virgule < 0) "$source, $date" else "${source.substring(0, virgule)}, $date${source.substring(virgule)}"
}
