# Que peut-on lire automatiquement d'une ordonnance sur le téléphone ?

Recherche pour l'issue #3. Contrainte de départ : PRD section 9, tout marche hors ligne et les données de santé restent sur le téléphone (pas de compte, pas de serveur).

Date de la recherche : décembre 2026. Les sources sont citées à chaque point. Quand une source primaire n'a pas pu être consultée ou ne dit rien, c'est écrit.

## En bref

- **Ordonnance imprimée + ML Kit Text Recognition v2** : faisable entièrement sur le téléphone. La reconnaissance du texte lui-même devrait être bonne sur un document imprimé net. Le vrai travail est ailleurs : transformer des lignes de texte en (médicament, dosage, posologie). Google ne publie aucun chiffre de fiabilité, il faudra mesurer sur de vraies ordonnances. Une saisie à valider par l'utilisateur reste obligatoire.
- **Ordonnance manuscrite** : Google ne dit rien sur l'écriture manuscrite pour Text Recognition v2. Rien ne permet d'annoncer une fiabilité. À considérer comme non supporté tant qu'on n'a pas testé.
- **QR code de l'ordonnance numérique** : il ne contient pas l'ordonnance, seulement un **numéro unique de prescription**. Le contenu est dans une base de l'Assurance Maladie accessible aux professionnels via leur logiciel "Ségur". Lire le QR code hors ligne est trivial, mais ça ne donne qu'un identifiant inutilisable seul. Une appli patient n'a pas accès au téléservice.
- **Autres pistes hors ligne** : Gemini Nano via ML Kit GenAI (le Galaxy S25 est listé), qui accepte une image et peut structurer le texte ; le recoupement avec la base médicaments embarquée (ADR 0003) pour fiabiliser le nom ; le code Data Matrix des boîtes (CIP13) plutôt que l'ordonnance.

## 1. Reconnaissance de texte sur l'appareil (ML Kit Text Recognition v2)

### Ce que dit Google

Source : [Text Recognition v2, guide Android](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) et [présentation v2](https://developers.google.com/ml-kit/vision/text-recognition/v2).

- **Écritures supportées** : latin (option par défaut), chinois, devanagari, japonais, coréen. Le français est couvert par le modèle latin.
- **Deux façons d'embarquer le modèle** :
  - *bundled* : `com.google.mlkit:text-recognition:16.0.1`, modèle lié dans l'APK, disponible tout de suite, environ **4 Mo par écriture et par architecture** ;
  - *unbundled* : `com.google.android.gms:play-services-mlkit-text-recognition:19.0.2`, environ 260 Ko, le modèle est téléchargé par les Google Play Services. Les requêtes faites avant la fin du téléchargement ne renvoient rien.
- **Sur l'appareil** : le modèle est soit dans l'appli, soit téléchargé sur l'appareil, l'inférence est locale. La page v2 ne contient pas de phrase explicite "fonctionne hors ligne", contrairement à la page Barcode Scanning (voir plus bas). Le fonctionnement hors ligne de la version *bundled* découle du fait que le modèle est dans l'APK ; je ne l'ai pas vu écrit noir sur blanc.
- **Android minimum** : API 23.
- **Sortie structurée** : blocs, lignes, éléments (mots), symboles, avec boîtes englobantes, rotation, langue détectée et **score de confiance** à chaque niveau. Google ne dit pas comment interpréter ces scores ni quel seuil utiliser.
- **Conditions de prise de vue** : idéalement au moins 16x16 pixels par caractère, sans gain au-delà de 24x24. Pour une page format lettre, Google cite environ 720x1280. Un flou de mise au point dégrade la précision, il faut alors redemander une photo.
- **Manuscrit** : aucune mention sur ces pages. La reconnaissance d'écriture "Digital Ink" de ML Kit ne s'applique pas : elle travaille sur des tracés dessinés à l'écran, pas sur des photos ([Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition) : "If you need to read text from images taken with the camera, use the Text Recognition API").

### Ce que ça veut dire pour une ordonnance française imprimée

- **Lecture du texte** : une ordonnance imprimée est un cas favorable (fond clair, police d'imprimante, une page). Google ne publie **aucun taux d'erreur**, donc pas de chiffre à annoncer. À mesurer sur un jeu de vraies ordonnances.
- **Extraction (nom, dosage, posologie)** : ML Kit rend du texte et sa position, pas du sens. Il faut ensuite :
  - repérer le nom du médicament : le plus fiable est de chercher les mots reconnus dans la base médicaments embarquée (ADR 0003), avec tolérance aux fautes de lecture ;
  - lire le dosage (ex. "500 mg", "1 g") : motifs réguliers simples ;
  - lire la posologie ("1 comprimé matin et soir pendant 7 jours", "3 fois par jour") : formulation libre, propre à chaque prescripteur et à chaque logiciel. C'est la partie la plus fragile. Pas de source qui chiffre cette difficulté.
- Hypothèse non vérifiée : depuis la généralisation de la prescription en DCI, beaucoup d'ordonnances imprimées portent la DCI plutôt que le nom commercial, ce qui complique le rapprochement avec une base indexée par nom de spécialité. À vérifier sur les champs gardés dans la base embarquée.
- **Conséquence produit** : l'OCR peut **préremplir** le formulaire de traitement, jamais le valider seul. Un écran de relecture est indispensable (erreur de dose = risque réel).
- **Taille** : la version *bundled* (environ 4 Mo par architecture) pèse plus que la base médicaments (environ 3 Mo, PRD section 9). La version *unbundled* est légère mais dépend des Google Play Services et d'un premier téléchargement réseau. Sur un Galaxy S25 les Play Services sont présents ; la distribution hors Play Store (ADR 0002) n'empêche pas a priori d'utiliser les Play Services, mais je ne l'ai pas vérifié dans une source.

### Ordonnance manuscrite

Aucune source Google ne revendique la lecture de l'écriture manuscrite pour Text Recognition v2. Je ne peux pas donner de fiabilité attendue. Vu la lisibilité habituelle des ordonnances manuscrites, partir du principe que ça ne marchera pas, et le vérifier par un test rapide si le sujet compte.

## 2. Ordonnance numérique et QR code

### Ce que contient le QR code

- La doctrine du numérique en santé (ANS) décrit : le logiciel du prescripteur génère un identifiant unique de prescription et un QR code ; le patient reçoit une version papier portant un QR code qui contient cet identifiant ([esante.gouv.fr, doctrine ordonnance numérique](https://esante.gouv.fr/doctrine/ordonnance-numerique), contenu repris par le moteur de recherche, la page elle-même n'a pas pu être chargée par mon outil).
- L'Ordre des pharmaciens : le QR code correspond à "un numéro unique de prescription" ; en le scannant, ou en tapant le numéro à la main, le pharmacien accède à la prescription "de manière sécurisée grâce à son logiciel métier référencé Ségur", via le téléservice de l'Assurance Maladie ([Ordre des pharmaciens, "L'ordonnance numérique : comment ça marche ?", 18/09/2025](https://www.ordre.pharmacien.fr/les-communications/focus-sur/les-actualites/l-ordonnance-numerique-comment-ca-marche)).
- G_NIUS (ANS) : la base des e-prescriptions est "hébergée et sécurisée par l'Assurance Maladie" ; le numéro unique figure sous le QR code ([G_NIUS, Digital prescription](https://gnius.esante.gouv.fr/en/regulations/regulation-profiles/digital-prescription)).
- Une source secondaire (Le Quotidien du pharmacien) parlerait de 18 caractères ; je n'ai pas pu le confirmer (article payant, pas de source primaire trouvée). **Format exact du numéro : non confirmé.**
- Le QR code est à usage unique côté délivrance : une fois le traitement délivré, il est désactivé ([Le Quotidien du pharmacien, 24/11/2022](https://www.lequotidiendupharmacien.fr/exercice-pro/ordonnance-numerique-une-revolution-au-comptoir)).

**Conclusion** : le QR code est un **identifiant**, pas le contenu. Le lire ne demande aucun service tiers (ML Kit Barcode Scanning lit le QR code et le Data Matrix entièrement sur l'appareil, "doesn't require a network connection", [Barcode Scanning](https://developers.google.com/ml-kit/vision/barcode-scanning)). Mais sans appel au téléservice, l'identifiant ne donne ni médicament, ni dose, ni posologie.

### Une appli patient peut-elle accéder au contenu ?

- **Téléservice de l'Assurance Maladie** : réservé aux logiciels professionnels. G_NIUS indique que les éditeurs obtiennent les spécifications auprès du GIE SESAM-Vitale, signent une convention et font vérifier leurs développements par le CNDA ([G_NIUS](https://gnius.esante.gouv.fr/en/regulations/regulation-profiles/digital-prescription)). Rien n'indique une ouverture aux applis patients. Je n'ai trouvé aucune source qui l'autorise.
- **Mon espace santé** : l'ordonnance numérique est versée automatiquement dans le DMP et le patient la retrouve dans Mon espace santé ([G_NIUS](https://gnius.esante.gouv.fr/en/regulations/regulation-profiles/digital-prescription)). Un service tiers peut, avec l'accord du patient, lire des documents s'il est **référencé** au catalogue Mon espace santé (plus de 150 critères, [Référencement Mon espace santé](https://esante.gouv.fr/produits-et-services/referencement-mon-espace-sante)). C'est un service en ligne, un appel réseau vers une plateforme publique, et une démarche de référencement d'éditeur : incompatible avec le cadre du projet (appli perso, pas de serveur). Je n'ai pas vérifié si une appli sans serveur pourrait être référencée.
- **Textes** : loi n° 2019-774 du 24 juillet 2019 (art. 55), ordonnance n° 2020-1408 du 18 novembre 2020, décret du 20 décembre 2023 (G_NIUS cite à la fois 2023-1210 et 2023-1222, contradiction non levée : Légifrance a refusé mon accès automatisé). Je n'ai pas lu ces textes directement, donc je ne peux pas affirmer ce qu'ils disent sur l'accès des applis patients.
- **Ce qui reste utilisable** : le papier remis au patient reste une ordonnance imprimée lisible. On retombe donc sur la piste 1 (OCR), le QR code n'apporte rien de plus hors ligne.
- Calendrier : généralisation prévue au 31 décembre 2024, objectif non tenu, 2025-2026 consacrées au déploiement chez les prescripteurs et officines ([Ordre des pharmaciens](https://www.ordre.pharmacien.fr/les-communications/focus-sur/les-actualites/l-ordonnance-numerique-comment-ca-marche), [G_NIUS](https://gnius.esante.gouv.fr/en/regulations/regulation-profiles/digital-prescription)).

Page ameli.fr dédiée : je n'en ai pas trouvé d'accessible (recherche infructueuse, une URL testée en 404). Les informations ci-dessus viennent de l'ANS (esante.gouv.fr, G_NIUS) et de l'Ordre des pharmaciens.

## 3. Autres pistes hors ligne

- **Gemini Nano via ML Kit GenAI (Prompt API)** : modèle génératif sur l'appareil, entrée texte ou image + texte, API "Generally Available" pour le prompt de base ; sortie structurée encore expérimentale ([Prompt API](https://developers.google.com/ml-kit/genai/prompt/android)). Google indique que les données sont traitées localement et que la fonction reste la même sans connexion fiable ; la gamme Galaxy S25 est listée parmi les appareils compatibles ([ML Kit GenAI](https://developers.google.com/ml-kit/genai)). Limites : dépend d'AICore, usage au premier plan seulement, quotas batterie, sorties variables d'une version de modèle à l'autre, **support du français non documenté** sur la page générale. Usage possible : donner le texte OCR (ou la photo) et demander un JSON (médicament, dose, posologie). Intéressant pour la posologie en langage libre, mais à tester, et toujours avec relecture humaine. Le premier téléchargement du modèle : non précisé par Google.
- **Recoupement avec la base médicaments embarquée** (ADR 0003) : c'est ce qui fiabilisera le plus le nom et le dosage, quelle que soit la méthode de lecture.
- **Data Matrix des boîtes de médicaments** : lu hors ligne par ML Kit Barcode Scanning ([source](https://developers.google.com/ml-kit/vision/barcode-scanning)). Hypothèse non vérifiée ici : le code des boîtes porte le CIP13, qui identifie la présentation exacte dans la base embarquée. Ça ne donne pas la posologie, mais c'est une saisie du médicament beaucoup plus sûre que l'OCR. À traiter dans une recherche séparée si utile.
- Le "Google code scanner" de ML Kit ne demande pas la permission caméra ([source](https://developers.google.com/ml-kit/vision/barcode-scanning)) ; il passe par les Play Services.

## Points non confirmés

- Fiabilité chiffrée de ML Kit sur ordonnance imprimée : aucune donnée publique, à mesurer.
- Manuscrit : aucune revendication de Google.
- Format exact (longueur) du numéro unique de prescription.
- Numéro exact du décret de décembre 2023 (2023-1210 ou 2023-1222).
- Support du français par Gemini Nano via ML Kit GenAI.
- Possibilité de référencer au catalogue Mon espace santé une appli sans serveur.
