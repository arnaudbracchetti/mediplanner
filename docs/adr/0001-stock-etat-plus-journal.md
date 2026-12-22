# Stock : état courant + journal des mouvements

Les boîtes et les contenants portent leurs quantités courantes, et chaque mouvement est ajouté au journal dans la même transaction. Le journal sert à l'historique (HIS-3), pas au calcul du stock. On a écarté l'event sourcing (stock recalculé depuis les mouvements) : sa cohérence par construction ne vaut pas la complexité qu'il ajoute aux requêtes, aux migrations et à l'export/import, vu les volumes minuscules d'un seul utilisateur.

Note : contenants hors V1 (#93). La prise décompte directement les boîtes ; ce qui est dit ici des contenants vaudra quand ils arriveront.
