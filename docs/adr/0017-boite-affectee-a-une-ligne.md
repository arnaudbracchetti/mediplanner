# Chaque boîte est affectée à une seule ligne d'ordonnance

Une boîte porte la ligne d'ordonnance à laquelle elle est affectée, en plus de son produit. L'équivalence (produit, ligne, ratio) ne sert plus qu'à proposer les lignes possibles et à convertir les unités. Quand plusieurs lignes actives ont une équivalence avec le produit (deux ordonnances qui prescrivent le même médicament, ou un doublon ajouté quand même), l'utilisateur choisit la ligne à l'entrée de la boîte. L'appli lui montre les unités de ce produit déjà affectées à chaque ordonnance. Une boîte qui ne correspond à aucune ligne n'entre pas en stock : le stock n'existe que pour le traitement.

On a écarté le rattachement par la seule équivalence, où le stock d'une ligne serait la somme des boîtes de tous les produits équivalents. Il comptait deux fois la même boîte dès qu'un produit était équivalent à deux lignes actives, et ne savait pas dire à quelle ordonnance appartenait une boîte. Il ne savait donc pas non plus quelles boîtes deviennent hors traitement à l'archivage d'une seule des deux ordonnances.

## Conséquences

- Corrige l'ADR 0014 : au démarrage d'une ordonnance qui renouvelle, les boîtes de la ligne remplacée sont réaffectées à la ligne reprise. Ce n'est plus un transfert implicite par les équivalences recopiées.
- Une boîte est hors traitement quand sa ligne ne fait plus partie du traitement, quelles que soient les équivalences de son produit avec d'autres lignes.
- Corriger une erreur d'affectation demande un geste explicite de réaffectation.
