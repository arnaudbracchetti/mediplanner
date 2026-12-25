package app.mediplanner.rappels

import app.mediplanner.core.EtapeEscalade
import app.mediplanner.core.LigneOrdonnance
import app.mediplanner.core.PrescriptionDePrise
import app.mediplanner.core.Prise
import app.mediplanner.core.RappelDePrise
import app.mediplanner.core.UniteLigne
import app.mediplanner.core.escalade
import app.mediplanner.ui.accueil.ProduitDecompte
import app.mediplanner.ui.accueil.doseASortir
import app.mediplanner.ui.heure

/** Ce que dit la notification d'une prise : un [titre] et ses [lignes]. */
data class TexteRappelPrise(val titre: String, val lignes: List<String>)

/**
 * Le texte d'un [rappel] à l'heure, en retard ou manqué. [lignes] : les lignes d'ordonnance, pour relire les libellés ;
 * [produit] : ce que la prise sortirait des boîtes pour chacune.
 */
internal fun texteRappelPrise(rappel: RappelDePrise, lignes: List<LigneOrdonnance>, produit: (LigneOrdonnance) -> ProduitDecompte?): TexteRappelPrise {
    val prise = rappel.prise
    val nom = "Prise ${prise.moment.duMoment}"
    val prevue = heure(prise.heurePrevue)
    val medicaments = { prise.prescriptions.map { p -> medicament(p, lignes.firstOrNull { it.id == p.ligne }, produit) } }
    return when (rappel.etape) {
        EtapeEscalade.A_L_HEURE -> TexteRappelPrise("$nom, $prevue", medicaments())
        EtapeEscalade.RELANCE, EtapeEscalade.ALARME -> TexteRappelPrise("$nom en retard", listOf("Prévue à $prevue") + medicaments())
        EtapeEscalade.MANQUEE -> TexteRappelPrise("$nom manquée", listOf("Prévue à $prevue. Touche pour noter ce que tu as pris."))
        EtapeEscalade.AVANT, EtapeEscalade.REPORTEE, EtapeEscalade.TERMINEE -> error("Aucun rappel à l'étape ${rappel.etape}")
    }
}

/**
 * Le texte de la notification de l'alarme : celui de la relance pour une seule prise ; pour plusieurs, leur nombre et une
 * ligne par prise.
 */
internal fun texteAlarme(prises: List<Prise>, lignes: List<LigneOrdonnance>, produit: (Prise, LigneOrdonnance) -> ProduitDecompte?): TexteRappelPrise {
    prises.singleOrNull()?.let { seule -> return texteRappelPrise(RappelDePrise(seule, EtapeEscalade.ALARME, sonore = true), lignes) { produit(seule, it) } }
    return TexteRappelPrise(
        "${prises.size} prises en retard",
        prises.map { prise ->
            val medicaments = prise.prescriptions.map { p -> medicament(p, lignes.firstOrNull { it.id == p.ligne }) { produit(prise, it) } }
            "${prise.moment.libelle} ${heure(prise.heurePrevue)} : ${medicaments.joinToString(", ")}"
        },
    )
}

/** « 1 comprimé · Ramipril 5 mg », ou « ½ comprimé de Ramipril 10 mg » quand la boîte est d'un autre dosage. */
private fun medicament(p: PrescriptionDePrise, ligne: LigneOrdonnance?, produit: (LigneOrdonnance) -> ProduitDecompte?): String {
    val aSortir = doseASortir(p.dose, ligne?.unite ?: UniteLigne.AUTRE, ligne?.let(produit))
    return if (aSortir.autreDosage) aSortir.texte else "${aSortir.texte} · ${ligne?.libelle.orEmpty()}"
}

/**
 * Après « Reporter » : « Midi 12h30 : reporté, le rappel revient à 12h45 », ou « l'alarme revient » à l'étape alarme. Quand le report va jusqu'au passage en manquée,
 * aucun rappel ne revient : le texte le dit.
 */
internal fun texteReport(prise: Prise): String {
    val fin = requireNotNull(prise.reporteeJusqua) { "La prise n'est pas reportée" }
    val suite = when (prise.escalade(fin).etape) {
        EtapeEscalade.MANQUEE -> "plus de rappel, prise manquée à"
        EtapeEscalade.ALARME -> "l'alarme revient à"
        else -> "le rappel revient à"
    }
    return "${prise.moment.libelle} ${heure(prise.heurePrevue)} : reporté, $suite ${heure(fin.time)}"
}
