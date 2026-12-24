package app.mediplanner.ui.theme

import androidx.compose.ui.graphics.Color

/** Palette de DESIGN.md. Une couleur = un rôle, partout. Pas de gris : on atténue l'encre. */
object Couleurs {
    /** Traits, texte, ombres. */
    val Encre = Color(0xFF16140F)
    /** Fond neutre chaud : barre de navigation, frise, feuilles. */
    val Papier = Color(0xFFFFF8EA)
    /** Cartes de contenu, cases, tuiles, disque de la pastille. */
    val Blanc = Color(0xFFFFFFFF)
    /** Fond de l'écran Aujourd'hui. */
    val JaunePastille = Color(0xFFFFC93C)
    /** Choisi ou actif : onglet actif, bouton principal. */
    val Citron = Color(0xFFDFF34A)
    /** Information neutre, sélection secondaire. */
    val Pervenche = Color(0xFF8C95E3)
    /** Attention : stock bas, prise partielle. */
    val Orange = Color(0xFFFF8A3D)
    /** Maintenant ou en retard. */
    val Corail = Color(0xFFFF6B5B)
    /** Rappels administratifs (ordonnance). */
    val Rose = Color(0xFFFFA6C9)
    /** Pris, fait, tout va bien. */
    val Menthe = Color(0xFF7FE0C2)
    /** Seulement le trait à main levée qui barre un médicament non pris. */
    val Rouge = Color(0xFFE5322D)
    /** Le lien « Annuler la prise » : le même rouge, assombri pour rester lisible en texte. */
    val RougeTexte = Color(0xFFB3261E)
}
