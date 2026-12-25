# Tests manuels sur le téléphone

Ce qui ne peut pas être vérifié par les tests automatiques : le son, l'écran verrouillé, la veille et les réglages de Samsung. Téléphone de référence : Galaxy S25, Android 17. Dernière mise à jour : 25 décembre 2026, tickets #108 à #111.

Quand un test est fait, cocher la case et ajouter la date. S'il échoue, noter l'heure exacte : elle sert à retrouver le problème dans le journal du téléphone.

## Avant de commencer

- **Prendre ses médicaments à l'heure habituelle.** Pour un test, on retarde seulement le moment où on les note dans l'appli.
- Maintenir « pris » décompte le stock. Ne le faire que si toute la prise est vraiment prise.
- L'appli enregistre l'heure à laquelle on note la prise, pas celle à laquelle on a pris les médicaments.
- Vérifier que le volume des alarmes n'est pas à zéro.
- Remettre ensuite le mode sonnerie et Ne pas déranger comme avant.

Rappel des étapes, pour une prise prévue à 20h00 :

| Heure | Ce qui se passe |
|---|---|
| 20h00 | Notification |
| 20h15 | Relance |
| 20h30 | Alarme plein écran, puis toutes les 15 min |
| 22h00 | Prise manquée, plus rien ne sonne |

## Alarme plein écran (#106)

Ticket fermé le 25 décembre 2026, avec ces tests encore à faire. Si l'un d'eux échoue, ouvrir un nouveau ticket.

### Peut se faire en une soirée

- [ ] **1. Alarme en silencieux.** Mettre le téléphone en silencieux, écran éteint et verrouillé, et attendre +30 min.
  Attendu : l'écran s'allume sur l'alarme et la sonnerie s'entend.
- [ ] **2. Alarme laissée sans réponse.** Ne rien toucher pendant le test 1.
  Attendu : la sonnerie s'arrête au bout d'1 min et la notification reste.
- [ ] **3. Retour de l'alarme sans réponse, en Ne pas déranger.** À la suite du test 2, activer Ne pas déranger sans toucher à l'alarme ni à sa notification, éteindre l'écran et attendre +45 min.
  Attendu : l'écran se rallume sur l'alarme et elle sonne. C'est le point le plus incertain.
- [ ] **4. Déverrouillage vers l'accueil.** Pendant que l'alarme sonne, toucher le cartouche de la prise (pas la pastille « pris »).
  Attendu : le téléphone demande le déverrouillage, l'accueil s'ouvre sur cette prise et la sonnerie s'arrête.

### À faire un autre jour

- [ ] **5. Maintien interrompu.** Maintenir la pastille « pris », puis relâcher avant la fin.
  Attendu : l'anneau vert se remplit puis se vide, et rien n'est noté.
- [ ] **6. Alarme pour deux prises.** Il faut deux moments qui ont chacun des médicaments. Rapprocher leurs heures dans les Réglages si besoin, par exemple 20h00 et 20h15, puis attendre 30 min après la seconde.
  Attendu : une seule alarme, « 2 prises en retard », avec un cartouche par prise, la plus ancienne en premier.
- [ ] **7. Une prise sur deux validée.** Pendant le test 6, maintenir « pris » sur une seule prise.
  Attendu : elle se réduit à une ligne verte (« Soir pris à 20h46 »), l'autre reste et l'alarme ne se ferme pas.
- [ ] **8. Report de deux prises.** Refaire le test 6, puis toucher « Reporter les 2 prises 15 min ».
  Attendu : l'alarme se ferme, une notification par prise dit quand l'alarme revient, et elle revient 15 min plus tard.
- [ ] **9. Redémarrage pendant l'étape alarme.** Redémarrer le téléphone entre +30 min et +2 h, puis le déverrouiller.
  Attendu : l'alarme sonne peu après le déverrouillage, sans rejouer la notification ni la relance.

### Déjà vérifié

- [x] L'alarme s'ouvre en plein écran et sonne (25 décembre 2026).
- [x] « Reporter 15 min » : l'alarme revient 15 min plus tard, écran verrouillé (25 décembre 2026).
- [x] « Pris » sans déverrouiller : la sonnerie s'arrête, l'alarme se ferme et la confirmation s'affiche (25 décembre 2026).

## Fiabilité dans la durée (#93)

Prévu par la spec, sans trace d'un test jusqu'ici.

- [ ] **10. Téléphone immobile depuis plus d'une heure.** Appli fermée, téléphone débranché et posé écran éteint au moins 1 h avant l'heure de la prise.
  Attendu : la notification arrive à l'heure prévue, puis l'alarme à +30 min.
- [ ] **11. Trois jours sans ouvrir l'appli, avec « Applis jamais en veille ».** Ajouter mediplanner à cette liste (Paramètres > Batterie > Limites d'utilisation en arrière-plan). Pendant 3 jours, répondre seulement depuis les notifications et l'alarme.
  Attendu : tous les rappels arrivent à l'heure.
- [ ] **12. Trois jours sans ouvrir l'appli, sans ce réglage.** Retirer mediplanner de la liste et recommencer.
  Résultat inconnu : Samsung peut limiter les alarmes. Noter les rappels absents ou en retard. **Ne pas compter sur l'appli pendant ces 3 jours : prévoir un autre rappel.**

## Prises « si besoin » (#103, #108 à #111)

Le ticket #103 est fermé depuis le 25 décembre 2026, avec ces tests encore à faire. Si l'un d'eux échoue, ouvrir un nouveau ticket. L'accueil change avec le nombre de prescriptions « si besoin » actives : les tests 13 à 18 en demandent une seule, avec le délai écrit sur l'ordonnance (« Espacer d'au moins »), le test 19 au moins deux. Une prise notée pour le test décompte le stock : finir par le test 17, qui rend les unités.

- [ ] **13. Noter une prise.** Entre 6h et minuit, toucher « + Si besoin » au-dessus de la frise, cocher le médicament, régler la dose avec - et +, puis maintenir la pastille.
  Attendu : un petit rond pervenche apparaît sur la piste de la frise à l'heure actuelle, suivi d'une zone hachurée orange avec l'heure de fin du délai en gras. La prise affichée sur l'accueil ne change pas.
- [ ] **14. Dernière prise, stock et fin du délai.** Rouvrir la liste, puis le détail de la prescription dans le stock. Laisser ensuite l'accueil ouvert au moment où le délai finit.
  Attendu : la rangée du médicament a un rond à l'heure de la prise et la même zone hachurée que l'accueil, avec « pas avant... ». Le stock a baissé de la dose prise et le journal dit « Prise si besoin » avec la date. À la fin du délai, sans rien toucher, le trait corail passe après la zone, qui reste affichée.
- [ ] **15. Modifier l'heure et la dose.** Toucher le rond, changer l'heure et la dose dans « Dernière prise », enregistrer.
  Attendu : « Prochaine prise pas avant... » suit l'heure. Une fois enregistré, le rond et la zone hachurée se déplacent et le stock suit la nouvelle dose.
- [ ] **16. Deux prises proches.** Noter une seconde prise moins de 2 h après la première, malgré « Maintiens quand même », puis toucher chaque rond.
  Attendu : les deux ronds sont côte à côte, leurs heures se lisent, chacun ouvre sa propre prise, et seule la seconde a une zone hachurée. Leurs zones tactiles se chevauchent un peu : c'est ce qu'on vérifie.
- [ ] **17. Supprimer.** Toucher chaque rond, puis « Supprimer » et « Enregistrer ».
  Attendu : la carte dit « sera supprimée », et rien ne change avant « Enregistrer ». Ensuite le rond et sa zone disparaissent et les unités reviennent dans le stock.
- [ ] **18. Remettre une prise à la veille.** Juste après minuit, noter une prise, toucher la rangée du médicament dans la frise et reculer l'heure avant minuit.
  Attendu : de minuit à 6h, une rangée « encore... » remplace la piste. « hier » s'écrit au-dessus de l'heure, et une fois enregistrée la prise est sur la piste d'hier, sans zone hachurée, par le lien « Hier ». La rangée d'aujourd'hui compte le délai depuis la nouvelle heure. À partir de 6h, la piste revient.
- [ ] **19. Plusieurs médicaments.** Avec au moins deux prescriptions « si besoin » actives, en noter une, regarder la frise, puis toucher les rangées n'importe où.
  Attendu : plus de piste, une rangée par médicament, dans l'ordre de la liste : carré hachuré et « encore... » pour un délai en cours, carré vert et « 6 h passées » ensuite, « jamais prise » pour les autres. Le toucher ouvre « Dernières prises » avec la dernière prise de chaque médicament déjà pris. Par le lien « Hier », la frise garde sa piste et ses ronds.

## À venir

- **Section « Rappels » des Réglages (#107)** : pas encore développée. Son test sur le S25 est prévu dans le ticket ; les étapes seront à ajouter ici.
