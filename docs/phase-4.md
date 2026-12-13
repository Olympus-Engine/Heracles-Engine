# Phase 4 — Modificateurs et valeurs effectives

Version `2.0.0-alpha.4`, après la phase 3 (`96036e5`). [Ouvrir le comparatif des phases 0 à 4](benchmarks/index.html).

## Exemple

```java
try (var world = HeraclesContext.create()) {
    world.register(new DoubleStatistic("power", 100));
    world.freeze();
    var power = world.registry().doubleKey("power");
    var id = UUID.randomUUID();
    var hero = world.attach(() -> id);
    world.add(hero, power);

    var gear = new ModifierSource("item:42");
    var skill = new ModifierSource("skill:power");
    world.applyModifier(hero, new StatisticModifier(power, gear, "equipment", ModifierOperation.ADD, 20.0));
    world.applyModifier(hero, new StatisticModifier(power, skill, "passive", ModifierOperation.ADD_PERCENT, 0.15));
    var potion = world.applyModifier(hero, new StatisticModifier(power, new ModifierSource("potion:1"),
            "potion", ModifierOperation.MULTIPLY, 1.5));
    double base = world.getBaseDouble(hero, power); // 100
    double effective = world.getDouble(hero, power); // 202.5
    world.removeModifier(hero, potion); // 135
    world.removeModifiersBySource(hero, gear); // 115
}
```

## Contrats et migration

- `HeraclesContext` expose les lectures effectives via `get`, `getDouble` et `getLong`. Pour modifier la base, partir de `getBaseDouble` ou `getBaseLong`. `addLong` agit sur la base. Les effets exigent une clé numérique présente du même registre.
- `ModifierEngine` calcule `(base + sommeFixe + base × sommePourcentages) × produit`, puis applique le remplacement prioritaire et les bornes. À priorité égale, le dernier remplacement gagne. Les opérations sont triées par priorité croissante puis par séquence d’application. Surcharger `minimum()` et `maximum()` dans la définition pour borner le résultat. Ces limites sont lues au gel du registre. La validation de la base reste distincte.
- `StatisticModifier` demande une magnitude `Double` finie ou `Long` selon la clé. Les calculs entiers utilisent les méthodes exactes de `Math`, y compris la multiplication. Les pourcentages sont refusés sur les entiers. Un dépassement intermédiaire, un résultat non fini ou des bornes incompatibles font échouer la modification sans changer la valeur antérieure.
- `ModifierContainer` est créé au premier effet et libéré au dernier retrait. Seules les clés modifiées ont une liste. Pour refuser immédiatement les calculs invalides, la mutation valide le résultat et le met en cache dès l’écriture. Les lectures suivantes réutilisent ce résultat. Ce choix avance le calcul prévu à la première lecture et peut coûter plus cher lors d’écritures successives sans lecture. Les retraits par source parcourent les seules clés modifiées. Un index secondaire reste à évaluer selon les charges réelles.
- Une suppression de statistique, un détachement ou une réconciliation supprimant la clé détruit ses effets. Les clés communes conservent leurs effets. `removeModifier` utilise l’identité du handle, `removeModifierGroup` cible une seule clé et `removeModifiersBySource` couvre toutes les clés de l’entité.
- Pour réutiliser une définition sans état, implémenter `ModifierDefinition`, puis utiliser `registerModifier` ou `@ModifierAnnotation(id = "...")` avec `RegisterType.MODIFIERS` ou `ALL`. La factory reçoit le registre finalisé et la source lors de l’application. Les échéances absolues de simulation sont stockées et renouvelables. Leur traitement automatique attend la phase 6. L’invalidation des dépendances suivra en phase 5.

### Cumul

Une politique s’applique par entité, clé et groupe. Le constructeur court choisit `STACK` sans échéance. Le constructeur complet ajoute la priorité, la politique, la limite de cumul et l’échéance nullable.

| Politique | Comportement |
| --- | --- |
| STACK | Conserve tous les effets |
| UNIQUE | Refuse un doublon |
| REPLACE | Remplace et invalide l’ancien handle |
| REFRESH_DURATION | Renouvelle uniquement l’échéance et conserve le handle et la source |
| KEEP_HIGHEST / KEEP_LOWEST | Compare les magnitudes signées d’une même opération. Conserve le premier en cas d’égalité et écarte les perdants |
| LIMITED_STACK | Refuse tout dépassement de la limite positive commune |

## Validation

Les tests de `ModifierTest` complètent la suite des phases précédentes. Les 34 tests passent sous Java 21 et Java 25. Ils couvrent notamment les valeurs supérieures à 2⁵³, les conflits de bornes, les priorités, le retrait atomique multi-clés, le scan et la réconciliation.

### Résultats JMH

Le tableau compare les temps moyens en ns/op du module `ModifierBenchmarks`. L’ajout et le retrait forment une seule opération. Le nombre d’effets indique l’état avant chaque opération.

| Effets | Lecture effective | Écriture puis lecture | Ajout puis retrait | Allocation ajout/retrait (o/op) |
| ---: | ---: | ---: | ---: | ---: |
| 0 | 5,57 | 8,55 | 509,21 | 600 |
| 1 | 39,53 | 41,59 | 375,99 | 464 |
| 10 | 9,05 | 84,01 | 603,30 | 592 |
| 100 | 9,70 | 616,42 | 2 048,12 | 2 184 |

Les lectures stables restent sous 0,002 octet/opération. Les intervalles sont larges, en particulier la lecture à un effet (39,53 ± 65,63 ns). Cet essai ne permet pas de classer les latences proches. Les mutations allouent des listes temporaires pour valider les modifications avant leur publication. Ce coût mérite un suivi lors de la phase 9.

[Comparaisons et reproduction](benchmarks/README.md) · [Données des modificateurs](benchmarks/phase-4/modifier.json)
