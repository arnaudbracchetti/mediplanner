# Open data ANSM : identifier un médicament prescrit

Recherche pour l'issue #2. Question : quels identifiants et champs l'open data ANSM fournit-il pour reconnaître un médicament tel qu'il est écrit sur une ordonnance (CIS, substance, dosage, forme, groupe générique, rôle dans le groupe, CIP13), et quelle taille prévoir pour un index de recherche par nom embarqué ? Répond aussi aux questions ouvertes 1 et 3 du PRD.

Données analysées le 13/12/2026 : version `2026-12-02` du datapackage ANSM, comparée aux fichiers BDPM téléchargés le même jour. Les chiffres ci-dessous viennent de ces fichiers. Ils bougeront d'une version à l'autre.

## En bref

- Le jeu "ANSM Open Data" existe sur data.gouv.fr, mais sa description dit en toutes lettres **"travaux en cours, ne pas utiliser"**. C'est le point le plus important : le schéma peut encore changer.
- La bascule BDPM vers Info Médicament est annoncée par l'ANSM pour **janvier 2027** (question ouverte 1 du PRD : confirmée par une source ANSM).
- Tout ce qu'il faut pour reconnaître une ligne d'ordonnance est là : CIS, dénomination, substances avec code et dosage, synonymes de substances, groupes génériques avec rôle, CIP13, nombre d'unités par récipient.
- Deux manques par rapport à la BDPM : **pas de champ "forme pharmaceutique" ni "voie d'administration"** dédiés, et **pas de numéro de liaison substance active / fraction thérapeutique**.
- Correspondance des rôles génériques (question ouverte 3) : 0 → `REFERENCE`, 1 → `GENERIQUE`, 4 → `SUBSTITUTION`. Le type 2 n'a **pas** d'équivalent direct : la modélisation de la complémentarité posologique a changé (voir plus bas).
- Taille mesurée d'une base embarquée : environ **0,8 Mo (xz) à 1,3 Mo (gzip)** pour l'index par nom seul, environ **1,5 à 2,4 Mo compressé** (6,4 Mo sur disque) pour une base complète CIP13 + substances + groupes. Compatible avec l'hypothèse "environ 3 Mo" du PRD.

## 1. Le jeu de données

| Élément | Valeur | Source |
|---|---|---|
| Page | https://www.data.gouv.fr/datasets/ansm-open-data | data.gouv.fr |
| Producteur | Agence Nationale de Sécurité du Médicament et des produits de santé (ANSM) | API data.gouv.fr, `/api/1/datasets/6af32d9a2a3ba5095b6702a0/` |
| Description | "Données ouvertes de l'ANSM (travaux en cours, ne pas utiliser)" | idem |
| Fréquence déclarée | `monthly` | idem |
| Licence | **Incohérente** : `fr-lo` (Licence Ouverte) dans les métadonnées data.gouv.fr, `ODbL-1.0` dans `datapackage.json` | API data.gouv.fr et `datapackage.json` |
| Format | Frictionless Data Package : un `data.csv` (UTF-8, en-tête, virgule) et un `schema.json` (Table Schema, avec clés primaires et étrangères) par table, plus un zip de l'ensemble (20 Mo) | `datapackage.json` |
| Tables | 32 tables CSV, plus un fichier `ceps-prix.xml` (prix CEPS) à part | liste des ressources |

L'ANSM annonce que "Janvier 2027 : la Base de données publique des médicaments devient Info Médicament", que "les données sur les médicaments sont désormais publiées directement par leurs producteurs, notamment l'ANSM et la HAS, sous forme de données ouvertes sur data.gouv.fr", que "les fichiers, les formats et les liens entre données évoluent" et que "les données de l'ANSM seront mises à jour hebdomadairement" ([présentation ANSM du 07/10/2026](https://ansm.sante.fr/uploads/2026/10/29/20261007-ci-medicaments-gt-amelioration-processus-1-info-me-dicament-pre-sentation-ge-ne-rale.pdf), p. 2 et 6). Cette présentation renvoie vers un "guide technique" que je n'ai pas trouvé. Le rythme hebdomadaire annoncé ne correspond pas à la fréquence "monthly" déclarée sur data.gouv.fr : non tranché.

Conséquence pour la licence : le PRD dit "la licence impose de citer la source et la date de mise à jour". C'est vrai pour la Licence Ouverte comme pour l'ODbL, mais l'ODbL ajoute une clause de partage à l'identique sur la base dérivée. Tant que l'ANSM n'a pas levé l'incohérence, je ne peux pas dire laquelle s'applique. Le dépôt étant public (ADR 0008), publier le jeu réduit sous la même licence que la source suffit dans les deux cas, mais c'est mon interprétation, pas une information de l'ANSM.

## 2. Les tables utiles pour reconnaître un médicament

Toutes les descriptions de champs ci-dessous sont reprises des `schema.json` de chaque table.

### `specialite` (38 704 lignes) : la spécialité, clé `cis`

| Champ | Description (schéma) |
|---|---|
| `cis` | code identifiant de la spécialité (CIS) |
| `denomination` | dénomination de la spécialité |
| `generique` | "CIS optionnel vers le princeps d'un générique" |
| `procedure` | type de procédure d'AMM (enum) |
| `date_amm`, `statut_amm` | statut : `ACTIVE`, `ABROGEE`, `ARCHIVEE`, `RETIREE`, `SUSPENDUE`, `INACTIVE` |
| `disponibilite` | `DISPONIBLE`, `INDISPONIBLE`, `PARTIELLE`, `ALERTE` (non décrit dans le schéma) |
| `code_ema`, `een`, `date_modification` | numéro EMA, excipients à effet notoire, date de mise à jour |

Différence avec la BDPM : la table contient aussi les spécialités abrogées et archivées (18 227 seulement sont `ACTIVE`), alors que `CIS_bdpm.txt` ne contient que les médicaments "commercialisés ou en arrêt de commercialisation depuis moins de deux ans" (15 884 lignes). Il faut donc filtrer.

La dénomination suit le format habituel "NOM DOSAGE, forme" : `KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose`. 38 483 dénominations sur 38 704 contiennent ", ".

Le champ `generique` n'est pas documenté plus loin. Observé : sur les spécialités présentes dans un groupe générique, il pointe vers la spécialité de référence du groupe dans 8 770 cas et ailleurs dans 52 cas. 10 136 spécialités l'ont rempli sans être dans aucun groupe (surtout abrogées ou archivées, 703 actives). À ne pas utiliser à la place de `specialite_groupe_generique`.

### `element` (47 497 lignes) et `composant` (74 648 lignes) : substances et dosages

- `element` : `cis`, `numero_element`, `denomination` ("ex. comprimé, solution injectable"), `reference_dosage` ("ex. pour un comprimé, pour 100 g").
- `composant` : `cis`, `numero_element`, `numero_composant`, `code_substance`, `substance`, `nature` (`Substance active` ou `Fraction active`), `dosage`, `ordre`. Les excipients ne sont pas dans cette table malgré sa description ("Substances actives et excipients").

Exemple pour Kardégic 75 mg (CIS 64755969) :

| nature | substance | dosage |
|---|---|---|
| Substance active | DL-lysine (acétylsalicylate de) | 135 mg pour un sachet-dose de 153,45 mg |
| Fraction active | acide acétylsalicylique | 75 mg |

Le "75 mg" écrit sur l'ordonnance correspond ici à la fraction active, pas à la substance active. La BDPM avait un "Numéro permettant de lier, le cas échéant, substances actives et fractions thérapeutiques" ([doc BDPM v5, § 3.3](https://base-donnees-publique.medicaments.gouv.fr/download/file/Contenu_et_format_des_fichiers_telechargeables_dans_la_BDM_v5.pdf)). **Ce numéro n'existe pas dans le schéma ANSM** : on sait seulement que les deux lignes appartiennent au même élément. Le dosage est une chaîne libre ("1000 mg pour un comprimé"), à parser si on veut un nombre.

### `substance_nom` (14 168 lignes) : noms et synonymes des substances

`code_substance`, `code_nom`, `nom`, `type` (`CANONIQUE` ou `SYNONYME`). Exemple : `lopéramide (chlorhydrate de)` (canonique) et `chlorhydrate de lopéramide` (synonyme). C'est la table qui permet de chercher une ordonnance rédigée en dénomination commune. Je n'ai pas vérifié si tous les noms "DCI" usuels y figurent sous une forme directement saisissable.

### Forme pharmaceutique et voie d'administration : pas de champ dédié

`CIS_bdpm.txt` avait "Forme pharmaceutique" et "Voies d'administration" (doc BDPM v5, § 3.1). Aucun des 32 schémas ANSM ne contient de champ forme ou voie (recherche sur tous les `schema.json`). Il reste :

- la fin de `specialite.denomination` après la dernière virgule (forme complète, ex. "comprimé pelliculé sécable") ;
- `element.denomination`, plus court (ex. "solution" pour un stylo prérempli) ;
- `recipient.unite_contenance` (ex. "comprimé(s)").

Je ne sais pas si l'ANSM prévoit de réintroduire ces champs.

### `groupe_generique` (1 709 groupes) et `specialite_groupe_generique` (10 666 lignes)

- `groupe_generique` : `code_groupe`, `libelle` ("dénomination commune, dosage et spécialité de référence", ex. `CIMETIDINE 200 mg - TAGAMET 200 mg, comprimé pelliculé`), `code_atc`, `commentaire`.
- `specialite_groupe_generique` : `code_groupe`, `cis`, `role`, `rang` ("rang d'affichage").

Les codes de groupe sont les mêmes que dans la BDPM. Le `rang` ne l'est pas (CIS 67535309 : rang 2 dans la BDPM, 4 dans l'ANSM).

Sur les 12 423 spécialités actives avec au moins une présentation commercialisée, 7 271 sont dans un groupe générique.

### `presentation` (162 918 lignes) et `recipient` (165 908 lignes) : la boîte

- `presentation` : `cis`, `cip` ("code identifiant de la présentation (CIP)", toujours 13 chiffres, toujours préfixe `34009` dans cette version), `cip7` (vide pour 40 046 lignes), `denomination` (libellé de la boîte), `statut_commercialisation` (`COMMERCIALISEE`, `NON_COMMUNIQUEE`, `ARRETEE`, `RETIREE`, `SUSPENDUE`, `INCONNUE`), `statut` (`ACTIVE` ou `ABROGEE`), dates de commercialisation, `retrocession`.
- `recipient` : `cip`, `numero_element`, `numero_recipient`, `nature_recipient`, `nombre` ("nombre de récipients"), `quantite_contenance` ("quantité contenue dans le récipient"), `unite_contenance`.

Pas de prix ni de taux de remboursement dans `presentation`, contrairement à `CIS_CIP_bdpm.txt`. Les prix sont dans `ceps-prix.xml`, que je n'ai pas analysé.

Seules 17 204 présentations sont `COMMERCIALISEE` et `ACTIVE`. 119 601 sont `NON_COMMUNIQUEE` : filtrer sur `COMMERCIALISEE` seul pourrait écarter des boîtes réellement en pharmacie. Je n'ai pas vérifié ce cas.

**Question ouverte 2 du PRD (sens de la quantité)** : la nouvelle donnée est le champ `nombre`, distinct de `quantite_contenance`. Exemples : `nombre=4, quantite_contenance=0.75, ml` pour "4 stylos préremplis de 0,75 mL", et `nombre` vide avec `quantite_contenance=10, comprimé(s)` pour "plaquette(s) ... de 10 comprimé(s)". Le total d'unités de la boîte serait donc `nombre × quantite_contenance` quand `nombre` est rempli. Le schéma ne le dit pas explicitement : la confirmation utilisateur (PRO-7) reste utile. Sur les 17 195 présentations commercialisées des spécialités actives, 16 192 ont un seul récipient avec une quantité (calcul possible), 1 003 non.

## 3. Rôles des groupes génériques : BDPM vers ANSM (question ouverte 3)

Définition BDPM ([doc v5, § 3.7](https://base-donnees-publique.medicaments.gouv.fr/download/file/Contenu_et_format_des_fichiers_telechargeables_dans_la_BDM_v5.pdf)) : 0 « princeps », 1 « générique », 2 « génériques par complémentarité posologique », 4 « générique substituable ».

Valeurs ANSM (schéma `specialite_groupe_generique`) : `REFERENCE`, `GENERIQUE`, `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE`, `COMPLEMENTARITE_POSOLOGIQUE`, `SUBSTITUTION`. Pas de définition textuelle dans le schéma.

Jointure sur (code_groupe, CIS) entre `CIS_GENER_bdpm.txt` et `specialite_groupe_generique`, versions du 13/12/2026 :

| Type BDPM | Rôle ANSM | Lignes |
|---|---|---|
| 0 princeps | `REFERENCE` | 1 823 |
| 1 générique | `GENERIQUE` | 8 744 |
| 1 générique | `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE` | 36 |
| 4 générique substituable | `SUBSTITUTION` | 63 |
| 2 complémentarité posologique | aucune ligne ANSM | 36 |
| (aucun) | `COMPLEMENTARITE_POSOLOGIQUE` | 0 (valeur prévue dans le schéma, jamais utilisée) |

Les correspondances 0, 1 et 4 sont exactes. Le type 2 a changé de sens. Exemple, groupe 33 (metformine 1000 mg - Glucophage 1000 mg) :

- BDPM : `METFORMINE ARROW LAB 500 mg` est dans le groupe 33 en type 2, et `METFORMINE ARROW LAB 1000 mg` y est en type 1.
- ANSM : la 500 mg n'est plus dans le groupe 33 (elle reste `GENERIQUE` dans son propre groupe 31), et c'est la 1000 mg du même laboratoire qui porte `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE`.

Ma lecture : la BDPM ajoutait au groupe le dosage complémentaire (500 mg, à prendre deux fois), l'ANSM marque plutôt le générique du groupe qui a un dosage complémentaire ailleurs. Ce n'est documenté nulle part, et la valeur `COMPLEMENTARITE_POSOLOGIQUE` inutilisée pourrait servir plus tard à l'ancien type 2. À revérifier sur une version ultérieure du jeu.

Pour mediplanner (équivalence de noms suggérée par groupe générique) : traiter `REFERENCE`, `GENERIQUE`, `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE` et `SUBSTITUTION` comme membres équivalents du groupe, à dosage égal. On perd les 36 cas où le groupe suggérait un dosage différent (ex. 2 × 500 mg pour 1000 mg). Ces cas demandaient de toute façon un ratio différent de 1, donc une confirmation explicite.

## 4. Taille d'un index de recherche embarqué

Mesures réelles : bases SQLite construites avec Python 3 `sqlite3` à partir de la version du 02/12/2026, après `VACUUM`. Clé de recherche = dénomination en minuscules sans accents. FTS5 avec `tokenize='unicode61 remove_diacritics 2'` et `prefix='2 3'`, contenu externe. La requête `kardeg*` renvoie bien les trois Kardégic. Script de mesure non versionné (exploratoire).

| Périmètre | Contenu | Sur disque | gzip -9 | xz |
|---|---|---|---|---|
| 12 423 spécialités actives avec présentation commercialisée | nom + clé, index B-tree (recherche par préfixe en `LIKE 'abc%'`) | 2,23 Mo | 0,66 Mo | 0,41 Mo |
| idem | nom + clé, FTS5 (recherche par mot) | 2,74 Mo | 1,33 Mo | 0,79 Mo |
| idem | FTS5 + substances actives et dosages + groupes génériques et rôles + 17 195 CIP13 avec unités | 6,39 Mo | 2,39 Mo | 1,52 Mo |
| 18 227 spécialités actives (toutes) | nom + clé, FTS5 | 4,26 Mo | 2,05 Mo | 1,21 Mo |
| idem | base complète | 9,24 Mo | 3,45 Mo | 2,13 Mo |

Ordre de grandeur : le texte brut des 12 423 dénominations pèse 645 Ko. Le jeu complet tient dans les "environ 3 Mo" compressés du PRD, mais occupe 6 à 9 Mo une fois décompressé sur le téléphone. Si la contrainte "quelques Mo" vise l'espace sur disque, rester sur le périmètre "actif et commercialisé", et éventuellement retirer la colonne de clé dupliquée.

## 5. Ce qui n'a pas pu être confirmé

- Le statut définitif du jeu : "travaux en cours, ne pas utiliser", schéma susceptible de changer.
- La licence applicable (Licence Ouverte ou ODbL).
- La fréquence réelle (mensuelle déclarée, hebdomadaire annoncée).
- Le sens exact de `GENERIQUE_AVEC_COMPLEMENTARITE_POSOLOGIQUE` et l'usage futur de `COMPLEMENTARITE_POSOLOGIQUE`.
- Le sens de `nombre` × `quantite_contenance` (déduit des exemples, pas documenté).
- Le contenu du "guide technique" Info Médicament cité par l'ANSM : introuvable.
- Le retour éventuel des champs forme pharmaceutique, voie d'administration et liaison substance active / fraction.

## Sources

- Jeu ANSM Open Data : https://www.data.gouv.fr/datasets/ansm-open-data (métadonnées via `https://www.data.gouv.fr/api/1/datasets/6af32d9a2a3ba5095b6702a0/`, datapackage `https://static.data.gouv.fr/resources/ansm-open-data/20261202-143829/datapackage.zip`, version `2026-12-02`)
- Format BDPM : https://base-donnees-publique.medicaments.gouv.fr/download/file/Contenu_et_format_des_fichiers_telechargeables_dans_la_BDM_v5.pdf (mise à jour du 13/10/2026)
- Fichiers BDPM `CIS_GENER_bdpm.txt` et `CIS_bdpm.txt` : https://base-donnees-publique.medicaments.gouv.fr/telechargement (version du 30/11/2026)
- Présentation ANSM "Info Médicament" (comité d'interface du 07/10/2026) : https://ansm.sante.fr/uploads/2026/10/29/20261007-ci-medicaments-gt-amelioration-processus-1-info-me-dicament-pre-sentation-ge-ne-rale.pdf
