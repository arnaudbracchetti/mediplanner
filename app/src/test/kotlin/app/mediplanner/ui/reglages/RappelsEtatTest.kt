package app.mediplanner.ui.reglages

import app.mediplanner.core.ReglagesTelephone
import app.mediplanner.core.VeilleSamsung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Un Samsung neuf : rien n'est accordé, le plein écran l'est d'office. */
internal val SAMSUNG_NEUF = ReglagesTelephone(
    notifications = false, batterieSansRestriction = false, samsung = true, pleinEcran = true, volumeAlarmesNul = false,
)
internal val SAMSUNG_REGLE = SAMSUNG_NEUF.copy(notifications = true, batterieSansRestriction = true)

class RappelsEtatTest {
    private fun section(telephone: ReglagesTelephone, veille: VeilleSamsung = VeilleSamsung.A_FAIRE, essai: EtatEssai = EtatEssai.POSSIBLE) =
        sectionRappels(telephone, veille, essai)

    private fun SectionRappels.etats() = lignes.map { it.titre to it.etat }

    @Test
    fun `sur un Samsung neuf, trois lignes à faire, dans l'ordre`() {
        assertEquals(
            listOf("Notifications" to "à faire", "Batterie sans restriction" to "à faire", "Jamais en veille" to "à faire"),
            section(SAMSUNG_NEUF).etats(),
        )
    }

    @Test
    fun `une ligne réglée reste, avec son état`() {
        assertEquals(
            listOf("Notifications" to "fait", "Batterie sans restriction" to "fait", "Jamais en veille" to "fait"),
            section(SAMSUNG_REGLE, VeilleSamsung.FAIT).etats(),
        )
    }

    @Test
    fun `la veille est une ligne de Samsung seulement`() {
        assertEquals(listOf(ReglageRappel.NOTIFICATIONS, ReglageRappel.BATTERIE), section(SAMSUNG_NEUF.copy(samsung = false)).lignes.map { it.reglage })
    }

    @Test
    fun `le plein écran coupé et le volume à zéro n'ont une ligne que dans ce cas, à la fin`() {
        val lignes = section(SAMSUNG_REGLE.copy(pleinEcran = false, volumeAlarmesNul = true), VeilleSamsung.FAIT).lignes

        assertEquals(listOf("Plein écran" to "à faire", "Volume des alarmes" to "à faire"), lignes.drop(3).map { it.titre to it.etat })
    }

    @Test
    fun `seule la ligne Samsung se coche à la main, et elle dit pourquoi la vérifier`() {
        val aFaire = section(SAMSUNG_REGLE, VeilleSamsung.A_FAIRE)
        assertEquals(listOf(null, null, false), aFaire.lignes.map { it.cochee })
        assertEquals(true, section(SAMSUNG_REGLE, VeilleSamsung.FAIT).lignes.last().cochee)

        val aVerifier = section(SAMSUNG_REGLE, VeilleSamsung.A_VERIFIER).lignes.last()
        assertEquals("à vérifier", aVerifier.etat)
        assertEquals(false, aVerifier.cochee)
        assertEquals("Une alarme est arrivée en retard. Vérifie que mediplanner est toujours dans la liste.", aVerifier.explication)
    }

    @Test
    fun `l'essai lancé invite à verrouiller le téléphone`() {
        assertTrue(section(SAMSUNG_NEUF).essaiActif)
        assertEquals("Une vraie alarme dans 1 minute, sans rien noter ni décompter.", section(SAMSUNG_NEUF).texteEssai)
        assertEquals("L'alarme sonne dans 1 minute. Verrouille ton téléphone et attends.", section(SAMSUNG_NEUF, essai = EtatEssai.LANCE).texteEssai)
    }

    @Test
    fun `sans aucune prise, il n'y a rien à montrer à l'essai`() {
        val s = section(SAMSUNG_NEUF, essai = EtatEssai.SANS_PRISE)
        assertFalse(s.essaiActif)
        assertEquals("Il faut une prise prévue aujourd'hui ou demain pour l'essayer.", s.texteEssai)
    }
}
