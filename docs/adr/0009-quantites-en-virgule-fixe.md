# Quantités et ratios en virgule fixe au millième

Les quantités (unités de boîte, de contenant, doses) et les ratios sont représentés par un type `Quantite` en virgule fixe au millième, stocké comme un entier (1 comprimé = 1000, un demi = 500), et jamais en `Double`. Les flottants accumulent des erreurs d'arrondi qui faussent les comparaisons à zéro (boîte vide, stock bas) et l'écart toléré lors d'un inventaire. On accepte l'imprécision d'un millième sur les ratios en tiers. On arrondit seulement à l'affichage.
