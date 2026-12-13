# Phase 9 · Intégrations Olympus et optimisation mesurée

Heracles `2.0.0-rc.1` conserve un cœur indépendant des quatre autres moteurs. L’exemple Olympus est un projet Gradle facultatif dans ce dépôt. Il montre la gestion des UUID et groupes, un paiement atomique, les prérequis et effets d’une compétence, puis l’admission d’une opération de forge.

```powershell
.\gradlew.bat :examples:run -PjavaVersion=21
```

[Exemple exécutable](../examples/src/main/java/fr/olympus/heracles/examples/OlympusIntegration.java)

L’exemple autonome passe sous Java 21 et Java 25. Les points d’appel ont aussi été compilés sous Java 25 contre les JAR locaux de Prometheus, Nomos et Hephaestus et l’interface `Prerequisites` d’Athena. Le JAR Nomos examiné cible Java 25. L’intégration complète dans le jeu dépend de ses versions et de ses hooks de cycle de vie.

## Intégration dans le jeu

| API examinée dans le workspace | Point d’intégration |
| --- | --- |
| Prometheus 1.2.0, `5318f17` | `IEntity.currentUUID()` fournit l’identité et `IEntity.entityGroup()` fournit les groupes. `StatableEntity.getStatsValues()` expose une collection mutable historique. |
| Nomos 1.0.0, `a26e99b` et sources locales | `SpellCost.getCosts()` fournit les coûts normalisés. Nomos utilise son propre `ResourceContainer` pour les consommateurs existants. |
| Athena 1.0-SNAPSHOT, `8bc6d8d` et sources locales | `Prerequisites.isValid(Object...)` accepte une condition définie par le jeu. `Competence.getRegistryId()` identifie une compétence enregistrée. |
| Hephaestus 1.2.0, `bcf476d` | `Factory.startFactory()`, `Factory.update(float, HephaestusData)` et `Factory.stopFactory()` pilotent le traitement. `Factory.getRegistryId()` identifie la définition. Le jeu doit fournir une identité unique par instance. |

### Prometheus

```java
var statsOwner = new OlympusIntegration.Owner(entity.currentUUID(), entity::entityGroup);
var handle = world.attach(statsOwner, profiles);
```

Conserver le handle et la même instance d’adaptateur tant que l’entité vit. À la suppression Prometheus, appeler `world.detach(handle.uuid())`. Après un changement des groupes ou des profils, appeler `world.reconcile`. Lire les valeurs via les clés Heracles après la migration. Pour le code historique qui exige une map, produire une vue en lecture à la frontière. Les mutations `mergeStats` et `replaceStats` continueraient autrement à modifier uniquement la map historique.

### Nomos

```java
boolean paid = OlympusIntegration.pay(world, handle, spellCost.getCosts());
```

L’exemple prend l’instantané des coûts Nomos et traduit chaque nom en clé double. Si les noms du jeu diffèrent, les traduire avant l’appel. Afficher les ressources et payer les coûts depuis le même état Heracles. La méthode valide le lot avant d’écrire. Ne lancer l’effet du sort qu’après un paiement réussi.

### Athena

```java
Prerequisites requiredPower = ignored -> world.getDouble(handle, powerKey) >= 5;
var source = new ModifierSource("athena:" + competence.getRegistryId());
world.applyModifier(handle, new StatisticModifier(powerKey, source, "skill",
        ModifierOperation.ADD, 3.0));
world.removeModifiersBySource(handle, source);
```

Le jeu choisit le bénéficiaire et installe la condition dans son flux d’acquisition. Appeler l’application et le retrait dans les transitions de compétence. Le nom de la source est stable par définition et les effets sont propres au handle. Si plusieurs instances d’une compétence peuvent coexister, ajouter une identité d’instance choisie par le jeu.

### Hephaestus

```java
if (world.getDouble(machineHandle, temperatureKey) >= 55
        && world.tryConsume(machineHandle, energyKey, 10)) {
    factory.startFactory();
}
```

Ce contrôle s’exécute une fois à l’admission. Le jeu fait avancer la session existante via `factory.update(dt, data)`. Les recettes gardent leur accès à `ProcessContext`. Le jeu associe l’UUID du handle à chaque instance, décide comment traiter l’énergie lors d’une annulation, puis arrête et détache la machine à sa destruction. Les quatre intégrations suivent le thread propriétaire du contexte. Dans le mode file de commandes, faire transiter les opérations autorisées par la file ou exécuter la coordination sur ce thread.

## Optimisations retenues

- Le codec HERC écrit et lit directement les charges primitives de taille fixe. Le décodage valide toujours la longueur exacte. La voie ASCII accélère les identifiants courants et la voie UTF-8 conserve le rejet des séquences malformées. Une capture mixte produite par la bêta 3 vérifie la compatibilité octet par octet.
- Le suivi des deltas note la clé pour une écriture primitive sur une entité sans cache de calcul. Il recapture les seules valeurs concernées à l’export. Les modifications de structure, d’effets et les écritures susceptibles d’ajuster d’autres valeurs passent par la comparaison de l’image entière. Un export sans différence et sans effet peut réutiliser sa réponse immuable.
- Le stockage reste dense. Le test de densité maintient cinq valeurs attribuées et fait varier le nombre de définitions. Il sert à estimer le coût à partir duquel un backend compact mériterait un prototype. Aucun changement de stockage ou d’ordonnanceur n’est nécessaire aux intégrations présentées.

## Protocole de validation

Les deux versions comparées tournent sur le même poste Windows, Intel Core i7-8565U, sous HotSpot 21.0.6. Pour les trois comparaisons d’optimisation, deux JVM exécutent chacune quatre périodes de chauffe et sept mesures de 300 ms. La suite complémentaire couvre les tailles de sauvegarde, les opérations par clé, la densité et le coût complet d’un lot concurrent. Le profilage GC donne des octets alloués par opération, tandis que la mesure de heap estime les octets retenus au repos. [Procédure et rapport JMH](benchmarks/README.md)

## Résultats

**85 tests passent sous Java 21 et Java 25.** Les tests de compatibilité couvrent tous les tags de valeur et une liste mixte d’effets permanents et temporaires. Les comparaisons différentielles exercent notamment des lecteurs retardés et des écritures primitives qui réduisent une capacité.

| Scénario répété | Bêta 3 allocations | RC 1 allocations | Baisse |
| --- | ---: | ---: | ---: |
| Encodage de 100 entités | 1 024 469 o | 309 240 o | 70 % |
| Décodage de 100 entités | 980 900 o | 427 676 o | 56 % |
| Écriture d’une valeur et delta sur 16 clés | 4 784 o | 888 o | 81 % |

Les moyennes de latence passent de 1,63 ± 0,30 à 2,13 ± 1,75 ms pour l’encodage, de 1,29 ± 0,84 à 0,82 ± 0,09 ms pour le décodage, et de 4,94 ± 1,03 à 1,38 ± 1,56 µs pour l’écriture suivie d’un delta. Les deux JVM du nouvel encodage ont donné environ 1,05 et 3,21 ms. Les résultats d’allocation sont plus stables que les mesures de temps de l’encodage. La lecture primitive affiche 11,34 ± 2,05 ns/op en bêta 3 et 13,20 ± 8,04 ns/op en RC 1, avec des allocations proches de zéro dans les deux cas. [Bêta 3](benchmarks/phase-8/optimization.json) · [RC 1](benchmarks/phase-9/optimization.json)

| Définitions pour cinq valeurs par entité | Allocation au rattachement et détachement | Heap retenu estimé par entité, médiane |
| ---: | ---: | ---: |
| 10 | 272 o | 315 o |
| 100 | 992 o | 891 o |
| 1 000 | 8 352 o | 8 217 o |

Le débit pour 1 000 définitions est de 350 132 ± 88 203 opérations par seconde. La densité du registre pèse donc sur la mémoire, même avec cinq valeurs présentes. Un stockage compact mérite un prototype pour les jeux qui utilisent peu de statistiques par entité parmi des centaines de définitions. Il faudra mesurer aussi le coût de son indirection et de ses changements de profil. [Latence et allocations](benchmarks/phase-9/density.json) · [Débit](benchmarks/phase-9/density-throughput.json) · [Heap retenu](benchmarks/phase-9/retained-heap.csv)

| Producteurs pour un lot de 128 commandes | p50 | p95 | p99 |
| ---: | ---: | ---: | ---: |
| 1 | 84 µs | 137 µs | 455 µs |
| 4 | 175 µs | 302 µs | 660 µs |

Ce scénario inclut la synchronisation des producteurs, le drainage puis la publication d’une vue. Il mesure la durée du lot et dépend de l’ordonnancement du système. La charge générée ici ne simule pas une file saturée sur plusieurs pas. [Échantillons de latence](benchmarks/phase-9/commands.json)
