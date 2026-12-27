package app.mediplanner.rappels

import app.mediplanner.core.EtapeEscalade
import app.mediplanner.core.Prise
import app.mediplanner.core.RappelDePrise
import app.mediplanner.ui.heure

/**
 * Ce que dit la notification d'une prise : un [titre] et un [texte], assez courts pour se lire en entier sans la déplier.
 * Jamais le nom des médicaments : le détail est dans l'appli, qu'on ouvre en la touchant.
 */
data class TexteRappelPrise(val titre: String, val texte: String)

/** Le texte de l'alarme d'essai. */
internal val TEXTE_ALARME_ESSAI = TexteRappelPrise("Essai de l'alarme", "Rien n'est noté ni décompté")

/** Le texte d'un [rappel] à l'heure, en retard ou manqué. */
internal fun texteRappelPrise(rappel: RappelDePrise): TexteRappelPrise {
    val prise = rappel.prise
    val nom = "Prise ${prise.moment.duMoment}"
    val prevue = heure(prise.heurePrevue)
    val n = prise.prescriptions.size
    val medicaments = "$n médicament${if (n > 1) "s" else ""}"
    return when (rappel.etape) {
        EtapeEscalade.A_L_HEURE -> TexteRappelPrise("$nom, $prevue", "$medicaments à prendre")
        EtapeEscalade.RELANCE, EtapeEscalade.ALARME -> TexteRappelPrise("$nom en retard", "Prévue à $prevue · $medicaments")
        EtapeEscalade.MANQUEE -> TexteRappelPrise("$nom manquée", "Touche pour noter ce que tu as pris")
        EtapeEscalade.AVANT, EtapeEscalade.REPORTEE, EtapeEscalade.TERMINEE -> error("Aucun rappel à l'étape ${rappel.etape}")
    }
}

/** Le texte de la notification de l'alarme : celui de la relance pour une seule prise ; pour plusieurs, leur nombre et leurs moments. */
internal fun texteAlarme(prises: List<Prise>): TexteRappelPrise {
    prises.singleOrNull()?.let { return texteRappelPrise(RappelDePrise(it, EtapeEscalade.ALARME, sonore = true)) }
    val moments = prises.mapIndexed { i, p -> if (i == 0) p.moment.libelle else p.moment.libelle.lowercase() }
    return TexteRappelPrise("${prises.size} prises en retard", moments.dropLast(1).joinToString(", ") + " et " + moments.last())
}
