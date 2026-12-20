# Dénominations communes calculées pour les compositions sans groupe générique

Le médecin prescrit le plus souvent sans marque ni laboratoire (« Paracétamol 1 g »), mais la base ANSM ne connaît que des spécialités et des groupes génériques, et beaucoup de compositions courantes n'ont pas de groupe (paracétamol seul, une partie de la lévothyroxine). Sans groupe, on devait choisir le générique d'un laboratoire au hasard. Ce choix empêchait aussi la suggestion de la ligne au scan d'une boîte d'un autre laboratoire. La construction de la base calcule donc une dénomination commune pour chaque composition sans groupe : ses substances, leurs dosages et l'unité de ligne déduite de la forme. Une ligne peut y être rattachée, comme à une spécialité ou à un groupe. Son identifiant est cette composition normalisée et non un numéro attribué à la construction : il reste le même quand la base est remplacée chaque mois (ADR 0003, 0012).

On a écarté le remplacement des groupes génériques par des dénominations communes calculées partout. Une seule notion aurait été plus simple, mais les groupes sont définis par l'ANSM alors que notre calcul dépend de dosages exprimés tantôt en sel, tantôt en substance active (« équivalant à »). La donnée fiable reste utilisée quand elle existe. Le calcul ne sert qu'à combler les manques, et l'écran présente les deux de la même façon.

## Conséquences

- Le dosage d'une substance est pris dans sa fraction thérapeutique quand la base en donne une, sinon dans la substance active : deux sels d'une même molécule au même dosage actif tombent dans la même dénomination commune.
- La substitution hors groupe n'a pas de cadre légal. Une boîte de la même dénomination commune rend seulement une ligne probable au scan, sans la choisir d'office, alors qu'une boîte du même groupe générique la suggère.
- Si un groupe générique apparaît plus tard pour une composition, la dénomination commune disparaît de la base. Les lignes qui y étaient rattachées deviennent des lignes libres sans rien perdre (ADR 0012).
