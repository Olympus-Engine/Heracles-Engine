# Phase 2 — Contextes et stockage indexé (2.0.0-alpha.2)

Point de départ sur `feature/heracles-2.0` au commit `25b6fee`. Java 21 minimum.

```java
try (var world = HeraclesContext.create(new HeraclesConfiguration(1000))) {
    world.register(new DoubleStatistic("game:speed", 1.0));
    world.freeze();
    var speed = world.registry().doubleKey("game:speed");
    var id = java.util.UUID.randomUUID();
    var player = world.attach(() -> id);
    world.add(player, speed);
    world.setBaseDouble(player, speed, 2.5);
    double current = world.getDouble(player, speed);
    world.detach(id);
}
```

## Contrats

- `HeraclesContext` regroupe le stockage indexé et la table UUID. `EntityHandle` est aussi le conteneur. Son identité sert de génération, sans recyclage. Conserver la même instance de `Statable` et un UUID stable jusqu'au détachement. Un second objet avec le même UUID est refusé. `handle(uuid)` retourne null en cas d'absence.
- Enregistrer les définitions ou scanner leurs packages avec `autoRegister` avant `freeze()`. Une définition annotée doit fournir un constructeur sans argument et le même ID que l'annotation. Le registre trie les ID et vérifie l'identité de chaque clé. Résoudre par ID si plusieurs définitions ont la même classe. Les index sont locaux au contexte.
- Les entités démarrent vides. `add` installe la valeur initiale, les setters créent ou remplacent la valeur. `has` distingue absence, zéro, false et null. Une lecture absente lève `MissingStatisticException`. Les valeurs effectives sont encore égales aux bases. Par défaut, les doubles doivent être finis et `addLong` utilise `Math.addExact`.
- Les définitions sont partagées. Garder les validations sans effets de bord. Pour `CustomStatistic`, fournir une copie défensive à chaque frontière ou `UnaryOperator.identity()` pour une valeur immuable. Le copieur est ignoré pour null.
- Utiliser le contexte sur un seul thread. Les opérations historiques synchronisent la publication et les lectures sur le contexte. Les constructeurs s'exécutent hors verrou. Une factory doit produire une instance neuve par appel.

## Migration et limites

`Heracles.init()`, `Heracles.autoRegister` et `Heracles.getData()` utilisent `Heracles.context()`. La façade dépréciée `HeraclesData` expose les inscriptions et instances historiques. La première création avec un ID historique connu fige le registre avant l'appel à la factory, même si celle-ci échoue. Les lectures seules ne le figent pas. Toute inscription ultérieure échoue. `destroyStatistics` détache l'entité entière, valeurs typées comprises. Supprimer la dernière valeur par `destroyStatistic` détache aussi l'entité si elle est vide.

Les modifications directes de champs historiques échappent au suivi des changements, événements et snapshots automatiques. Migrer vers des définitions typées et écrire via le contexte. Les sélecteurs et codecs restent à définir aux phases 3 et 8. La pertinence d'un stockage compact pour les registres peu remplis reste à mesurer en phase 9.

## Vérification

Les tests `ContextTest`, `HeraclesTest` et `HeraclesDataTest` couvrent le cycle de vie, les types, les erreurs, les copies, l'isolation, le scan et la compatibilité concurrente. Le module benchmarks ajoute `IndexedBenchmarks`.

```powershell
.\gradlew.bat test
.\gradlew.bat test -PjavaVersion=25
.\gradlew.bat :benchmarks:installDist
$cp = 'benchmarks/build/install/benchmarks/lib/*'
java -Xms256m -Xmx256m -cp $cp fr.olympus.heracles.benchmarks.IndexedBenchmarks
java -cp $cp org.openjdk.jmh.Main IndexedBenchmarks -wi 2 -i 3 -w 300ms -r 300ms -f 1 -prof gc
java -cp $cp org.openjdk.jmh.Main IndexedBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -prof gc -rf json -rff docs/benchmarks/phase-2/indexed.json
```

### Mesures exploratoires sous HotSpot 21.0.6

La [seconde série JMH](benchmarks/phase-2/indexed.json), réalisée après le build avec cinq itérations de mesure, donne 9,41 ± 5,80 ns en lecture par clé et 8,12 ± 3,83 ns en écriture. Les six chemins allouent entre 0,0001 et 0,0004 octet/opération. La seconde estimation du tas donne 460 octets par entité. Les chiffres ci-dessous correspondent au premier essai.

JMH 1.37, un thread et une entité active. La colonne chaîne inclut la résolution de la clé. La colonne UUID inclut la résolution du handle avec une clé déjà connue.

| Opération (ns/op) | Handle et clé | Handle et chaîne | UUID et clé |
| --- | ---: | ---: | ---: |
| Lecture | 19,8 | 60,5 | 30,0 |
| Écriture | 29,6 | 61,9 | 70,7 |

Le profileur GC relève environ 0,001 à 0,002 octet/opération. Les intervalles JMH sont très larges (lecture par clé à 19,8 ± 42,6 ns/op). Cet essai court effectué pendant les builds ne démontre aucun gain de vitesse.

La différence de tas utilisé après GC pour 100 000 entités supplémentaires donne environ 461 octets par entité, avec 32 doubles enregistrés et un seul présent. Cette estimation inclut les propriétaires, UUID, handles, tableaux, bits de présence et la table de hachage. Elle dépend de la JVM et du remplissage de la table.
