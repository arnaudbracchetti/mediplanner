# Extrait de la base médicaments pour les tests

`extrait.sqlite` est un extrait de la vraie base médicaments (schéma v1), réduit aux spécialités de `cis.txt` :
médicaments témoins de la spec #33 et quelques autres. Il sert aux tests SQLite de l'appli, sans réseau.

- Base d'origine : `base-v1-20261217-2016`, construite le 17 décembre 2026, avec les unités par boîte.
- Source : ANSM Open Data (data.gouv.fr), données du 14 décembre 2026, extrait transformé.
- Licence : Open Database License (ODbL) 1.0, comme le jeu source (ADR 0016).

Régénérer, depuis la racine du dépôt :

```
./gradlew :base-medicaments:construireBase
./gradlew :base-medicaments:extraireBase -Pcis=app/src/test/resources/base-medicaments/cis.txt \
  -Pbase=base-medicaments/build/base/medicaments-v1.sqlite -Psortie=app/src/test/resources/base-medicaments/extrait.sqlite
```
