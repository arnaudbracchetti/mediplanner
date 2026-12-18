package app.mediplanner.ui.reglages

import app.mediplanner.core.SchemaBaseMedicaments
import app.mediplanner.donnees.EtatBaseMedicaments
import app.mediplanner.donnees.ResultatMiseAJour
import app.mediplanner.ui.dateLongue

/** Tout ce que l'écran Réglages affiche, déjà mis en mots. Une section par réglage. */
data class ReglagesEtat(
    val baseMedicaments: SectionBaseMedicaments,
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
 * L'état de l'écran Réglages, depuis l'état [base] de la base installée et de sa mise à jour, conservé entre deux
 * lancements. [enCours] : une vérification lancée par le bouton tourne. [resultat] : ce qu'a donné le dernier appui
 * sur le bouton depuis l'ouverture de l'écran.
 */
fun reglagesEtat(base: EtatBaseMedicaments, enCours: Boolean = false, resultat: ResultatMiseAJour? = null): ReglagesEtat {
    val publication = base.publication
    val (donnees, credit) = if (publication == null) {
        "Date des données inconnue" to "Source : ${SchemaBaseMedicaments.SOURCE}"
    } else {
        val date = dateLongue(publication.dateDonnees)
        "Données du $date" to "Source : ${avecDate(publication.source, "données du $date")}"
    }
    return ReglagesEtat(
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
