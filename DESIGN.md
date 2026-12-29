---
name: mediplanner
description: Carnet de prises dessiné à la main, couleurs acidulées, trait d'encre qui tremble.
colors:
  encre: "#16140F"
  papier: "#FFF8EA"
  blanc: "#FFFFFF"
  jaune-pastille: "#FFC93C"
  citron: "#DFF34A"
  pervenche: "#8C95E3"
  orange: "#FF8A3D"
  corail: "#FF6B5B"
  rose: "#FFA6C9"
  menthe: "#7FE0C2"
typography:
  horloge:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "58px"
    fontWeight: 800
    lineHeight: 1
    letterSpacing: "-0.04em"
  display:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "40px"
    fontWeight: 800
    lineHeight: 1
    letterSpacing: "-0.03em"
  headline:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "28px"
    fontWeight: 800
    lineHeight: 1.05
    letterSpacing: "-0.03em"
  title:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "22px"
    fontWeight: 800
    lineHeight: 1.1
    letterSpacing: "-0.02em"
  button:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "18px"
    fontWeight: 750
    lineHeight: 1
    letterSpacing: "-0.01em"
  item:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "17px"
    fontWeight: 700
    lineHeight: 1.15
    letterSpacing: "-0.01em"
  body:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "16px"
    fontWeight: 500
    lineHeight: 1.35
  action:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "15px"
    fontWeight: 700
    lineHeight: 1.2
  small:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "14px"
    fontWeight: 600
    lineHeight: 1.3
  label:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "13px"
    fontWeight: 650
    lineHeight: 1.25
  caption:
    fontFamily: "Bricolage Grotesque, sans-serif"
    fontSize: "12px"
    fontWeight: 650
    lineHeight: 1.2
  hand-title:
    fontFamily: "Shantell Sans, cursive"
    fontSize: "22px"
    fontWeight: 700
    lineHeight: 1.1
    letterSpacing: "-0.02em"
  hand-lg:
    fontFamily: "Shantell Sans, cursive"
    fontSize: "17px"
    fontWeight: 700
    lineHeight: 1.2
  hand:
    fontFamily: "Shantell Sans, cursive"
    fontSize: "16px"
    fontWeight: 500
    lineHeight: 1.4
  hand-tag:
    fontFamily: "Shantell Sans, cursive"
    fontSize: "15px"
    fontWeight: 700
    lineHeight: 1.2
  hand-sm:
    fontFamily: "Shantell Sans, cursive"
    fontSize: "14px"
    fontWeight: 500
    lineHeight: 1.4
  hand-xs:
    fontFamily: "Shantell Sans, cursive"
    fontSize: "12px"
    fontWeight: 500
    lineHeight: 1.2
rounded:
  tag: "10px 6px 12px 8px"
  card: "22px 16px 24px 18px / 18px 24px 16px 22px"
  big: "28px 34px 26px 32px / 32px 26px 34px 28px"
  pill: "999px"
spacing:
  s1: "4px"
  s2: "8px"
  s3: "12px"
  s4: "16px"
  s5: "20px"
  s6: "24px"
components:
  button-primary:
    backgroundColor: "{colors.citron}"
    textColor: "{colors.encre}"
    rounded: "{rounded.card}"
    padding: "0 24px"
    height: "56px"
  button-dark:
    backgroundColor: "{colors.encre}"
    textColor: "{colors.jaune-pastille}"
    rounded: "{rounded.card}"
    padding: "0 24px"
    height: "56px"
  button-small:
    backgroundColor: "{colors.papier}"
    textColor: "{colors.encre}"
    rounded: "{rounded.card}"
    padding: "0 18px"
    height: "48px"
  container-select:
    backgroundColor: "{colors.blanc}"
    textColor: "{colors.encre}"
    rounded: "{rounded.pill}"
    padding: "0 14px"
    height: "44px"
  tile-taken:
    backgroundColor: "{colors.blanc}"
    textColor: "{colors.encre}"
    rounded: "{rounded.card}"
    padding: "8px 10px"
    height: "62px"
  tile-not-taken:
    backgroundColor: "{colors.jaune-pastille}"
    textColor: "{colors.encre}"
    rounded: "{rounded.card}"
    padding: "8px 10px"
    height: "62px"
  tag-late:
    backgroundColor: "{colors.corail}"
    textColor: "{colors.encre}"
    rounded: "{rounded.tag}"
    padding: "1px 9px"
  tag-done:
    backgroundColor: "{colors.menthe}"
    textColor: "{colors.encre}"
    rounded: "{rounded.tag}"
    padding: "1px 9px"
  sticker-stock:
    backgroundColor: "{colors.orange}"
    textColor: "{colors.encre}"
    rounded: "{rounded.card}"
    padding: "12px 14px"
  sticker-ordonnance:
    backgroundColor: "{colors.rose}"
    textColor: "{colors.encre}"
    rounded: "{rounded.card}"
    padding: "12px 14px"
  snackbar:
    backgroundColor: "{colors.encre}"
    textColor: "{colors.papier}"
    rounded: "{rounded.card}"
    padding: "12px 12px 12px 16px"
  nav-bar:
    backgroundColor: "{colors.papier}"
    textColor: "{colors.encre}"
    height: "72px"
  nav-item-active:
    backgroundColor: "{colors.citron}"
    textColor: "{colors.encre}"
  nav-item-stock-alert:
    backgroundColor: "{colors.orange}"
    textColor: "{colors.encre}"
---

# Design System: mediplanner

Ce fichier est la référence visuelle de l'appli. Les valeurs de l'en-tête font foi. Les fichiers qui l'accompagnent :

| Quoi | Où |
|---|---|
| Feuille de style commune des maquettes (jetons + composants) | `docs/design/system/mediplanner.css` |
| Tous les dessins : icônes, comprimés, mascottes, gribouillis, filtre de tremblement | `docs/design/system/sprite.js` (source unique) |
| Les mêmes dessins en SVG séparés, pour Android Studio | `docs/design/assets/` (générés par `node docs/design/tools/export-assets.mjs`) |
| Les mêmes dessins en Vector Drawables, pour l'appli | `app/src/main/res/drawable/` (générés par `bash docs/design/tools/export-drawables.sh`) |
| L'icône de l'appli : la pastille avec la gélule en attente, sur fond jaune | `app/src/main/res/mipmap-anydpi/ic_launcher.xml` (dessins générés par `node docs/design/tools/export-icone.mjs`) |
| Polices auto-hébergées | `docs/design/system/fonts/` (maquettes, woff2) et `app/src/main/res/font/` (appli, TTF variables) |
| Jetons et trait dessiné en Compose | `app/src/main/kotlin/app/mediplanner/ui/theme/` (`Couleurs`, `Typo`, `Encre`) |
| Écran de référence "Aujourd'hui" | `docs/design/maquettes/accueil.html` |
| Planche de tous les jetons, composants et dessins | `docs/design/maquettes/planche.html` |
| Explorations archivées (ne plus s'en servir comme référence) | `docs/design/explorations/` |
| Images d'inspiration d'origine | `docs/design/refs/` |

Une nouvelle maquette part d'une copie de `maquettes/accueil.html` : elle charge `mediplanner.css` et `sprite.js`, rien d'autre. Un nouveau dessin s'ajoute dans `sprite.js`, puis on relance les deux exports (SVG, puis Vector Drawables). Les comprimés font exception côté appli : leur couleur change par produit, ils sont redessinés dans `ui/dessins/Comprimes.kt`.

## Overview

**Creative North Star: "Le carnet de prises gribouillé"**

L'appli ressemble au carnet qu'on tiendrait soi-même au feutre : des contours d'encre noirs qui tremblent un peu, des aplats de couleurs acidulées posés dedans, des annotations écrites à la main, quelques étoiles griffonnées dans les marges. Le ton est joyeux et direct, jamais médical ni clinique : pas de blanc d'hôpital, pas de bleu santé, pas de gris.

Sous le dessin, l'écran reste une appli Android ordinaire. Barre de navigation en bas, boutons, cases à cocher, messages de confirmation : chaque contrôle est à sa place habituelle et se comporte comme on s'y attend. Le style ne change que quatre choses : la typographie, la palette, la densité et un geste signature, l'appui long sur la pastille.

La densité est faible. Un écran a une action principale, elle est grosse et touchable. Le reste se replie, ou part dans un onglet.

**Key Characteristics:**
- Contour d'encre de 2,5 px qui tremble, coins irréguliers, ombre d'encre pleine décalée vers le bas à droite.
- Aplats acidulés à l'échelle de l'écran : l'écran Aujourd'hui est entièrement jaune.
- Deux voix typographiques : une grotesque expressive pour structurer, une écriture à la main pour annoter.
- Mascottes comprimé et gélule qui réagissent aux actions (inquiète, en attente, contente).
- Statuts toujours doublés d'un mot ou d'une icône, jamais portés par la seule couleur.

## Colors

Une encre presque noire qui trace tout, et des couleurs vives qui remplissent, chacune avec un rôle fixe.

### Primary
- **Jaune pastille** (jaune-pastille) : fond de l'écran Aujourd'hui, la couleur de l'appli. Sert aussi de fond aux tuiles "pas pris".
- **Citron** (citron) : ce qui est choisi ou actif. Onglet actif, bouton principal, surligneur sous un mot de titre.

### Secondary
- **Menthe** (menthe) : pris, fait, tout va bien. Moment validé, anneau de la pastille une fois la prise notée.
- **Corail** (corail) : à faire maintenant ou en retard. Étiquette "+11 min", moment en cours, étiquette "pas pris".
- **Orange** (orange) : attention. Stock bas (onglet Stock, autocollant), prise partielle (moitié de pastille), délai entre deux prises pas encore passé (hachures, disque de la pastille, arc et "pas avant 17h40" d'une petite pastille).

### Tertiary
- **Pervenche** (pervenche) : information neutre et sélection secondaire. Bandeaux d'information, segment choisi, mascotte comprimé.
- **Rose** (rose) : rappels administratifs, en pratique l'ordonnance qui expire.

### Neutral
- **Encre** (encre) : tous les traits, tout le texte, toutes les ombres. Il n'y a pas de gris dans l'appli. Un texte secondaire est de l'encre à 78 % d'opacité.
- **Papier** (papier) : fond neutre chaud. Barre de navigation, frise de la journée, feuilles du bas.
- **Blanc** (blanc) : cartes de contenu, cases à cocher, tuiles, disque de la pastille.

### Named Rules
**The Un Rôle Une Couleur Rule.** Une couleur ne change jamais de sens d'un écran à l'autre. Le corail veut toujours dire "maintenant / en retard", la menthe toujours "fait". Si un nouvel état n'a pas de couleur, il prend l'encre et un mot.

**The Pas De Gris Rule.** Ni texte gris, ni bordure grise, ni fond gris. Pour atténuer, on baisse l'opacité de l'encre ou on passe en pointillés.

**The Écran Coloré Rule.** Chaque onglet a un fond de couleur pleine (Aujourd'hui = jaune pastille). Les cartes blanches se posent dessus. On ne fait pas d'écran blanc avec une touche de couleur.

## Typography

**Display Font:** Bricolage Grotesque (repli : police sans-serif du système)
**Hand Font:** Shantell Sans (repli : cursive)

**Character:** Une grotesque ronde et un peu bancale qui structure l'écran, et une vraie écriture de feutre pour tout ce qu'on noterait à la main dans un carnet.

### Hierarchy
Dix tailles, toujours les mêmes, de 12 à 40 sp (l'heure de l'alarme plein écran fait exception, à 58 sp). Une maquette n'utilise que les variables `--fs-*` de `mediplanner.css`, jamais une taille en dur.

**Bricolage Grotesque**
- **Display** (800, 40 sp, 1) : le nom du moment en cours ("Midi"). Un seul par écran. "Coucher", trop long pour tenir à côté de l'heure, passe à 28 sp.
- **Headline** (800, 28 sp, 1.05) : titre d'un écran secondaire ("Stock", "Samedi 12 décembre").
- **Title** (800, 22 sp, 1.1) : titre de carte ou de feuille ("Qu'as-tu pris ce midi ?").
- **Button** (750, 18 sp, 1) : texte du bouton principal et du bouton encre.
- **Item** (700, 17 sp, 1.15) : nom de médicament dans une liste à cocher.
- **Body** (500, 16 sp, 1.35) : phrases, texte courant.
- **Action** (700, 15 sp, 1.2) : petit bouton, lien ("Pas tout pris ?"), ligne de contexte en haut d'écran ("Sam. 12 déc.").
- **Small** (600, 14 sp, 1.3) : texte dense dans un petit contenant. Nom de médicament dans une tuile (en 750), sélecteur de contenant, autocollant, message de confirmation.
- **Label** (650, 13 sp, 1.25) : précision sous un nom ("pendant le repas", "20 mg · ×1").
- **Caption** (650, 12 sp, 1.2) : libellés de la barre du bas, noms des moments dans la frise, compteur d'alerte, noms sous les petites pastilles (en 750). Un de ces noms, trop long pour sa colonne, se resserre : même taille, lettres plus étroites (axe de largeur de la police, 85 puis 75 %).

**Shantell Sans (écrit à la main)**
- **Hand-lg** (700, 17 sp) : quantité en bout de ligne (×1, ×½, 1 sachet).
- **Hand** (500, 16 sp) : heure du moment ("12h30") et annotations.
- **Hand-tag** (700, 15 sp) : étiquettes d'état ("+11 min"). À côté du moment, sur l'accueil, 13 sp ; "pris à 8h04", le plus long, 12 sp en 600.
- **Hand-sm** (500, 14 sp) : consignes et résumés ("Touche un médicament que tu n'as pas pris.", "3 prises sur 4 à faire").
- **Hand-xs** (500, 12 sp) : heures sous la frise, étiquette "pas pris" (en 700).

12 sp est le minimum : rien de plus petit, même pour une heure.

### Named Rules
**The Écrit À La Main Rule.** Shantell Sans sert à ce qu'on écrirait au feutre : une heure, une quantité, un encouragement, une consigne. Jamais pour un titre ni pour un bouton.

**The Nom D'Ordonnance Rule.** Le nom affiché est celui de la ligne d'ordonnance ("Atorvastatine 20 mg"), jamais celui de la boîte. Seule exception : dans la dose d'une tuile, le produit d'un autre dosage ("½ comprimé de Ramipril 10 mg"), sous le nom de la prescription.

**The Prescription Rule.** Le mot "ligne" n'apparaît jamais à l'écran : c'est un mot de la spec et du code. On nomme le médicament prescrit ("Ramipril 5 mg"), avec le médecin quand il faut lever un doute ("Ramipril 5 mg (Dr Bernard)"). Quand il faut un nom commun : "médicament" sur les écrans d'ordonnance ("Médicaments", "Ajouter un médicament", "2 médicaments"), "prescription" quand il faut distinguer une boîte de ce qui est prescrit ("Pour quelle prescription est cette boîte ?").

## Layout

Écran de téléphone compact (référence : 360 × 780 dp, Galaxy S25). Marges latérales de 20 dp, grille d'espacement de 4 (4, 8, 12, 16, 20, 24). Les éléments d'un même groupe sont à 8 ou 12 dp, les groupes entre eux à 16 à 24 dp.

Structure d'un onglet, de haut en bas : ligne de contexte (date à gauche, résumé manuscrit à droite), bloc principal avec l'action, contenu, puis la barre de navigation fixe de 72 dp. Le contenu défile, la barre reste. Sur l'accueil, la ligne de contexte fait 28 dp de haut, juste sous la barre d'état : la zone tactile de 48 dp des réglages en déborde.

Les listes de médicaments passent en tuiles sur deux colonnes (gap 12 dp). Un nombre impair laisse la dernière tuile sur toute la largeur. À partir de 7 ou 8 médicaments, l'écran défile, la pastille reste en haut.

Cibles tactiles de 48 dp au minimum, 8 dp entre deux cibles. Quand la place manque, le dessin ou le texte peut déborder de sa cible, jamais l'inverse. L'action principale fait 56 dp de haut ou plus.

## Elevation & Depth

La profondeur ne vient pas de la lumière mais de l'encre : chaque élément détaché a une ombre pleine, couleur encre, sans flou, décalée vers le bas à droite et qui tremble comme son contour. Pas d'ombre floue, pas de dégradé, pas de verre dépoli.

### Shadow Vocabulary
- **Petite** (décalage 2 dp, 3 dp vers le bas) : cases à cocher, sélecteur de contenant, étiquettes.
- **Moyenne** (3 dp, 4 dp) : tuiles, autocollants, boutons secondaires.
- **Grande** (5 dp, 6 dp) : la pastille, les panneaux principaux.
- **Aucune** : ce qui est posé à plat ou déjà sombre (message de confirmation, bouton encre, feuille du bas).

### Named Rules
**The Enfoncé Rule.** Appuyer sur un élément le fait glisser sur son ombre (décalage de 3 à 4 dp), comme un tampon qu'on presse. Au survol ou au focus, l'ombre s'allonge de 1 dp.

## Shapes

Tout est dessiné à main levée : contour de 2,5 dp couleur encre qui ondule légèrement, et coins jamais égaux entre eux.

- **Carte** (coins 22 / 16 / 24 / 18, voir `rounded.card`) : tuiles, panneaux, boutons rectangulaires.
- **Grande carte** (`rounded.big`) : grands panneaux.
- **Pilule** (999) : sélecteur de contenant, puces.
- **Étiquette** (`rounded.tag`) : petites étiquettes d'état manuscrites.
- **Disque irrégulier** (rayons 50 / 47 / 52 / 49 %) : la pastille.

**Mise en œuvre dans les maquettes HTML.** Le contour et l'ombre sont deux calques (`::before`, `::after`) déformés par le filtre SVG `#wobble` (bruit fractal, fréquence 0,035, intensité 3,2). Le texte n'est jamais déformé.

**Mise en œuvre en Jetpack Compose** (en place depuis l'écran Aujourd'hui, voir `ui/theme/Encre.kt`) :
- une `Shape` maison qui trace le contour en ajoutant un léger décalage pseudo-aléatoire (1 à 1,5 dp) sur des points intermédiaires. Le hasard part d'une graine fixe par composant, pour que le dessin ne bouge pas à chaque affichage ;
- l'ombre est le même tracé, rempli d'encre et décalé, dessiné avec `drawBehind` ;
- les icônes et mascottes s'importent depuis `docs/design/assets/` en Vector Drawable. Le tremblement des icônes peut s'obtenir par un `RenderEffect` AGSL (Android 13 et plus), sinon on garde les icônes nettes. Ce n'est pas bloquant, le contour des formes suffit à porter le style.

### Named Rules
**The Jamais Droit Rule.** Aucun contour n'est un rectangle parfait. Un séparateur est un pointillé d'encre, pas un filet.

## Components

### Buttons
- **Shape :** carte (`rounded.card`), contour d'encre, ombre moyenne.
- **Principal :** fond citron, texte encre 750 18 sp, 56 dp de haut. Un seul par écran.
- **Encre :** fond encre, texte jaune pastille, sans ombre. Pour valider dans une feuille du bas ("Noter 4 sur 5").
- **Petit :** fond papier, 48 dp, texte 15 sp, icône à gauche possible.
- **Compact :** le petit en moins haut, 34 dp dessinés, texte 14 sp, ombre petite, dans une zone tactile de 48 dp. Pour un accès secondaire à droite d'un titre : "Mes ordonnances", en haut de l'onglet Pharmacie. Il passe sous le titre si le texte du système est agrandi.
- **Lien :** texte souligné de 2 dp, pour les actions de repli ("Pas tout pris ?").
- **États :** enfoncé = glisse sur l'ombre ; focus = anneau d'encre de 3 dp décalé de 3 dp ; désactivé = encre à 40 %.

### Chips
- **Étiquettes d'état :** manuscrites, bordure 2 dp, fond selon le rôle : corail (retard), menthe (pris), papier (sautée), orange (stock). Un temps qui reste ("dans 3 h 30") n'a pas de cadre.

### Cards / Containers
- **Corner Style :** carte (`rounded.card`).
- **Background :** blanc sur un fond coloré, papier pour les éléments de structure.
- **Shadow Strategy :** moyenne par défaut, voir Elevation & Depth.
- **Internal Padding :** 12 à 16 dp, 24 dp pour un panneau.
- **Jamais** de carte dans une carte.

### Inputs / Fields
- **Case à cocher :** carré de 30 dp aux coins irréguliers, fond blanc, coche dessinée qui apparaît en tournant. Décochée, le nom à côté est barré et atténué.
- **Tuile médicament :** 62 dp de haut au moins, 10 dp d'écart, sur deux colonnes : comprimé dessiné, libellé de la prescription (750) et dose en mots manuscrite ("½ comprimé"). Le dessin montre ce qu'il faut sortir de la boîte, avec l'aspect du produit décompté : un morceau de la forme pour ¼, ½ et ¾, une à trois formes en quinconce jusqu'à 3 (1½ : une entière et une moitié), au-delà une seule et "×4" dessous. Un pictogramme (flacon, goutte, spray, tube) reste entier et seul. Sans aspect connu, la silhouette de l'unité de la prescription en pointillé, sans couleur. Quand la boîte est d'un autre dosage, la tuile garde le nom de la prescription et la dose se compte en unités de produit ("½ comprimé de Ramipril 10 mg"). Une prise notée garde le produit qu'elle a décompté. Non prise, elle garde son fond, son texte et son dessin, et se barre d'un trait rouge (#E5322D, seul usage de ce rouge) à main levée, du coin bas gauche au coin haut droit, qui déborde un peu de la tuile. Dans la feuille "Modifier", les tuiles sont compactes : 52 dp de haut.
- **Champs texte :** pas encore dessinés. Même contour et même ombre petite que le sélecteur, fond blanc, libellé au-dessus en Label.
- **Panneau de champs :** pour un formulaire court (en-tête d'ordonnance), les champs se regroupent dans une seule carte blanche, ombre petite. Une rangée de 48 dp par champ, libellé en Label à gauche, valeur à droite, filet d'encre léger entre deux rangées. Une rangée de date se touche en entier et finit par un chevron.
- **Compteurs d'une prescription "si besoin" :** une carte par compteur, sur toute la largeur, - et + de part et d'autre de la valeur manuscrite. "Par prise" passe en citron dès qu'il y a une dose. Dessous, "Espacer d'au moins" reste blanc, parce que le délai est facultatif : "pas de délai" au départ, puis par pas de 1 h, de 1 h à 24 h. L'appli ne propose jamais de valeur, elle dit où la trouver, à la main sous la carte : "Recopie le délai écrit sur l'ordonnance. S'il n'y en a pas, demande à ton pharmacien." Le résumé finit par "6 h entre deux prises", avant le seuil.
- **Liste dans une carte :** les lignes d'une même liste (lignes d'ordonnance en saisie) partagent une carte blanche, séparées par le même filet, plutôt qu'une carte chacune.

### Navigation
- **Barre du bas :** 4 onglets (Aujourd'hui, Stock, Pharmacie, Historique), fond de la couleur de l'écran, filet d'encre de 2,5 dp au-dessus, icône 26 dp et libellé 12 sp.
- **Glisser entre onglets :** glisser le contenu à gauche ou à droite passe à l'onglet voisin, dans l'ordre de la barre, sans boucler. La page suit le doigt et le fond de la barre passe d'une couleur à l'autre. Pas de glissement sur un écran sans barre du bas, ni sous une feuille. Toucher un onglet y va directement, sans animation.
- **Onglet actif :** tache citron dessinée derrière l'icône, légèrement penchée.
- **Onglet Stock en alerte** (une ligne sous le seuil de couverture, 7 jours par défaut) : icône "boîte !", tache orange, libellé "Stock bas" en gras, compteur corail du nombre de lignes concernées. L'icône remue deux fois à l'ouverture, puis reste immobile. Libellé d'accessibilité : "Stock : 1 médicament bientôt épuisé".

### Snackbar
- Fond encre, texte papier, action en citron, visible 5 secondes. Elle confirme une prise avec l'heure et ce qui manque ("Midi pris à 13h00, sans Ramipril", "Midi sauté"), avec "Modifier".

### En-tête de la prise
À gauche de la pastille, le moment en Display et, à sa droite sur deux lignes, l'heure prévue puis l'écart : "Midi", "12h30", "+30 min". Le retard garde son étiquette corail, "dans 3 h 30" s'écrit à la main sans cadre, "pris à 13h00" et "sautée" gardent leur étiquette. Dessous, s'il y a lieu, "puis Coucher 21h30" (lien de 48 dp) et le cadre en pointillé "Avant l'heure, sans rappel", sur une ligne. Puis, s'il y en a, les petites pastilles "si besoin" ; "puis Coucher 21h30" ne prend alors que la hauteur de son texte : ses 48 dp à toucher montent sur le moment, qui ne se touche pas, au lieu de descendre sur les petites pastilles. À 360 dp de large, tout tient à côté de la pastille. Quand la place manque (texte du système agrandi), l'heure et l'écart passent sous le moment : on ne coupe jamais un texte. Les lecteurs d'écran disent le moment (titre), l'heure, puis l'écart.

### La pastille (signature)
Le bouton de validation d'une prise. Disque blanc irrégulier avec une mascotte, ombre grande. Un appui long de 1,1 s remplit un anneau d'encre tremblé autour du disque, puis la prise est notée : l'anneau passe en menthe et la mascotte saute, contente. S'il manque un médicament, l'anneau est orange et le libellé dit "Maintiens (4/5)". Pour un "si besoin" pris trop tôt, c'est le disque qui est orange ("Maintiens quand même"). Au clavier, Entrée maintenue. L'appui long évite les validations par erreur ; on corrige ou annule par "Modifier", dans la snackbar ou depuis la frise, pendant 24 heures.

### Les petites pastilles "si besoin"
Une par prescription "si besoin" active, dans l'ordre de la feuille "Si besoin", sous le moment et à gauche de la grande pastille : un disque blanc irrégulier de 42 dp, ombre petite, avec le dessin de la dose, dans une zone tactile d'au moins 48 dp qui comprend aussi le nom et l'heure. Entre deux zones voisines, 8 dp : le nom et l'heure en débordent un peu, pas le disque. Le nom est sans son dosage, en Caption. Trois par ligne, puis une ligne de plus ; un médicament seul a son texte à droite du disque. Un nom trop long se resserre en lettres plus étroites avant tout : "Paracétamol", "Métoclopramide" restent entiers à la taille de texte normale. Un nom de plusieurs mots passe sur deux lignes ; un seul mot qui ne tient toujours pas finit par "…". Elles restent là quand la prise est notée, et sans prise à afficher, sous "Rien à prendre pour l'instant.". Quand la frise montre un jour passé, elles ne sont pas là : on y vient pour corriger, pas pour noter une prise de maintenant ; "Aujourd'hui" les ramène.

**Une heure sous le nom veut dire "attends".** Tant que le délai court, "pas avant 17h40" en Hand-xs sur fond orange, sur deux lignes à plusieurs, sur une ligne pour un seul, et un arc orange autour du disque pour la part du délai qui reste. Rien dans tous les autres cas : délai passé, pas de délai saisi, jamais prise. Pas de "jamais" : il se lisait "ne jamais prendre". L'heure est écrite sans "demain", faute de place ; les lecteurs d'écran le disent. Tout avance seul avec l'horloge, et minuit n'y change rien.

Les maintenir 1,1 s note la prise tout de suite, à la dose prescrite : l'anneau d'encre se remplit comme sur la grande, puis vient le message de confirmation, avec "Modifier". Un délai en cours ne bloque rien et ne demande rien de plus, seul l'orange prévient. Les toucher (moins de 0,4 s) ouvre la feuille "Si besoin", ce médicament déjà coché. Relâcher entre les deux ne fait rien. Au clavier, Entrée et Entrée maintenue. Elles ne touchent jamais à la prise planifiée. Pour les lecteurs d'écran, chacune est un bouton, "Doliprane 1000 mg, 1 comprimé, pas avant 17h40", avec deux actions, "noter la prise" et "ouvrir le détail".

À côté de la grande pastille, elles débordent de 18 dp dans la marge gauche pour que deux libellés voisins ne se touchent pas, jusqu'à 115 % de taille de texte. Au-delà, à plusieurs, elles passent sous la grande pastille, sur toute la largeur, et par deux au-delà de 150 %. Sous "Rien à prendre pour l'instant.", elles débordent de même à gauche et s'arrêtent avant "Hier", dont la zone tactile descend à leur hauteur.

**Hauteur.** De un à cinq médicaments, à la taille de texte normale, l'accueil n'est pas plus haut qu'avec l'ancienne piste : la seconde ligne prend la place de "Mes ordonnances", parti dans l'onglet Pharmacie. Avec un texte agrandi et quatre ou cinq médicaments en attente, il peut l'être. L'écran défile alors : on ne serre pas davantage, les noms et les heures passent avant.

Conséquence acceptée : le jour même, seule la dernière prise de chaque médicament se corrige, par "Corriger une prise" dans la feuille.

### Frise de la journée
Un rond de 28 dp par prise du jour, dans l'ordre des moments, avec le moment, l'heure prévue et dessous ce qui s'est passé ("à 8h04", "+30 min", "à venir", "sautée", "à 12h52, sans Ramipril"). Menthe + coche = effectuée, moitié menthe moitié orange = effectuée en partie, corail = à l'heure ou en retard, encre pleine + "!" = manquée, papier en pointillé + croix = sautée, blanc = à venir. La prise affichée sur l'accueil est entourée d'un anneau citron cerclé d'encre. Un moment sans prise ce jour-là n'a pas de rond : un rond vide se lirait "à venir". Une prise figée (plus de 24 h) est atténuée, avec "figée" dessous. Toucher une prise qui attend l'affiche sur l'accueil ; avant l'heure, l'en-tête dit "dans 4 h 30" et un cadre en pointillé "Avant l'heure, sans rappel". Aujourd'hui, la frise n'a que ces ronds : les prises "si besoin" sont dans les petites pastilles. Le lien "Hier" est au bout de la ligne "Touche ce que tu n'as pas pris.", juste au-dessus, ou de "Rien à prendre pour l'instant.", seulement si la veille a encore une prise modifiable.

**Un jour passé.** La frise passe sur fond blanc et dit "hier, lundi 21" sous les ronds. Si le traitement a une prescription "si besoin" active, ou s'il y a une prise "si besoin" ce jour-là, une piste en pointillé de 6h à minuit s'y ajoute. Chaque prise "si besoin" y est un petit rond pervenche de 18 dp cerclé d'encre, son heure dessous ; deux repères trop proches s'écartent vers la gauche, à 36 dp au moins ; leur zone tactile fait 48 dp et peut alors se chevaucher. Le nom du jour passe alors au-dessus de la piste. Figé, un repère est atténué sans le mot "figée", faute de place : la feuille le dit, et les lecteurs d'écran aussi. Des prises notées ensemble ont un repère chacune, à la même heure. Toucher un repère ouvre "Dernières prises" sur sa prise. Au bout de la même ligne, avec ou sans piste, "Jour précédent" remonte d'un jour tant que le jour d'avant a une prise modifiable (la frise dit alors "samedi 19") ; ça n'arrive qu'après un rattrapage. "Aujourd'hui", à côté, ramène toujours au jour courant, et la frise y revient d'elle-même après minuit.

### Feuille "Modifier"
Feuille du bas sur l'accueil assombri, barre du bas comprise ; toucher en dehors la ferme. Elle s'ouvre par "Modifier" dans la snackbar, en touchant une prise réglée sur l'accueil, ou en touchant dans la frise une prise réglée, manquée ou figée. En haut, le rond de la frise, le titre ("Midi 12h30", "Midi 12h30, hier") et l'état ("effectuée à 13h00 · modifiable jusqu'à demain 12h30" ; "manquée · modifiable jusqu'à demain 12h30. Coche ce que tu as pris, et quand."). Puis "Pris à" avec - et + par pas de 5 min : le + se désactive à l'heure actuelle ("pas après maintenant"), le - au début du jour de la prise, 0h00 ("pas avant ce jour-là"). Une heure passée minuit dit son jour ("Pris mercredi 23 à"). Puis les tuiles compactes, "Modifier la prise" (bouton encre) et, pour une prise réglée, le lien rouge "Annuler la prise" (#B3261E, le rouge des liens qui retirent une prise, comme "Supprimer" dans "Dernières prises"). Six médicaments tiennent sans défiler. Prise figée : seulement pourquoi, et "Fermer". Une prise "si besoin" a sa propre feuille, "Dernières prises".

### Feuille "Dernières prises"
La correction des prises "si besoin", même feuille du bas que "Modifier". "Modifier" dans la snackbar l'ouvre sur les prises qu'on vient de noter, un repère de la frise d'un jour passé sur la sienne, "Corriger une prise" dans la feuille "Si besoin" sur la dernière de chaque médicament déjà pris. En haut, le rond pervenche et le titre, "Dernière prise" quand il n'y en a qu'une. Puis une carte blanche par prise, ombre petite, à 12 dp d'écart : le dessin de la dose, le nom et, à droite, le lien rouge "Supprimer" en Label ; dessous, l'heure à gauche par pas de 5 min et la dose à droite aux mêmes pas que la saisie d'une prescription, chacune entre - et + de 48 dp. Sous le nom, une seule phrase manuscrite, "Prochaine prise pas avant 17h40", celle que diront l'accueil et la feuille "Si besoin" après "Enregistrer" : le délai part de la prise la plus récente du médicament, sur la feuille ou non, et suit les heures réglées et les annulations ("demain 4h10", "hier 20h00" un autre jour) ; rien si la prescription n'a pas de délai. "hier" ou "avant-hier" s'écrit en petit au-dessus de l'heure quand elle n'est pas d'aujourd'hui. L'heure va du début de la veille de la prise, pour une prise du soir notée après minuit, à maintenant.

"Supprimer" barre le nom et met la carte sur papier, avec "sera supprimée" et le lien "Garder", à l'encre, qui la rend telle qu'elle était. Rien n'est écrit avant "Enregistrer", un seul bouton encre pour toutes les cartes : heures, doses et annulations ensemble. Fermer la feuille ne change rien. Une prise de plus de 24 h n'a ni lien ni réglage : "hier 11h40, ne se modifie plus". Si elles le sont toutes, "Fermer" remplace "Enregistrer".

### Feuille "Si besoin"
Toucher une petite pastille sans la maintenir ouvre une feuille du bas : une seule carte blanche, avec un axe commun qui va de 9 h avant à 9 h après maintenant, "maintenant" en gras au milieu et l'heure 8 h avant et 8 h après. Dessous, une rangée par prescription, séparées par un pointillé : le même dessin que sur l'accueil, le nom, la dose, et une phrase manuscrite sur le délai entre deux prises : "pas avant 17h40" ("pas avant demain 4h10"), "6 h passées", "jamais prise" ou "pas de délai saisi". Puis sa ligne de temps, une piste en pointillé avec un rond pervenche de 18 dp par prise, son heure dessous, et le trait corail de maintenant au milieu. Minuit n'y change rien. Des heures trop proches s'écartent, entières et lisibles ; les ronds restent à leur place. Les lecteurs d'écran disent la phrase et la dernière prise ("dernière prise hier 22h10").

En haut, à droite du titre, le lien "Corriger une prise" en Label, avec une zone tactile de 48 dp qui déborde de la ligne sans agrandir la feuille. Il remplace la feuille par "Dernières prises", sur la dernière prise de chaque médicament "si besoin" déjà pris, sans rien noter de ce qui était coché. Pas de lien si aucun n'a été pris.

Elle s'ouvre sur le médicament touché, déjà coché à sa dose prescrite ; on peut en cocher d'autres, pour les noter ensemble. Toucher une rangée n'importe où la coche : fond citron, - et + de 48 dp pour la dose, aux mêmes pas que la saisie d'une prescription, et la prise à venir sur la piste, un rond blanc de 22 dp en pointillé sur maintenant avec la zone de son délai et "puis 19h00". Dessous, la pastille : "Coche ce que tu prends", puis "Maintiens". Coché trop tôt, son disque passe en orange, la mascotte s'inquiète, elle dit "Maintiens quand même" et, dessous, "Doliprane : 4 h 40 trop tôt", une ligne par médicament, sans le dosage sauf si deux médicaments ne s'en distinguent plus. Un appui long fait une prise par prescription cochée, toutes à la même heure, avec un seul message de confirmation. Le délai informe seulement : il ne bloque jamais une prise. Aucun maximum par jour.

**Zone hachurée.** Le temps à laisser passer après la dernière prise, et rien d'autre : une bande de 16 dp sur la piste, bandes orange de 5 dp penchées sur papier, contour d'encre de 2 dp, de l'heure de la prise à la fin du délai, l'heure de fin en gras dessous. Seule la dernière prise a la sienne. Elle reste une fois le délai passé, avant le trait de maintenant, jusqu'à sortir de l'axe ; un délai plus long que l'axe s'arrête au bord. À 55 % d'opacité avec un contour en pointillé, c'est le délai d'une prise pas encore notée ; son heure ("puis 19h00") remplace alors celle de la fin.

### Alarme plein écran
Un écran à part, par-dessus l'écran verrouillé, sur fond corail ("maintenant / en retard"). En haut, l'heure en grand (Bricolage 800, 58 sp, seul usage de cette taille), puis, écrit à la main, "2 prises en retard" quand il y en a plusieurs. Un cartouche papier par prise, de la plus ancienne à la plus récente : le moment, l'heure prévue, l'étiquette de retard, puis une ligne par médicament avec le dessin de la dose, le nom et la dose en mots. À droite, sa pastille de 84 dp, "pris" : elle note toute la prise. Sa jauge est menthe et plus épaisse que sur l'accueil, où elle reste à l'encre : l'encre disparaîtrait sur l'ombre de la pastille. Une prise réglée se réduit à une ligne menthe, coche et "Soir pris à 21h30". En bas, toujours visible, un seul bouton papier "Reporter les 2 prises 15 min" ("Reporter 15 min" pour une seule), et "Pas tout pris ? Touche une prise pour déverrouiller." Les cartouches défilent s'ils ne tiennent pas. L'alarme se ferme quand toutes les prises sont réglées, reportées ou manquées.

**Essai.** "Essayer l'alarme" ouvre le même écran, avec un bandeau pervenche sous l'heure, "Essai : rien n'est noté ni décompté.", et "Fermer l'essai" à la place de "Reporter". Maintenir la pastille le ferme aussi : la phrase du bas le dit. Il montre les médicaments de la prochaine prise, comme si elle avait 30 min de retard.

### Section "Rappels" des Réglages
Tout en haut des Réglages : une seule carte blanche, une rangée par réglage du téléphone, séparées par un filet. Dans chaque rangée, le nom, l'étiquette d'état ("fait" menthe, "à faire" ou "à vérifier" orange), une phrase courte et un bouton compact qui ouvre l'écran d'Android. La rangée "Applis en veille", sur Samsung après une alarme en retard, a en plus un bouton compact "C'est vérifié", qui la retire. Une phrase par rangée, sur une ligne si possible : même les cinq rangées tiennent sur un écran avec "Essayer l'alarme". Sous la carte, "Essayer l'alarme" et sa phrase.

Sur l'accueil, l'icône des réglages porte une pastille orange "!" de 18 dp dès qu'un réglage est à revoir. Un bandeau orange "Les rappels ne peuvent pas sonner, corriger" s'y ajoute sous la date si les rappels sont bloqués ; il se touche en entier.

### Mascottes et illustrations
- Deux personnages : la gélule (corail et blanc) et le comprimé (pervenche). Trois humeurs : attente, inquiète (retard), contente (prise notée). Elles réagissent à une action, elles ne décorent pas. Chaque mascotte est un corps (`m-caps`, `m-tab`) plus un visage par humeur (`m-caps-inquiete`, etc.) : changer d'humeur, c'est changer de visage, jamais redessiner le corps.
- Comprimés dessinés (ovale, rond, gélule, demi, sachet) : la couleur se règle par produit pour ressembler au vrai comprimé.
- Gribouillis (étincelle, étoile, boucle, cœur) : deux ou trois par écran au plus, dans les marges, jamais sur une zone qu'on touche.
- Pour une illustration plus riche (écran vide, fin de journée, accueil du premier lancement), la générer avec ce gabarit puis la déposer dans `docs/design/assets/illustrations/` :

  > Hand-drawn flat illustration of [SUJET], thick wobbly black ink outline (#16140F), flat fills only in acid yellow #FFC93C, lime #DFF34A, periwinkle #8C95E3, coral #FF6B5B, orange #FF8A3D, pink #FFA6C9, mint #7FE0C2, white highlights, no gradient, no shading, small doodle sparkles and stars around, playful sticker style, transparent background

## Do's and Don'ts

### Do:
- **Do** partir de `docs/design/maquettes/accueil.html` pour toute nouvelle maquette, et ne charger que `mediplanner.css` et `sprite.js`.
- **Do** ajouter tout nouveau dessin dans `sprite.js` (grille 24, trait 2 arrondi, currentColor), puis relancer `node docs/design/tools/export-assets.mjs`.
- **Do** donner à chaque écran une seule action principale, en haut, d'au moins 56 dp.
- **Do** doubler chaque statut d'un mot ou d'une icône : "+11 min", "pas pris", "Stock bas".
- **Do** garder les contrôles Android habituels (barre de navigation en bas, feuille du bas, snackbar) et ne changer que leur dessin.
- **Do** proposer d'annuler après chaque action qui écrit quelque chose (ajustement, entrée en stock) ; pour une prise, c'est "Modifier", qui permet aussi de l'annuler.
- **Do** dire "pris" pour le geste du patient ("Pris !", "Midi pris à 13h00", "Soir pris à 21h30") et "effectuée" pour le statut d'une prise (frise, lecteurs d'écran, feuille "Modifier"). Le sujet du message est le moment, d'où "Midi sauté" au masculin.

### Don't:
- **Don't** utiliser de gris, de dégradé, d'ombre floue ou d'effet verre.
- **Don't** tracer un rectangle parfait ou un filet droit : contour tremblé ou pointillé d'encre.
- **Don't** utiliser d'emoji ou de caractère Unicode à la place d'une icône dessinée.
- **Don't** mettre Shantell Sans sur un titre ou un bouton.
- **Don't** poser une carte dans une carte.
- **Don't** utiliser de tiret cadratin dans les textes de l'appli : utiliser "-".
- **Don't** afficher l'alerte de stock bas sur l'écran Aujourd'hui : elle vit dans l'onglet Stock.
- **Don't** modifier à la main les SVG de `docs/design/assets/` : ils sont régénérés depuis `sprite.js`.
