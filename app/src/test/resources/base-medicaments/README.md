# Extrait de la base médicaments pour les tests

`extrait.sqlite` est un extrait de la vraie base médicaments (schéma v2), réduit aux spécialités de `cis.txt` :
médicaments témoins de la spec #33, cas des dénominations communes (spec #69) et quelques autres. Il sert aux tests SQLite de l'appli, sans réseau.

- Base d'origine : `base-v2-20261220-1551`, construite le 20 décembre 2026, avec les unités par boîte, les dénominations communes et les synonymes des substances.
- Source : ANSM Open Data (data.gouv.fr), données du 14 décembre 2026, extrait transformé.
- Licence : Open Database License (ODbL) 1.0, comme le jeu source (ADR 0016).

Régénérer, depuis la racine du dépôt :

```
./gradlew :base-medicaments:construireBase
./gradlew :base-medicaments:extraireBase -Pcis=app/src/test/resources/base-medicaments/cis.txt \
  -Pbase=base-medicaments/build/base/medicaments-v2.sqlite -Psortie=app/src/test/resources/base-medicaments/extrait.sqlite
```
