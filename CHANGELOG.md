# Changelog

## 2.0.0

- Final 2.0 build after application testing, with the API from `2.0.0-rc.2`.
- `generateCentralBundle` builds a signed Maven-layout ZIP for manual upload.

## 2.0.0-rc.2 — Phase 10

- Local trial ZIP with the binary, sources, Javadoc, and Maven metadata. The test candidate uses a local staging repository.
- Apache License 2.0 included in the repository and JARs, matching the historical Maven license.
- Executable lifecycle and Olympus examples, English Wiki, and a GitHub Wiki sync workflow.
- [Release candidate validation](docs/phase-10.md) and [optimization backlog](docs/optimization-backlog.md).

## 2.0.0-rc.1 — Phase 9

- Exemple Olympus facultatif avec Prometheus, Nomos, Athena et Hephaestus comme points d’intégration.
- Encodage et décodage HERC v1 avec moins de tampons temporaires pour les valeurs primitives.
- Suivi ciblé des écritures primitives pour les deltas, avec comparaison complète pour les changements complexes.
- Mesures répétées de l’encodage, des deltas, de la densité du registre et de la file concurrente. [Phase 9](docs/phase-9.md)

## 2.0.0-beta.3 — Phase 8

- Sauvegardes HERC v1, codecs personnalisés et import validé par entité.
- Deltas avec révisions indépendantes par lecteur, suppressions explicites et renouvellement de génération.
- [Contrat de sauvegarde et mesures](docs/phase-8.md)

## 2.0.0-beta.2 — Phase 7

- Événements ciblés, seuils et livraison finale ou exhaustive par lot.
- Contrôle du thread propriétaire, file de commandes et vues immuables publiées en fin de pas.
- [Guide et mesures](docs/phase-7.md) · [Pistes à approfondir](docs/observations.md)

## 2.0.0-beta.1 — Phase 6

- Horloge pilotée par le jeu, expiration des modificateurs, régénération et évolution temporelle.
- Graphiques par part active et par seuil de compactage.
- [Guide et mesures](docs/phase-6.md) · [Pistes à approfondir](docs/observations.md)

## 2.0.0-alpha.5 — Phase 5

- Statistiques dérivées, contrôle des entrées au rattachement et invalidation du cache par entité.
- Ressources à capacité fixe ou calculée, ajustement immédiat et consommation atomique de plusieurs coûts.
- Compteurs entiers bornés et définitions temporelles. L’ordonnancement reste prévu pour la phase 6.
- [Guide de la phase 5](docs/phase-5.md) et [graphiques de comparaison](docs/benchmarks/index.html).

## 2.0.0-alpha.4 — Phase 4

- Modificateurs numériques, cumul, priorités, bornes et retrait par instance, groupe ou source.
- Les lectures typées et génériques renvoient la valeur effective. La base reste accessible séparément.
- [Guide de migration et mesures](docs/phase-4.md) et [rapport comparatif hors ligne](docs/benchmarks/index.html) pour les phases 0 à 4.

## 2.0.0-alpha.3 — Phase 3

- Attribution automatique par type, groupes et profils. Les annotations sans critère restent manuelles par défaut.
- Profils avec héritage multiple, priorités et détection des conflits à la compilation ou au rattachement.
- Rattachement transactionnel et réconciliation explicite avec conservation des valeurs communes.
- Voir les [exemples, règles de migration et mesures JMH](docs/phase-3.md).

## 2.0.0-alpha.2 — Phase 2

- Contextes isolés, définitions typées, clés vérifiées et stockage par tableaux primitifs.
- Le détachement invalide les handles, même après réutilisation de l’UUID.
- La façade historique finalise le registre à la première création avec un ID connu.
- Voir le [guide de migration et les mesures](docs/phase-2.md).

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
