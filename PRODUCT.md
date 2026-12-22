# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

Kotlin + Jetpack Compose natif, cœur métier en Kotlin pur (voir docs/adr/0004). Les maquettes de design sont en HTML statique au format téléphone (docs/design/), elles servent de référence avant le code Compose.

## Users

Un seul utilisateur : un patient sous traitement chronique, autonome, à l'aise avec un smartphone Android (Samsung Galaxy S25). Il prend plusieurs médicaments par jour, utilise un pilulier à la maison et des petits récipients nomades sur lui.

## Product Purpose

Gérer la prise de médicaments au quotidien : valider ses prises à l'heure, savoir combien de jours de traitement il reste, arriver en pharmacie avec la liste exacte de ce qui manque, préparer piluliers et récipients sans calcul mental, garder un historique fiable.

Usage principal, confirmé : "je viens de prendre mes médicaments, je les valide pour noter que je les ai pris". L'écran d'accueil sert d'abord cette action. Le stock, la pharmacie et l'historique sont des pages secondaires.

## Positioning

Le stock est suivi boîte par boîte (les contenants, pilulier et récipients nomades, viendront en V2) et exprimé avec les noms de l'ordonnance, ce qui permet une liste pharmacie juste malgré les génériques au conditionnement différent.

## Operating Context

- Validation d'une prise depuis une notification (sans déverrouiller) ou depuis l'appli, avec possibilité de décocher une ligne. La prise décompte les boîtes, sans rien demander.
- Moments de la journée : matin, midi, soir, coucher, chacun avec une heure réglée ; chaque prise est à l'heure de son moment. L'heure forcée d'une ligne (ex. Lévothyrox à 7h, à jeun) viendra en V2.
- Escalade des rappels : notification, relances toutes les 15 min, alarme plein écran à 30 min, "manquée" à 2 h.
- Passage en pharmacie avec scan Datamatrix des boîtes reçues.

## Capabilities and Constraints

- Hors ligne, données uniquement sur le téléphone, pas de compte.
- Statuts de prise : à venir, prise, en retard, manquée.
- Une prise n'est jamais bloquée, même si le contenant semble vide.
- Vocabulaire : voir GLOSSARY.md (ligne d'ordonnance, produit, boîte, contenant, contenant principal, moment, prise, couverture, liste pharmacie). Éviter "pilulier" pour désigner un contenant en général.
- Formes gérées en V1 : comprimés, gélules, sachets (comptés à l'unité, fractions acceptées).

## Brand Commitments

- Univers visuel choisi par l'utilisateur : dessin fait main, traits et courbes tremblés, couleurs acidulées. Références dans docs/design/refs/ (5 images : contours noirs épais, ombres décalées, jaune et citron acides, bleu pervenche, orange, corail, rose, mascottes à visage, gribouillis étoiles/cœurs, fonds pointillés, coups de surligneur).
- Pas de tiret cadratin dans les textes, utiliser "-".

## Evidence on Hand

- Aucune donnée réelle d'ordonnance dans le dépôt : les maquettes utilisent des données de démonstration.
- Aucune illustration produite pour l'instant.

## Product Principles

- Valider une prise doit prendre un seul geste depuis l'accueil.
- Toujours dire la vérité sur l'état : en retard, manquée, stock bas se voient sans chercher.
- Parler avec les noms de l'ordonnance, pas ceux des boîtes.
- Ne jamais bloquer l'utilisateur : on enregistre, puis on propose de corriger.

## Accessibility & Inclusion

Usage quotidien, parfois pressé ou fatigué : cibles tactiles larges, textes lisibles, statuts qui ne reposent pas uniquement sur la couleur.
