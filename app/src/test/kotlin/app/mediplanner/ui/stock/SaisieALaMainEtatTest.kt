package app.mediplanner.ui.stock

import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val TRIATEC = Specialite("60001", "TRIATEC 5 mg, comprimé sécable")
private val BIOGARAN = Specialite("60003", "RAMIPRIL BIOGARAN 5 mg, comprimé sécable")

class SaisieALaMainEtatTest {
    @Test
    fun `la recherche propose les spécialités par leur nom et leur forme, et laisse saisir un produit hors base`() {
        val etat = saisieALaMain(SaisieOuverte(texte = "ramip", resultats = listOf(TRIATEC, BIOGARAN), cherche = "ramip"))

        assertEquals("Saisir à la main", etat.titre)
        assertEquals("ramip", etat.recherche)
        assertEquals(
            listOf(OptionSaisie("60001", "Triatec 5 mg", "comprimé sécable"), OptionSaisie("60003", "Ramipril biogaran 5 mg", "comprimé sécable")),
            etat.options,
        )
        assertEquals(null, etat.vide)
        assertEquals("Il n'est pas dans la base", etat.horsBaseLien)
        assertEquals(null, etat.voirPlus)
        assertEquals(null, etat.horsBase)
    }

    @Test
    fun `tant que la liste n'est pas complète, « Voir plus » remplace « Il n'est pas dans la base »`() {
        val etat = saisieALaMain(SaisieOuverte(texte = "ramip", resultats = listOf(TRIATEC, BIOGARAN), cherche = "ramip", encore = true))

        assertEquals("Voir plus", etat.voirPlus)
        assertEquals(null, etat.horsBaseLien)
    }

    @Test
    fun `une recherche sans résultat le dit, seulement une fois la recherche faite`() {
        assertEquals(
            "Aucun médicament de ce nom dans la base.",
            saisieALaMain(SaisieOuverte(texte = "zzz", cherche = "zzz")).vide,
        )
        assertEquals(null, saisieALaMain(SaisieOuverte(texte = "zzz", cherche = "zz")).vide)
        assertEquals(null, saisieALaMain(SaisieOuverte(texte = "z", cherche = "z")).vide)
    }

    @Test
    fun `une spécialité choisie propose ses conditionnements, avec les unités par boîte quand la base les connaît`() {
        val etat = saisieALaMain(
            SaisieOuverte(
                texte = "triatec",
                specialite = TRIATEC,
                conditionnements = listOf(
                    Presentation("3400930000014", "60001", "plaquette(s) PVC aluminium de 30 comprimé(s)", 30),
                    Presentation("3400930000021", "60001", "flacon(s) de 100 comprimé(s)", null),
                ),
            ),
        )

        assertEquals("Triatec 5 mg", etat.titre)
        assertEquals("Choisis le conditionnement de ta boîte.", etat.consigne)
        assertEquals(null, etat.recherche)
        assertEquals(
            listOf(
                OptionSaisie("3400930000014", "plaquette(s) PVC aluminium de 30 comprimé(s)", "30 par boîte"),
                OptionSaisie("3400930000021", "flacon(s) de 100 comprimé(s)", "unités à compter"),
            ),
            etat.options,
        )
    }

    @Test
    fun `hors base, le nom et les unités sont demandés avant « Ajouter »`() {
        val vide = saisieALaMain(SaisieOuverte(horsBase = HorsBaseTape()))
        val rempli = saisieALaMain(SaisieOuverte(horsBase = HorsBaseTape("Arnica 9 CH", "80")))

        assertEquals("Hors de la base", vide.titre)
        assertEquals(emptyList(), vide.options)
        assertEquals(null, vide.horsBaseLien)
        assertEquals(FormulaireHorsBase("", "", "Ajouter", permis = false), vide.horsBase)
        assertFalse(saisieALaMain(SaisieOuverte(horsBase = HorsBaseTape("Arnica 9 CH", ""))).horsBase!!.permis)
        assertFalse(saisieALaMain(SaisieOuverte(horsBase = HorsBaseTape(" ", "80"))).horsBase!!.permis)
        assertTrue(rempli.horsBase!!.permis)
    }

    @Test
    fun `le mot « ligne » n'apparaît jamais`() {
        val etats = listOf(
            saisieALaMain(SaisieOuverte(texte = "zzz", cherche = "zzz")),
            saisieALaMain(SaisieOuverte(specialite = TRIATEC)),
            saisieALaMain(SaisieOuverte(horsBase = HorsBaseTape())),
        )
        val textes = etats.flatMap { listOfNotNull(it.titre, it.consigne, it.vide, it.horsBaseLien, it.horsBase?.bouton) }
        assertTrue(textes.none { "ligne" in it.lowercase() })
    }
}
