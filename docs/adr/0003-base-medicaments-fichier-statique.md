# Base médicaments publiée en fichier statique sur GitHub Releases

Le jeu réduit issu de l'open data ANSM est construit par un script de ce dépôt, puis publié chaque mois par une GitHub Action sur GitHub Releases : un fichier SQLite compressé avec sa date de version et une empreinte de contrôle. L'appli le télécharge à la demande (REG-5). On respecte ainsi la contrainte "pas de serveur" sans rien héberger, et aucune donnée de santé ne quitte le téléphone : seul le référentiel public descend.

Le script de construction est écrit en Kotlin, dans un module JVM du même projet Gradle, pour que le schéma de la base médicaments soit défini une seule fois et partagé avec l'appli. Le dépôt est public (voir ADR 0008), ce qui permet à l'appli de télécharger le fichier sans jeton.
