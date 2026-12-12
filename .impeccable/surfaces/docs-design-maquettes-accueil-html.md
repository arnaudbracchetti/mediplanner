---
version: 1
slug: "docs-design-maquettes-accueil-html"
primary_target: "docs/design/maquettes/accueil.html"
related_targets: []
---

# Aujourd'hui (écran principal Android)

Mode: Operate. Build: code-led. Maquette de référence : docs/design/maquettes/accueil.html (360x780 dp).
Audience : le patient, seul utilisateur. Tâche : noter la prise du moment en un geste, signaler ce qui n'a pas été pris, voir la journée.
Choix de l'utilisateur (12/12/2026) : variante "pastille + tuiles" (exploration C). L'alerte stock bas passe par l'onglet Stock de la barre du bas. L'alerte d'expiration d'ordonnance n'a pas encore d'emplacement (notification ORD-5 ou onglet Pharmacie, à décider).

## Direction contract

THESIS: La prise du moment se note d'un appui long sur une pastille-mascotte ; les médicaments sont des tuiles toutes visibles qu'on décoche. Refuse le tableau de bord santé gris (anneau d'observance, chiffres en vedette, cartes blanches sur blanc).

OWN-WORLD: Voir DESIGN.md. Fond jaune pastille plein, cartes blanches au contour d'encre tremblé, ombres d'encre décalées, citron pour l'actif, corail pour le retard, menthe pour le fait, orange pour le stock. Bricolage Grotesque + Shantell Sans. Mascottes gélule/comprimé.

STORY: J'ouvre, je vois "Midi +11 min" et mes 5 médicaments, je décoche celui que je n'ai pas pris, je maintiens la pastille, la mascotte saute, la frise se colore, je peux annuler.

FIRST VIEWPORT: Ligne de contexte (date, "3 prises sur 4 à faire") ; à gauche "Midi" en display, heure + étiquette retard, sélecteur de contenant ; à droite la pastille 150 dp et "Maintiens" ; tuiles 2 colonnes ; consigne manuscrite ; frise des 4 moments ; barre du bas avec Stock en alerte.

FORM: pinned by user brief. seed: none (pinned) - "un design basé sur des dessins et des couleurs acidulés, du dessin fait à la main avec des courbes panettes, des traits panettes" + références docs/design/refs/. Signature : appui long sur la pastille.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
