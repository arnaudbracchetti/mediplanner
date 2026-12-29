# mediplanner

Gestion personnelle de la prise de médicaments : stock, passages en pharmacie, rappels de prise et historique.

## Prescription

**Ordonnance**:
Prescription d'un médecin : date, prescripteur, nature (à renouveler ou ponctuelle) et liste de lignes. Elle est en attente, active ou archivée. Plusieurs ordonnances peuvent être actives en même temps ; seules les ordonnances actives comptent dans le traitement.

**Ordonnance à renouveler**:
Ordonnance d'un traitement au long cours, avec une durée de validité (en jours ou en mois, comptée à partir de sa date, qui est le premier jour) dont la fin déclenche une alerte de fin de validité.

**Alerte de fin de validité**:
Avertissement affiché pour une ordonnance à renouveler active, avec son prescripteur, à partir de son dernier jour de validité moins un délai unique pour toutes les ordonnances (30 jours par défaut). Après ce dernier jour, elle reste affichée comme « expirée » jusqu'au renouvellement ou à l'archivage : l'ordonnance reste active.

**Ordonnance en attente**:
Nouvelle ordonnance déjà saisie qui ne compte pas encore dans le traitement, parce que ses médicaments n'ont pas encore été pris en pharmacie. L'ordonnance qu'elle remplace reste active jusqu'à son démarrage.

**Ordonnance ponctuelle**:
Ordonnance utilisée une seule fois, sans renouvellement, avec une durée de traitement facultative (en jours ou en mois) au terme de laquelle elle est archivée.

**Renouvellement**:
Remplacement d'une ordonnance à renouveler par une nouvelle, qui reprend ses lignes ; l'ordonnance remplacée est archivée quand la nouvelle démarre.

**Geste annulable**:
Archivage d'une ordonnance, à la main ou à la fin de sa durée, ou démarrage d'une ordonnance en attente. Il s'applique sans confirmation et se défait pendant 24 heures (ADR 0019). Annuler un archivage rend l'ordonnance active ; annuler un démarrage remet l'ordonnance en attente et rend active celle qu'il avait archivée. Les boîtes que le geste a déplacées reviennent sur leur ligne d'origine. Un démarrage se fige dès qu'une prise est notée sur une de ses lignes. Un archivage à la fin de la durée se défait en prolongeant l'ordonnance.
_À l'écran_ : « Annuler » dans le bandeau qui suit le geste, puis sur la fiche (« Archivée aujourd'hui à 14h30 ») ; « Prolonger » pour une fin de durée.

**Traitement**:
Ensemble des lignes non retirées des ordonnances actives.

**Ligne d'ordonnance**:
Un médicament tel qu'écrit sur l'ordonnance (ex. "Kardégic 75 mg"), avec sa posologie et son rythme. Elle appartient à une seule ordonnance. Son libellé lui appartient, même quand elle est rattachée à la base médicaments. Unité de référence pour le stock et la liste pharmacie.
_Avoid_: médicament (ambigu entre ligne et produit), traitement (c'est l'ensemble des lignes)
_À l'écran_ : jamais « ligne » ; on affiche son libellé. Sur les écrans d'ordonnance, le nom commun est « médicament » (« Médicaments », « Ajouter un médicament », « 2 médicaments », « inchangé »). Ailleurs, quand il faut distinguer une boîte de ce qui est prescrit, c'est « prescription » (« Cette boîte est pour une autre prescription ? »).

**Ligne retirée**:
Ligne qu'on a retirée d'une ordonnance active en cours de route. Elle reste sur l'ordonnance, avec sa date de retrait, pour l'historique des prises, mais ne compte plus dans le traitement.

**Ligne reprise**:
Ligne d'une nouvelle ordonnance qui reprend une ligne de l'ordonnance remplacée : même médicament, posologie et rythme éventuellement modifiés. Quand la nouvelle ordonnance démarre, elle hérite des équivalences et des boîtes de la ligne qu'elle reprend.

**Rattachement**:
Lien facultatif entre une ligne d'ordonnance et une entrée de la base médicaments : une spécialité, un groupe générique ou une dénomination commune. Il sert à suggérer la ligne quand on scanne une boîte : une boîte de la spécialité rattachée ou de n'importe quelle spécialité de son groupe générique, puisque le pharmacien peut substituer. Une boîte de la même dénomination commune hors groupe rend seulement la ligne probable, sans la choisir d'office.
_À l'écran_ : jamais « rattacher » ; quand une boîte n'a pas encore de prescription, on dit « Choisir sa prescription ».

**Ligne libre**:
Ligne d'ordonnance sans rattachement, parce que le médicament n'a pas été trouvé dans la base ou que l'utilisateur a gardé son texte tel quel.
_À l'écran_ : « tel que saisi » sous son libellé.

**Unité de ligne**:
Ce que vaut « 1 » dans la posologie d'une ligne : comprimé, gélule, sachet, ml, goutte, pulvérisation, dose ou application.
_À l'écran_ : « Unité ».

**Posologie**:
Dose prise à chaque moment pour une ligne (ex. matin 1, soir 0,5), en unités de ligne.

**Rythme**:
Jours où une ligne se prend : tous les jours, certains jours de la semaine, ou "si besoin". Une ligne "si besoin" n'a pas de moment ni d'heure : elle a une seule dose par prise, ajustable au moment de la prise déclarée, et un délai entre deux prises facultatif.

**Délai entre deux prises**:
Temps à laisser entre deux prises d'une ligne « si besoin », tel qu'écrit sur l'ordonnance, en heures entières de 1 h à 24 h. Facultatif, et saisi par l'utilisateur : l'appli n'en propose jamais. Il informe seulement et ne bloque aucune prise. Une ligne planifiée n'en a pas.
_Avoid_: intervalle minimum, espacement
_À l'écran_ : « Espacer d'au moins » à la saisie, « 6 h entre deux prises » dans le résumé, « pas de délai » sans valeur ; « pas avant 17h40 » puis « 6 h passées » dans la feuille « Si besoin », « pas de délai saisi » sans valeur ; « pas avant 17h40 » sous le nom d'une petite pastille de l'accueil, tant que le délai court, et rien ensuite.

**Doublon**:
Ligne qu'on ajoute alors que le même médicament figure déjà sur une ligne non retirée d'une autre ordonnance active : rattachements à la même spécialité, au même groupe générique (une marque et son générique comptent ensemble) ou à la même dénomination commune, ou même libellé quand l'une des deux lignes est libre. L'appli avertit avec le prescripteur de l'autre ordonnance et propose par défaut de ne pas l'ajouter ; « L'ajouter quand même » crée une ligne indépendante.

**Hors traitement**:
Situation d'une boîte non vide dont la ligne ne fait plus partie du traitement (ordonnance archivée ou ligne retirée), quelles que soient les équivalences de son produit. Ce n'est pas un statut : la boîte reste fermée ou entamée. Elle ne compte plus dans le stock d'aucune ligne : c'est le stock à rapporter en pharmacie.
_À l'écran_ : quand on choisit ce que deviennent des boîtes, « À rapporter en pharmacie » et « ne compte plus » ; « hors traitement » reste dans l'onglet Pharmacie.

## Produits

**Produit**:
Médicament réellement délivré (nom commercial, ex. "Aspirine Biogaran 75 mg"), identifié par son code CIP13 quand il est connu, sinon par un identifiant interne. Un produit dont le CIP13 est absent de la base médicaments est complété par le patient (nom, unités) et retrouvé ensuite par son CIP13 ; un produit hors base, saisi à la main sans CIP13, reçoit l'identifiant interne.
_Avoid_: générique, boîte

**Aspect**:
Forme et couleurs dessinées d'un produit, pour qu'il ressemble au vrai comprimé : ovale, rond, gélule (deux couleurs, tête et corps) ou sachet ; les autres unités ont un pictogramme fixe dont seule la couleur se choisit. La base médicaments le propose quand elle le connaît ; une correction de l'utilisateur l'emporte toujours, survit aux mises à jour de la base et vaut pour toute la spécialité du produit. Une prise montre l'aspect du produit de la boîte qui sera décomptée (une fois notée, de celle qui l'a été), découpé selon la dose (demi, quart, plusieurs) ; sans aspect connu, une silhouette en pointillé. Une ligne d'ordonnance n'a pas d'aspect.
_Avoid_: apparence, représentation

**Équivalence**:
Lien mémorisé entre un produit et une ligne d'ordonnance, avec son ratio. Une boîte ne reste affectée à une ligne que tant que son produit a une équivalence avec elle.
_À l'écran_ : « équivalence » (« Modifier l'équivalence », « Ces produits sont équivalents à Ramipril 5 mg »).

**Ratio**:
Nombre d'unités de ligne représentées par une unité de produit (1 par défaut, toujours 1 entre spécialités d'un même groupe générique). Ex. ligne Ramipril 5 mg, produit Ramipril 10 mg : ratio 2.
_À l'écran_ : jamais « ratio » ; une phrase en toutes lettres, sans abréviation : « 1 comprimé = 2 comprimés de Ramipril 5 mg ».

**Spécialité**:
Médicament autorisé dans la base médicaments, identifié par son code CIS, avec un nom, un dosage et une forme (ex. "Kardégic 75 mg, poudre pour solution buvable en sachet-dose"). Un même produit appartient à une spécialité ; une spécialité a plusieurs conditionnements.

**Groupe générique**:
Ensemble de spécialités substituables entre elles (même substance, même dosage), autour d'une spécialité de référence (le princeps).

**Dénomination commune**:
Médicament défini par ses substances, leurs dosages et son unité de ligne, sans marque ni laboratoire, tel qu'un médecin le prescrit (ex. "Paracétamol 1 g", comprimé ; "Ibuprofène 400 mg + caféine 100 mg", comprimé). Elle n'existe que pour une composition qui n'a pas de groupe générique, et réunit toutes les spécialités de cette composition, marques comprises. Une boîte dosée en sel et une boîte dosée en base ne sont pas dans la même dénomination commune, puisque ce n'est pas la même quantité de molécule ; le libellé n'affiche le sel que pour les distinguer (ex. "Morphine (sulfate) 10 mg" et "Morphine 10 mg"). Elle se trouve aussi par les synonymes de ses substances : "aspirine" propose "Acide acétylsalicylique 100 mg", et une spécialité de cette dénomination commune dont le nom commence par ce synonyme (Aspirine Upsa) est un générique de laboratoire, comme Paracetamol Arrow.
_Avoid_: DCI (c'est le nom de la substance seule), médicament virtuel, composition
_À l'écran_ : jamais le terme ; seulement son libellé, présenté comme un groupe générique.

**Base médicaments**:
Référentiel public des médicaments commercialisés en France, et de ceux arrêtés depuis moins de 3 ans pour reconnaître les boîtes encore à la maison, embarqué dans l'appli dès l'installation puis mis à jour par téléchargement. Il permet de retrouver une spécialité, un groupe générique ou une dénomination commune par nom ou par substance, y compris par un synonyme de la substance selon l'ANSM ("aspirine" pour l'acide acétylsalicylique), et donne pour un CIP13 le produit, son conditionnement, ses unités par boîte et son groupe générique. Il ne contient aucune donnée de l'utilisateur.
_Avoid_: référentiel

## Stock

**Boîte**:
Une boîte physique d'un produit, avec ses unités initiales, ses unités restantes et son statut : fermée, entamée (ouverte d'office au premier décompte, jamais à la main, ou entrée déjà entamée ; plusieurs par ligne possibles), vide (dès qu'elle arrive à 0 unité ; elle quitte le stock mais reste dans le journal). Elle porte aussi, quand son code les donne, son numéro de série, son lot et sa date de péremption ; le numéro de série empêche d'entrer deux fois la même boîte. Elle est affectée à une seule ligne d'ordonnance, parmi celles qui ont une équivalence avec son produit ; quand plusieurs lignes actives conviennent, l'utilisateur choisit à l'entrée.

**Mouvement**:
Toute variation de stock : entrée de boîte, ouverture, prise et prise annulée, liés à la prise qui les a causés (une prise annulée rend les unités aux boîtes d'où elles venaient, sans dépasser leurs unités initiales, ni remettre en stock une boîte jetée, rapportée en pharmacie ou sortie du suivi, ou une boîte vide dont le produit n'a plus d'équivalence avec sa ligne ; elle s'inscrit au journal même quand rien n'a pu être rendu), ajustement, réaffectation (une boîte passe d'une ligne d'ordonnance à une autre, sans changer ses unités).
_À l'écran_ : l'historique des boîtes ; une réaffectation s'y lit « déplacée ».

**Ajustement**:
Mouvement de correction manuelle d'une boîte, avec une raison (inventaire, perte, casse, jeté, autre ; et, pour une boîte hors traitement seulement, rapportée en pharmacie ou sortie du suivi). Seuls inventaire et autre peuvent faire monter une boîte, jamais au-delà de ses unités initiales.
_Avoid_: réaffectation (ce n'est pas une correction de quantité)
_À l'écran_ : « Corriger » pour le geste, « correction » au journal ; la raison inventaire s'affiche « recompté », sortie du suivi « gardée hors suivi ».

**Couverture**:
Nombre de jours de traitement que le stock d'une ligne permet encore.

**Stock bas**:
Situation d'une ligne du traitement dont la couverture passe sous un seuil unique pour tout le traitement (7 jours par défaut), ou sous les jours de traitement restants s'ils sont moins nombreux (ordonnance ponctuelle avec durée). Une ligne « si besoin » est en stock bas quand son stock passe sous son seuil minimum, si elle en a un. Elle cesse quand le stock remonte au-dessus du seuil.

**Rappel de stock bas**:
Notification qui dit combien de lignes sont en stock bas et ce qu'il reste de la plus urgente : envoyée à l'heure du moment « matin » qui suit le passage en stock bas, puis tous les deux jours tant qu'une ligne y reste.

**Liste pharmacie**:
Lignes du traitement, regroupées par ordonnance, avec pour chacune le nombre de boîtes conseillé pour couvrir un horizon (30 jours par défaut), ou « pas besoin ». Elle dit quoi demander au pharmacien, et quoi ne pas prendre, quand la totalité de l'ordonnance n'est pas nécessaire. Les ordonnances en attente n'y figurent pas.

## Prises

**Moment**:
Créneau global (matin, midi, soir, coucher) auquel l'utilisateur associe une heure. Les moments restent dans cet ordre, dans la même journée. Toutes les lignes d'un moment se prennent à son heure : une ligne n'a pas d'heure propre.

**Heures habituelles**:
L'heure de chaque moment, valable les jours sans heures alternatives.

**Heures alternatives**:
Autre heure pour chacun des quatre moments, qui remplace les heures habituelles certains jours de la semaine choisis par l'utilisateur (ex. le week-end). Un seul jeu, facultatif. L'heure d'une prise dépend du jour de la prise.

**Prise**:
Occurrence d'un moment un jour donné, avec les lignes à prendre (prise planifiée), ou prise d'une seule ligne « si besoin » notée par l'utilisateur au moment où il la prend (prise déclarée). Plusieurs lignes « si besoin » notées ensemble font une prise déclarée chacune, à la même heure. Une prise déclarée n'a pas de rappel, elle est toujours effectuée, et l'annuler la supprime ; elle se modifie ou s'annule pendant 24 heures après son heure réelle. Statuts d'une prise planifiée : à venir, en retard (15 minutes après l'heure prévue), manquée (2 heures après l'heure prévue, l'appli cesse de la rappeler), effectuée (toutes ses lignes prises), effectuée en partie (au moins une ligne prise et au moins une non prise), sautée (aucune ligne prise, par choix). Une ligne non prise l'est pour de bon : elle ne se rattrape qu'en modifiant la prise. Une prise se valide, se modifie ou s'annule pendant 24 heures après son heure prévue, avec l'heure réelle, même manquée ou avant son heure ; au-delà, elle est figée. L'heure réelle se règle du début du jour de la prise (0h00) à maintenant ; pour une prise déclarée, du début de la veille, pour remettre au soir une prise notée après minuit. Une prise créée après coup, pour des jours où l'appli n'a pas pu la créer à temps (téléphone éteint, appli arrêtée), est manquée d'office et reste modifiable 24 heures après sa création.
_Avoid_: prise « prise » (dire effectuée), oubliée (dire manquée), notée à l'écran (dire « pris » pour le geste : « Pris ! », « Midi pris à 13h00 » ; « effectuée » pour le statut)

**Escalade**:
Suite des rappels d'une prise tant qu'elle n'est pas réglée : notification à l'heure prévue, relance à 15 minutes, alarme plein écran à 30 minutes qui sonne même en silencieux et revient toutes les 15 minutes, jusqu'à ce que la prise soit manquée. Seule l'alarme se reporte : reporter coupe les rappels 15 minutes sans repousser le passage en manquée. Plusieurs prises en alarme en même temps partagent une seule alarme.
_Avoid_: relance (c'est une étape de l'escalade), snooze

**Fiabilité des rappels**:
Ce qu'on peut attendre des rappels avec les réglages actuels du téléphone : sûrs, fragiles (ils pourraient arriver en retard ou sans son) ou bloqués (ils ne peuvent pas sonner). Rien n'est signalé tant que le traitement n'a aucune ligne planifiée.

**Alarme d'essai**:
Alarme lancée depuis les Réglages pour vérifier que le téléphone sonne. Elle montre les lignes d'une vraie prise, mais n'en est pas une : elle ne note rien et ne décompte rien.
_Avoid_: test

## Hors V1

Termes prévus par le PRD et gardés pour plus tard. En V1, il n'y a pas de contenants : une prise décompte directement les boîtes.

**Contenant**:
Pilulier, réserve, récipient nomade ou autre, qui contient des quantités de produits sorties des boîtes. Les quantités sont suivies par produit, la cible est définie par ligne d'ordonnance en unités de ligne.
_Avoid_: pilulier (c'est un type de contenant)

**Contenant principal**:
Le contenant décompté par défaut à la validation d'une prise.

**Cible**:
Quantité, en unités de ligne, qu'un contenant doit contenir pour une ligne d'ordonnance après remplissage.

**Remplissage**:
Transfert d'unités d'une ou plusieurs boîtes vers un contenant.
