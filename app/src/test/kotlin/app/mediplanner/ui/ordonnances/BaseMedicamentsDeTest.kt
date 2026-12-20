package app.mediplanner.ui.ordonnances

import app.mediplanner.core.BaseMedicaments
import app.mediplanner.core.DenominationCommune
import app.mediplanner.core.GroupeGenerique
import app.mediplanner.core.MembreGroupe
import app.mediplanner.core.Presentation
import app.mediplanner.core.Specialite

/**
 * Base médicaments minimale pour les tests des parcours d'ordonnance : elle ne connaît que le groupe générique
 * de quelques spécialités ([groupes] : CIS vers code du groupe), ce qui suffit à reconnaître un doublon.
 */
class BaseMedicamentsDeTest(private val groupes: Map<String, String> = emptyMap()) : BaseMedicaments {
    override fun groupesParSubstance(texte: String) = emptyList<GroupeGenerique>()
    override fun specialitesParNom(texte: String) = emptyList<Specialite>()
    override fun specialitesHorsGroupeParSubstance(texte: String) = emptyList<Specialite>()
    override fun specialite(cis: String): Specialite? = null
    override fun groupe(code: String): GroupeGenerique? = null
    override fun presentation(cip13: String): Presentation? = null
    override fun presentations(cis: String) = emptyList<Presentation>()
    override fun groupeDeLaSpecialite(cis: String): GroupeGenerique? = groupes[cis]?.let { GroupeGenerique(it, "") }
    override fun membres(codeGroupe: String) = emptyList<MembreGroupe>()
    override fun substances(cis: String) = emptyList<String>()
    override fun denominationsCommunesParSubstance(texte: String) = emptyList<DenominationCommune>()
    override fun denominationCommune(cle: String): DenominationCommune? = null
    override fun specialitesDeLaDenominationCommune(cle: String) = emptyList<Specialite>()
    override fun denominationCommuneDeLaSpecialite(cis: String): DenominationCommune? = null
    override fun synonymes(cis: String): List<String> = emptyList()
    override fun groupesParSynonyme(texte: String): List<GroupeGenerique> = emptyList()
    override fun denominationsCommunesParSynonyme(texte: String): List<DenominationCommune> = emptyList()
}

/** Une base sans groupe : les doublons ne se reconnaissent qu'au même rattachement ou au même libellé. */
val SANS_GROUPE = BaseMedicamentsDeTest()

/** « Ajouter la ligne », le doublon cherché dans [base] comme le fait le ViewModel. */
fun <P : ParcoursLigne<P>> P.ajouterLigne(base: BaseMedicaments = SANS_GROUPE): P = ajouterLigne(doublonDeLaLigne(base))

/** « L'ajouter comme nouvelle », le doublon cherché dans [base] comme le fait le ViewModel. */
fun SaisieOrdonnance.ajouterNouvelleLigne(base: BaseMedicaments = SANS_GROUPE) = ajouterNouvelleLigne(doublonDeLaLigne(base))

/** « L'ajouter comme nouvelle », le doublon cherché dans [base] comme le fait le ViewModel. */
fun ModificationOrdonnance.ajouterNouvelleLigne(base: BaseMedicaments = SANS_GROUPE) = ajouterNouvelleLigne(doublonDeLaLigne(base))
