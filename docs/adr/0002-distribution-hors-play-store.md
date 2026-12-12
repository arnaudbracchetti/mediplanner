# Distribution par APK, hors Play Store

En V1, l'appli s'installe par un APK signé, publié sur GitHub Releases, et non par le Play Store. Le Play Store réserve `USE_EXACT_ALARM` et `USE_FULL_SCREEN_INTENT` aux applis dont c'est la fonction principale (réveil, agenda, appels), ce qui impose une déclaration et un risque de refus, alors que les rappels avec escalade sont au coeur du produit. On garde des choix de permissions compatibles avec le Play Store pour pouvoir y aller plus tard.
