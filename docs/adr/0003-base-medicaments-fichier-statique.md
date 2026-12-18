# Base médicaments publiée en fichier statique sur GitHub Releases

Le jeu réduit issu des données publiques de l'ANSM (source retenue : ADR 0016) est construit par un script de ce dépôt, puis publié par une GitHub Action sur GitHub Releases : un fichier SQLite compressé avec sa date de version et une empreinte de contrôle. L'Action tourne chaque semaine et ne publie que si le contenu a changé. On respecte ainsi la contrainte "pas de serveur" sans rien héberger, et aucune donnée de santé ne quitte le téléphone : seul le référentiel public descend.

Une copie de la base est incluse dans l'APK, pour que l'autocomplétion et le scan marchent dès l'installation, sans réseau. L'appli la rafraîchit ensuite en arrière-plan (REG-5). Ce téléchargement est le seul usage du réseau par l'appli.

La base porte un numéro de version de schéma, repris dans le nom du fichier publié. L'appli ne télécharge que le fichier de son numéro de schéma : une appli trop ancienne garde sa base jusqu'à sa propre mise à jour. Seul le schéma courant est publié.

Chaque publication est une release datée (tag `base-v<schéma>-AAAAMMJJ-HHMM`), marquée « latest », qui porte la base compressée et un petit fichier de description JSON (identifiant de publication, date des données, empreinte). L'appli lit `releases/latest/download/medicaments-v<schéma>.json` et ne télécharge la base que si l'identifiant a changé. Cette URL est figée dans les applis installées : toute autre release du dépôt, un APK par exemple, doit être publiée sans être marquée « latest » (`make_latest=false` par l'API, `gh release create --latest=false`, ou « Set as the latest release » décoché dans l'interface), sinon les applis ne trouvent plus leur base. La règle est rappelée en tête du workflow `.github/workflows/base-medicaments.yml`, qui publie la base.

Le script de construction est écrit en Kotlin, dans un module JVM du même projet Gradle, pour que le schéma de la base médicaments et la normalisation des colonnes de recherche soient définis une seule fois et partagés avec l'appli. Le dépôt est public (voir ADR 0008), ce qui permet à l'appli de télécharger le fichier sans jeton.
