# Dépôt GitHub public

Le dépôt est public, parce que l'appli télécharge la base médicaments et ses propres mises à jour (APK, via Obtainium) depuis GitHub Releases. Avec un dépôt privé, il faudrait embarquer un jeton d'accès dans l'appli. Le dépôt ne contient jamais de données de santé : seulement du code et le référentiel public de l'ANSM. Les clés de signature de l'APK vivent dans les secrets GitHub et dans une sauvegarde hors dépôt, jamais dans le dépôt.
