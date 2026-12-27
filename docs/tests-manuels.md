# Tests manuels sur le téléphone

Ce qui ne peut pas être vérifié par les tests automatiques : le son, l'écran verrouillé, la veille et les réglages de Samsung. Téléphone de référence : Galaxy S25, Android 17. Dernière mise à jour : 27 décembre 2026, tickets #107 à #114.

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
  Attendu : l'alarme se ferme, aucune notification ne reste, et l'alarme revient 15 min plus tard.
- [ ] **9. Redémarrage pendant l'étape alarme.** Redémarrer le téléphone entre +30 min et +2 h, puis le déverrouiller.
  Attendu : l'alarme sonne peu après le déverrouillage, sans rejouer la notification ni la relance.

### Déjà vérifié

- [x] L'alarme s'ouvre en plein écran et sonne (25 décembre 2026).
- [x] « Reporter 15 min » : l'alarme revient 15 min plus tard, écran verrouillé (25 décembre 2026).
- [x] « Pris » sans déverrouiller : la sonnerie s'arrête et l'alarme se ferme (25 décembre 2026, quand une confirmation s'affichait encore : à refaire avec le test 26).

## Notifications courtes

À faire écran verrouillé, sans déplier les notifications.

- [ ] **25. Rien n'est coupé.** Regarder la notification à l'heure, la relance, l'alarme d'une prise, celle de deux prises (test 6), la prise manquée et le stock bas.
  Attendu : le titre, le texte et les boutons se lisent en entier. Aucun nom de médicament. Le point le plus incertain : les trois boutons de l'alarme de deux prises, « Matin pris », « Coucher pris », « Reporter ».
- [ ] **26. « Pris » fait partir la notification.** Toucher « Pris » sur une notification à l'heure, un autre jour sur la relance, puis sur l'alarme.
  Attendu : « Pris » est le seul bouton avant l'alarme. La notification disparaît, sans confirmation, et la prise est notée dans l'appli.
- [ ] **27. Toucher la notification.** Toucher un rappel, puis, un autre jour, la notification de l'alarme.
  Attendu : le rappel ouvre l'accueil sur cette prise, l'alarme ouvre l'écran d'alarme.

## Fiabilité dans la durée (#93)

Prévu par la spec, sans trace d'un test jusqu'ici.

- [ ] **10. Téléphone immobile depuis plus d'une heure.** Appli fermée, téléphone débranché et posé écran éteint au moins 1 h avant l'heure de la prise.
  Attendu : la notification arrive à l'heure prévue, puis l'alarme à +30 min.
- [ ] **11. Trois jours sans ouvrir l'appli.** Batterie « Sans restriction » (ligne « fait » dans les Réglages). Pendant 3 jours, répondre seulement depuis les notifications et l'alarme. **Ne pas compter sur l'appli pendant ces 3 jours : prévoir un autre rappel.**
  Attendu : tous les rappels arrivent à l'heure. Noter les rappels absents ou en retard : c'est le seul moyen de savoir si « Sans restriction » suffit contre la mise en veille de Samsung.

Le test 12 n'existe plus : il comparait avec la liste « Applis jamais en veille », où une appli « Sans restriction » ne peut pas figurer.

## Prises « si besoin » (#103, #108 à #114)

Le ticket #103 est fermé depuis le 25 décembre 2026, avec ces tests encore à faire. Si l'un d'eux échoue, ouvrir un nouveau ticket. Les tests 13 à 18 demandent une seule prescription « si besoin » active, avec le délai écrit sur l'ordonnance (« Espacer d'au moins »), le test 19 au moins deux. Une prise notée pour le test décompte le stock : finir par le test 17, qui rend les unités.

- [ ] **13. Noter une prise en maintenant.** Sur l'accueil, maintenir la petite pastille du médicament, sous le moment, et relâcher une première fois avant la fin. Puis la maintenir jusqu'au bout.
  Attendu : relâchée trop tôt, l'anneau se vide et rien n'est noté. Maintenue, l'anneau se remplit et le message « ... pris à 14h10 » s'affiche avec « Modifier ». La petite pastille a un arc orange et, à droite, le nom avec « pas avant... » sur fond orange. La prise affichée sur l'accueil ne change pas.
- [ ] **14. Dernière prise, stock et fin du délai.** Toucher la petite pastille sans la maintenir, fermer la feuille, puis ouvrir le détail de la prescription dans le stock. Laisser ensuite l'accueil ouvert au moment où le délai finit.
  Attendu : la feuille « Si besoin » s'ouvre, le médicament déjà coché, avec un rond à l'heure de la prise, sa zone hachurée et la même heure « pas avant... » que l'accueil. La fermer ne note rien. Le stock a baissé de la dose prescrite et le journal dit « Prise si besoin » avec la date. À la fin du délai, sans rien toucher, l'arc et « pas avant... » disparaissent : il reste le nom seul.
- [ ] **15. Corriger une prise.** Toucher la petite pastille, puis « Corriger une prise » à droite du titre de la feuille. Changer l'heure et la dose dans « Dernière prise », enregistrer.
  Attendu : le lien remplace la feuille par « Dernière prise », sans rien noter de ce qui était coché. « Prochaine prise pas avant... » suit l'heure. Une fois enregistré, l'heure sous le nom et l'arc changent sur l'accueil, et le stock suit la nouvelle dose.
- [ ] **16. Reprendre trop tôt.** Pendant que le délai court, maintenir de nouveau la petite pastille.
  Attendu : la prise est notée sans rien demander de plus, et « pas avant... » repart de cette prise. « Corriger une prise » n'ouvre que la dernière : c'est voulu, l'autre ne se corrige plus que le lendemain, par « Hier ».
- [ ] **17. Supprimer.** Par « Corriger une prise », « Supprimer » puis « Enregistrer », et recommencer pour chaque prise notée pendant les tests.
  Attendu : la carte dit « sera supprimée », et rien ne change avant « Enregistrer ». Ensuite l'accueil revient à la prise d'avant, avec son délai s'il court encore, et les unités reviennent dans le stock. Quand il ne reste aucune prise, le lien « Corriger une prise » n'est plus là.
- [ ] **18. Remettre une prise à la veille.** Juste après minuit, noter une prise, puis « Corriger une prise » et reculer l'heure avant minuit. Toucher ensuite « Hier », au bout de la ligne au-dessus de la frise.
  Attendu : l'accueil a la même forme avant et après minuit. « hier » s'écrit au-dessus de l'heure, et l'attente compte depuis la nouvelle heure. Une fois enregistrée, la prise est un petit rond pervenche sur la piste d'hier, sans zone hachurée ; le toucher ouvre « Dernière prise ». Tant que la frise montre hier, les petites pastilles ne sont pas là. « Aujourd'hui » les ramène, avec la frise du jour, sans piste.
- [ ] **19. Plusieurs médicaments.** Avec au moins deux prescriptions « si besoin » actives, en noter une, puis toucher une pastille et l'autre, d'un seul pouce.
  Attendu : une petite pastille par médicament, trois par ligne, dans l'ordre de la feuille ; « pas avant... » sur deux lignes sous le nom, seulement pour un délai en cours, et rien sous les autres. On ne se trompe pas de pastille, et les libellés se lisent sans se toucher. Un nom long (« Paracétamol ») est entier, en lettres plus étroites. S'il y a « puis Coucher 21h30 » au-dessus, ou « Hier » à droite de « Rien à prendre pour l'instant. », toucher juste sous le lien l'ouvre bien, sans ouvrir la feuille « Si besoin ». « Corriger une prise » ouvre « Dernières prises » avec la dernière prise de chaque médicament déjà pris.

## Section « Rappels » des Réglages (#107)

Il faut au moins une prise programmée. Aucun de ces tests ne note de prise ni ne décompte le stock.

- [ ] **20. Rien au lancement.** Désinstaller n'est pas nécessaire : couper les notifications de mediplanner dans les paramètres Android, puis ouvrir l'appli.
  Attendu : aucun dialogue. L'accueil a le bandeau « Les rappels ne peuvent pas sonner, corriger » et une pastille orange sur l'icône des réglages. Toucher le bandeau ouvre les Réglages sur la section « Rappels ».
- [ ] **21. Chaque ligne ouvre le bon écran.** Toucher le bouton de chaque ligne, régler, revenir.
  Attendu : Notifications ouvre le dialogue d'Android, ou leurs réglages si Android ne le montre plus. Batterie ouvre le dialogue « sans restriction ». Au retour, la ligne passe à « fait » sans rien toucher d'autre.
- [ ] **22. Lignes qui n'apparaissent que coupées.** Mettre le volume des alarmes à zéro, puis couper les notifications plein écran de mediplanner (Paramètres > Applis > Accès spécial).
  Attendu : une ligne « Volume des alarmes », avec seulement la pastille sur l'accueil ; puis une ligne « Plein écran », avec le bandeau en plus. Réglées, les deux lignes disparaissent. **Remettre le volume.**
- [ ] **23. Essayer l'alarme.** Toucher « Essayer l'alarme », verrouiller le téléphone et attendre 1 minute. Recommencer en silencieux.
  Attendu : l'écran s'allume sur l'alarme avec le bandeau « Essai », les médicaments de la prochaine prise, et la sonnerie. « Fermer l'essai », ou « pris » maintenu, la fait taire et la ferme. Ni prise notée, ni stock changé.
- [ ] **24. Alarme en retard.** Pas de test simple : si un rappel arrive un jour plus de 10 min après son heure, ouvrir les Réglages.
  Attendu : une ligne « Applis en veille » dit « à vérifier » et l'icône des réglages a sa pastille. « Ouvrir la liste » ouvre « Applications en veille » de Samsung. « C'est vérifié » retire la ligne et la pastille.
