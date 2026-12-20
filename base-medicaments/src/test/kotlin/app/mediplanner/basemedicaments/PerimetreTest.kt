package app.mediplanner.basemedicaments

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** La base médicaments ne garde que ce qui peut encore être dans une armoire à pharmacie. */
class PerimetreTest {
    @TempDir
    lateinit var dossier: Path

    @Test
    fun `une présentation commercialisée, suspendue ou arrêtée depuis moins de 3 ans est retenue, les autres non`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf(
                "3400900000011", // Kardégic, commercialisée
                "3400900000021", // Triatec, commercialisée (sa boîte de 100 arrêtée en 2021 ne l'est pas)
                "3400900000031", // Ramipril Biogaran, arrêtée en 2024
                "3400900000051", // arrêtée le 2023-12-17 : 3 ans pile, statut abrogé sans effet
                "3400900000061", // Lévothyrox, suspendue
                "3400900000121", // Associé, commercialisée
                "3400900000201", "3400900000211", "3400900000221", "3400900000231", "3400900000241", // paracétamol 1 g
                "3400900000251", "3400900000261", // paracétamol et codéine
                "3400900000271", "3400900000281", "3400900000291", // aspirine, sirop, sans dosage
                "3400900000301", // Triatec d'importation, hors groupe
            ),
            colonne(base, "SELECT cip FROM presentation ORDER BY cip"),
        )
    }

    @Test
    fun `une spécialité entre si une présentation est retenue, et n'est commercialisée que si l'une d'elles l'est`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf(
                listOf("60000001", 1), // Kardégic
                listOf("60000002", 1), // Triatec : une boîte commercialisée, une arrêtée hors fenêtre
                listOf("60000003", 0), // Ramipril Biogaran, arrêté
                listOf("60000005", 0), // Ramipril limite, arrêté
                listOf("60000006", 0), // Lévothyrox, suspendu
                listOf("60000012", 1), // Associé
            ) + (20..30).map { listOf("600000$it", 1) }, // les cas des dénominations communes, commercialisés

            lire(base, "SELECT cis, commercialisee FROM specialite ORDER BY cis"),
        )
    }

    @Test
    fun `un groupe générique ne garde que ses spécialités retenues et disparaît s'il n'en a plus`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(
            listOf(listOf("374", "RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable.")),
            lire(base, "SELECT code_groupe, libelle FROM groupe_generique ORDER BY code_groupe"),
        )
        assertEquals(
            listOf(
                listOf("374", "60000002", "REFERENCE"),
                listOf("374", "60000003", "GENERIQUE"),
                listOf("374", "60000005", "SUBSTITUTION"),
            ),
            lire(base, "SELECT code_groupe, cis, role FROM specialite_groupe_generique ORDER BY code_groupe, cis"),
        )
    }

    @Test
    fun `une spécialité en complémentarité posologique n'est pas rattachée au groupe générique`() {
        val base = JeuDeTest.base(dossier)

        assertEquals(listOf("1"), colonne(base, "SELECT count(*) FROM specialite WHERE cis = '60000012'"))
        assertEquals(
            listOf("0"),
            colonne(base, "SELECT count(*) FROM specialite_groupe_generique WHERE cis = '60000012'"),
        )
    }
}
