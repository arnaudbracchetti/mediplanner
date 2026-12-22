# Une source ouverte qui décrit l'aspect des comprimés (décembre 2026)

> Note : depuis cette recherche, le code a renommé `Apparence` en `Aspect` (`core/src/main/kotlin/app/mediplanner/core/Aspect.kt`) et retiré la forme `DEMI` : la dose découpe le dessin, ce n'est plus une forme (#97). Le texte ci-dessous est laissé tel quel.

Recherche pour l'issue #79 (carte #78). Question : une source ouverte décrit-elle l'aspect (forme, couleur, sécabilité, gélule bicolore) des spécialités françaises, exploitable hors ligne par CIS ou CIP13 ? Le texte libre se laisse-t-il ramener à nos formes (`OVALE`, `ROND`, `GELULE`, `DEMI`, `SACHET`) et à deux couleurs (`Apparence` dans `core/src/main/kotlin/app/mediplanner/core/Prise.kt`) ?

Vérifications faites le 21/12/2026 : métadonnées du jeu via l'API data.gouv.fr, téléchargement du manifeste, des notices et des RCP de l'instantané `20261208T103550Z-aeae274b3758`, extraction par script de la rubrique 3 du RCP et de la rubrique « contenu de l'emballage extérieur » de la notice, croisement avec notre base `medicaments-v2.sqlite` (construite depuis ANSM Open Data). Les chiffres viennent de ces fichiers et bougeront d'un instantané à l'autre. Les scripts d'essai sont jetables et ne sont pas dans le dépôt.

## En bref

- **Oui, une source existe : le jeu « RCP et notices de médicaments en HTML - Info Médicament » sur data.gouv.fr.** Il donne, par CIS, le RCP et la notice en HTML. La rubrique 3 du RCP (« Forme pharmaceutique ») et la rubrique 6 de la notice (« Qu'est-ce que X et contenu de l'emballage extérieur » ou « Comment se présente X ») décrivent souvent la couleur, la forme, la barre de cassure, la gravure et les couleurs de tête et de corps des gélules.
- **Il n'y a aucun champ structuré.** Ni le datapackage ANSM Open Data (aucun champ forme, voir `docs/research/ansm-identification-medicament.md`), ni la BDPM, ni ce jeu HTML n'ont de champ couleur ou forme du comprimé. Tout passe par du texte libre.
- **Couverture mesurée sur nos spécialités commercialisées en comprimé, gélule ou capsule (7 233 CIS) :** 7 084 ont un RCP dans le jeu (98 %), et **5 166 (71 %) ont au moins une couleur citée** dans le RCP ou la notice. Les 29 % restants ont un texte réduit à « Comprimé. » ou « Ce médicament se présente sous forme de comprimé » : Doliprane 1000 mg comprimé, Kestin, Lasilix 40 mg, Seresta, Metformine Biogaran par exemple.
- **Le texte se ramène bien à nos formes et à deux couleurs dans la majorité des cas**, avec quelques mots-clés : sur 7 469 spécialités commercialisées (comprimés, gélules, sachets), un essai naïf trouve une forme pour 73 % et une couleur pour 70 %, les deux pour 65 %. Les pièges (encre d'impression, microgranules, plaquettes à plusieurs comprimés, notices multi-dosages) demandent des règles en plus, et une relecture humaine reste nécessaire pour un usage de vérification.
- **Licence : non précisée** (`notspecified` sur data.gouv.fr). Le jeu se présente comme des « représentations dérivées des documents ANSM et EMA ». Je ne sais pas sous quelles conditions on peut redistribuer un extrait dans la base embarquée : à faire confirmer par Info Médicament avant de l'embarquer.
- **Taille :** les fichiers sources sont lourds (RCP 528 Mo gzip, notices 267 Mo gzip), mais l'extrait utile est petit : la rubrique 3 du RCP des 7 233 spécialités commercialisées pèse 1,4 Mo en texte brut et 216 Ko en gzip. Réduit à une forme et deux couleurs par CIS, ce serait quelques dizaines de Ko.

Recommandation en fin de document.

## 1. Le jeu « RCP et notices de médicaments en HTML - Info Médicament »

| Élément | Valeur au 21/12/2026 | Source |
|---|---|---|
| Page | https://www.data.gouv.fr/datasets/6b11790d02a9f31912db8895/ | data.gouv.fr |
| Description | « Export des RCP et notices en HTML sémantique stockés par Info Médicament, avec codes CIS, dates de notification, métadonnées et archive des images. Représentations dérivées des documents ANSM et EMA ; les documents officiels restent les références. » | `/api/1/datasets/6b11790d02a9f31912db8895/` |
| Licence | `notspecified` | idem |
| Fréquence | `unknown` ; dernière publication 08/12/2026 | idem |
| Ressources | `manifest.json` (2 Ko), `rcps.csv.gz` (528 Mo, 1,8 Go décompressé), `leaflets.csv.gz` (267 Mo, 953 Mo décompressé), `images.zip` (693 Mo) | idem et `manifest.json` |
| Comptages | 30 083 lignes, 30 004 RCP, 29 961 notices, 26 398 images | `manifest.json` (`counts`) |
| Colonnes RCP | `cis`, `denomination`, `procedure`, `code_ema`, `rcp_html`, `rcp_date_notif`, `rcp_source_url`, `rcp_catalog_url` | en-tête de `rcps.csv.gz` |
| Colonnes notice | `cis`, `denomination`, `procedure`, `code_ema`, `notice_html`, `notice_date_notif`, `notice_indication`, `notice_source_url`, `notice_catalog_url` | en-tête de `leaflets.csv.gz` |
| Procédures (notices) | nationale 15 726, décentralisée 7 445, centralisée (EMA) 3 503, reconnaissance mutuelle 3 108, phytothérapie 120 | colonne `procedure` |

Ce que dit le manifeste sur sa propre fiabilité (champ `provenance`) : « Reviewed database export. Parse-time source URLs and parser version are not stored. [...] Missing HTML means absent, not deletion. Coverage counts describe stored documents, not completeness against upstream sources. » Le manifeste porte aussi `"images_complete": false`.

Clé : le **CIS**. Il n'y a pas de CIP13, mais notre base fait déjà le lien CIP13 vers CIS (table `presentation`).

Téléchargement : les liens stables `https://www.data.gouv.fr/api/1/datasets/r/<id_ressource>` fonctionnent (testé avec `curl -L`), comme pour ANSM Open Data (ADR 0016). Identifiants : manifeste `fafa792c-7a09-4d0f-800f-59f40d6838fb`, RCP `042c0710-785a-4501-a464-4d339dd74a03`, notices `e70c0be0-ac3a-4a05-accd-7e75d38659f5`, images `59ca2853-e143-40e8-86c3-c1526374d35d`.

Je n'ai pas téléchargé `images.zip` : je ne sais pas ce que contiennent ces images (schémas de dispositifs, photos de comprimés ou autre).

Le HTML est propre et régulier : blocs `<h2>`, `<h3>`, `<p>` avec `data-block-id`, et des identifiants de rubrique hérités des documents ANSM (par exemple `id="RcpEmballage"` sur le titre de la rubrique emballage de la notice de Doliprane 1000 mg).

## 2. Où se trouve l'aspect

### RCP, rubrique 3 « Forme pharmaceutique »

La rubrique 3 suit le modèle QRD : la forme, puis souvent une phrase de description. Extraction par script (bloc qui commence par « 3. Forme pharmaceutique », jusqu'au titre suivant) : **trouvée dans 29 988 RCP sur 30 004**. C'est la source la plus fiable à découper.

Exemples réels (instantané du 08/12/2026) :

| Spécialité | Rubrique 3 du RCP |
|---|---|
| ELIQUIS 5 mg, comprimé pelliculé | « Comprimé pelliculé (comprimé) Comprimés ovales (10 mm x 5 mm), roses, gravés avec 894 sur une face et 5 sur l'autre face. » |
| XARELTO 20 mg, comprimé pelliculé | « Comprimé brun-rouge, rond, biconvexe (diamètre de 6 mm, rayon de courbure de 9 mm) marqué de la croix BAYER sur une face et sur l'autre face du nombre « 20 » et d'un triangle. » |
| COUMADINE 2 mg, comprimé sécable | « Comprimé sécable. Comprimé rose. » |
| LEVOTHYROX 75 microgrammes, comprimé sécable | « Comprimé sécable. Le comprimé peut être divisé en deux demi-doses égales. » (pas de couleur) |
| DOLIPRANE 1000 mg, comprimé | « Comprimé. » |
| OMEPRAZOLE BIOGARAN 20 mg, gélule gastro-résistante | « Gélule renfermant des microgranules gastro-résistants. » |

### Notice, rubrique 6 « Qu'est-ce que X et contenu de l'emballage extérieur »

Le titre varie selon l'âge et la procédure du document : « Qu'est-ce que X et contenu de l'emballage extérieur », « Comment se présente X et contenu de l'emballage extérieur » (documents EMA), « Forme pharmaceutique et contenu » (anciennes notices). Extraction par script : **texte trouvé dans 28 664 notices sur 29 961**, avec des ratés (Xarelto 20 mg non trouvé, Eliquis 5 mg qui tombe sur le paragraphe des plaquettes). La notice complète parfois le RCP :

| Spécialité | Notice |
|---|---|
| LEVOTHYROX 75 microgrammes | « Ce médicament se présente sous la forme d'un comprimé sécable blanc. » (la couleur manque dans le RCP) |
| AMLOR 5 mg, gélule | « Gélule jaune et blanche portant l'impression noire « AML 5 » sur une face et « VTRS » sur l'autre face. » |
| AMOXICILLINE BIOGARAN 500 mg, gélule | « Les gélules [...] sont de couleur jaune et rouge avec l'inscription « GS JVL » à l'encre blanche sur l'enveloppe. » |
| DAFALGAN 500 mg, gélule | « Ce médicament se présente sous forme de gélule rouge et blanche. » |
| PREVISCAN 20 mg, comprimé quadrisécable | « comprimé quadrisécable, de couleur rose, légèrement bombé, à cassure cruciforme sur les deux faces. » |
| INEXIUM 20 mg, comprimé gastro-résistant | « comprimé pelliculé, rose pâle, oblong, biconvexe gravé 20 mg sur une face et A/EH sur l'autre face. » |
| TAHOR 20 mg, comprimé pelliculé | « comprimés pelliculés blancs, ronds de 7,1 mm de diamètre, gravés avec « 20 » sur une face et « ATV » sur l'autre face. » |
| KARDEGIC 75 mg, sachet-dose | « Ce médicament se présente sous forme de poudre pour solution buvable. Chaque boîte contient 30 ou 90 sachets-dose. » |
| DOLIPRANE 1000 mg, comprimé | « Ce médicament se présente sous forme de comprimé. Chaque boîte contient 8 ou 100 comprimés. » (pas de couleur, ni dans le RCP ni dans la notice) |

## 3. Couverture sur notre base

Croisement avec `base-medicaments/build/base/medicaments-v2.sqlite` (12 413 spécialités commercialisées, dont 7 233 en comprimé, gélule ou capsule d'après la dénomination). Une « couleur » ici est un mot de couleur trouvé dans le texte (blanc, jaune, rose, rouge, bleu, vert, orange, brun, marron, gris, violet, beige, crème, ivoire, pêche, etc.).

| Spécialités commercialisées en comprimé, gélule ou capsule | Nombre | Part |
|---|---|---|
| Total | 7 233 | 100 % |
| Avec RCP dans le jeu | 7 084 | 98 % |
| Avec notice dans le jeu | 7 077 | 98 % |
| Couleur dans la rubrique 3 du RCP | 5 093 | 70 % |
| Couleur dans la notice | 4 441 | 61 % |
| Couleur dans l'un ou l'autre | 5 166 | 71 % |

Sur tout le jeu (toutes spécialités en comprimé, gélule ou capsule, 18 406 RCP avec rubrique 3) : 11 878 citent une couleur, 13 048 un mot de forme, 5 712 une dimension en mm, 4 193 la sécabilité, 7 553 une gravure ou inscription.

Les textes sans couleur sont surtout des génériques et d'anciennes AMM nationales dont la rubrique se limite à « Comprimé pelliculé. » ou « Ce médicament se présente sous forme de comprimé ». Aucune autre source ouverte trouvée ne comble ce trou (voir section 5).

## 4. Ramener le texte à nos formes et deux couleurs

Essai naïf par mots-clés sur les 7 469 spécialités commercialisées en comprimé, gélule, capsule ou sachet, texte du RCP et de la notice mis bout à bout :

- `SACHET` : mot « sachet », « poudre » ou « granulé » dans la dénomination.
- `GELULE` : « gélule » ou « capsule molle » dans la dénomination ou le texte.
- `OVALE` : « ovale », « oblong », « ovoïde », « elliptique », « en forme de capsule », « amande ».
- `ROND` : « rond », « circulaire », « discoïde ».
- Couleurs : mots de couleur ramenés à une douzaine de teintes, dans l'ordre d'apparition, après avoir retiré ce qui suit « encre », « impression », « inscription », « gravure », « marqué ».

| Résultat | Nombre | Part |
|---|---|---|
| Forme trouvée | 5 472 | 73 % |
| Au moins une couleur | 5 260 | 70 % |
| Forme et couleur | 4 887 | 65 % |
| Plus de deux couleurs trouvées (à arbitrer) | 429 | 6 % |
| Sécabilité mentionnée (dénomination ou texte) | 1 700 | 23 % |

`DEMI` n'est pas un aspect de la source : c'est un demi-comprimé à prendre. La source dit seulement si le comprimé est sécable (« sécable », « barre de cassure », « quadrisécable »), ce qui autorise à proposer `DEMI`.

Cas qui marchent tels quels : « Comprimé blanc, ovale, biconvexe » (Fusidate de sodium Zentiva) donne `OVALE`, blanc ; « Gélule bleu pâle et blanche » (Fluconazole Evolugen 50 mg) donne `GELULE`, bleu et blanc ; « Gélule rose clair (corps) et marron (tête) » (Oxycodone Sandoz 20 mg) donne `GELULE`, rose et brun. Sur 462 gélules à deux couleurs, 329 précisent tête et corps, ce qui permet d'ordonner les deux couleurs.

Pièges rencontrés, avec exemples réels :

- **Encre et gravure** : « Gélule blanche et orange, portant en noir la mention « PGB 75 » » (Prégabaline Biogaran 75 mg) ; l'encre noire n'est pas une couleur du comprimé. Le filtre sur « encre », « impression », « portant en » enlève la plupart des cas, pas tous.
- **Contenu visible** : « Gélule avec tête jaune opaque et un corps transparent contenant des microgranules sphériques blancs » (Tramadol Arrow LP 200 mg) ; « contenant des microgranules [...] orange à brun foncé » (Lansoprazole Arrow 15 mg orodispersible).
- **Plaquettes à plusieurs comprimés** : « 21 comprimés pelliculés blancs et 7 comprimés pelliculés rouges » (Optilova) ; un seul aspect par CIS ne suffit pas pour les pilules.
- **Fourchettes de teinte** : « blanc à blanc cassé », « blanc cassé à crème clair » (Kétoconazole Esteve) ; il faut garder la première teinte.
- **Formes hors liste** : « en forme de larme » (Cozaar 100 mg), triangulaire, hexagonal, losange ; à ramener à la forme la plus proche ou laisser au réglage manuel.
- **Documents multi-dosages** : les notices EMA décrivent tous les dosages à la suite (la notice de Xarelto 20 mg commence par « Les comprimés pelliculés de Xarelto 15 mg sont ronds, de couleur rouge »). Il faut choisir le paragraphe du bon dosage. Le RCP de Xarelto 20 mg, lui, décrit bien le 20 mg.
- **Textes sans aspect** : 29 % des spécialités commercialisées, voir section 3.

Conclusion : le texte se ramène à une forme et deux couleurs pour environ deux tiers des spécialités avec des règles simples ; quelques règles de plus amélioreront ce chiffre, mais une valeur déduite automatiquement reste une proposition. Pour une appli de vérification des prises, l'aspect proposé doit rester modifiable par l'utilisateur, et le reste des spécialités garde le réglage manuel.

## 5. Autres sources examinées

| Source | Ce qu'elle apporte | Pourquoi elle ne convient pas |
|---|---|---|
| ANSM Open Data (datapackage) | dénomination avec la forme (« comprimé pelliculé sécable ») | aucun champ couleur ou forme du comprimé dans les 30 tables (`docs/research/ansm-identification-medicament.md`). La dénomination donne `GELULE`, `SACHET` et la sécabilité, pas la couleur ni rond ou ovale |
| BDPM (fichiers texte) | champ « forme pharmaceutique » | même limite : forme galénique, pas d'aspect ; fermeture annoncée (`docs/research/sources-base-medicaments.md`) |
| Thériaque (CNHIM) | base agréée HAS, consultation gratuite pour les professionnels | intégration sous licence commerciale ; je n'ai pas trouvé de source qui dise si elle décrit l'aspect ([lonasante.com](https://www.lonasante.com/theriaque/), [HAS](https://has-sante.fr/jcms/c_2790851/en/bases-de-donnees-sur-les-medicaments-ayant-recu-un-agrement-has)) |
| Pillbox (NLM) et SPL DailyMed (FDA) | couleur, forme, gravure structurées (`SPLCOLOR`, `SPLSHAPE`, `SPLIMPRINT`) | médicaments américains uniquement ; Pillbox est retiré depuis janvier 2021 ([NLM](https://www.nlm.nih.gov/pubs/techbull/ja20/ja20_pillbox_discontinue.html), [data.gov](https://catalog.data.gov/dataset/pillbox-retired-january-28-2021)) |

Je n'ai pas trouvé d'autre jeu ouvert qui décrive l'aspect des spécialités françaises de façon structurée. Je n'ai pas cherché du côté des bases commerciales (Vidal, Claude Bernard), fermées par nature.

## 6. Recommandation

1. **Source : le jeu HTML Info Médicament, rubrique 3 du RCP d'abord, notice en complément.** Le RCP se découpe de façon fiable (29 988 sur 30 004) ; la notice ajoute des couleurs absentes du RCP (Levothyrox) et précise tête et corps des gélules.
2. **Traitement au build, pas dans l'appli** : le script de `base-medicaments` télécharge les deux fichiers (800 Mo gzip, à lire en flux), extrait le texte, en déduit une proposition `forme`, `couleur`, `couleurSecondaire`, `secable`, et n'embarque que ce résultat, avec éventuellement la phrase source pour l'afficher. Gain de taille négligeable pour la base.
3. **Dans l'appli, une proposition modifiable** : l'aspect déduit pré-remplit `Apparence`, l'utilisateur corrige. Sans texte exploitable (29 % des commercialisées), on garde la forme déduite de la dénomination (`GELULE`, `SACHET`, sécable) et la couleur par défaut.
4. **Avant de l'embarquer, lever la licence** : la licence du jeu n'est pas précisée. À demander à Info Médicament (ou à l'ANSM), et à consigner dans un ADR comme pour ADR 0016.

## Sources

- Jeu « RCP et notices de médicaments en HTML - Info Médicament » : https://www.data.gouv.fr/datasets/6b11790d02a9f31912db8895/ (API : `https://www.data.gouv.fr/api/1/datasets/6b11790d02a9f31912db8895/`)
- Manifeste de l'instantané `20261208T103550Z-aeae274b3758` : `https://www.data.gouv.fr/api/1/datasets/r/fafa792c-7a09-4d0f-800f-59f40d6838fb`
- RCP : `https://www.data.gouv.fr/api/1/datasets/r/042c0710-785a-4501-a464-4d339dd74a03`
- Notices : `https://www.data.gouv.fr/api/1/datasets/r/e70c0be0-ac3a-4a05-accd-7e75d38659f5`
- ANSM Open Data et BDPM : `docs/research/ansm-identification-medicament.md`, `docs/research/sources-base-medicaments.md`, `docs/adr/0016-base-medicaments-depuis-ansm-open-data.md`
- Pillbox retiré : https://www.nlm.nih.gov/pubs/techbull/ja20/ja20_pillbox_discontinue.html
- Thériaque : https://www.lonasante.com/theriaque/ et https://has-sante.fr/jcms/c_2790851/en/bases-de-donnees-sur-les-medicaments-ayant-recu-un-agrement-has
