# Migrate from Heracles 1.2.0

## Establish a test baseline

Keep a representative save and a list of IDs and expected values. Test 2.0 using the local trial ZIP in a separate consumer. The historical Maven artifact is `fr.olympus-engine:Heracles-Engine:1.2.0`. Use the coordinates in the trial ZIP for the release candidate. [Local installation](Getting-Started.md)

## Adopt contexts and typed keys

| 1.2.0 API | 2.0 API and behavior |
| --- | --- |
| `Heracles.init()` | Use `HeraclesContext.create()` for each game world. The singleton persists for compatibility. |
| `Heracles.autoRegister(...)` | Use the context's `autoRegister` before `freeze()`. The facade delegates to its default context. |
| `registerStatistic(StatisticRegistryEntry)` | Register a typed definition via `world.register`. The old registration accepts legacy definitions. |
| `createStatistic(id, statable)` | Attach once and add a typed key, or attach with a profile. Duplicate `add` calls fail. |
| `getStatisticForStatable(uuid, id)` | Cache a typed key and use the read method for that type. Use `has` to test presence. |
| `getStatisticsForStatable(uuid)` | The historical list contains legacy objects only. For modern statistics, use keys and `has`, or capture a snapshot. |
| `getStatistics()`, `getLoadedStatistics()` | Compatibility collections are snapshots. Mutating a collection no longer changes the registry or entity state. |
| `destroyStatistic`, `destroyStatistics` | Use `remove(handle, key)` or `detach(uuid)`. Removal rejects a key used by an assigned dependent. |
| `IStatistic.getValue(Class<T>)` | Use a typed key or retain the legacy object for that definition during migration. |

Freeze the registry before attaching entities. Legacy creation can implicitly freeze when it first needs an attachment. Register all definitions before any legacy entity creation. Unknown IDs and wrong key types raise `IllegalArgumentException`; missing values in modern reads raise `MissingStatisticException`. A stale handle cannot be reused after detach.

## Migrate stored values without two sources of truth

1. Define the IDs and types you intend to keep. Preserve ID strings if an old save refers to them.
2. Read legacy values into an application-owned migration record. Decide how non-finite doubles, out-of-range values and missing data should be handled.
3. Attach each game owner once, install the converted base values and inspect the resulting effective values. Configure resources and dependencies before freezing the production registry.
4. Switch gameplay reads and writes to the typed context. Wire detach into the factory or removal path. Use snapshots to persist modern values.
5. Keep older code using `HeraclesData` only for definitions that still use legacy objects. Those objects can expose mutable application state and require explicit application migration before capture. The compatibility facade does not synthesize objects for primitive statistics.

Where a world stores numbers from other Olympus engines, migrate one category at a time and route debit or modifier operations to a single owner. [Olympus integration](Olympus-Integration.md) · [Changelog](../CHANGELOG.md)
