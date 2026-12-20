package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Une base fausse ne sort pas de la construction : chaque garde-fou la refuse en disant ce qu'il a vu. */
class GardeFousTest {
    @TempDir
    lateinit var dossier: Path

    /** Le mini-jeu retient 17 spécialités, 17 présentations et 1 groupe. */
    private fun derniere(json: String): Path = dossier.resolve("derniere.json").also { it.writeText(json) }

    private fun volumes(specialites: Int, presentations: Int, groupes: Int) =
        """{"versionAnsm": "2026-12-07", "volumes": {"specialites": $specialites, "presentations": $presentations, "groupes": $groupes}}"""

    private fun echec(construction: Construction, gardeFou: GardeFou): String {
        val echec = assertIs<Construction.Echec>(construction)
        assertEquals(gardeFou, echec.gardeFou, echec.motif)
        assertEquals(emptyList(), dossier.resolve("sortie").listDirectoryEntries(), "rien n'est produit")
        return echec.motif
    }

    @Test
    fun `sans dernière description, un volume sous son plancher fait échouer la construction`() {
        val gardeFous = JeuDeTest.GARDE_FOUS.copy(planchers = Volumes(specialites = 17, presentations = 18, groupes = 1))

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = gardeFous), GardeFou.VOLUMES)

        assertEquals("Garde-fou volumes : présentations 17, sous le plancher de 18", motif)
    }

    @Test
    fun `une dernière description sans volumes fait appliquer les planchers`() {
        val gardeFous = JeuDeTest.GARDE_FOUS.copy(planchers = Volumes(specialites = 18, presentations = 17, groupes = 2))

        val motif = echec(
            JeuDeTest.construire(dossier, derniere = derniere("""{"versionAnsm": "2026-12-07"}"""), gardeFous = gardeFous),
            GardeFou.VOLUMES,
        )

        assertEquals("Garde-fou volumes : spécialités 17, sous le plancher de 18 ; groupes 1, sous le plancher de 2", motif)
    }

    @Test
    fun `une baisse de plus de 10 pour cent par rapport à la dernière publication fait échouer la construction`() {
        val motif = echec(JeuDeTest.construire(dossier, derniere = derniere(volumes(17, 19, 1))), GardeFou.VOLUMES)

        assertEquals("Garde-fou volumes : présentations 17 contre 19 à la dernière publication, baisse de 11 % (au plus 10 %)", motif)
    }

    @Test
    fun `une baisse qui ne dépasse pas le seuil passe, et les planchers ne s'appliquent plus`() {
        val gardeFous = JeuDeTest.GARDE_FOUS.copy(baisseMaximale = 0.25, planchers = Volumes(100, 100, 100))

        val construction = JeuDeTest.construire(dossier, derniere = derniere(volumes(21, 18, 1)), gardeFous = gardeFous)

        assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif)
    }

    private fun avecTemoin(temoin: Temoin) = JeuDeTest.GARDE_FOUS.copy(temoins = JeuDeTest.TEMOINS + temoin)

    @Test
    fun `un témoin absent de la base fait échouer la construction`() {
        val absent = Temoin("Triatec 5 mg en 100", cip13 = "3400900000022", cis = "60000002", unites = 100, groupe = "374", princeps = true)

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = avecTemoin(absent)), GardeFou.TEMOINS)

        assertEquals("Garde-fou témoins : Triatec 5 mg en 100 (CIP13 3400900000022) absent de la base", motif)
    }

    @Test
    fun `un témoin aux unités fausses fait échouer la construction`() {
        val faux = JeuDeTest.TEMOINS[0].copy(unites = 28)

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = avecTemoin(faux)), GardeFou.TEMOINS)

        assertEquals("Garde-fou témoins : Kardégic 75 mg (CIP13 3400900000011) : unités 30 au lieu de 28", motif)
    }

    @Test
    fun `un témoin qui a changé de spécialité, de groupe, de rôle ou de commercialisation fait échouer la construction`() {
        val faux = Temoin(
            "Ramipril Biogaran 5 mg", cip13 = "3400900000031", cis = "60000099", unites = null,
            commercialisee = true, groupe = "375", princeps = true,
        )

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = avecTemoin(faux)), GardeFou.TEMOINS)

        assertEquals(
            "Garde-fou témoins : Ramipril Biogaran 5 mg (CIP13 3400900000031) : CIS 60000003 au lieu de 60000099, " +
                "unités 30 au lieu de aucune, commercialisée non au lieu de oui, groupe 374 au lieu de 375, princeps non au lieu de oui",
            motif,
        )
    }

    @Test
    fun `un témoin sans groupe qui en a un fait échouer la construction`() {
        val faux = JeuDeTest.TEMOINS[1].copy(groupe = null, princeps = false)

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = avecTemoin(faux)), GardeFou.TEMOINS)

        assertEquals("Garde-fou témoins : Triatec 5 mg (CIP13 3400900000021) : groupe 374 au lieu de aucun", motif)
    }

    @Test
    fun `un témoin qui change de dénomination commune ou la perd fait échouer la construction`() {
        val autre = JeuDeTest.TEMOINS[0].copy(denominationCommune = "acetylsalicylique acide 100 mg / sachet")
        val perdue = JeuDeTest.TEMOINS[1].copy(denominationCommune = "ramipril 5 mg / comprime")

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = JeuDeTest.GARDE_FOUS.copy(temoins = listOf(autre, perdue))), GardeFou.TEMOINS)

        assertEquals(
            "Garde-fou témoins : Kardégic 75 mg (CIP13 3400900000011) : dénomination commune acetylsalicylique acide 75 mg / sachet " +
                "au lieu de acetylsalicylique acide 100 mg / sachet ; " +
                "Triatec 5 mg (CIP13 3400900000021) : dénomination commune aucune au lieu de ramipril 5 mg / comprime",
            motif,
        )
    }

    @Test
    fun `trop de spécialités hors groupe écartées pour un dosage illisible font échouer la construction`() {
        // Le mini-jeu en compte 2 sur 12 : 60000028 (dosé pour 100 ml) et 60000029 (sans dosage).
        val gardeFous = JeuDeTest.GARDE_FOUS.copy(dosagesIllisiblesMaximum = 0.15)

        val motif = echec(JeuDeTest.construire(dossier, gardeFous = gardeFous), GardeFou.DOSAGES)

        assertEquals(
            "Garde-fou dosages : 2 spécialités hors groupe sur 12 écartées des dénominations communes pour un dosage illisible, " +
                "soit 17 % (au plus 15 %) : 60000028, 60000029",
            motif,
        )
    }

    @Test
    fun `une part de dosages illisibles sous le seuil passe`() {
        val construction = JeuDeTest.construire(dossier, gardeFous = JeuDeTest.GARDE_FOUS.copy(dosagesIllisiblesMaximum = 0.17))

        assertIs<Construction.Reussie>(construction, (construction as? Construction.Echec)?.motif)
    }
}
