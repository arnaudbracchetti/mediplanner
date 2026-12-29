# Archiver et Commencer s'annulent pendant 24 h, par compensation

Archiver une ordonnance et en commencer une étaient les deux seuls gestes définitifs de l'appli, précédés d'une feuille de confirmation et d'un « Ce n'est pas annulable ». Ils s'annulent désormais pendant 24 h, comme une prise : le geste s'applique tout de suite, sans confirmation, et « Annuler » le défait.

Annuler ne revient pas à un état sauvegardé : c'est un geste de plus, qui compense le premier. L'appli garde, pour chaque ordonnance, son dernier geste annulable : son type (archivage, archivage à la fin de la durée, démarrage), son heure, l'ordonnance qu'un démarrage a archivée, et les boîtes que le geste a déplacées, avec la prescription d'où elles venaient et celle où elles sont allées.

- Annuler un archivage rend l'ordonnance active.
- Annuler un démarrage remet la nouvelle ordonnance en attente et rend active celle qu'elle avait archivée.
- Dans les deux cas, chaque boîte déplacée revient sur sa prescription d'origine par une réaffectation inverse, et les prises à venir sont recalculées.

On a écarté la photo de l'état d'avant, restaurée à l'annulation. Elle effacerait ce qui s'est passé entre-temps : une prise notée sur une autre ordonnance, une boîte corrigée ou entrée. Le journal du stock dirait alors autre chose que ce qui a eu lieu (ADR 0001).

## Conséquences

- Un démarrage ne s'annule plus dès qu'une prise est notée sur un médicament de la nouvelle ordonnance. Cette prise, et les boîtes qu'elle a consommées, appartiennent à la nouvelle ordonnance : la remettre en attente la ferait compter dans le traitement sans l'être.
- L'archivage à la fin de la durée d'une ponctuelle ne s'annule pas tel quel, puisqu'il recommencerait aussitôt. Pendant 24 h, la fiche propose « Prolonger » : une durée plus longue rend l'ordonnance active.
- Une boîte vidée entre-temps reste où elle est : seules les boîtes non vides reviennent.
- Les équivalences recopiées au démarrage restent sur les lignes de l'ordonnance remise en attente. Elles ne comptent pas tant qu'elle n'a pas commencé, et seraient recopiées à l'identique au démarrage suivant.
- Une prise dont l'heure est passée pendant que l'ordonnance était archivée est créée après coup, manquée (ADR 0011).
- Commencer une ordonnance depuis l'entrée de boîtes ne s'annule pas : les boîtes entrées sont rangées sur la nouvelle ordonnance, la remettre en attente les laisserait hors traitement.
- Supprimer une ordonnance en attente garde sa confirmation : elle disparaît avec ses lignes.
- Les feuilles de confirmation d'Archiver et de Commencer disparaissent. « Que deviennent ces boîtes ? » reste, puisque c'est un choix et non une confirmation.
