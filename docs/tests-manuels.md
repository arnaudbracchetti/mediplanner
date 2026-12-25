# Tests manuels sur le téléphone

Ce qui ne peut pas être vérifié par les tests automatiques : le son, l'écran verrouillé, la veille et les réglages de Samsung. Téléphone de référence : Galaxy S25, Android 17. Dernière mise à jour : 25 décembre 2026, commit `b97d097`.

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

## Prises « si besoin » (#103)

Ticket fermé le 25 décembre 2026, avec ces tests encore à faire. Si l'un d'eux échoue, ouvrir un nouveau ticket. Il faut une ordonnance active avec une prescription « si besoin ». Une prise notée pour le test décompte le stock : finir par le test 17, qui rend les unités.

- [ ] **13. Noter une prise.** Toucher « + Si besoin » au-dessus de la frise, cocher un médicament, régler la dose avec - et +, puis maintenir la pastille.
  Attendu : un petit rond pervenche apparaît sur la frise à l'heure actuelle, et la prise affichée sur l'accueil ne change pas.
- [ ] **14. Dernière prise et stock.** Rouvrir la liste, puis le détail de la prescription dans le stock.
  Attendu : la rangée du médicament a un rond à l'heure de la prise et, si un délai est saisi, sa zone hachurée avec « pas avant... ». Le stock a baissé de la dose prise et le journal dit « Prise si besoin » avec la date.
- [ ] **15. Modifier l'heure et la dose.** Toucher le rond, changer l'heure et la dose dans « Dernière prise », enregistrer.
  Attendu : si un délai est saisi, « Prochaine prise pas avant... » suit l'heure. Une fois enregistré, le rond se déplace et le stock suit la nouvelle dose.
- [ ] **16. Deux prises proches.** Noter une seconde prise moins de 2 h après la première, puis toucher chaque rond.
  Attendu : les deux ronds sont côte à côte, leurs heures se lisent, et chacun ouvre sa propre prise. Leurs zones tactiles se chevauchent un peu : c'est ce qu'on vérifie.
- [ ] **17. Annuler.** Toucher chaque rond, puis « Annuler » et « Enregistrer ».
  Attendu : la carte dit « sera annulée », et rien ne change avant « Enregistrer ». Ensuite le rond disparaît et les unités reviennent dans le stock.
- [ ] **18. Remettre une prise à la veille.** Juste après minuit, noter une prise, toucher son rond et reculer l'heure avant minuit.
  Attendu : « hier » s'écrit au-dessus de l'heure, et une fois enregistrée la prise est sur la frise d'hier, par le lien « Hier ».

## À venir

- **Section « Rappels » des Réglages (#107)** : pas encore développée. Son test sur le S25 est prévu dans le ticket ; les étapes seront à ajouter ici.
