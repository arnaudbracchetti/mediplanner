# Base médicaments construite depuis le jeu ANSM Open Data, sans source de repli

La base médicaments est construite à partir du seul jeu « ANSM Open Data » publié sur data.gouv.fr, alors qu'il porte encore la mention « travaux en cours, ne pas utiliser » (décembre 2026). C'est la source que l'ANSM et Info Médicament désignent pour remplacer la BDPM, dont la fermeture est annoncée sans date. Elle couvre les trois usages de la base, et elle apporte les synonymes de substances et des récipients structurés pour calculer les unités par boîte. Un import BDPM aurait été plus simple et plus stable aujourd'hui, mais il aurait fallu le réécrire dans quelques mois, à une date inconnue.

On ne prévoit pas de source de repli. Si le jeu disparaît, change d'identifiant ou casse son format, l'Action échoue, les téléphones gardent leur base, et on adapte le script à ce moment-là. Une base vieille de quelques semaines reste utilisable pendant ce temps.

Puisque le jeu bouge encore, le script :

- télécharge le zip complet par le lien stable `https://www.data.gouv.fr/api/1/datasets/r/<id>`, jamais par l'URL datée, que data.gouv.fr supprime à la publication suivante ;
- lit d'abord `datapackage.json` et s'arrête si sa `version` est celle de la dernière base publiée (rangée dans le fichier de description). Le critère de publication reste l'empreinte du contenu ;
- vérifie à chaque exécution les tables, les champs et les valeurs d'énumération qu'il lit, et échoue si l'un d'eux manque ou change, ou si une énumération gagne une valeur. Les tables et champs ajoutés ailleurs sont ignorés : le schéma s'enrichit presque à chaque publication.

Le jeu annonce deux licences : Licence Ouverte sur data.gouv.fr, ODbL dans son `datapackage.json`. On applique l'ODbL, qui couvre les deux cas. La base publiée est diffusée sous ODbL, et les notes de release comme les réglages de l'appli créditent la source : « Source : ANSM Open Data (data.gouv.fr), données du <date>, extrait transformé ».
