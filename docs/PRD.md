# PRD - mediplanner

Application Android de gestion de la prise de médicaments : stock, passages en pharmacie, rappels de prise et historique. Le remplissage des piluliers viendra en V2.

- Version : 1.0
- Date : 6 décembre 2026
- Statut : validé pour démarrage

---

## 1. Contexte et problème

Je prends plusieurs médicaments chaque jour, sur ordonnance. Trois difficultés reviennent :

1. **Savoir quoi demander en pharmacie.** Les boîtes ne contiennent pas toutes le même nombre d'unités (28, 30, 90...) et la pharmacie remplace souvent un médicament par un générique au conditionnement différent. Résultat : à chaque passage, on n'a pas besoin de toute l'ordonnance, et il est difficile de savoir quels médicaments demander et en quelle quantité.
2. **Suivre un stock éclaté.** Les médicaments sont répartis entre des boîtes fermées, des boîtes entamées (parfois dans des lieux différents), un pilulier à la maison et des petits récipients que je garde sur moi pour les prises à l'extérieur.
3. **Être sûr d'avoir pris mes médicaments à l'heure**, et en garder une trace.

## 2. Objectifs

- Savoir à tout moment combien de jours de traitement il me reste, médicament par médicament.
- Arriver en pharmacie avec la liste exacte de ce qu'il me manque, exprimée avec les noms de mon ordonnance.
- Préparer piluliers et récipients sans calcul mental (V2).
- Ne pas oublier de prise grâce à des rappels qui montent en intensité.
- Garder un historique fiable des prises et des mouvements de stock.

### Indicateurs de réussite

- Aucune rupture de stock non anticipée sur 3 mois d'usage.
- Taux de prises validées à l'heure (moins de 30 min de retard) supérieur à 95 %.
- Écart entre stock calculé et stock réel constaté inférieur à 2 unités par médicament lors d'un inventaire.

### Hors objectifs

- Remplacer un avis médical ou pharmaceutique.
- Gérer plusieurs patients (voir v2).
- Échanger des données avec un médecin, une pharmacie ou un service tiers.

## 3. Utilisateur

Un seul utilisateur : un patient sous traitement chronique, autonome, qui utilise un pilulier et des récipients nomades. Il est à l'aise avec un smartphone Android.

Le modèle de données ne doit pas empêcher l'ajout ultérieur de plusieurs profils.

## 4. Glossaire

| Terme | Définition |
|---|---|
| **Ordonnance** | Prescription d'un médecin : date, prescripteur, fin de validité, liste de lignes. |
| **Ligne d'ordonnance** | Un médicament prescrit, tel qu'écrit sur l'ordonnance (ex. "Kardégic 75 mg"), avec sa posologie. C'est l'unité de référence pour le stock et la liste pharmacie. |
| **Produit** | Médicament réellement délivré (nom commercial, ex. "Aspirine Biogaran 75 mg"), identifié par son code CIP13 quand il est connu. Un produit est rattaché à une ligne d'ordonnance. |
| **Équivalence** | Lien mémorisé entre un produit et une ligne d'ordonnance, avec un ratio. |
| **Ratio** | Nombre d'unités de ligne représentées par 1 unité de produit. Exemple : ligne en 100 mg, produit en 50 mg, ratio = 0,5. Valeur par défaut : 1. |
| **Boîte** | Une boîte physique d'un produit : nombre d'unités initial, unités restantes, statut (fermée, entamée, vide), lieu optionnel. |
| **Contenant** | Hors V1. Pilulier, réserve, récipient nomade ou autre. Contient des quantités de médicaments, sorties des boîtes. |
| **Contenant principal** | Hors V1. Le contenant utilisé par défaut à la validation d'une prise (en général le pilulier de la maison). |
| **Moment** | Créneau horaire global (matin, midi, soir, coucher) auquel l'utilisateur associe une heure. |
| **Prise** | Occurrence planifiée d'un moment, un jour donné, avec les médicaments à prendre. Statuts : à venir, prise, en retard, manquée. |
| **Mouvement** | Toute variation de stock : entrée de boîte, ouverture, prise, ajustement. Le remplissage d'un contenant s'y ajoutera avec les contenants (hors V1). |

## 5. Modèle de stock

En V1, le stock tient sur un seul niveau, les boîtes ; il n'y a pas de contenants (voir §10) :

```
Boîtes (fermées / entamées)  --prise-->  consommé
```

- **Valider une prise** décompte les boîtes de la ligne, selon la règle §8.5.
- **Stock total d'une ligne** = somme, convertie en unités de ligne via le ratio, des unités restantes dans les boîtes non vides.

Les quantités acceptent les fractions (demi-comprimé).

En V2, les contenants (pilulier, réserve, récipient nomade) ajouteront un second niveau : remplir un contenant y transférera des unités des boîtes, la prise décomptera le contenant d'où elle a été prise, et le stock d'une ligne comptera aussi ce qu'ils contiennent.

## 6. Parcours utilisateur

### 6.1 Premier lancement

Parcours guidé en 2 étapes. Chaque étape peut être sautée et reprise plus tard.

1. Saisir l'ordonnance en cours et ses lignes.
2. Scanner les boîtes déjà à la maison, en indiquant celles qui sont entamées et ce qu'il y reste.

Rien d'autre n'est demandé. Les heures des moments partent de valeurs par défaut (8h00, 12h30, 19h30, 22h30) et se règlent ensuite dans les réglages. Aucune permission n'est demandée au lancement : les rappels se configurent depuis la section « Rappels » des réglages (voir §9).

### 6.2 Passage en pharmacie

1. Avant ou pendant le passage, j'ouvre la **liste pharmacie** : elle affiche les lignes d'ordonnance à demander et le nombre de boîtes conseillé.
2. Une fois servi, je **scanne chaque boîte reçue** (Datamatrix).
3. L'appli identifie le produit et propose la ligne d'ordonnance correspondante (équivalence déjà mémorisée, sinon groupe générique).
4. Je confirme la ligne et le nombre d'unités de la boîte.
5. La boîte entre en stock avec le statut "fermée".

Si le scan échoue ou si le produit est absent de la base, je saisis le produit à la main.

### 6.3 Remplissage d'un contenant

Hors V1 (voir §10).

1. Je choisis un contenant à remplir.
2. L'appli affiche, pour chaque médicament, la quantité à ajouter : cible - contenu actuel.
3. Pour chaque médicament, elle propose une boîte source : une boîte entamée en priorité, sinon une boîte fermée. Je peux changer la boîte proposée.
4. Si la boîte source ne suffit pas, l'appli la passe en "vide" et me demande d'en ouvrir une autre.
5. Je valide : les boîtes sont décomptées, le contenant est crédité.

### 6.4 Prise de médicaments

1. À l'heure du moment, je reçois une notification courte : le moment, l'heure et le nombre de médicaments, sans leur nom. Le détail est dans l'appli.
2. Depuis la notification, sans déverrouiller le téléphone :
   - **« Pris »** note toute la prise, à l'heure actuelle, et la notification disparaît ;
   - **« Reporter 15 min »**, sur l'alarme seulement, coupe la sonnerie et les rappels pendant 15 minutes.

   Toucher la notification ouvre l'accueil sur cette prise.
3. Si je n'ai pas tout pris, je le dis dans l'appli : sur l'accueil, je touche les médicaments que je n'ai pas pris, puis je maintiens la pastille.
4. Sans réponse de ma part, l'escalade continue (PRI-7) : relance, puis alarme plein écran.
5. Pendant 24 heures, je peux modifier la prise (heure réelle, médicaments pris ou non) ou l'annuler.

### 6.5 Changement d'ordonnance

1. Je saisis la nouvelle ordonnance.
2. L'appli propose de reprendre les lignes de la précédente, avec leurs équivalences et leur posologie.
3. L'ancienne ordonnance passe en "archivée".
4. Un médicament qui n'est plus prescrit sort du planning de prises. Ses boîtes restent en stock, avec la mention "hors traitement".

## 7. Exigences fonctionnelles

### 7.1 Ordonnances

- **ORD-1** Créer, modifier et archiver une ordonnance : date, prescripteur, date de fin de validité.
- **ORD-2** Ajouter des lignes : nom, dosage, forme, posologie par moment (ex. matin 1, soir 0,5), rythme.
- **ORD-3** Rythmes gérés : tous les jours, certains jours de la semaine, "si besoin". Une ligne "si besoin" peut avoir un délai à laisser entre deux prises, de 1 h à 24 h, recopié de l'ordonnance : l'appli n'en propose jamais.
- **ORD-4** (V2) Forcer une heure spécifique pour une ligne (ex. Lévothyrox à 7h, à jeun) à la place de l'heure du moment.
- **ORD-5** Alerte 30 jours avant la fin de validité de l'ordonnance active (délai réglable).
- **ORD-6** Reprendre les lignes d'une ordonnance précédente lors d'un renouvellement.

### 7.2 Produits et équivalences

- **PRO-1** Identifier un produit par scan du Datamatrix de la boîte (lecture du CIP13).
- **PRO-2** Retrouver depuis le CIP13, dans la base embarquée : nom du produit, libellé du conditionnement, nombre d'unités par boîte, groupe générique.
- **PRO-3** Saisir un produit à la main quand le scan ou la base ne donnent rien.
- **PRO-4** Suggérer la ligne d'ordonnance correspondante à partir du groupe générique. L'utilisateur confirme ou choisit une autre ligne.
- **PRO-5** Mémoriser l'équivalence confirmée (produit, ligne, ratio) pour les boîtes suivantes.
- **PRO-6** Saisir ou modifier le ratio d'une équivalence (1 par défaut).
- **PRO-7** Le nombre d'unités par boîte lu dans la base est toujours présenté pour confirmation, jamais appliqué sans validation.

### 7.3 Boîtes

- **BOI-1** Ajouter une boîte : produit, nombre d'unités, statut initial (fermée ou entamée avec unités restantes).
- **BOI-2** Ouvrir une boîte (fermée vers entamée). Plusieurs boîtes entamées sont possibles pour une même ligne.
- **BOI-3** Indiquer un lieu libre sur une boîte (ex. "maison", "bureau").
- **BOI-4** Quand j'ouvre une boîte alors que l'appli pense qu'il reste des unités dans une autre boîte entamée de la même ligne, l'appli me demande combien il en reste vraiment : 0 (la boîte passe en vide, l'écart est tracé en ajustement) ou N (la boîte reste en stock).
- **BOI-5** Une boîte à 0 unité passe automatiquement en "vide".

### 7.4 Contenants

Hors V1 (voir §10).

- **CON-1** Créer un contenant : nom, type indicatif (pilulier, réserve, nomade, autre).
- **CON-2** Désigner un contenant principal (un seul à la fois).
- **CON-3** Définir une quantité cible par médicament et par contenant. Pour un pilulier, la cible peut se calculer à partir du planning sur N jours, ou se saisir à la main.
- **CON-4** Remplir un contenant selon le parcours 6.3.
- **CON-5** Rappel de remplissage pour les contenants de type nomade uniquement, quand la quantité d'un médicament passe sous un seuil réglable (par défaut : moins d'un jour de traitement).
- **CON-6** Vider ou corriger le contenu d'un contenant à la main, avec une raison (voir STK-3).

### 7.5 Stock et liste pharmacie

- **STK-1** Afficher le stock de deux façons :
  - **par ligne d'ordonnance** : stock total en unités de ligne et nombre de jours de couverture ;
  - **par produit réel** : détail des boîtes, avec les vrais noms (et des contenants en V2).
- **STK-2** Alerte "stock bas" quand la couverture d'une ligne passe sous un seuil (7 jours par défaut, réglable).
- **STK-3** Ajuster le stock d'une boîte à la main avec une raison : inventaire, perte, casse, jeté, autre. Le contenu d'un contenant s'ajustera de même en V2 (CON-6).
- **STK-4** Générer la liste pharmacie selon les règles de la section 8.
- **STK-5** Pour une ligne "si besoin", définir un seuil minimum (en unités ou en boîtes) qui déclenche son apparition dans la liste pharmacie.

### 7.6 Prises et rappels

- **PRI-1** Générer chaque jour une prise par moment qui a au moins une ligne des ordonnances actives, à l'heure du moment ce jour-là (heures habituelles, ou heures alternatives certains jours). Pas d'heure forcée par ligne en V1.
- **PRI-2** Valider une prise par moment, avec la possibilité de décocher un médicament.
- ~~**PRI-3**~~ Retiré : plus de contenant à choisir à la prise.
- **PRI-4** Déclarer une prise "si besoin" à tout moment, en ajustant la dose. Le délai entre deux prises informe seulement, il ne bloque jamais une prise. Pas de maximum par jour.
- **PRI-5** Une prise n'est jamais bloquée. Elle décompte la dose de chaque ligne prise dans les boîtes de la ligne, selon la règle §8.5, sans rien demander. Si les boîtes sont vides selon l'appli, ou si la ligne n'a aucune boîte, la prise est enregistrée quand même, le stock reste à 0, aucun message n'apparaît et aucun écart n'est tracé.
- **PRI-6** Valider une prise après coup en corrigeant l'heure réelle.
- **PRI-7** Séquence d'escalade, à délais fixes en V1 :

  | Délai après l'heure prévue | Action |
  |---|---|
  | 0 | Notification avec un son propre à l'appli, au volume des notifications (muette en silencieux) |
  | +15 min | Relance de la notification, avec son ; la prise passe en retard |
  | +30 min | Alarme plein écran, sonnerie d'alarme même en silencieux ou Ne pas déranger ; elle sonne 1 min puis se tait, la notification reste |
  | toutes les 15 min ensuite | L'alarme revient |
  | +2 h | Prise manquée : fin des rappels, notification silencieuse « manquée » |

  « Reporter » n'existe que sur l'alarme : avant elle, le rappel suivant arrive de lui-même. Il coupe les rappels 15 minutes, puis l'escalade reprend à l'étape que l'horloge a atteinte ; il ne repousse jamais le passage en manquée. Les prises qui en sont à l'étape alarme en même temps partagent une seule alarme.
- **PRI-8** (V2) Option par ligne : "alarme plein écran directement", pour les traitements critiques.
- **PRI-9** Les actions de la notification fonctionnent sans déverrouiller l'appli.

### 7.7 Historique

- **HIS-1** Calendrier des prises avec leur statut : prise à l'heure, en retard, manquée.
- **HIS-2** Taux d'observance par ligne et global, sur une période choisie.
- **HIS-3** Journal des mouvements de stock (entrée de boîte, ouverture, prise, ajustement avec raison ; remplissage d'un contenant en V2), filtrable par médicament.

### 7.8 Réglages et données

- **REG-1** Heures des prises (heures habituelles, et heures alternatives certains jours), seuils d'alerte, horizon de la liste pharmacie. Les délais d'escalade ne se règlent pas en V1.
- **REG-2** Verrouillage de l'appli par empreinte ou code, en option, désactivé par défaut.
- **REG-3** Export et import manuels de toutes les données dans un fichier.
- **REG-4** Sauvegarde automatique Android (compte Google de l'utilisateur) activée.
- **REG-5** Mise à jour de la base médicaments embarquée : automatique, une fois par semaine en arrière-plan sur un réseau non facturé (Wi-Fi), et à la demande avec le bouton « Mettre à jour maintenant » des réglages, sur n'importe quel réseau, données mobiles comprises. Les réglages montrent la date des données, la dernière vérification réussie et le résultat du bouton.

## 8. Règles de calcul

### 8.1 Consommation journalière d'une ligne

```
conso_jour = (somme des doses par moment) x (nombre de jours de prise par semaine / 7)
```

Exemple : matin 1 + soir 0,5, du lundi au vendredi : (1 + 0,5) x 5/7 = 1,07 unité par jour.

Les lignes "si besoin" ont une consommation journalière nulle.

### 8.2 Stock total d'une ligne

```
stock_ligne = somme sur les boîtes non vides (unités restantes x ratio du produit)
```

En V2, s'y ajoutera la somme sur les contenants (quantité x ratio du produit).

### 8.3 Couverture et stock bas

```
couverture_jours = stock_ligne / conso_jour
stock bas si couverture_jours < seuil (7 par défaut)
```

### 8.4 Liste pharmacie

Pour une ligne planifiée, avec un horizon H (30 jours par défaut, réglable) :

```
besoin = conso_jour x H - stock_ligne
si besoin > 0 :
    boîtes = arrondi supérieur (besoin / (unités par boîte de référence x ratio))
```

L'unité par boîte de référence est celle de la dernière boîte reçue pour cette ligne. Si aucune boîte n'a encore été reçue, l'appli affiche seulement le besoin en unités.

Pour une ligne "si besoin" : elle apparaît dans la liste quand stock_ligne passe sous son seuil minimum.

La liste affiche le nom de la ligne d'ordonnance (ce qu'on demande au pharmacien) et le nombre de boîtes conseillé.

### 8.5 Choix de la boîte source

La règle vaut pour la prise et pour le remplissage d'un contenant (hors V1) :

1. Boîte entamée de la ligne. S'il y en a plusieurs, celle qui contient le moins d'unités.
2. Sinon, la boîte fermée entrée en stock en premier.

À la prise, l'utilisateur ne choisit rien : l'appli décompte selon cette règle. Au remplissage, il peut toujours choisir une autre boîte.

## 9. Contraintes non fonctionnelles

- **Plateforme** : Android, sur le téléphone de l'utilisateur (Samsung Galaxy S25). Stack : Kotlin + Jetpack Compose en natif, avec le cœur métier dans un module Kotlin pur, prêt à passer en Kotlin Multiplatform pour iOS (voir `docs/adr/0004`). Distribution par APK hors Play Store (voir `docs/adr/0002`).
- **Hors ligne** : toutes les fonctions marchent sans réseau, sauf la mise à jour de la base médicaments.
- **Données de santé** : stockées uniquement sur le téléphone. Pas de compte, pas de serveur, donc pas d'hébergement HDS à prévoir.
- **Rappels fiables** : les rappels doivent sonner à l'heure, même téléphone en veille, en silencieux ou en Ne pas déranger. Rien n'est demandé au lancement. Une section « Rappels », en haut des réglages, présente une liste de contrôle sur un seul écran. Chaque ligne a une phrase d'explication, son état (fait / à faire), mis à jour au retour dans l'appli, et un bouton qui ouvre le dialogue ou l'écran Android. Dans l'ordre :
  1. Notifications (valent aussi pour le rappel de stock bas) ;
  2. Batterie « Sans restriction » ;
  3. « Applis en veille », sur Samsung seulement, quand une alarme de prise est arrivée avec plus de 10 minutes de retard, hors redémarrage : la ligne ouvre la liste Samsung et reste « à vérifier » jusqu'à ce que l'utilisateur touche « C'est vérifié ». La liste « Applis jamais en veille » n'est pas demandée : une appli « Sans restriction » ne peut pas y figurer ;
  4. Plein écran, seulement s'il est coupé ;
  5. Volume des alarmes, seulement s'il est à zéro.

  Un bouton « Essayer l'alarme » programme une vraie alarme dans 1 minute, par le même chemin que les prises : elle montre les médicaments d'une vraie prise avec un bandeau « Essai », sans rien valider ni décompter. Si les rappels ne peuvent pas sonner (notifications refusées, plein écran coupé), un bandeau sur l'accueil ouvre la section « Rappels » et une pastille apparaît sur l'icône Réglages. S'ils sont seulement fragilisés (batterie, alarme en retard sur Samsung, volume à zéro), il n'y a que la pastille. Ni bandeau ni pastille tant qu'aucune prise n'est programmée. Les alarmes sont reposées après un redémarrage, une mise à jour de l'appli ou un changement d'heure ou de fuseau ; avant le premier déverrouillage qui suit un redémarrage, rien ne sonne (trou accepté). Détails techniques : `docs/research/rappels-android-fiables.md`.
- **Base médicaments** :
  - source : jeu "ANSM Open Data" publié sur data.gouv.fr, qui remplace la base publique des médicaments (BDPM) ;
  - contenu embarqué réduit aux champs utiles (CIP13, nom, conditionnement, unités par boîte, groupes génériques), environ 3 Mo ;
  - la licence impose de citer la source et la date de mise à jour dans l'appli.
- **Taille** : appli légère. La base embarquée ne doit pas dépasser quelques Mo.

## 10. Périmètre

### V1

Tout ce qui est décrit dans les sections 6 à 9, sauf ce qui est marqué hors V1 ou V2 :

- ordonnances simplifiées ;
- scan et équivalences ;
- boîtes multiples ;
- liste pharmacie ;
- rappels avec escalade ;
- historique et journal ;
- export/import.

Formes gérées : uniquement les formes qui se comptent à l'unité (comprimés, gélules, sachets).

### V2 et au-delà

- Contenants (pilulier, réserve, nomade), cible et remplissage : la prise décompte directement les boîtes en V1.
- Heure forcée pour une ligne (ORD-4) et alarme plein écran directe pour une ligne (PRI-8).
- Délais d'escalade réglables.
- Suivi des dates de péremption (lues dans le Datamatrix) et alertes associées.
- Suivi du reste à délivrer et des renouvellements d'une ordonnance.
- Export PDF/CSV de l'historique pour le médecin.
- Formes non unitaires : liquides, sprays, injections, patchs.
- Rythmes "tous les X jours" et posologies par paliers.
- Plusieurs profils (proche, enfant).
- Version iOS.

## 11. Questions ouvertes

1. **Date de bascule de la BDPM vers Info Médicament.** Elle serait annoncée pour janvier 2027, mais ce n'est pas confirmé. Sans impact si on part directement de l'open data ANSM.
2. **Sens exact du champ quantité dans la table des récipients ANSM.** On suppose qu'il donne le total d'unités de la boîte. C'est cohérent avec les exemples observés, mais ce n'est pas documenté. La confirmation par l'utilisateur (PRO-7) couvre ce risque.
3. **Correspondance des rôles des groupes génériques** entre l'ancienne base (types 0, 1, 2, 4) et l'open data ANSM. À vérifier au moment de construire le jeu embarqué.
4. ~~**Choix de la stack**~~ : tranché, voir `docs/adr/` (notamment ADR 0004).

---

## Annexe - Décisions prises pendant le cadrage

| # | Sujet | Décision |
|---|---|---|
| 1 | Utilisateurs | Un seul utilisateur, usage perso. Modèle ouvert au multi-profils. |
| 2 | Plateforme | Android. Kotlin natif, cœur métier portable vers iOS (ADR 0004). |
| 3 | Stockage | Local uniquement, sans compte ni serveur. |
| 4 | Unité de stock | Compteur d'unités par ligne d'ordonnance, fractions acceptées. |
| 5 | Génériques | Deux niveaux : ligne d'ordonnance et produit réel. Stock visible dans les deux vues. Liste pharmacie en lignes d'ordonnance. |
| 6 | Formes | Formes unitaires seulement en v1. |
| 7 | Ordonnance | Entité à part entière. Pas de reste à délivrer en v1. Alerte de fin de validité. |
| 8 | Liste pharmacie | Horizon réglable (30 j), alerte stock bas (7 j), conversion en boîtes. |
| 9 | Rythmes | Quotidien, jours de la semaine, "si besoin" avec un délai facultatif entre deux prises. |
| 10 | Base médicaments | Scan Datamatrix en v1. Jeu réduit d'environ 3 Mo issu de l'open data ANSM, embarqué et mis à jour par téléchargement. |
| 11 | Équivalences | Ratio entre produit et ligne, 1 par défaut. Équivalence de noms suggérée par groupe générique, confirmée, mémorisée. |
| 12 | Boîtes | Suivi boîte par boîte. Plusieurs boîtes entamées possibles, avec un lieu. |
| 13 | Pilulier | Le choix de la boîte se fait au remplissage, pas à la prise. |
| 14 | Contenants | Modèle unique (pilulier, réserve, nomade...) : quantité par médicament, cible optionnelle, pas de suivi par case ni par période. |
| 15 | Prise | Décompte le contenant choisi. Contenant principal par défaut. Jamais bloquée, écarts tracés. |
| 16 | Rappels | Notification, relances, alarme plein écran à 30 min, manquée à 2 h. Option alarme directe par ligne. |
| 17 | Rappels de remplissage | Uniquement pour les récipients nomades, sur seuil. |
| 18 | Ouverture d'une boîte | Si l'ancienne boîte devrait encore contenir des unités, demander ce qu'il reste. |
| 19 | Historique | Calendrier, observance, journal des mouvements. Export en v2. |
| 20 | Ajustements | Correction manuelle avec raison. |
| 21 | Posologie | Moments globaux à heure réglable, heure forcée possible par ligne. |
| 22 | Renouvellement | Reprise des lignes, ancienne ordonnance archivée, médicament arrêté "hors traitement". |
| 23 | Péremption | Hors v1. |
| 24 | Sauvegarde | Sauvegarde auto Android + export/import manuel. |
| 25 | Verrouillage | Empreinte ou code, en option. |
| 26 | Premier lancement | Parcours guidé en 4 étapes, chacune peut être sautée. |

Les décisions 13 à 17, 21 et 26 ont été revues par la spec de la prise (#93) : pas de contenants en V1, prise qui décompte les boîtes, escalade à délais fixes, pas d'heure forcée, premier lancement en 2 étapes. La décision 9 a été complétée par le délai entre deux prises d'une ligne "si besoin" (#108). Les sections 5 à 10 en tiennent compte.
