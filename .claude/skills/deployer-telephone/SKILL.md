---
name: deployer-telephone
description: Installe et lance l'appli sur le téléphone de l'utilisateur, en USB ou par débogage sans fil, puis suit le test manuel (journaux, captures d'écran). Utiliser pour déployer, installer ou lancer l'appli sur le téléphone, ou pour diagnostiquer un problème signalé pendant un test sur le téléphone.
---

# Déployer sur le téléphone

Le dépôt est utilisé sur deux machines :

- **macOS** : le téléphone est joignable en USB ou par débogage sans fil, et la découverte mDNS donne les adresses et les ports.
- **WSL2** : seul le débogage sans fil fonctionne, sans découverte mDNS. Chaque port doit donc venir de l'utilisateur.

Utilise toujours l'adb du SDK, celui que Gradle utilise :

- macOS : `ADB=~/Library/Android/sdk/platform-tools/adb`
- WSL2 : `ADB=/opt/android-sdk/platform-tools/adb`

Un autre adb (`/usr/bin/adb` sous WSL2, celui de Homebrew sous macOS) peut être d'une autre version, et deux versions qui se croisent arrêtent le serveur l'une de l'autre, ce qui coupe la connexion sans fil.

## Étapes

1. **Connexion.** Lance `$ADB devices`. Si un téléphone est listé en `device`, passe à l'étape 3.
   S'il est en `unauthorized`, demande à l'utilisateur d'accepter le débogage sur l'écran du téléphone.
2. **Association.** Sous macOS, propose d'abord l'USB : câble branché et « Débogage USB » activé, le téléphone apparaît dans `$ADB devices`, sans association. Sinon, passe par le sans fil (Options pour les développeurs > Débogage sans fil).
   - **macOS** : lance `$ADB mdns services`. La ligne `_adb-tls-connect` donne l'adresse et le port de connexion : essaie `$ADB connect <ip>:<port>`. Si le téléphone n'est pas encore associé, demande à l'utilisateur d'ouvrir « Associer l'appareil avec un code d'association » et de donner le code ; tant que cet écran est ouvert, la ligne `_adb-tls-pairing` donne l'adresse et le port d'association. Si la liste est vide, suis la méthode WSL2.
   - **WSL2** : demande en une seule question les trois valeurs affichées par le téléphone :
     - l'adresse et le port de « Associer l'appareil avec un code d'association », et le code ;
     - le port de l'écran principal « Débogage sans fil » (« Adresse IP et port »), différent du premier.

   Pour associer, lance `$ADB pair <ip>:<port d'association> <code>`, puis `$ADB connect <ip>:<port de connexion>`. Si l'utilisateur ne donne qu'un port de connexion, essaie `$ADB connect` directement : l'association survit aux redémarrages, le port de connexion non.
3. **Installation.** Lance `./gradlew :app:installDebug -q`, puis `$ADB shell am start -n app.mediplanner/.MainActivity`.

   Terminé quand `$ADB shell pidof app.mediplanner` renvoie un numéro de processus.
4. **Suivi du test.** Lance en arrière-plan `$ADB logcat --pid=$($ADB shell pidof app.mediplanner)`, sortie dans le dossier temporaire de la session, puis donne à l'utilisateur le parcours à tester, tiré des critères d'acceptation du ticket.

## Pendant le test

- Plantage ou comportement bizarre signalé : lis d'abord le journal logcat de l'étape 4. Après un plantage, l'appli a changé de numéro de processus : relance logcat sur le nouveau.
- Problème d'affichage signalé : prends une capture avec `$ADB exec-out screencap -p > <dossier temporaire>/ecran.png` et lis l'image.
- Après une modification du code, refais l'étape 3 seulement.
