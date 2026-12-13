# Phase 3 — Attribution automatique et profils

Version `2.0.0-alpha.3`, sur la base de `5d3d176`. Les fichiers principaux sont dans `assignment/`, `HeraclesContext`, `EntityHandle`, `AutoRegistrar` et `stats/`. L'interface `Statable` reste fonctionnelle.

## Exemple

```java
@StatisticAnnotation(id = "game:health", targets = Living.class,
        groups = {"player", "ally"}, profiles = "fighter")
final class Health extends DoubleStatistic {
    Health() { super(100.0); }
}

interface Living extends GroupedStatable {}
record Hero(UUID uuid, Set<String> groups) implements Living {}
```

```java
try (var world = HeraclesContext.create()) {
    world.register(new Health());
    world.register(new LongStatistic("game:armor", 0));
    world.registerProfile(new StatisticProfile("fighter", Map.of("game:armor", 5L)));
    world.freeze();

    var hero = new Hero(UUID.randomUUID(), Set.of(" Player "));
    var h = world.attach(hero, Set.of("fighter"), Map.of("game:armor", 8L));
    var health = world.registry().doubleKey("game:health");
    double hp = world.getDouble(h, health); // 100
    world.reconcile(h, Set.of(), RemovalPolicy.REMOVE);
    world.detach(hero.uuid());
}
```

## Enregistrement et sélection

- `autoRegister(RegisterType.ALL, ...)` scanne les statistiques puis les profils. Pour séparer les scans, utiliser `STATS` et `PROFILES` dans l'un ou l'autre ordre. Un profil découvert étend `StatisticProfile`, porte `@StatisticProfileAnnotation(id = "...")` et fournit un constructeur sans argument avec le même ID. Le lot est vérifié avant insertion. Les références sont validées à `freeze()`.
- Une annotation sans critère conserve le comportement manuel, sauf avec `autoAttach = true`. Ce drapeau ne contourne aucun critère. Les classes et interfaces acceptent les sous-types. Les groupes de `GroupedStatable` passent par `strip()` et `toLowerCase(Locale.ROOT)`. Le mode par défaut est `GroupMatch.ANY`. Avec `ALL`, tous les groupes demandés doivent être présents. Au moins un des profils demandés doit être actif, parents inclus. Toutes les catégories renseignées doivent correspondre.
- Une inscription programmatique peut fournir un `StatisticSelector` explicite. Une clé incluse directement par un profil est attribuée indépendamment du sélecteur. Une clé n'occupe qu'une place. Le cache LRU garde au plus 256 plans par contexte, identifiés par la classe, les groupes normalisés et les profils explicitement demandés. Les valeurs propres à un rattachement restent hors du cache.

## Priorités et cycle de vie

- Le constructeur complet de `StatisticProfile` reçoit l'ID, les parents, les clés sans valeur explicite, les valeurs par ID et la priorité entière. Une valeur implique l'inclusion de sa clé. Employer les types Java exacts, par exemple `5L` pour un long. Les objets historiques se déclarent uniquement par clé, leur factory crée une instance par entité.
- La définition fournit la valeur par défaut. Une valeur enfant remplace celle d'un ancêtre. Entre branches indépendantes, la priorité la plus élevée gagne. Des valeurs différentes à égalité provoquent une erreur lors de la compilation du profil ou de la combinaison des profils demandés. Les valeurs explicites de `attach` s'appliquent ensuite, au premier rattachement uniquement. Une clé ajoutée uniquement par ce paramètre est traitée comme manuelle.
- Le même objet avec les mêmes groupes et profils retrouve son handle. Un changement de groupes ou de profils requiert `reconcile`. La méthode conserve les valeurs communes et initialise les nouvelles clés. `REMOVE` retire les clés sorties du plan précédent. `KEEP` les conserve comme valeurs manuelles. Les clés manuelles indépendantes du plan restent intactes.
- L'initialisation précède la publication. La réconciliation prépare les modifications sur une copie temporaire. Si une validation ou une factory échoue, l'ancien état reste accessible. Les effets externes du code utilisateur ne peuvent pas être annulés. Le jeu doit appeler `detach` à la destruction. La gestion des dépendances des ressources et statistiques dérivées suivra en phase 5 et les événements en phase 7.

## Vérification et mesures

`AssignmentTest` et les fixtures de scan complètent les tests historiques. Ils couvrent les ordres d'inscription et de scan, l'héritage, les conflits, les cycles, les groupes, le nettoyage et les échecs transactionnels.

```powershell
.\gradlew.bat test -PjavaVersion=25
.\gradlew.bat test :benchmarks:installDist
$cp = 'benchmarks/build/install/benchmarks/lib/*'
java -cp $cp org.openjdk.jmh.Main AssignmentBenchmarks -wi 3 -i 5 -w 500ms -r 500ms -f 1 -jvmArgs '-Xms256m -Xmx256m' -prof gc -rf json -rff docs/benchmarks/phase-3/assignment.json
```

Les [résultats JMH 1.37](benchmarks/phase-3/assignment.json) proviennent de HotSpot 21.0.6, avec un thread et un seul fork. Le profil complet comprend 32 doubles dont 16 hérités. Le scénario sans cache alterne 512 groupes préconstruits pour dépasser la capacité de 256 plans. La réconciliation alterne entre 16 et 32 valeurs sur le même handle.

| Opération | Temps moyen ± erreur JMH (µs/op) | Allocation (octets/op) |
| --- | ---: | ---: |
| Rattachement et détachement avec plan en cache | 5,64 ± 4,41 | 848 |
| Rattachement et détachement avec nouveau plan | 9,92 ± 17,50 | 2 553 |
| Réconciliation avec suppression | 2,43 ± 3,16 | 320 |

Les intervalles sont trop larges pour conclure à un gain de vitesse. Les allocations incluent les objets temporaires. Elles ne mesurent pas la taille retenue après GC. La capacité du cache pourra être réévaluée sur les distributions réelles de groupes en phase 9.
