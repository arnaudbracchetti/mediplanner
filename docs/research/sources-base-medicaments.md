# Sources publiques pour la base médicaments (décembre 2026)

Recherche pour l'issue #27. Question : quelles sources publiques permettent de construire la base médicaments embarquée (autocomplétion par nom ou substance, reconnaissance d'une boîte par CIP13, substituables du groupe générique), et dans quel état sont-elles en décembre 2026 ? La base sera construite chaque semaine par un script Kotlin dans une GitHub Action, sans authentification.

Vérifications faites le 16/12/2026 : métadonnées et historique du jeu ANSM via l'API data.gouv.fr, téléchargement du datapackage ANSM (version `2026-12-14`) et des fichiers BDPM, lecture du guide de migration d'Info Médicament. Les chiffres viennent de ces fichiers et bougeront d'une version à l'autre.

Point de départ : la recherche de l'issue #2 (`docs/research/ansm-identification-medicament.md` sur la branche `research/ansm-identification-medicament`, données du 02/12/2026 et du 13/12/2026).

## En bref

- **Trois sources, mais une seule d'avenir.** Info Médicament ne publie pas de référentiel à lui : son guide de migration renvoie vers le jeu "ANSM Open Data" sur data.gouv.fr (et vers la HAS pour SMR/ASMR). Le seul jeu propre à Info Médicament sur data.gouv.fr contient les RCP et notices en HTML, inutiles ici.
- **BDPM : toujours en ligne, fermeture annoncée sans date.** Les fichiers texte se téléchargent sans authentification (dernière mise à jour 30/11/2026, présentations le 16/12/2026). Info Médicament écrit que la fermeture de la BDPM est "prévue dans les prochains mois" et qu'"une date de fermeture précise sera ajoutée lorsqu'elle sera confirmée". Sa page d'accueil dit : "En janvier 2027, Info Médicament devient le site officiel de référence sur les médicaments."
- **ANSM Open Data : toujours marqué "travaux en cours, ne pas utiliser"**, licence toujours incohérente (Licence Ouverte sur data.gouv.fr, ODbL dans `datapackage.json`). Mais c'est la source officiellement désignée pour remplacer la BDPM, et elle contient tous les champs nécessaires sauf la forme pharmaceutique dédiée.
- **Nouvelle version `2026-12-14`** depuis la recherche précédente : une table ajoutée (`disponibilite`), un champ ajouté (`recipient.code_unite_contenance`, toujours vide), un champ disparu (`presentation.retrocession`). Rôles génériques et comptages quasi inchangés.
- **URL stables :** les URL `static.data.gouv.fr` sont datées et l'ancienne version est supprimée (la version du 02/12 renvoie 404). Il faut passer par `https://www.data.gouv.fr/api/1/datasets/r/<id_ressource>`, qui redirige vers la dernière version. Le guide Info Médicament recommande lui-même ces identifiants.
- **Fréquence réelle :** les tables ANSM ont été publiées le 10/11, le 02/12 et le 14/12/2026. Pas encore l'hebdomadaire annoncé par l'ANSM. Seul `ceps-prix.xml` est mis à jour chaque jour depuis le 09/12.
- **Correction de la recherche précédente :** "unités par boîte = `nombre` × `quantite_contenance`" est faux quand l'unité de contenance est une masse ou un volume par récipient. Exemple : Kardégic 75 mg, `nombre=30`, `quantite_contenance=153.45`, `unite_contenance=mg` pour une boîte de 30 sachets.
- **Recommandation :** construire la base depuis le datapackage ANSM, avec contrôle du schéma à chaque exécution. Détail en fin de document.

## 1. ANSM Open Data (data.gouv.fr)

### Métadonnées

| Élément | Valeur au 16/12/2026 | Source |
|---|---|---|
| Page | https://www.data.gouv.fr/datasets/ansm-open-data | data.gouv.fr |
| Producteur | ANSM (organisation `534fff50a3a7292c64a77cbb`) | API data.gouv.fr |
| Description | "Données ouvertes de l'ANSM (travaux en cours, ne pas utiliser)" | `/api/1/datasets/6af32d9a2a3ba5095b6702a0/` |
| Création | 10/11/2026 | idem |
| Fréquence déclarée | `monthly` | idem |
| Licence data.gouv.fr | `fr-lo` (Licence Ouverte) | idem |
| Licence datapackage | `ODbL-1.0` | `datapackage.json`, version `2026-12-14` |
| Format | Frictionless Data Package : par table, un `data.csv` (UTF-8, virgule, en-tête) et un `schema.json` (Table Schema avec clés primaires et étrangères), plus un zip de l'ensemble (19,7 Mo) et `datapackage.json` | ressources du jeu |
| Tables du datapackage | 30 | `datapackage.json` |
| Hors datapackage | `ceps-prix.xml` (27,6 Mo) et son descriptif, `specialite_exploitant` et `specialite_infosecurite` (ajoutées le 02/12, pas mises à jour depuis) | liste des ressources |

Rien n'a changé sur le statut : la mention "travaux en cours, ne pas utiliser" et l'incohérence de licence sont toujours là.

### Historique des publications

D'après l'API d'activité (`/api/1/activity/?related_to=6af32d9a2a3ba5095b6702a0`) :

| Date | Événement |
|---|---|
| 10/11/2026 | création du jeu, 60 ressources |
| 02/12/2026 | mise à jour des tables (version étudiée dans l'issue #2), ajout de `specialite_exploitant` et `specialite_infosecurite` |
| 08 et 09/12/2026 | ajout de `ceps-prix.xml` et de son descriptif, puis mise à jour quotidienne de `ceps-prix.xml` jusqu'au 16/12 |
| 14/12/2026 | mise à jour des tables (version `2026-12-14`), ajout de `disponibilite` |

L'ANSM a annoncé que "les données de l'ANSM seront mises à jour hebdomadairement" (présentation du 07/10/2026 citée dans l'issue #2). Observé : intervalles de 22 puis 12 jours. Le fichier `datapackage.json` porte un champ `version` (date) exploitable pour savoir si une nouvelle version est sortie.

### URL téléchargeables sans authentification

Testé avec `curl`, sans en-tête particulier :

- Les URL de fichiers sont datées, par exemple `https://static.data.gouv.fr/resources/ansm-open-data/c27bc8a4-.../20261214-151414/datapackage.zip`. L'URL de la version du 02/12 citée dans l'issue #2 (`.../20261202-143829/datapackage.zip`) renvoie maintenant **404** : les anciennes versions ne sont pas conservées.
- L'URL stable est celle de la ressource : `https://www.data.gouv.fr/fr/datasets/r/<id>` répond 301 vers `https://www.data.gouv.fr/api/1/datasets/r/<id>`, qui répond 302 vers le fichier daté courant. `curl -L` suffit.
- Le guide Info Médicament donne exactement ces liens et conseille : "Centralisez l'URL du portail et les identifiants des ressources dans votre configuration" et "Vérifiez ces identifiants lors des évolutions du jeu de données".

Identifiants utiles (stables depuis la création du jeu le 10/11, sauf `disponibilite`) :

| Ressource | Identifiant |
|---|---|
| datapackage (zip) | `c27bc8a4-3c4c-4ab9-b05a-8d3cc6bf1d9b` |
| `datapackage.json` | `98880cf7-9110-48aa-ae5a-3be17484dba1` |
| `specialite` | `4e57bd7c-c2d3-487b-b40c-e4be810c9756` |
| `presentation` | `62434987-737e-40c7-853b-ef3a9e78cd61` |
| `recipient` | `f7d314dd-766e-4eaa-9fdb-2dccc42ac5fd` |
| `element` | `f11d26a8-8bf5-4f43-af18-28500c24966b` |
| `composant` | `396a593b-08f6-41a2-89e7-9ba7e864929c` |
| `substance_nom` | `e971f1fc-c915-4d8b-9e46-124e9878d1a6` |
| `groupe_generique` | `14af0ac0-b65c-4e81-98d5-40a916061834` |
| `specialite_groupe_generique` | `4781731b-11c8-470d-bf8b-5df02eb48f24` |

Le zip seul suffit (une requête, schémas inclus). Rien ne garantit que l'ANSM ne supprimera pas une ressource pour la recréer avec un autre identifiant : c'est arrivé une fois, pour `ceps-prix.xml` (ressources créées le 08/12, supprimées et recréées le 09/12).

### Champs nécessaires à mediplanner

Schémas de la version `2026-12-14` :

| Besoin | Table et champ | Remarque |
|---|---|---|
| CIS | `specialite.cis` | |
| Dénomination | `specialite.denomination` | format "NOM DOSAGE, forme" |
| Forme pharmaceutique | **pas de champ dédié** | aucun `schema.json` ne contient de champ forme ou voie (seul `interaction` mentionne le mot dans une description). Reste la fin de la dénomination après la dernière virgule, ou `element.denomination` |
| Statut AMM | `specialite.statut_amm` | `ACTIVE`, `ABROGEE`, `ARCHIVEE`, `RETIREE`, `SUSPENDUE`, `INACTIVE` |
| Substances et dosages | `composant` (`code_substance`, `substance`, `nature`, `dosage`), relié à `element` par `cis` + `numero_element` | dosage en texte libre ; toujours pas de lien substance active / fraction thérapeutique |
| Synonymes de substances | `substance_nom` (`CANONIQUE` / `SYNONYME`) | |
| Groupes génériques et rôles | `groupe_generique`, `specialite_groupe_generique.role` | `REFERENCE`, `GENERIQUE`, `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE`, `COMPLEMENTARITE_POSOLOGIQUE`, `SUBSTITUTION` |
| CIP13 | `presentation.cip` | 163 072 lignes, toutes à 13 chiffres et préfixe `34009` |
| Libellé de conditionnement | `presentation.denomination` | |
| Unités par boîte | `recipient` : `nombre`, `quantite_contenance`, `unite_contenance` | voir plus bas, règle à adapter |
| Commercialisation | `presentation.statut_commercialisation` (`COMMERCIALISEE`, `NON_COMMUNIQUEE`, `ARRETEE`, `RETIREE`, `SUSPENDUE`, `INCONNUE`), `date_commercialisation`, `date_arret_commercialisation` | |
| Abrogation | `presentation.statut` : "ABROGEE si son autorisation a été abrogée, ACTIVE sinon. Indépendant du statut de commercialisation." | description du schéma |

### Ce qui a changé depuis la version du 02/12

| Changement | Détail |
|---|---|
| Nouvelle table `disponibilite` | 596 lignes, clé `cis`, avec `cip`, `Code_statut`, `statut`, dates et lien vers la fiche ANSM. Champ `Code_statut` sans description, casse incohérente avec le reste du schéma |
| `recipient.code_unite_contenance` | nouveau champ "code de l'unité de contenance", vide sur les 166 067 lignes |
| `presentation.retrocession` | listé dans l'issue #2, absent du schéma du 14/12 (je n'ai pas pu revoir l'ancien schéma, le fichier du 02/12 n'est plus en ligne) |
| `specialite.een` | désormais décrit dans le schéma (`PRESENTS`, `AUCUN_NOTIFIE`, `NON_RENSEIGNE`) |
| `element.ordre` | présent dans le schéma (non mentionné dans l'issue #2) |
| Volumes | `specialite` 38 750 (dont 18 264 `ACTIVE`), `presentation` 163 072, `recipient` 166 067, `groupe_generique` 1 713, `specialite_groupe_generique` 10 670 |

Le schéma bouge donc encore d'une version à l'autre, sur des champs secondaires pour l'instant.

**Rôles génériques** : jointure refaite entre `CIS_GENER_bdpm.txt` (30/11) et la version du 14/12. Résultat identique à l'issue #2 : 0 → `REFERENCE` (1 823), 1 → `GENERIQUE` (8 744) ou `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE` (36), 4 → `SUBSTITUTION` (63), type 2 sans équivalent (36 lignes), `COMPLEMENTARITE_POSOLOGIQUE` jamais utilisé. Seule différence : 4 lignes `REFERENCE` absentes de la BDPM.

**Périmètre utile** : 17 178 présentations `COMMERCIALISEE` et `ACTIVE` de spécialités `ACTIVE`, pour 12 408 spécialités. Tous les CIP13 de `CIS_CIP_bdpm.txt` (20 950) sont présents dans `presentation`. 119 727 présentations sont `NON_COMMUNIQUEE` ; exemple : la boîte de 90 sachets de Kardégic 75 mg (CIP 3400930339312). Je ne sais pas si ces boîtes sont en pharmacie, donc s'il faut les garder pour la reconnaissance par scan.

### Unités par boîte : la règle de l'issue #2 est incomplète

Répartition sur les 17 178 présentations du périmètre utile, quand il y a un seul récipient :

| Cas | Présentations | Exemple (libellé ; nombre, quantité, unité) |
|---|---|---|
| sans `nombre`, unité comptable (comprimé, gélule, capsule, pastille, suppositoire...) | 8 572 | "plaquette(s) PVC PVDC aluminium de 30 comprimé(s)" ; vide, 30, comprimé(s) |
| `nombre` + unité comptable | 1 667 + 592 ("autre", surtout dispositif(s)) | "2 plaquette(s) ... de 20 comprimé(s)" ; 2, 20, comprimé(s) |
| `nombre` + unité de volume ou de masse (ml, g, mg) | 5 256 | "30 sachet(s)-dose(s) ... de 153,45 mg" ; 30, 153.45, mg |
| `nombre` sans quantité | 373 | "5 flacon(s) en verre" ; 5, vide, vide |
| sans `nombre`, volume ou masse | 74 | "flacon(s) ... de 100 ml" ; vide, 100, ml |
| plusieurs récipients | 627 | kits poudre + solvant |

Lecture proposée (déduite des exemples, aucun texte ANSM ne la donne) :

- unité comptable : unités = (`nombre` ou 1) × `quantite_contenance` ;
- unité de masse ou de volume : l'unité de prise est le récipient (sachet, ampoule, stylo), unités = `nombre` ; pour un flacon unique (sirop, collyre) il n'y a pas d'unité de prise dénombrable ;
- plusieurs récipients ou quantité absente : pas de valeur, confirmation par l'utilisateur.

Les quantités sont des flottants simple précision (`153.4499969482422`), à arrondir. `code_unite_contenance` aurait pu servir à classer les unités, mais il est vide.

## 2. Fichiers texte de la BDPM

| Élément | Valeur au 16/12/2026 | Source |
|---|---|---|
| Page | https://base-donnees-publique.medicaments.gouv.fr/telechargement | site BDPM |
| Disponibilité | en ligne, aucun avertissement de fermeture sur le site | pages d'accueil et de téléchargement |
| Fin annoncée | "Sa fermeture est prévue dans les prochains mois" ; "Une date de fermeture précise sera ajoutée lorsqu'elle sera confirmée." | guide Info Médicament, "État du guide au 30 septembre 2026" |
| Mise à jour | "La base de données est actualisée tous les mois." Dernière mise à jour 30/11/2026 ; fichier des présentations daté du 16/12/2026, ruptures du 10/12/2026 | page de téléchargement |
| Licence | Licence Ouverte (PDF `licence_bdpm.pdf`), obligation de citer la source et la date de mise à jour, de ne pas altérer les données | page de téléchargement |
| Format | texte tabulé sans en-tête ni délimiteur | doc BDPM v5, mise à jour du 13/10/2026 |
| URL | `https://base-donnees-publique.medicaments.gouv.fr/download/file/<nom>.txt`, 200 sans authentification, `application/octet-stream` | testé avec `curl` |

Encodages observés le 16/12 (avec `file`) : `CIS_CIP_bdpm.txt` est en **UTF-8** ; `CIS_bdpm.txt`, `CIS_COMPO_bdpm.txt` et `CIS_GENER_bdpm.txt` sont en ISO-8859-1 / Windows-1252. Un import doit gérer les deux.

Champs : la BDPM couvre tout le besoin, y compris ce qui manque côté ANSM.

| Besoin | Fichier |
|---|---|
| CIS, dénomination, **forme pharmaceutique**, voies, statut AMM, état de commercialisation | `CIS_bdpm.txt` (15 884 lignes, médicaments commercialisés ou arrêtés depuis moins de deux ans) |
| CIP7, CIP13, libellé, statut administratif, état et date de commercialisation, prix, remboursement | `CIS_CIP_bdpm.txt` (20 950 lignes, 13 champs) |
| Substances, dosage, référence du dosage, nature SA/FT, **numéro de liaison SA/FT** | `CIS_COMPO_bdpm.txt` |
| Groupes génériques, type 0/1/2/4, rang | `CIS_GENER_bdpm.txt` |
| Unités par boîte | **aucun champ** : à extraire du libellé de conditionnement par analyse de texte |

Remarque : le site de test `bdpmt.ansm.sante.fr` (même interface, messages d'alerte de test) est en ligne, ce qui laisse penser que le site BDPM est encore maintenu. Je n'en tire rien sur la date de fermeture.

Pour mediplanner, la BDPM est la source la plus simple aujourd'hui, mais elle peut disparaître pendant la vie du projet, sans date connue. Un script qui en dépend cassera du jour au lendemain.

## 3. Info Médicament

| Élément | Valeur au 16/12/2026 | Source |
|---|---|---|
| Site | https://infomedicament.beta.gouv.fr/ ("Ce site est actuellement en version bêta.") | site |
| Domaine final | `infomedicament.gouv.fr` cité dans la présentation ANSM du 07/10/2026 (signets du PDF) ; ne résout pas en DNS le 16/12 | PDF ANSM, test DNS |
| Bascule | "En janvier 2027, Info Médicament devient le site officiel de référence sur les médicaments." Mais aussi : "Ce site ne se substitue pas à la Base de Données Publique des Médicaments." | page d'accueil |
| Données | aucune donnée de référentiel propre. La page `/donnees` ("Réutiliser les données : migrer depuis la BDPM") renvoie vers ANSM Open Data et vers le jeu HAS "Évaluation des médicaments" | https://infomedicament.beta.gouv.fr/donnees |
| Jeu propre sur data.gouv.fr | "RCP et notices de médicaments en HTML - Info Médicament" (manifest JSON, CSV gzip des RCP et notices, zip d'images), licence `notspecified`, fréquence `unknown`, dernière publication 08/12/2026 | `/api/1/datasets/6b11790d02a9f31912db8895/` |
| Prix | "Leur publication est prévue dans un jeu de données porté par Info Médicament." (sans objet pour mediplanner) | `/donnees` |
| API publique | annoncée ("Faciliter l'accès aux données sur les médicaments notamment via une API publique"), aucune URL ni documentation trouvée | `/a-propos`, fiche beta.gouv.fr |
| Licence du site | etalab-2.0 pour les contenus du site ; la page `/donnees` renvoie aux conditions de chaque producteur pour les jeux | pied de page, `/donnees` |
| Code source | https://github.com/betagouv/infomedicament | fiche beta.gouv.fr |

Ce que dit le guide de migration sur les fichiers utiles à mediplanner :

- `CIS_bdpm.txt` : "Correspondance partielle. [...] Le nouveau fichier specialite ne remplace pas à lui seul toutes les colonnes de CIS_bdpm."
- `CIS_CIP_bdpm.txt` : "Correspondance partielle. La ressource presentation fournit les codes CIS, CIP et CIP7, la dénomination et les statuts et dates de commercialisation. Les prix ne sont pas encore disponibles dans le nouveau dispositif."
- `CIS_COMPO_bdpm.txt` : "les anciennes colonnes de référence du dosage et de liaison SA/FT n'ont pas de correspondance directe documentée dans ce guide."
- `CIS_GENER_bdpm.txt` : "Sources disponibles. [...] Vérifiez les valeurs du rôle avant de remplacer les anciens types numériques de générique."
- Conseils d'import : "Les CSV ANSM utilisés ici sont en UTF-8 avec une virgule comme séparateur", "Conservez les identifiants comme du texte", "Ne supposez pas que les ressources ouvertes appliquent les mêmes filtres que les anciens exports BDPM."

Le guide ne dit rien de la forme pharmaceutique ni des voies d'administration. Le "guide technique" mentionné dans la présentation ANSM du 07/10/2026 est vraisemblablement cette page `/donnees`, mais rien ne le confirme explicitement.

## 4. Synthèse par critère

| Critère | ANSM Open Data | BDPM (fichiers texte) | Info Médicament |
|---|---|---|---|
| Disponibilité | oui, depuis le 10/11/2026 | oui | site bêta, pas de référentiel propre |
| Fin annoncée | aucune | "dans les prochains mois", sans date | sans objet |
| Statut du schéma | "travaux en cours, ne pas utiliser" ; a changé entre le 02/12 et le 14/12 | stable, documenté (v5, 13/10/2026) | sans objet |
| URL stable sans authentification | oui, via `/api/1/datasets/r/<id>` | oui, `/download/file/<nom>` | sans objet |
| Fréquence | déclarée mensuelle, annoncée hebdomadaire, observée 3 publications en 5 semaines | mensuelle | sans objet |
| Licence | incohérente : Licence Ouverte (data.gouv.fr) / ODbL (datapackage) | Licence Ouverte | etalab-2.0 pour le site ; non précisée pour le jeu HTML |
| CIS, dénomination | oui | oui | renvoie à l'ANSM |
| Forme pharmaceutique | non (à déduire de la dénomination) | oui | non documenté |
| Substances, dosages, synonymes | oui, synonymes en plus ; pas de liaison SA/FT | oui, liaison SA/FT ; pas de synonymes | renvoie à l'ANSM |
| Groupes génériques et rôles | oui (rôles nommés ; type 2 modélisé autrement) | oui (types 0/1/2/4) | renvoie à l'ANSM |
| CIP13, libellé | oui | oui | renvoie à l'ANSM |
| Unités par boîte | oui, structuré (`recipient`), règle à adapter selon l'unité | non, à extraire du libellé | renvoie à l'ANSM |
| Commercialisation / arrêt / abrogation | oui (statut de commercialisation, dates, statut ACTIVE/ABROGEE) | oui | renvoie à l'ANSM |

## 5. Recommandation

Construire la base depuis le **datapackage ANSM Open Data**, et ne pas investir dans un import BDPM.

Raisons :

1. C'est la source que l'ANSM et Info Médicament désignent pour remplacer la BDPM. Un import BDPM écrit maintenant serait à réécrire dans quelques mois, à une date que personne ne connaît.
2. Elle couvre tous les besoins de mediplanner sauf la forme pharmaceutique dédiée, que la dénomination porte déjà. Elle apporte deux choses que la BDPM n'a pas : les synonymes de substances (autocomplétion par substance) et un nombre de récipients structuré (unités par boîte).
3. Le format (CSV + Table Schema + `datapackage.json` versionné) se prête bien à une vérification automatique.

Précautions, puisque le jeu reste "travaux en cours" :

- Télécharger le zip par `https://www.data.gouv.fr/api/1/datasets/r/c27bc8a4-3c4c-4ab9-b05a-8d3cc6bf1d9b` (jamais par l'URL datée), en suivant les redirections.
- Lire `datapackage.json` et chaque `schema.json` à chaque exécution, et vérifier les tables, champs et valeurs d'énumération utilisés. En cas d'écart, faire échouer l'Action et garder la base précédente plutôt que publier une base fausse.
- Lire `version` dans `datapackage.json` et ne reconstruire que si elle a changé. L'Action hebdomadaire ne trouvera souvent rien de nouveau.
- Ranger dans la base la date de version et la mention de source, ce qui satisfait les deux licences possibles. Le choix entre Licence Ouverte et ODbL reste ouvert (voir issue #2).
- Calculer les unités par boîte selon le type d'unité (comptable, masse ou volume), pas avec le produit `nombre × quantite_contenance` seul.

Une solution de repli BDPM n'a d'intérêt que si la livraison de la base doit avoir lieu avant que le jeu ANSM perde la mention "ne pas utiliser" et que l'on refuse ce risque. Je ne la recommande pas.

## 6. Ce qui n'a pas pu être établi

- La date de fermeture de la BDPM : ni le site BDPM, ni Info Médicament, ni data.gouv.fr ne la donnent.
- Si la mention "travaux en cours, ne pas utiliser" sera levée, et quand.
- La licence applicable au jeu ANSM (Licence Ouverte ou ODbL).
- Le rythme réel de publication à partir de janvier 2027 (hebdomadaire annoncé, pas encore observé).
- La stabilité des identifiants de ressources data.gouv.fr dans la durée (aucun engagement trouvé).
- Le sens exact de `nombre` et `quantite_contenance` : la règle ci-dessus est déduite des exemples.
- Le sens de `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE` et l'usage futur de `COMPLEMENTARITE_POSOLOGIQUE` (inchangé depuis l'issue #2).
- Si les présentations `NON_COMMUNIQUEE` sont réellement en pharmacie.
- L'URL et le contenu de l'API publique annoncée par Info Médicament.
- Le contenu textuel de la présentation ANSM du 07/10/2026 : le PDF n'est pas lisible avec les outils disponibles ici ; les citations viennent de l'issue #2, seuls les signets (`infomedicament.gouv.fr`) ont été relus.
- Le schéma exact de la version du 02/12 (fichier supprimé), donc la liste complète des changements de schéma.

## Sources

- Jeu ANSM Open Data : https://www.data.gouv.fr/datasets/ansm-open-data ; métadonnées `https://www.data.gouv.fr/api/1/datasets/6af32d9a2a3ba5095b6702a0/` ; activité `https://www.data.gouv.fr/api/1/activity/?related_to=6af32d9a2a3ba5095b6702a0` ; datapackage `https://www.data.gouv.fr/api/1/datasets/r/c27bc8a4-3c4c-4ab9-b05a-8d3cc6bf1d9b` (version `2026-12-14`)
- Organisation ANSM sur data.gouv.fr : `https://www.data.gouv.fr/api/1/organizations/534fff50a3a7292c64a77cbb/datasets/`
- Jeu Info Médicament (RCP et notices HTML) : `https://www.data.gouv.fr/api/1/datasets/6b11790d02a9f31912db8895/`
- BDPM, page de téléchargement : https://base-donnees-publique.medicaments.gouv.fr/telechargement (consultée le 16/12/2026) ; fichiers `CIS_bdpm.txt`, `CIS_CIP_bdpm.txt`, `CIS_COMPO_bdpm.txt`, `CIS_GENER_bdpm.txt` sous `/download/file/`
- Format BDPM : https://base-donnees-publique.medicaments.gouv.fr/download/file/Contenu_et_format_des_fichiers_telechargeables_dans_la_BDM_v5.pdf (mise à jour du 13/10/2026)
- Info Médicament : https://infomedicament.beta.gouv.fr/ , https://infomedicament.beta.gouv.fr/donnees (état du guide au 30/09/2026), https://infomedicament.beta.gouv.fr/a-propos
- Fiche beta.gouv.fr : https://beta.gouv.fr/startups/infomedicament.html
- Présentation ANSM "Info Médicament" (comité d'interface du 07/10/2026) : https://ansm.sante.fr/uploads/2026/10/29/20261007-ci-medicaments-gt-amelioration-processus-1-info-me-dicament-pre-sentation-ge-ne-rale.pdf
- Recherche précédente : issue #2, `docs/research/ansm-identification-medicament.md` (branche `research/ansm-identification-medicament`)
