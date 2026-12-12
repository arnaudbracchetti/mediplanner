# Import en remplacement total, sans fusion

L'export (REG-3) produit un fichier JSON versionné, qui contient le numéro de version du format, la date et toutes les tables de la base utilisateur. L'import remplace toutes les données après confirmation : il ne fusionne jamais deux jeux de données. Avec un seul utilisateur, le besoin de fusion est quasi nul, alors que fusionner des stocks et des mouvements serait complexe et source d'incohérences.
