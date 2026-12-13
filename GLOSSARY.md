# mediplanner

Gestion personnelle de la prise de médicaments : stock, passages en pharmacie, remplissage des contenants, rappels de prise et historique.

## Prescription

**Ordonnance**:
Prescription d'un médecin : date, prescripteur, date de fin de validité et liste de lignes. Une seule ordonnance est active, les précédentes sont archivées.

**Ligne d'ordonnance**:
Un médicament tel qu'écrit sur l'ordonnance (ex. "Kardégic 75 mg"), avec sa posologie et son rythme. Son libellé lui appartient, même quand elle est rattachée à la base médicaments. Unité de référence pour le stock, la cible d'un contenant et la liste pharmacie.
_Avoid_: médicament (ambigu entre ligne et produit), traitement

**Rattachement**:
Lien facultatif entre une ligne d'ordonnance et une entrée de la base médicaments : une spécialité ou un groupe générique. Il sert à suggérer la ligne quand on scanne une boîte.

**Ligne libre**:
Ligne d'ordonnance sans rattachement, parce que le médicament n'a pas été trouvé dans la base ou que l'utilisateur a gardé son texte tel quel.

**Unité de ligne**:
Ce que vaut « 1 » dans la posologie d'une ligne : comprimé, gélule, sachet, ml, goutte, pulvérisation, dose ou application.

**Posologie**:
Dose prise à chaque moment pour une ligne (ex. matin 1, soir 0,5), en unités de ligne.

**Rythme**:
Jours où une ligne se prend : tous les jours, certains jours de la semaine, ou "si besoin".

**Hors traitement**:
Situation d'un produit encore en stock dont la ligne n'existe plus dans l'ordonnance active.

## Produits

**Produit**:
Médicament réellement délivré (nom commercial, ex. "Aspirine Biogaran 75 mg"), identifié par son code CIP13 quand il est connu.
_Avoid_: générique, boîte

**Équivalence**:
Lien mémorisé entre un produit et une ligne d'ordonnance, avec son ratio.

**Ratio**:
Nombre d'unités de ligne représentées par une unité de produit (1 par défaut).

**Spécialité**:
Médicament autorisé dans la base médicaments, identifié par son code CIS, avec un nom, un dosage et une forme (ex. "Kardégic 75 mg, poudre pour solution buvable en sachet-dose"). Un même produit appartient à une spécialité ; une spécialité a plusieurs conditionnements.

**Groupe générique**:
Ensemble de spécialités substituables entre elles (même substance, même dosage), autour d'une spécialité de référence (le princeps).

**Base médicaments**:
Référentiel embarqué issu de l'open data ANSM, qui donne pour un CIP13 le produit, son conditionnement, ses unités par boîte et son groupe générique.

## Stock

**Boîte**:
Une boîte physique d'un produit, avec ses unités initiales, ses unités restantes, son statut (fermée, entamée, vide) et un lieu optionnel.

**Contenant**:
Pilulier, réserve, récipient nomade ou autre, qui contient des quantités de produits sorties des boîtes. Les quantités sont suivies par produit, la cible est définie par ligne d'ordonnance en unités de ligne.
_Avoid_: pilulier (c'est un type de contenant)

**Contenant principal**:
Le contenant décompté par défaut à la validation d'une prise.

**Cible**:
Quantité, en unités de ligne, qu'un contenant doit contenir pour une ligne d'ordonnance après remplissage.

**Remplissage**:
Transfert d'unités d'une ou plusieurs boîtes vers un contenant.

**Mouvement**:
Toute variation de stock : entrée de boîte, ouverture, remplissage, prise, ajustement.

**Ajustement**:
Mouvement de correction manuelle avec une raison (inventaire, perte, casse, jeté, autre).

**Couverture**:
Nombre de jours de traitement que le stock d'une ligne permet encore.

**Liste pharmacie**:
Lignes d'ordonnance à demander au pharmacien, avec le nombre de boîtes conseillé.

## Prises

**Moment**:
Créneau global (matin, midi, soir, coucher) auquel l'utilisateur associe une heure.

**Prise**:
Occurrence planifiée d'un moment un jour donné, avec les lignes à prendre. Statuts : à venir, prise, en retard, manquée.
