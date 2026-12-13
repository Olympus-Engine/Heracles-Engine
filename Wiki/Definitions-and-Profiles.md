# Definitions, keys, and profiles

## Context lifecycle

| State | Typical operations |
| --- | --- |
| `CONFIGURING` | Register definitions, profiles, modifier factories, codecs, and annotated listeners |
| `READY` after `freeze()` | Resolve keys, attach entities, read and write values, register runtime listeners, and update simulation |
| `CLOSED` after `close()` | Dispose of the context and its entities, subscribers, queued commands, and scheduled effects |

A `Statable` supplies a stable UUID. A `GroupedStatable` also supplies groups. Keys and handles belong to their original context. Within one context, attaching the same object with the same profile and groups returns the existing handle. A different owner with the same UUID or a changed assignment requires a deliberate lifecycle decision. Use `reconcile` to change the current owner's assignment. Detaching invalidates its handle even if a new entity later uses that UUID. `handle(uuid)` returns `null` when absent.

## Definitions and access

| Definition | Type | Access |
| --- | --- | --- |
| `DoubleStatistic` | `double` | `doubleKey`, `getDouble`, `getBaseDouble`, `setBaseDouble` |
| `LongStatistic`, `CounterStatistic` | `long` | `longKey`, `getLong`, `getBaseLong`, `setBaseLong` |
| `BooleanStatistic` | `boolean` | `booleanKey`, `getBoolean`, `setBaseBoolean` |
| `CustomStatistic<T>` | application type | `key(id, Type.class)`, `get`, `set` |
| `DerivedStatistic` | read-only calculated double | `doubleKey`, `getBaseDouble` for the formula result, `getDouble` after modifiers and bounds |
| `ResourceStatistic`, `TemporalStatistic` | double | Typed lookup and the resource or simulation API |

`add` installs the definition's initial value or enables a derived calculation. Setters can install a supplied value for writable definitions. `has` distinguishes a present zero, false, or null from a missing statistic. Reading an absent value raises `MissingStatisticException`. A duplicate `add` is an error. `remove` reports whether a value was present and rejects removal of an input still used by a present dependent.

Use typed primitive access in update loops. Registry slot numbers are internal to the context and may change between builds or registries. A `CustomStatistic` requires a copier for mutable values so callers cannot mutate storage through a read. Use an identity copier for immutable values. Custom nulls are supported when the definition accepts them.

## Profiles and selectors

```java
world.registerProfile(new StatisticProfile("adventurer", Set.of(),
        Set.of("power", "health"), Map.of(), 0));
world.registerProfile(new StatisticProfile("veteran", Set.of("adventurer"),
        Set.of("xp"), Map.of("power", 15.0), 5));
var entity = world.attach(player, Set.of("veteran"), Map.of("power", 18.0));
```

Register all referenced definitions before freezing. A profile adds its keys and keys mentioned in its defaults. The five constructor arguments are ID, parents, keys, overrides, and priority. A derived key appears in the key set only. Include dependencies in the final assignment. Explicit attachment overrides take precedence over a valid plan. Derived values and historical statistic objects cannot be supplied as overrides. Long defaults use a Java `long` or `Long`, such as `5L`.

Child profile values supersede ancestors for the same key. Independent branches use the highest priority and reject incompatible defaults tied at that priority. A rejected plan leaves the world unchanged. `reconcile(handle, profiles, RemovalPolicy.REMOVE)` removes old profile-owned keys absent from the new plan. `KEEP` retains them. Both preserve existing values for retained keys and initialize newly assigned keys. [Assignment tests](../src/test/java/fr/olympus/heracles/AssignmentTest.java)

A `StatisticSelector` can match classes, normalized groups, and active profile IDs. Selectors combine their class, group, and profile constraints. `GroupMatch.ANY` or `ALL` controls the group match. Active profiles include inherited profiles. A definition with an unconstrained selector only attaches automatically if `autoAttach` is enabled. Explicit profile keys remain assigned independently of the selector.

## Annotation discovery

Use `world.autoRegister(RegisterType.ALL, "your.game.stats")` before freezing. Use `STATS`, `PROFILES`, `MODIFIERS`, or `LISTENERS` to narrow scanning. Definitions can use `@StatisticAnnotation`, profiles `@StatisticProfileAnnotation`, and reusable effects `@ModifierAnnotation`. The scanner looks for accessible no-argument constructors for registered classes and validates listener signatures. The annotated ID must match the instance ID. Registration and callback discovery may use reflection. Typed reads and writes work with resolved keys after freeze. [Annotation fixtures](../src/test/java/fr/olympus/heracles/profilefixture/Fixtures.java)
