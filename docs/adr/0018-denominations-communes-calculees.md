# Dénominations communes calculées pour les compositions sans groupe générique

Le médecin prescrit le plus souvent sans marque ni laboratoire (« Paracétamol 1 g »), mais la base ANSM ne connaît que des spécialités et des groupes génériques, et beaucoup de compositions courantes n'ont pas de groupe (paracétamol seul, une partie de la lévothyroxine). Sans groupe, on devait choisir le générique d'un laboratoire au hasard. Ce choix empêchait aussi la suggestion de la ligne au scan d'une boîte d'un autre laboratoire. La construction de la base calcule donc une dénomination commune pour chaque composition sans groupe : ses substances, leurs dosages et l'unité de ligne déduite de la forme. Une ligne peut y être rattachée, comme à une spécialité ou à un groupe. Son identifiant est cette composition normalisée et non un numéro attribué à la construction : il reste le même quand la base est remplacée chaque mois (ADR 0003, 0012).

On a écarté le remplacement des groupes génériques par des dénominations communes calculées partout. Une seule notion aurait été plus simple, mais les groupes sont définis par l'ANSM alors que notre calcul dépend de dosages exprimés tantôt en sel, tantôt en substance active (« équivalant à »). La donnée fiable reste utilisée quand elle existe. Le calcul ne sert qu'à combler les manques, et l'écran présente les deux de la même façon.

## Conséquences

- Le dosage d'une substance est celui que la boîte écrit (voir l'amendement du 2026-12-20 ci-dessous).
- La substitution hors groupe n'a pas de cadre légal. Une boîte de la même dénomination commune rend seulement une ligne probable au scan, sans la choisir d'office, alors qu'une boîte du même groupe générique la suggère.
- Si un groupe générique apparaît plus tard pour une composition, la dénomination commune disparaît de la base. Les lignes qui y étaient rattachées deviennent des lignes libres sans rien perdre (ADR 0012).

## Amendement du 2026-12-20 : le dosage de la boîte, une dénomination par libellé

Le dosage retenu n'est plus toujours celui de la fraction thérapeutique : c'est celui que la boîte et l'ordonnance écrivent. Avec la fraction, Lévothyrox 88 µg donnait « Lévothyroxine 85,58 µg » alors que le médecin écrit « Lévothyroxine 88 µg ». La base ANSM n'est pas constante sur ce point : selon le médicament, la boîte écrit le dosage de la substance active (lévothyroxine sodique 88 µg, sulfate de morphine 10 mg) ou celui de la fraction (Kardégic 75 mg d'acide acétylsalicylique, et non 135 mg d'acétylsalicylate de DL-lysine). On retient donc celui des deux qu'on lit dans la dénomination de la spécialité, la fraction d'abord ; si la dénomination n'écrit ni l'un ni l'autre, la fraction s'il y en a une.

L'identifiant se dérive désormais du libellé : noms sans sel ni hydratation, dosages et unité de ligne, normalisés. Deux compositions qui ne diffèrent que par le sel ou l'hydratation et donnent le même libellé (« Lévothyroxine 63 µg » en lévothyroxine sodique ou sodique anhydre) forment une seule dénomination commune : la recherche ne les affiche plus en double. Un garde-fou de la construction refuse deux dénominations communes de même libellé et de même unité. Les identifiants calculés avant cet amendement changent (par exemple « levothyroxine 0,088 mg / comprime » au lieu de « levothyroxine 0,08558 mg / comprime »).
