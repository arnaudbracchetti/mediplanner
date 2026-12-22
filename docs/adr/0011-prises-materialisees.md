# Prises matérialisées sur une fenêtre glissante

Les prises sont créées en base à l'avance pour aujourd'hui et demain, et une alarme est posée pour chacune. Cette fenêtre est régénérée à minuit, au démarrage du téléphone, à l'ouverture de l'appli et à chaque changement d'ordonnance ou d'heure de moment. Une prise à venir est recalculée si sa ligne change. Une prise réglée ou manquée n'est jamais modifiée par la régénération. On a écarté le calcul des prises à la volée (seules les prises validées ou manquées seraient enregistrées) : la correspondance une ligne en base = une prise = une alarme est plus simple à raisonner et à tester.

## Jours manqués et statut déduit

Si la fenêtre n'a pas pu être régénérée pendant un ou plusieurs jours (téléphone éteint, arrêt forcé, mise en veille par le système), la régénération suivante crée après coup les prises manquantes depuis la dernière génération, d'après les ordonnances et les heures actuelles. Elles sont manquées d'office, sans rappel, et restent modifiables 24 heures après leur création (et non après leur heure prévue), pour qu'on puisse noter ce qui a été pris. Sans ce rattrapage, l'historique aurait des trous au lieu de prises manquées.

Le statut d'une prise n'est pas stocké : il se déduit de son heure prévue, de l'heure courante, de son heure réelle et de l'état de chaque ligne (prise ou non prise). Une prise copie la dose de chacune de ses lignes, parce qu'une ligne peut être modifiée sur place après coup ; le libellé, lui, se relit sur la ligne, qui n'est jamais supprimée.
