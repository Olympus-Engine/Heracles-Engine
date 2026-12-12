# Changelog

## 2.0.0-alpha.1 — Phase 1

- Les recherches par UUID et ID accèdent directement aux statistiques indexées.
- Le registre refuse les IDs dupliqués et chaque UUID accepte une seule
  instance par ID. Les modifications structurelles sont atomiques par UUID.
- Les collections renvoyées par `HeraclesData` sont des snapshots immuables.
- L’auto-enregistrement valide le lot et résout les constructeurs avant
  l’inscription des définitions.
- Voir les [ruptures et mesures de la Phase 1](docs/phase-1.md).

## En préparation — Phase 0

- Ajout des tests JUnit 5 de caractérisation de Heracles 1.2.0. Les observations
  historiques sur les doublons restent activables séparément.
- Ajout d'une matrice GitHub Actions Java 21 et Java 25. L'artefact principal
  cible Java 21 avec `--release 21`.
- Ajout du sous-projet JMH et de la [référence de performance 1.2.0](docs/phase-0.md).
