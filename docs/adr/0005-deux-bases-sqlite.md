# Deux bases SQLite : utilisateur et médicaments

Les données de l'utilisateur (ordonnances, produits, équivalences, boîtes, contenants, prises, mouvements) et la base médicaments (référentiel ANSM) sont deux fichiers SQLite séparés. La base médicaments est en lecture seule, remplacée en bloc à chaque mise à jour et exclue de la sauvegarde automatique et de l'export. Au moment du scan, un produit copie dans la base utilisateur les données lues dans le référentiel (nom, conditionnement, unités par boîte). Une mise à jour du référentiel ou la disparition d'un CIP13 ne casse donc jamais les données de l'utilisateur. Il n'y a aucune clé étrangère entre les deux bases.

Note : contenants hors V1 (#93). La prise décompte directement les boîtes ; ce qui est dit ici des contenants vaudra quand ils arriveront.
