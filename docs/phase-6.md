# Phase 6 — Temps de simulation et traitements sélectifs

Version `2.0.0-beta.1`, après le commit `e320a8f`. [Comparatif hors ligne](benchmarks/index.html).

## Piloter le monde

```java
try (var world = HeraclesContext.create()) {
    world.register(new DoubleStatistic("rate", 2));
    world.register(new ResourceStatistic("health", 0, 0, 100, "rate"));
    world.freeze();
    var id = UUID.randomUUID();
    var hero = world.attach(() -> id);
    var rate = world.registry().doubleKey("rate");
    var hp = world.registry().doubleKey("health");
    world.add(hero, rate);
    world.add(hero, hp);
    long deadline = Math.addExact(world.timeNanos(), 1_000_000_000L);
    world.applyModifier(hero, new StatisticModifier(rate, new ModifierSource("aura"),
            "bonus", ModifierOperation.ADD, 3.0).withDeadline(deadline));
    world.update(3_000_000_000L);
    double current = world.getDouble(hero, hp); // 5 pendant 1 s puis 2 pendant 2 s, soit 9
}
```

Le jeu avance une horloge en nanosecondes de simulation à partir de zéro, sans lien avec UTC. Aucun thread ni timer système n’est créé. Une pause correspond à un delta nul ou à l’absence d’appel. Un delta négatif ou un dépassement de `long` est rejeté avant progression. Les échéances sont absolues et strictement futures. Une échéance nulle au sens de `null` signifie que l’effet est permanent.

## Ordre et cycle de vie

- `StatisticUpdateManager` maintient une liste dense de tâches actives avec retrait par échange avec le dernier élément. Les définitions temporelles évoluent linéairement, dans les deux sens, jusqu’aux bornes. Une ressource se régénère lorsque son taux est positif et que sa capacité n’est pas atteinte. Le taux peut être fixe ou fourni par l’attribut effectif d’une autre clé double. Les règles de dépendance de phase 5 s’appliquent à cette clé.
- Chaque segment utilise les taux au début du segment. Les montants sont intégrés en une fois, même sur un grand delta, puis les expirations sont traitées dans l’ordre échéance et séquence. Les échéances à la fin exacte du pas sont incluses. Il n’y a pas de rattrapage discret ni de subdivision arbitraire. Pour un taux continuellement variable, le jeu choisit un pas suffisamment fin.
- `ModifierScheduler` indexe les entrées par handle d’entité et de modificateur. Lors d’un renouvellement, l’identité de l’entrée de file et son numéro de séquence distinguent la nouvelle révision. Les anciennes entrées sont ignorées. La suppression de la dernière échéance vide la file. Sinon le compactage intervient quand les entrées obsolètes atteignent le seuil et sont au moins aussi nombreuses que les entrées vivantes.
- `new HeraclesConfiguration(1000, new UpdatePolicy(64))` configure la taille initiale et le seuil. `queuedExpirations()` compte les entrées physiques, y compris les révisions obsolètes en attente. `activeTasks()` compte les tâches d’intégration en cours.
- Les mises à jour sont validées par mutation. Une exception métier sur une entité ne garantit pas l’annulation des mutations déjà effectuées sur les autres entités du même segment. Les changements de taux continus ou les erreurs de formule nécessitent donc une attention particulière lors de l’intégration.

## Vérification

54 tests sous Java 21 et Java 25. `SimulationTest` couvre les échéances simultanées, le renouvellement, l’annulation, les générations d’UUID, les limites de l’horloge, les variations de taux et la saturation. Cinq graines déterministes de 500 pas chacune sont confrontées à un calcul indépendant. Un autre scénario renouvelle une échéance 10 000 fois avec un seuil de 16 et vérifie que la file reste bornée.

## Mesures

`SimulationBenchmarks` utilise deux JVM, trois itérations de chauffe et cinq de mesure par JVM avec le profileur GC. Pour le lot de 1 000 entités, une opération est un pas de 16 ms de simulation suivi d’une lecture témoin. Les ressources inactives sont pleines. Le test d’expiration inclut la création du modificateur. Le renouvellement mesure le coût de remplacement d’une échéance sans avancer l’horloge.

| Entités actives | Temps moyen par lot ± marge JMH | Allocation par lot |
| ---: | ---: | ---: |
| 0 | 18 ± 3 ns | 0,001 o |
| 10 | 689 ± 48 ns | 0,019 o |
| 100 | 8 073 ± 807 ns | 0,226 o |
| 1 000 | 102 508 ± 10 111 ns | 2,852 o |

| Seuil de compactage | Renouvellement ± marge JMH | Allocation |
| ---: | ---: | ---: |
| 16 | 725 ± 293 ns | 610 o |
| 64 | 447 ± 70 ns | 609 o |
| 256 | 454 ± 132 ns | 608 o |

Le seuil par défaut de 64 limite la rétention sans avantage temporel net à 256 sur cette charge. Il reste à observer les longues files mixtes. La création suivie de l’expiration coûte 2 076 ± 2 470 ns avec 1 011 octets alloués. Les moyennes des deux JVM divergent (1 201 et 2 951 ns). Il serait prématuré de fixer un seuil de performance sur cet essai.

[Mesures de simulation](benchmarks/phase-6/simulation.json) · [Expiration](benchmarks/phase-6/expiry.json) · [Protocole](benchmarks/README.md) · [Points à approfondir](observations.md)
