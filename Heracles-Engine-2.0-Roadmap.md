# Heracles Engine 2.0 — Spécification technique et feuille de route

> Migration de Heracles Engine 1.2.0 vers 2.0.0\
> Projet : Olympus Engine — package `fr.olympus.heracles`\
> Statut : proposition d’architecture et plan d’implémentation, non encore implémentés.\
> Cible : Java 21 minimum (compatibilité Java 25), Gradle, ClassGraph, JUnit 5 et JMH pour les benchmarks.

## 0. Comment utiliser ce document

Ce document constitue le cahier des charges de la migration. Les phases sont ordonnées par dépendances ; chaque phase doit être compilable, testée et validée avant la suivante. Les signatures et exemples d’API sont des contrats cibles, non des méthodes déjà disponibles dans la version 1.2.0. Les exemples illustratifs ne constituent pas une implémentation complète de la bibliothèque.

- **MUST** : exigence nécessaire à la version 2.0.0.
- **SHOULD** : exigence recommandée, à documenter si écartée.
- **MAY** : extension facultative, sans bloquer la livraison.
- Ne pas introduire de dépendance obligatoire à un autre moteur Olympus.
- Ne pas optimiser sur intuition seule : conserver une référence de performance 1.2.0 et mesurer chaque changement majeur.
- Toute modification incompatible doit être explicitée dans le guide de migration.

## 1. État de départ et références

Dépôt : https://github.com/Olympus-Engine/Heracles-Engine

Organisation : https://github.com/Olympus-Engine

Sources examinées sur la branche `main` de Heracles 1.2.0 :

- [Heracles.java](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/src/main/java/fr/olympus/heracles/Heracles.java) : singleton initialisé via `AtomicReference`.
- [HeraclesData.java](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/src/main/java/fr/olympus/heracles/resources/HeraclesData.java) : registre `String -> StatisticRegistryEntry` et stockage `UUID -> List<IStatistic>`.
- [AutoRegistrar.java](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/src/main/java/fr/olympus/heracles/register/AutoRegistrar.java) : découverte ClassGraph, constructeur recherché à chaque instanciation.
- [Statistic.java](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/src/main/java/fr/olympus/heracles/stats/Statistic.java) : métadonnées UUID et ID par instance.
- [IStatistic.java](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/src/main/java/fr/olympus/heracles/stats/IStatistic.java) : contrat extensible, `getValue(Class<T>)` réalise un cast de l’objet statistique.
- [Statable.java](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/src/main/java/fr/olympus/heracles/stats/Statable.java) : identification par UUID.
- [build.gradle](https://github.com/Olympus-Engine/Heracles-Engine/blob/main/build.gradle) : Java 21, ClassGraph 4.8.184, version 1.2.0.

Conventions Olympus à préserver : annotations, registre central, auto-enregistrement par packages, classes extensibles, indépendance du moteur de jeu. Références : [Hephaestus](https://github.com/Olympus-Engine/Hephaestus-Engine), [Nomos](https://github.com/Olympus-Engine/Nomos-Engine), [Prometheus](https://github.com/Olympus-Engine/Prometheus-Engine), [Athena](https://github.com/Olympus-Engine/Athena-engine).

### 1.1. Défauts à corriger

| Défaut 1.2.0 | Correction 2.0 |
|---|---|
| `getStatisticsForStatable(UUID)` parcourt la map | Accès direct par UUID |
| `getStatisticForStatable` utilise un Stream sur une liste | Index numérique et accès direct |
| `getOrDefault(uuid, new ArrayList<>())` évalue la création de liste même en cas de présence | Aucun objet temporaire sur le chemin de lecture |
| Constructeur recherché via réflexion à chaque création | Résolution unique au démarrage |
| `ConcurrentHashMap` contenant des `ArrayList` mutables | Politique de concurrence explicite |
| `registerStatistic` écrase les doublons malgré sa Javadoc | Rejet déterministe des collisions |
| `createStatistic` accepte plusieurs instances du même ID pour un UUID | Unicité par couple entité/statistique |
| Maps et listes internes exposées | Vues immuables ou snapshots |
| Métadonnées répétées par objet statistique | Définitions partagées et valeurs compactes |
| Pas d’attribution automatique native | Sélecteurs, profils et rattachement au cycle de vie |
| Pas de gestion standard des bonus, dépendances ou ressources | Sous-systèmes spécialisés et facultatifs à l’usage |

## 2. Objectifs et périmètre

### 2.1. Objectifs fonctionnels

- [ ] Déclarer une statistique par annotation ou enregistrement manuel.
- [ ] Attribuer automatiquement les statistiques selon les classes, interfaces, groupes et profils.
- [ ] Centraliser les valeurs de toute instance `Statable` sans imposer une classe parente.
- [ ] Supporter `double`, `long`, `boolean`, valeurs personnalisées et statistiques historiques extensibles.
- [ ] Gérer modificateurs permanents et temporaires, politiques de cumul, ressources, compteurs, valeurs dérivées et évolutions temporelles.
- [ ] Propager automatiquement les invalidations de cache et les événements intéressants.
- [ ] Sauvegarder et restaurer l’état, indépendamment du support de stockage.
- [ ] Permettre plusieurs contextes isolés et des intégrations Olympus optionnelles.

### 2.2. Objectifs de performance

Charge nominale : 100 à 1 000 entités avec 10 à 20 statistiques chacune. Charge de croissance : 10 000 entités ; stress test facultatif jusqu’à 100 000 entités.

| Opération | Objectif |
|---|---|
| Lecture via handle et clé typée | O(1), sans allocation sur le chemin stable |
| Recherche UUID | O(1) en moyenne |
| Lecture dérivée valide | O(1) |
| Attribution d’un profil déjà compilé | O(k), k = nombre de statistiques attribuées, hors initialisations personnalisées |
| Écriture | O(1) hors invalidations, modificateurs et événements |
| Invalidation | Proportionnelle au sous-graphe concerné |
| Expiration | O(log m) par opération de file, m = expirations planifiées |
| Tick | Proportionnel aux tâches actives ou arrivées à échéance, sans balayage global systématique |
| Réflexion | Aucune sur les lectures/écritures ordinaires |

Exemple de charge : 1 000 × 10 × 60 = 600 000 lectures/s si chaque statistique est lue une fois par tick à 60 Hz. Ce chiffre est un modèle de charge, pas un résultat de benchmark. La cible de temps par tick devra être fixée sur une machine de référence.

### 2.3. Hors périmètre

Pas de moteur ECS obligatoire, pas de système de combat, d’inventaire, de réseau, de base de données ou de règles RPG imposées. Pas de threads autonomes obligatoires, ni de scan permanent du classpath. Pas de dépendance cyclique entre bibliothèques Olympus. Les règles métier restent définies par le jeu.

## 3. Architecture cible

```mermaid
flowchart TD
  A[Heracles facade] --> C[HeraclesContext]
  C --> R[StatisticRegistry immutable]
  C --> S[StatisticStorage]
  C --> P[AssignmentResolver]
  C --> M[ModifierEngine]
  C --> G[DependencyGraph]
  C --> U[UpdateManager]
  C --> E[EventBus]
  C --> X[SnapshotService]
  P --> R
  P --> S
  M --> S
  G --> S
  U --> M
  U --> S
  X --> S
  AR[AutoRegistrar] --> R
  AR --> P
```

### 3.1. Responsabilités

| Composant | Responsabilité |
|---|---|
| `Heracles` | Façade statique et contexte par défaut compatible avec les habitudes Olympus |
| `HeraclesContext` | Cycle de vie, configuration, services et état d’un monde |
| `StatisticRegistry` | Définitions, IDs, clés typées, index, validation |
| `StatisticDefinition<T>` | Métadonnées immuables, type, valeur initiale, règles et dépendances |
| `StatisticKey<T>` | Identité typée, index global et index de stockage par type |
| `StatisticContainer` | Valeurs d’une entité, présence, cache et état dynamique |
| `EntityHandle` | Accès direct au conteneur, validation de contexte et de génération |
| `AssignmentResolver` | Compilation des sélecteurs et profils |
| `ModifierEngine` | Application, cumul, ordre de calcul, expiration |
| `DependencyGraph` | Validation des dépendances, invalidations et ordre topologique |
| `UpdateManager` | Horloge de simulation, tâches actives et échéances |
| `StatisticEventBus` | Notifications et regroupement des événements |
| `SnapshotService` | Export, import, validation et migrations de format |
| `HeraclesData` | Façade de compatibilité dépréciée, pas de second stockage |

### 3.2. Invariants globaux

1. Un identifiant public est unique dans un registre. Une entité ne possède qu’une valeur par clé.
2. Les index internes sont propres à un registre finalisé ; jamais persistés seuls.
3. Les définitions partagées ne contiennent aucun état mutable appartenant à une entité.
4. Un conteneur appartient à un seul contexte ; un handle détruit ne peut plus accéder aux données.
5. L’absence d’une statistique est différente de la valeur zéro, `false` ou d’une valeur nulle autorisée.
6. Les modifications passent par le contexte pour garantir cache, contraintes, événements et suivi des changements.
7. Le registre est immuable après finalisation dans la version initiale 2.0. Le hot reload est différé.
8. Les objets personnalisés doivent être immuables ou gérés par une stratégie de copie explicite.

## 4. Plan de livraison et dépendances

| Phase | Jalons | Dépendances | Résultat |
|---|---|---|---|
| 0 | 1.2.0 baseline | — | Tests et benchmarks de référence |
| 1 | 2.0.0-alpha.1 | 0 | Corrections de fiabilité et compatibilité |
| 2 | 2.0.0-alpha.2 | 1 | Contextes, registre typé, stockage indexé |
| 3 | 2.0.0-alpha.3 | 2 | Attribution automatique, profils, cycle de vie |
| 4 | 2.0.0-alpha.4 | 3 | Modificateurs et calculs de valeurs effectives |
| 5 | 2.0.0-alpha.5 | 4 | Dépendances, cache, ressources |
| 6 | 2.0.0-beta.1 | 5 | Horloge, expirations, mises à jour sélectives |
| 7 | 2.0.0-beta.2 | 6 | Événements et concurrence |
| 8 | 2.0.0-beta.3 | 7 | Snapshots, codecs et synchronisation différentielle |
| 9 | 2.0.0-rc.1 | 8 | Intégrations, documentation et optimisation mesurée |
| 10 | 2.0.0 | 9 | Validation finale et publication |

Les noms de versions sont proposés, pas des versions publiées. Créer une branche `feature/heracles-2.0` et des PR indépendantes par phase. Garder `main` stable jusqu’à validation de la migration ou utiliser une branche `develop/2.0` dédiée.

## 5. Phase 0 — Baseline et infrastructure

**Objectif :** disposer d’un point de comparaison fiable avant toute réécriture.

### Ordre d’implémentation

1. Identifier et noter le SHA exact de la branche `main` étudiée ; conserver un tag de référence 1.2.0 si absent.
2. Configurer les tests JUnit 5 et une CI exécutant le build sous Java 21 et Java 25. Garder `--release 21` pour l’artefact principal.
3. Écrire des tests de caractérisation des comportements actuels : initialisation, registre manuel, scan, création, recherche, suppression, UUID inconnu, classes personnalisées, doublons et accès concurrent.
4. Distinguer les comportements à conserver des bugs à corriger ; ne pas figer les bugs comme contrats permanents.
5. Ajouter un sous-projet `benchmarks` avec JMH (dépendances limitées aux benchmarks). Exécuter la baseline sans instrumentation de debug.
6. Ajouter un dossier `docs/` et un changelog ; conserver les résultats bruts des mesures et les paramètres JVM.

### Jeux de données

- 100, 1 000, 10 000 et 100 000 entités ; 10, 20 et 64 statistiques ; profils homogènes et hétérogènes.
- Lectures aléatoires et séquentielles, succès et absence, création/destruction, lecture par UUID et accès direct.
- Scénarios avec 1 %, 10 % et 100 % de valeurs modifiées ou actives.

**Validation :** CI verte ; résultats JMH versionnés avec CPU, OS, JVM, heap, GC, forks, warmup et mesures. Aucun objectif de gain chiffré présenté comme acquis.

## 6. Phase 1 — Corrections sur l’API existante

### Ordre d’implémentation

1. Rendre les références de collections `final` et valider les entrées (`Objects.requireNonNull`, ID non vide).
2. Remplacer le parcours de `getStatisticsForStatable(UUID)` par un accès direct.
3. Remplacer la structure interne par `Map<UUID, Map<String, IStatistic>>` transitoirement. Conserver les signatures publiques retournant des listes grâce à des snapshots.
4. Rejeter les IDs dupliqués par `putIfAbsent` ; rejeter une création dupliquée au lieu de créer une seconde valeur. Ajouter une méthode explicite `getOrCreate` si utile.
5. Pour cette phase transitoire, utiliser `ConcurrentHashMap.compute` sur l’UUID pour les créations et suppressions structurelles ; ne jamais supprimer une entrée en se fondant sur une vérification d’état effectuée hors de cette opération atomique. Documenter que les champs personnalisés des objets `IStatistic` ne deviennent pas thread-safe pour autant.
6. Retourner des snapshots de collections (y compris les listes imbriquées), et non les maps internes. Un snapshot structurel ne rend pas les objets historiques immuables.
7. Dans `AutoRegistrar`, résoudre et valider le constructeur sans argument une seule fois ; vérifier classe concrète, interface requise, accès et ID ; stocker un supplier utilisant ce constructeur déjà résolu. Corriger les messages mentionnant Entity au lieu de Statistic.
8. Ajouter une validation de lot avant publication des définitions ; aucune inscription partielle si un scan échoue.

**Tests :** doublon, accès absent, suppression du dernier élément, absence de modification externe des collections, scan invalide, courses création/suppression, exceptions de constructeur. Comparer les lectures et allocations à la baseline.

**Attention :** la modification du comportement des doublons et des collections exposées doit être documentée comme incompatible, même si les signatures restent identiques. Ne pas publier ces changements sous un simple patch 1.2.x sans décision explicite.

## 7. Phase 2 — Contextes, registre typé et stockage

### 7.1. Contextes et cycle de démarrage

Créer `HeraclesContext` et `HeraclesConfiguration`. Le contexte possède l’état runtime, le registre finalisé et les services. Le singleton historique devient une façade vers le contexte par défaut.

États : `CONFIGURING -> READY -> CLOSED`. Les inscriptions sont autorisées uniquement en configuration ; `freeze()` valide et publie le registre. Aucun rattachement avant `READY`. La fermeture libère les conteneurs, tâches et listeners ; un contexte fermé ne peut être réutilisé. La façade conserve `Heracles.init()`, `Heracles.autoRegister(...)`, `Heracles.getData()` via adaptation. Le premier accès runtime historique peut finaliser implicitement le registre, mais cette règle doit être documentée et testée ; l’API moderne préfère une finalisation explicite.

### 7.2. Définitions et clés

Créer les abstractions suivantes :

| Type | Contrat |
|---|---|
| `StatisticDefinition<T>` | Décrit ID, type, valeur initiale, contraintes, sélection, codec optionnel |
| `DoubleStatistic`, `LongStatistic`, `BooleanStatistic` | Définitions spécialisées, sans valeur d’entité dans leurs champs |
| `CustomStatistic<T>` | Définition d’un objet avec politique de copie/immutabilité |
| `StatisticKey<T>` | Clé immuable ; token de registre, ID, type, index global et index par type |
| `DoubleKey`, `LongKey`, `BooleanKey` | Clés spécialisées utilisées par les accès primitifs |
| `StatisticRegistry` | Lookup par ID et classe de définition ; indexation finale |

Utiliser des `record` pour les métadonnées et clés lorsque les invariants le permettent. Préférer des classes abstraites ou interfaces ouvertes pour les extensions utilisateur. Les clés doivent être créées uniquement par le registre ou validées contre celui-ci ; une clé forgée ou provenant d’un autre registre ne doit jamais permettre d’accéder arbitrairement à un tableau.

L’index global sert au suivi de présence et au graphe. L’index par type sert au stockage. Attribuer les index dans un ordre déterministe (IDs triés) à la finalisation. Les définitions possédant le même ID ou les classes incompatibles sont rejetées. Ne pas considérer le nom de classe comme identifiant persistant.

### 7.3. Stockage par entité

Premier backend recommandé : `IndexedStatisticStorage`, avec `Map<UUID, StatisticContainer>` et un conteneur par entité.

```text
StatisticContainer
  UUID owner
  generation / active
  double[] baseDoubles
  long[] baseLongs
  BitSet booleanValues
  Object[] customValues
  BitSet present
  optional EffectiveValueCache
  optional ModifierContainer
  optional DirtyTracker
```

Les tableaux sont dimensionnés aux index par type du registre finalisé ; les tableaux inutiles peuvent être omis. Les structures de modificateurs, caches et trackers sont créées seulement si nécessaires. La lecture primitive utilise directement le tableau ; éviter `Number`, `Optional<Double>` et lambdas capturantes sur le chemin fréquent. L’API générique peut boxer, mais les méthodes `getDouble`, `getLong`, `getBoolean` ne doivent pas le faire.

Une entité peut n’avoir qu’un sous-ensemble des statistiques : vérifier le bit de présence. Le stockage dense coûte en fonction du registre total, pas seulement des valeurs attribuées. Si le registre contient 1 000 statistiques mais que chaque entité n’en utilise que 10, envisager en phase 9 un backend compact par profil : table globale vers slot local partagée par profil, ou stockage sparse. Ne pas ajouter cette indirection avant mesure.

`EntityHandle` référence directement un conteneur et son contexte ; le handle n’est valide que si le conteneur est actif et correspond à sa génération. Un détachement invalide les anciens handles, y compris si le même UUID est réutilisé. Pas de pooling initial ; le réemploi des slots impose une génération distincte.

### 7.4. Contrats d’API cibles (pseudo-signatures)

```text
HeraclesContext.create(configuration) -> HeraclesContext
context.autoRegister(RegisterType, packages...)
context.freeze()
context.registry().doubleKey(id) -> DoubleKey
context.attach(Statable) -> EntityHandle
context.handle(UUID) -> EntityHandle ou absence
context.detach(UUID) -> boolean
context.getDouble(EntityHandle, DoubleKey) -> double
context.getBaseDouble(EntityHandle, DoubleKey) -> double
context.setBaseDouble(EntityHandle, DoubleKey, double)
context.has(EntityHandle, StatisticKey) -> boolean
context.remove(EntityHandle, StatisticKey) -> boolean
context.close()
```

- Statistique inconnue : exception claire à la résolution de clé.
- Statistique connue mais absente : `has` retourne faux ; `get` lève une exception spécifique (ou `getOrDefault` explicite).
- `attach` est idempotent pour le même objet logique et le même profil, mais une collision UUID avec identité incompatible est rejetée. Les changements de profil se font par une opération explicite.
- `detach` retourne faux si absent ; interdit l’utilisation ultérieure du handle.
- Les écritures `double` rejettent NaN et infinis par défaut. Les écritures `long` utilisent un comportement de débordement documenté (`Math.addExact` par défaut pour les opérations arithmétiques).

### 7.5. Compatibilité des statistiques personnalisées 1.2.0

Ne pas convertir arbitrairement les anciennes sous-classes de `Statistic` en singletons : elles peuvent contenir des champs mutables propres à chaque entité. Les conserver dans un slot `LEGACY_OBJECT` avec une factory mise en cache et une instance par entité. La façade `HeraclesData` délègue au même contexte et stockage.

Une classe ancienne qui modifie directement ses champs ne peut pas déclencher de manière fiable les invalidations, événements ou snapshots automatiques. Documenter cette limite ; proposer la migration vers une définition typée ou un adaptateur qui effectue les mutations via le contexte. Éviter les proxies ou l’instrumentation de bytecode implicites.

**Validation :** tests de types, présence, handles expirés, UUID réutilisés, contextes isolés, classes historiques, registre finalisé ; JMH lecture/écriture par clé vs chaîne et UUID. Mesurer les allocations et la taille réelle, pas seulement les valeurs primitives brutes.

## 8. Phase 3 — Attribution automatique et profils

### 8.1. Métadonnées de sélection

Étendre `@StatisticAnnotation` en gardant `id()` obligatoire et en ajoutant des paramètres facultatifs : `targets`, `groups`, `profiles`, éventuellement `autoAttach` et `groupMatch`. Conserver les annotations historiques sans cible comme enregistrement manuel par défaut (ne pas les attribuer à toutes les entités silencieusement).

- `targets` : correspondance si au moins une classe/interface est assignable depuis la classe réelle.
- `groups` : correspondance `ANY` par défaut, `ALL` configurable.
- `profiles` : correspondance si un des profils déclarés est actif.
- Les catégories de critères non vides se combinent avec AND ; les critères vides n’ajoutent aucune restriction. Une définition sans critère et sans `autoAttach=true` reste manuelle.
- Les groupes sont normalisés et exposés par une interface optionnelle `GroupedStatable` ou un `AssignmentContext` fourni par l’intégrateur.

Créer `StatisticSelector`, `AssignmentResolver`, `StatisticProfile`, `ProfileRegistry`, `@StatisticProfileAnnotation`. Les profils déclarent des clés, valeurs initiales et parents. Ils peuvent être enregistrés manuellement ou découverts automatiquement par ClassGraph.

### 8.2. Compilation et résolution

1. Scanner les statistiques puis les profils, indépendamment de l’ordre des classes découvertes.
2. Valider tous les IDs et références ; détecter les cycles d’héritage des profils.
3. Aplatir chaque profil en une structure immuable : clés, valeurs initiales, configuration.
4. Compiler les sélecteurs en structures compactes. Mettre en cache par classe, ensemble canonique de groupes et profils ; borner le cache si les combinaisons sont nombreuses.
5. Définir la priorité : valeur par défaut de la définition < profil parent < profil enfant < override explicite à l’attachement. Deux profils frères donnant des valeurs incompatibles au même niveau déclenchent une erreur sauf priorité explicite. Une seule entrée par clé.
6. Ajouter automatiquement les dépendances requises des statistiques dérivées et ressources (phase 5), ou rejeter le profil si elles ne peuvent être attribuées. Cette règle doit être explicite, sans création silencieuse d’un attribut métier incompatible.
7. À l’attachement, allouer le conteneur, initialiser les valeurs de manière transactionnelle, valider, publier puis émettre les événements (phase 7). En cas d’échec, aucun conteneur partiel ne doit rester.

### 8.3. Exemple de déclaration cible

Exemple d’une classe utilisateur pour la future API (les types Heracles 2.0 et `LivingEntity` devront être disponibles dans le projet consommateur) :

```java
package fr.mrqsdf.stats;

import fr.mrqsdf.entity.LivingEntity;
import fr.olympus.heracles.stats.DoubleStatistic;
import fr.olympus.heracles.stats.StatisticAnnotation;

@StatisticAnnotation(id = "game:health", targets = LivingEntity.class)
public final class HealthStatistic extends DoubleStatistic {
    public HealthStatistic() {
        super(100.0);
    }
}
```

### 8.4. Cycle de vie

`Statable` conserve son unique méthode `uuid()`. Ne pas ajouter de méthode abstraite qui casserait toutes les implémentations. Fournir des extensions par interfaces ou paramètres. La création/destruction est intégrée à la factory du jeu via `attach`/`detach`. Pas de scan du heap ni de finalizer pour détecter les objets morts. Fournir une méthode de réconciliation de profil explicite : conserver les valeurs communes, ajouter les nouvelles, supprimer les anciennes selon politique ; interdire les suppressions qui rendraient les dépendances invalides.

**Tests :** classe/interface héritée, groupes ANY/ALL, profils et héritages multiples, conflits, ordre de scan aléatoire, idempotence, rollback, changement de groupes, nettoyage complet après destruction.

## 9. Phase 4 — Modificateurs et valeurs effectives

### 9.1. Modèle

Créer `StatisticModifier` (record immuable pour les données), `ModifierOperation`, `ModifierStackPolicy`, `ModifierSource`, `ModifierHandle`, `ModifierContainer`, `ModifierEngine`, `@ModifierAnnotation` pour les définitions de modificateurs réutilisables.

Chaque instance appliquée possède une identité distincte, une clé cible, une source stable (équipement, compétence, effet), un groupe de cumul, une opération, une magnitude, une priorité et éventuellement une échéance en temps de simulation. Une définition partagée ne possède pas de timer ni d’état propre à une entité.

Stocker les modificateurs uniquement pour les entités et statistiques concernées. Prévoir un index secondaire par source si le retrait groupé est fréquent. L’ajout, le retrait et l’actualisation invalident le cache effectif et ses dépendances.

### 9.2. Ordre de calcul normatif

Pour une valeur de base B :

1. Additionner les `ADD` et `SUBTRACT` (soustraction = addition négative).
2. Additionner les `ADD_PERCENT` exprimés en fractions de B (0.20 = 20 % de B, pas de la valeur après équipement).
3. Appliquer le produit des `MULTIPLY`.
4. Appliquer l’`OVERRIDE` de priorité maximale, le cas échéant.
5. Appliquer les limites de la définition et les `CLAMP_MIN`/`CLAMP_MAX`.

`effective = (B + sumFlat + B * sumPercent) * productMultiplier`, puis override et clamp.

Exemple : B=100, équipement +20, passif +15 %, potion ×1.5 => 202.5.

Définir un ordre déterministe par priorité puis numéro de séquence pour les égalités ; ne pas dépendre de l’itération d’une HashMap. Si min > max, rejeter l’opération qui crée le conflit. Rejeter les résultats non finis. Les modificateurs numériques de la version initiale ciblent les `double` ; supporter les `long` via opérations entières exactes, et documenter explicitement l’arrondi si un pourcentage ou multiplicateur est autorisé. Ne pas convertir silencieusement un long en double au-delà de sa précision exacte.

### 9.3. Cumul et retrait

| Politique | Règle |
|---|---|
| STACK | Toutes les instances s’appliquent |
| UNIQUE | Rejeter une nouvelle instance si groupe déjà présent |
| REPLACE | Remplacer l’instance existante |
| REFRESH_DURATION | Conserver la magnitude et renouveler l’échéance |
| KEEP_HIGHEST / KEEP_LOWEST | Sélectionner la magnitude selon un comparateur défini par opération |
| LIMITED_STACK | Limite N ; stratégie explicite à saturation (rejet par défaut) |

Les politiques s’appliquent à une même entité, clé et groupe de cumul. Interdire des politiques contradictoires dans un même groupe. Pour les opérations non comparables, exiger un comparateur métier ou refuser KEEP_HIGHEST/LOWEST. Retirer un effet par handle, par groupe ou par source sans impacter les autres effets.

### 9.4. Mise en cache

Conserver la valeur de base séparément de la valeur effective. Si aucun modificateur et aucune contrainte supplémentaire, retour direct. Sinon, calculer une fois à la demande, conserver en cache et invalider lors des changements. L’implémentation initiale peut recalculer la petite liste d’effets d’une statistique à chaque invalidation ; des agrégats incrémentaux ne seront introduits que si les mesures le justifient.

**Tests :** ordre des opérations, valeurs négatives, bornes, overflow, politiques de cumul, sources distinctes, retrait, déterminisme, absence d’effets, cache, conflit de bornes.

## 10. Phase 5 — Dépendances, ressources et cache

### 10.1. Statistiques dérivées

Créer `DerivedStatistic`, `StatisticCalculator`, `CalculationContext`, `DependencyGraph` et `CalculationCache`. Une formule déclare explicitement ses entrées, résolues en clés au démarrage. Le contexte de calcul expose uniquement les lectures autorisées ; les formules doivent être pures, sans mutation ni accès implicite à l’horloge ou à un état externe. Les dépendances externes nécessitent un mécanisme d’invalidation explicite.

Exemple de contrat : `maxHealth = 100 + vitality * 10 + level * 5`. Une formule choisit de lire la valeur de base ou effective de chaque entrée. Pour la première version, invalider de manière conservatrice les dépendants dans les deux cas.

1. Construire les arcs entrée -> sortie avec listes d’adjacence d’index.
2. Détecter les cycles par tri topologique (Kahn) ou DFS ; fournir le chemin du cycle dans l’erreur.
3. Vérifier la compatibilité des dépendances lors de chaque attachement ou changement de profil.
4. Marquer les sorties affectées invalides via `BitSet` et une file réutilisable ; ne pas visiter plusieurs fois un même nœud durant une propagation.
5. Lors d’une lecture, calculer les dépendances invalides dans l’ordre requis puis mettre en cache le résultat.
6. Si des événements de valeur effective ou contraintes de ressources sont concernés, effectuer une réconciliation à la fin de la transaction ou du tick : le calcul paresseux seul ne doit pas retarder une mort ou une notification de seuil.
7. Interdire l’écriture directe d’une statistique dérivée ; ses modificateurs restent possibles si la définition l’autorise. Distinguer sa valeur calculée avant effets de sa valeur effective.

### 10.2. Ressources et compteurs

`ResourceStatistic` représente un état actuel avec un minimum, une capacité maximale fixe ou dérivée, et une régénération optionnelle. Implémenter les actions `consume`, `restore`, `tryConsume`, `setCurrent`. Une consommation refusée ne modifie rien. Utiliser une transaction par conteneur pour une consommation de plusieurs ressources ; toutes doivent être validées avant écriture.

La ressource actuelle n’est pas une valeur d’attribut modifiée directement par un équipement : les bonus ciblent généralement la capacité ou le taux de régénération. Lors d’un changement de capacité, politiques : `KEEP_CURRENT_CLAMPED` par défaut, `KEEP_RATIO`, `FILL`, ou stratégie personnalisée. La baisse de capacité doit réconcilier immédiatement les limites avant notification. Par défaut, une augmentation de capacité ne restaure pas automatiquement les ressources perdues.

`CounterStatistic` : valeur entière, incrément/décrément configurables, politique d’overflow et limites. Pas de tick nécessaire.

`TemporalStatistic` : définition d’une évolution temporelle ; l’état mutable appartient au conteneur. Son ordonnanceur est implémenté en phase 6. Pour une évolution linéaire et sans effets intermédiaires, un calcul différé à partir du dernier instant peut être proposé ; pour les seuils ou interactions, utiliser une tâche planifiée.

**Tests :** chaîne de dépendances, diamant, cycle, dépendance absente, cache, invalidation de modificateurs, indépendance entre entités, capacité réduite, ratio, consommation atomique, seuils, erreurs de formule et limites numériques. Un calcul qui échoue ne doit pas marquer sa sortie valide.

## 11. Phase 6 — Temps de simulation et traitements sélectifs

### 11.1. Horloge

Créer `StatisticUpdateManager`, `ModifierScheduler`, `UpdatePolicy`. Le jeu pilote `context.update(deltaNanos)` ; aucun thread ni timer système obligatoire. L’horloge du contexte est monotone, en nanosecondes de simulation représentées par `long`. Rejeter delta négatif et overflow. Une pause signifie qu’aucun temps de simulation ne s’écoule. Documenter que cette horloge n’est pas une date UTC.

### 11.2. Expirations

File `PriorityQueue<ScheduledExpiration>` ordonnée par deadline puis séquence. Chaque entrée contient handle/génération, ID de modificateur et révision. Lors d’un refresh, incrémenter la révision et planifier une nouvelle entrée. Lors de l’extraction, ignorer toute entrée devenue obsolète. Compacter la file si les entrées obsolètes dépassent un seuil mesuré et configurable ; ne pas laisser les refresh prolongés accumuler indéfiniment de la mémoire.

Une échéance est active jusqu’à `now >= deadline`. À durée nulle, rejeter ou appliquer immédiatement une opération instantanée distincte ; ne pas créer un effet permanent par accident. Le détachement invalide les tâches de l’entité.

### 11.3. Régénération et temporalité

Maintenir un ensemble dense des tâches réellement actives (liste + index de retrait swap-remove) et une file d’échéances pour les mises à jour moins fréquentes. Enregistrer une régénération quand une ressource est sous sa capacité et que son taux est positif ; la désactiver à saturation. Réévaluer l’activation lors d’un changement de capacité ou de taux.

Pour un tick traversant une échéance de modification, intégrer les ressources par segments entre les échéances si la précision temporelle est requise : avancer jusqu’à l’échéance, appliquer l’expiration, poursuivre jusqu’à la fin du tick. Ne pas utiliser rétroactivement le taux post-expiration sur tout le delta. Pour les évolutions discrètes, documenter la fréquence, le rattrapage et le traitement des grands deltas.

Ordre : commandes en attente -> progression temporelle/expirations -> réconciliation des dépendances et ressources -> publication des événements. À une même échéance, définir un ordre stable (expiration avant les nouvelles tâches planifiées à cet instant). Limiter ou rejeter les callbacks replanifiant indéfiniment à l’instant courant.

**Tests :** expiration exacte, pause, rafraîchissement, retrait anticipé, détachement, UUID réutilisé, grands deltas, plusieurs échéances identiques, régénération à saturation, changement de taux en cours de tick, aucune tâche active, stress de refresh.

## 12. Phase 7 — Événements et modèle de concurrence

### 12.1. Événements

Créer une interface `StatisticEvent` et des records immuables : `StatisticCreatedEvent`, `StatisticChangedEvent`, `StatisticRemovedEvent`, `StatisticMinReachedEvent`, `StatisticMaxReachedEvent`, `ModifierAddedEvent`, `ModifierRemovedEvent`, `ModifierExpiredEvent`, `ThresholdCrossedEvent`. Ajouter `@StatisticListener` et un enregistrement manuel ; l’auto-discovery valide les signatures et résout les callbacks une seule fois.

Chaque événement contient contexte ou identifiant de contexte, UUID, clé publique, ancienne/nouvelle valeur si pertinente, cause et temps de simulation. Un événement de valeur effective n’est émis que si elle change réellement ; distinguer un changement de base d’un changement effectif. Un seuil n’est franchi que lors d’une transition entre les côtés du seuil (définir précisément égalité et direction). À saturation inchangée, pas de notification répétée.

Indexer les listeners par type d’événement et éventuellement clé. Ne pas allouer l’objet événement si aucun listener n’est concerné. Dans un batch, fusionner les changements successifs d’une même valeur en conservant première ancienne et dernière nouvelle valeur ; ne pas fusionner les expirations ou franchissements intermédiaires si ces événements sont demandés. Définir deux modes explicites : notification finale ou transitions exhaustives.

Les événements sont publiés après validation de l’état, hors verrou. Une exception de listener ne doit pas annuler un état déjà validé ni empêcher les autres listeners ; fournir un gestionnaire d’erreurs. Empêcher la réentrance non bornée : une mutation depuis un callback est mise en file pour la prochaine transaction ou interdite selon configuration. Fournir des handles d’abonnement désinscriptibles.

### 12.2. Concurrence

MUST : `SINGLE_THREAD` et `COMMAND_QUEUE`. SHOULD : `SYNCHRONIZED` si un besoin réel est validé. MAY : `PARALLEL_BATCH` après profiling.

- `SINGLE_THREAD` : toutes les opérations d’état et de cache sont réservées au thread propriétaire ; diagnostic optionnel des violations.
- `COMMAND_QUEUE` : les autres threads publient des commandes immuables via une file concurrente ; le thread propriétaire les applique dans l’ordre de file. Les lectures externes utilisent des snapshots immuables publiés de façon sûre, pas les tableaux vivants. Prévoir retour asynchrone explicite (p. ex. CompletableFuture) et rejet des commandes lors de la fermeture. Ne pas utiliser de future pour chaque commande si aucun résultat n’est requis.
- `SYNCHRONIZED` : si implémenté, verrou par conteneur avec politique globale de cycle de vie ; protéger aussi les lectures paresseuses modifiant les caches. Les opérations multi-entités doivent définir un ordre de verrouillage stable. Ne jamais appeler les listeners sous verrou. Les opérations d’ordonnanceur et de détachement doivent avoir un contrat atomique documenté.
- `PARALLEL_BATCH` : traiter les conteneurs indépendants par lots, sans dépendance inter-entités dans une formule ; fusionner les résultats et événements de manière déterministe. Ne pas créer un thread par statistique.

Une ConcurrentHashMap seule ne constitue pas un modèle de concurrence. La configuration doit refuser un mode non implémenté au lieu de le simuler.

**Tests :** listeners ciblés, ordre, exceptions, seuils, batch, réentrance, désinscription, commandes multi-producteurs, fermeture, lecture de snapshots, attachement/détachement concurrents dans les modes qui les autorisent, tests de stress reproductibles.

## 13. Phase 8 — Snapshots, codecs et synchronisation différentielle

### 13.1. Modèle de sauvegarde

Créer `StatisticSnapshot`, `EntityStatisticSnapshot`, `StatisticCodec<T>`, `SnapshotService`, `BinaryStatisticCodec`, `DirtyTracker`. Ne pas imposer de dépendance JSON obligatoire : proposer un modèle Java indépendant et éventuellement un module JSON optionnel.

Un snapshot inclut version du format, UUID, identifiants textuels et types des statistiques, valeurs de base, ressources actuelles, modificateurs persistants, durée restante des effets temporaires à sauvegarder, profils et état temporel nécessaire. Ne pas sauvegarder les index de registre ni les caches dérivés comme source de vérité. Les durées restantes sont réappliquées à l’horloge du contexte de destination.

### 13.2. Format binaire proposé (v1)

| Champ | Encodage |
|---|---|
| Magic | 4 octets ASCII `HERC` |
| Version | entier non signé 16 bits |
| Flags | entier non signé 16 bits, bits inconnus rejetés |
| Nombre d’entités | entier non signé 32 bits borné |
| UUID | deux long 64 bits |
| Profils | nombre borné puis chaînes UTF-8 préfixées par longueur |
| Nombre de statistiques | entier non signé 32 bits borné |
| Entrée | ID UTF-8, type, longueur de payload, payload |
| Modificateurs | nombre borné puis entrées versionnées avec longueur |

Choisir big-endian de manière uniforme. Les chaînes sont encodées UTF-8 standard, pas modified UTF-8 de `DataOutput.writeUTF`. Documenter les valeurs des tags de types et l’encodage exact des payloads avant stabilisation ; le tableau ci-dessus fixe l’enveloppe, pas tous les octets du format. Les objets personnalisés exigent un codec enregistré, et les anciens `IStatistic` sans codec ne peuvent pas être sérialisés automatiquement.

L’import valide limites de taille, doublons, version, UUID, types, codec et références avant publication. Fournir mode strict (par défaut) et mode tolérant avec rapport des entrées ignorées. Aucune désérialisation Java native arbitraire. Restaurer les valeurs dans un conteneur temporaire puis réconcilier et publier atomiquement par entité ; définir la portée d’atomicité d’un import multi-entités.

### 13.3. Synchronisation

Différencier `calculationDirty` (cache invalidé) de `replicationDirty` (valeur à exporter). Utiliser un `BitSet` par conteneur seulement si suivi activé, et une révision croissante. Les deltas portent UUID, révision, IDs publics ou dictionnaire de session négocié, valeurs et suppressions explicites. Ne pas effacer globalement les dirty flags à la lecture si plusieurs consommateurs existent : employer un accusé de réception par consommateur ou un journal de révisions borné. Prévoir snapshot complet quand un consommateur est trop en retard.

Heracles produit les données ; le réseau, la fiabilité des paquets et le stockage durable restent hors périmètre.

**Tests :** round-trip, versions incompatibles, données corrompues, limites de taille, ordre d’index modifié, modificateurs temporaires restaurés, codecs personnalisés, import partiel documenté, deltas et consommateurs multiples.

## 14. Phase 9 — Intégrations Olympus et optimisation mesurée

### 14.1. Adaptateurs optionnels

| Bibliothèque | Intégration proposée |
|---|---|
| Prometheus | Adapter `currentUUID()` vers `Statable.uuid()` ; rattacher/détacher via la factory ; convertir les groupes et profils ; remplacer progressivement `Map<String, Number>` sans double source de vérité |
| Nomos | Adapter son `ResourceContainer` aux ressources Heracles ; vérifier et consommer les coûts en transaction |
| Athena | Lire les statistiques pour les prérequis, appliquer/retirer les modificateurs liés aux compétences via source stable |
| Hephaestus | Associer les valeurs d’énergie, température ou rendement aux instances de machine, sans imposer Heracles aux recettes |

Sources de référence : [StatableEntity Prometheus](https://github.com/Olympus-Engine/Prometheus-Engine/blob/main/src/main/java/fr/olympus/prometheus/entity/StatableEntity.java), [PrometheusData](https://github.com/Olympus-Engine/Prometheus-Engine/blob/main/src/main/java/fr/olympus/prometheus/resources/PrometheusData.java), [TokenRegistry Nomos](https://github.com/Olympus-Engine/Nomos-Engine/blob/master/src/main/java/fr/olympus/nomos/language/TokenRegistry.java), [AutoRegistrar Hephaestus](https://github.com/Olympus-Engine/Hephaestus-Engine/blob/main/src/main/java/fr/olympus/hephaestus/register/AutoRegistrar.java).

Ces intégrations sont des propositions : vérifier les API exactes et les versions compatibles au moment de les développer. Les adaptateurs peuvent vivre dans des modules dédiés ou dans les bibliothèques consommatrices. Ne pas modifier les autres dépôts sans validation explicite. La version 2.0 du cœur ne dépend pas de la publication des quatre adaptateurs.

### 14.2. Optimisations conditionnelles

| Optimisation | Quand l’introduire |
|---|---|
| Stockage compact par profil | Beaucoup de définitions globales mais peu de statistiques par entité |
| SoA / stockage dense par chunks | Traitements massifs d’une même statistique sur de nombreuses entités |
| Index inversé des entités par statistique | Requêtes fréquentes sur tous les porteurs d’un attribut |
| Agrégats de modificateurs incrémentaux | Recalculs dominés par de grandes listes d’effets |
| Timing wheel | File de priorité mesurée comme goulot d’étranglement |
| Annotation processor | Démarrage dominé par le scan ClassGraph |
| Traitements parallèles | Charge suffisamment grande pour amortir synchronisation et ordonnancement |

Garder l’API indépendante du backend. Toute optimisation doit conserver les mêmes résultats, exceptions, règles d’événement et garanties de cycle de vie. Un backend SoA doit gérer les suppressions, mappings UUID/slot, génération et réutilisation des slots sans invalidation accidentelle d’autres entités.

### 14.3. Plan JMH détaillé

Mesurer débit, latence par opération, allocations (`-prof gc`) et taille de heap via outils adaptés. Utiliser des forks JVM distincts, warmup et itérations de mesure ; exemple initial : 3 forks, 5 itérations de warmup, 5 de mesure, 1 seconde par itération, à ajuster selon stabilité. Comparer à JVM et matériel identiques. Consommer les résultats via Blackhole pour éviter l’élimination de code mort ; préparer les entités hors du benchmark de lecture. Mesurer séparément la construction et le teardown.

| Benchmark | Paramètres principaux |
|---|---|
| Lookup | UUID vs handle ; String vs clé ; hit/miss |
| Read/write | types primitifs, séquentiel/aléatoire, 10/20/64 stats |
| Attach/detach | profil déjà compilé, profil nouveau, destruction/recréation |
| Modifier | 0/1/10/100 effets par valeur, ajout et retrait |
| Derived | cache hit/miss, chaîne et diamant, invalidations 1/10/100 % |
| Update | 0/1/10/100 % de tâches actives, expirations et refresh |
| Event | aucun listener, listener ciblé, batch, callbacks mesurés séparément |
| Snapshot | complet, delta, import, objets personnalisés |
| Concurrency | producteurs multiples, drain de file, latence de commande |
| Memory | dense vs sparse, registre 10/100/1000 définitions |

Critères de sortie : pas de régression inexpliquée sur le chemin principal ; aucune allocation par lecture primitive stable dans les mesures isolées ; temps et mémoire proportionnés au nombre d’entités et de tâches réellement actives. Fixer un budget concret (p. ex. fraction du tick de 16,67 ms à 60 Hz) avec le développeur et la machine cible. Les seuils de CI doivent tenir compte du bruit des runners.

## 15. Phase 10 — Stabilisation et publication

- [x] Tests unitaires et d’intégration sous Java 21 et Java 25.
- [x] Contrats de l’API documentés dans le [wiki anglais](Wiki/Home.md), y compris absences, concurrence, modificateurs, snapshots et cycle de vie.
- [x] Les vues publiques protègent les collections de stockage. Les objets legacy et les valeurs custom suivent leur contrat de mutabilité.
- [x] Les lectures et écritures typées utilisent les clés résolues. La réflexion sert à la découverte des classes et des abonnements annotés.
- [x] [Benchmarks avant/après](docs/benchmarks/README.md) et protocole conservés dans le dépôt.
- [x] Exemples exécutables pour attribution, modificateurs, ressources, dépendances, multi-contextes et intégrations Olympus.
- [x] [Migration 1.2.0 vers 2.0](Wiki/Migration-from-1-2.md) et [changelog](CHANGELOG.md).
- [x] Coordonnées historiques confirmées sur Maven Central, `fr.olympus-engine:Heracles-Engine:1.2.0`.
- [x] Licence Apache 2.0 choisie pour le dépôt et les artefacts, conformément au POM historique.
- [x] JAR, sources, Javadoc et [bundle local d’essai](docs/phase-10.md) vérifiés dans un consommateur vierge. Le chemin de signature est testé avec une clé jetable.
- [ ] Terminer les essais en jeu, préparer la signature de production, puis mettre la version `2.0.0`, tagger et publier uniquement après approbation.

## 16. Guide de migration de l’API

| API 1.2.0 | API cible 2.0 | Compatibilité |
|---|---|---|
| `Heracles.init()` | Façade par défaut ou `HeraclesContext.create(config)` | Façade conservée |
| `Heracles.autoRegister(type, packages)` | Même appel ou méthode du contexte, puis `freeze()` | Conservée avant finalisation |
| `Heracles.getData()` | `HeraclesContext` et services | Façade dépréciée |
| `registerStatistic(entry)` | `registry` de configuration / inscription typée | Adaptateur historique |
| `createStatistic(id, statable)` | `attach` puis `add` explicite si non automatique | Ancienne méthode adaptée, doublons rejetés |
| `getStatisticForStatable(uuid, id)` | `getDouble(handle, key)` ou `get` générique | Adaptateur pour types historiques ; pas de wrapper mutable fictif |
| `getStatisticsForStatable(uuid)` | Snapshot des valeurs / clés présentes | Liste historique des objets legacy ; documenter la visibilité des types modernes |
| `getStatistics()` | Snapshot des définitions | Ne plus retourner une map modifiable |
| `getLoadedStatistics()` | Snapshot des entités et valeurs | Ne plus exposer de stockage interne |
| `destroyStatistic(...)` | `remove(handle, key)` | Refus si dépendants actifs, sauf cascade explicite |
| `destroyStatistics(...)` | `detach(uuid)` | Conservée via délégation |
| `IStatistic.getValue(Class<T>)` | Accès typé à la valeur ou objet legacy | Ancien cast conservé seulement pour objets historiques |

Le modèle numérique moderne ne doit pas fabriquer un nouvel objet IStatistic à chaque lecture simplement pour satisfaire une API ancienne. Les méthodes historiques typées IStatistic concernent les statistiques legacy ; les types modernes sont accessibles via les nouveaux accesseurs. Signaler clairement cette rupture dans le guide utilisateur. Maintenir une seule source de vérité.

### Exemple conceptuel d’utilisation 2.0 (pseudo-code)

```text
context = HeraclesContext.create(defaultConfiguration)
context.autoRegister(ALL, "fr.mrqsdf.stats")
context.freeze()
healthKey = context.registry().doubleKey("game:health")
playerHandle = context.attach(player)
context.setBaseDouble(playerHandle, healthKey, 100)
health = context.getDouble(playerHandle, healthKey)
context.update(deltaNanos)
context.detach(player.uuid())
context.close()
```

La résolution de la clé s’effectue une seule fois et sa référence est conservée par le système de jeu. Aucun lookup textuel n’est nécessaire à chaque tick.

## 17. Organisation des packages

```text
fr.olympus.heracles/
  Heracles.java
  HeraclesContext.java
  HeraclesConfiguration.java
  register/      AutoRegistrar, RegisterType, StatisticRegistry, StatisticRegistryEntry,
                 StatisticKey, DoubleKey, LongKey, BooleanKey
  stats/         Statable, GroupedStatable, IStatistic, Statistic, StatisticAnnotation,
                 StatisticDefinition, DoubleStatistic, LongStatistic, BooleanStatistic,
                 CustomStatistic, ResourceStatistic, CounterStatistic, TemporalStatistic, DerivedStatistic
  storage/       StatisticContainer, StatisticStorage, IndexedStatisticStorage,
                 EntityHandle, DirtyTracker
  assignment/    StatisticSelector, AssignmentContext, AssignmentResolver,
                 StatisticProfile, StatisticProfileAnnotation, ProfileRegistry
  modifier/      StatisticModifier, ModifierOperation, ModifierSource, ModifierStackPolicy,
                 ModifierHandle, ModifierContainer, ModifierEngine, ModifierAnnotation
  calculation/   StatisticCalculator, DependencyGraph, CalculationContext, CalculationCache
  update/        StatisticUpdateManager, ModifierScheduler, UpdatePolicy
  event/         StatisticEvent, StatisticEventBus, StatisticListener, events/
  serialization/ StatisticSnapshot, EntityStatisticSnapshot, SnapshotService,
                 StatisticCodec, BinaryStatisticCodec
  resources/     HeraclesData (compatibility facade)
  internal/      détails non publics, utilitaires et structures spécialisées
```

Ne pas créer de classes vides simplement pour respecter l’arborescence. Les composants peuvent être regroupés si leur responsabilité reste claire. Préférer `record` pour les données immuables, `enum` pour les politiques fermées, classes finales pour les implémentations internes, interfaces ou classes abstraites pour les extensions métier. Les `sealed` types ne doivent pas empêcher l’extension publique prévue par Olympus.

## 18. Règles de réalisation pour un développeur ou agent de code

1. Lire le dépôt réel et vérifier la branche/SHA avant toute modification.
2. Réaliser une phase à la fois ; ne pas introduire prématurément les optimisations de phase 9.
3. Pour chaque changement : écrire les tests de contrat, implémenter, exécuter les tests, documenter les décisions et mesurer les chemins concernés.
4. Garder les signatures historiques autant que possible sans sacrifier les invariants de la 2.0.
5. Ne pas modifier les autres bibliothèques ni publier d’artefacts sans demande explicite.
6. Éviter les allocations évitables, streams, boxing et réflexion sur le hot path ; ne pas interdire ces outils dans les opérations de configuration, de diagnostic ou de snapshot si pertinents.
7. Toute nouvelle fonctionnalité doit être extensible par le jeu, sans dépendance à un système métier spécifique.
8. Les tests doivent couvrir les erreurs et cas limites, pas uniquement les exemples nominaux.
9. À la fin de chaque phase, produire un résumé des fichiers modifiés, des tests exécutés, des mesures, des ruptures et des décisions ouvertes.
10. Ne pas affirmer qu’un gain de performance est établi sans résultat reproductible.

## 19. Décisions proposées à confirmer

| Sujet | Choix initial proposé |
|---|---|
| Java minimum | 21, exécution testée sur 25 |
| Registre dynamique | Non après freeze ; hot reload différé |
| Stockage initial | Tableaux primitifs par entité, objets legacy en complément |
| Modèle de thread | SINGLE_THREAD par défaut, COMMAND_QUEUE disponible |
| Temps | Temps de simulation fourni par le jeu, aucune horloge autonome |
| Profils concurrents | Erreur sur conflit sans priorité explicite |
| Calcul des pourcentages | Pourcentage de base, avant multiplicateurs |
| Sauvegardes | IDs publics et types, pas d’index seuls |
| Dépendances | ClassGraph obligatoire existant ; JMH/JUnit pour développement uniquement |
| Compatibilité | Façade historique dépréciée, pas de garantie binaire intégrale |
| Intégrations | Optionnelles ; aucune dépendance Olympus obligatoire |
| Publication | 2.0.0 après validation ; préversions proposées uniquement |

## 20. Définition finale de réussite

Heracles 2.0 doit rendre possible l’ajout de nouvelles statistiques par simple déclaration de classe annotée, leur attribution automatique lors du rattachement d’une entité, la modification de valeurs et effets via des clés typées, la propagation sélective des calculs et la gestion du temps par un unique appel du moteur de jeu. La complexité doit rester interne. Les fonctionnalités avancées ne doivent pas pénaliser une entité ne possédant que des valeurs simples.

Le volume cible initial de quelques centaines d’entités doit être traité sans architecture distribuée, ECS obligatoire ni parallélisation systématique. Les choix plus complexes sont conditionnés aux mesures. Ce document est une spécification : aucun benchmark n’a été exécuté et aucun code du dépôt n’a été modifié lors de sa rédaction.
