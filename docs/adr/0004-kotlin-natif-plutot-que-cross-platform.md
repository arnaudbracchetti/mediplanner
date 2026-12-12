# Kotlin + Jetpack Compose en natif, pas de framework cross-platform

Le PRD préférait une techno cross-platform pour ne pas fermer la porte à iOS. On a choisi Kotlin + Jetpack Compose en natif Android, et le cœur métier vit dans un module Kotlin pur, sans dépendance Android, prêt à passer en Kotlin Multiplatform. La partie critique de l'appli (alarmes exactes, escalade, alarme plein écran, actions de notification qui écrivent en base sans ouvrir l'appli, reprogrammation au redémarrage) passe directement par les API Android. Avec React Native ou Flutter, elle aurait demandé des ponts fragiles et, en pratique, du Kotlin en plus. Le partage de l'interface, seul vrai atout de ces frameworks, n'est pas une priorité : sur iOS, de toute façon, les rappels seront à réécrire.

## Consequences

- Cible : Samsung Galaxy S25 de l'utilisateur, dernière version d'Android. minSdk 35 (version livrée avec le S25), targetSdk = dernière version stable.
- One UI met en veille les applis en arrière-plan de façon agressive : l'exclusion de l'optimisation batterie fait partie du premier lancement et des tests des rappels.
