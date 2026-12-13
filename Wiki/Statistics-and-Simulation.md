# Modifiers, dependencies, and simulation

## Base and effective values

Write a base value with the typed setter. Read it with `getBaseDouble` or `getBaseLong`. `getDouble` and `getLong` apply the effective modifiers and definition bounds. They can differ from base values. In formulas, choose the input explicitly with `getDouble`, `getBaseDouble`, `getLong`, or `getBaseLong`. The base value of a derived statistic is its formula result.

```java
var source = new ModifierSource("game:iron-armor");
var armor = world.registry().doubleKey("armor");
var equipped = new StatisticModifier(armor, source, "equipment",
        ModifierOperation.ADD, 5.0);
var token = world.applyModifier(player, equipped);
world.removeModifier(player, token);
```

The modifier group scopes stacking to a target statistic on the entity. Use stable sources for equipment, buffs, or skills. Remove one token with `removeModifier`, a target group with `removeModifierGroup`, or all effects from a source on an entity with `removeModifiersBySource`. Register reusable factories with `registerModifier` or `@ModifierAnnotation`.

| Step | Operations |
| --- | --- |
| 1 | Add flat `ADD` and `SUBTRACT` effects |
| 2 | Apply additive `ADD_PERCENT` terms to the original base |
| 3 | Multiply by the product of `MULTIPLY` effects |
| 4 | Choose the winning `OVERRIDE`, highest priority and then latest application |
| 5 | Apply definition bounds and `CLAMP_MIN` or `CLAMP_MAX` |

For a base of 100, a flat addition of 20, a 15% bonus, and a multiplier of 1.5, the result is 202.5. Use `Double` magnitudes for double keys and `Long` magnitudes for long keys. Long arithmetic is exact and rejects overflow. Long modifiers reject fractional percentage operations. Invalid bounds, overflows, and incompatible groups fail validation.

| Stacking policy | Effect of another application |
| --- | --- |
| `STACK` | Adds an independent modifier |
| `UNIQUE` | Rejects an existing group |
| `REPLACE` | Replaces the existing member |
| `REFRESH_DURATION` | Renews expiry on the retained effect |
| `KEEP_HIGHEST` / `KEEP_LOWEST` | Retains the winning magnitude |
| `LIMITED_STACK` | Allows at most the configured number of effects |

## Derived statistics

```java
world.register(new DoubleStatistic("vitality", 10));
world.register(new DerivedStatistic("max-health", Set.of("vitality"),
        input -> 100 + 10 * input.getDouble("vitality")));
world.register(new ResourceStatistic("health", 100, 0, "max-health"));
```

Declare each input by registry ID and place the inputs and derived keys in the same entity assignment. Cycles or missing definitions fail validation. Keep formulas pure. The context resolves and caches dependency results, and invalidates affected calculations after writes or modifier changes. Use `invalidateDerived` when a non-statistic input changes. Direct writes to a formula result are rejected. Only explicitly modifiable derived definitions can receive modifiers. Resources use capacity attributes for bonuses.

## Resources and counters

A resource has a minimum, a current value, and either a fixed or a statistic-driven capacity. `setCurrent` and `restore` clamp the result. `tryConsume` returns false if funds are insufficient. `consume` throws on insufficient funds. To pay several resources from the same entity, call `tryConsume(handle, Map<DoubleKey, Double>)` once. Every debit is checked before any debit is committed.

`CapacityPolicy.KEEP_CURRENT_CLAMPED` is the default when maximum changes. `KEEP_RATIO` preserves relative fill and `FILL` fills to the new capacity. A capacity change is applied before event delivery. Custom policies receive the old and new ranges. A resource can regenerate at a fixed rate or use an effective statistic as its regeneration rate.

`CounterStatistic` defines a bounded long with configured increment and decrement amounts. Use `increment`, `decrement`, or `addLong`. The counter's overflow policy determines whether an arithmetic update throws or saturates.

## Simulation time

`world.update(deltaNanos)` advances a monotone clock owned by the context. `update(0)` drains commands and may publish their changes without advancing time. Heracles creates no clock thread. Negative steps and clock overflow are rejected. Continue calling `update` even when your game uses only timed effects.

A modifier deadline is absolute within this simulation. Calculate it from `world.timeNanos()` plus a positive duration, preferably using `Math.addExact`. `null` makes the modifier permanent. Past and current deadlines are rejected. The engine splits a step at expirations so restoration before and after the expiry uses the appropriate rate. Use `TemporalStatistic` for linearly advancing quantities. `activeTasks()` and `queuedExpirations()` expose scheduler diagnostics. The latter counts queued entries, including stale entries awaiting removal or compaction. [Lifecycle example](../examples/src/main/java/fr/olympus/heracles/examples/LifecycleExample.java)
