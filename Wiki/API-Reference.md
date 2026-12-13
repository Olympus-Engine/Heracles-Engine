# API reference and errors

The generated `-javadoc.jar` accompanies the trial artifact. For feature examples and precise options, follow the linked pages.

| Topic | Main API |
| --- | --- |
| Create a world | `HeraclesContext.create()`, `HeraclesConfiguration`, `state()`, `close()` |
| Build a registry | `register`, `registerProfile`, `registerModifier`, `autoRegister`, `freeze` |
| Resolve keys | `registry().keys()`, `key(id)`, `key(id, Class)`, `key(definitionClass)`, primitive key lookups |
| Manage entities | `attach`, `handle`, `reconcile`, `detach`, `EntityHandle.profiles()` |
| Manipulate values | `has`, `add`, `remove`, `get`, `set`, primitive getters and setters |
| Numeric simulation | `addLong`, `increment`, `decrement`, `invalidateDerived`, resource methods, `update` |
| Effects | `applyModifier`, `modifier`, `removeModifier`, `removeModifierGroup`, `removeModifiersBySource` |
| Observe changes | `on`, `onThreshold`, `batch`, `onError`, `Subscription.close()` |
| Concurrent use | `enqueue`, `submit`, `snapshot(uuid)` in queue mode |
| Persist and replicate | `snapshots().capture`, `restore`, `registerCodec`, `delta`, `apply`, `BinaryStatisticCodec` |
| Compatibility | `Heracles.init()`, `Heracles.context()`, `HeraclesData` |

| Signal | Likely meaning |
| --- | --- |
| `IllegalArgumentException` | Unknown ID, wrong or foreign key, unsupported override, invalid numeric value, invalid profile input or duration |
| `IllegalStateException` | Context in the wrong state, conflicting attach, foreign owner thread, reentrant mutation, dependency still in use, or a stale handle |
| `MissingStatisticException` | The entity is live but the requested value is absent |
| `ArithmeticException` | Exact long arithmetic overflow, configured counter limit, or simulation clock overflow |
| `IOException` | Invalid, unsupported, or truncated binary data |
| `RejectedExecutionException` | Queue unavailable due to context lifecycle, including rejected work on close |
| `false` from `tryConsume` | Resource balance too low. No debit is applied. |
| `false` from `detach` or `remove` | The requested entity or value was already absent. |
| `null` from `handle`, `modifier` or `snapshot(uuid)` | No live handle, no matching token, or no published view, respectively. |

Public state views are read-only copies or immutable values. When a custom statistic contains a mutable object, its copier controls whether returned values are independent. Treat a legacy object as an application object with its own lifetime. Use a single world's resolved keys in performance-sensitive loops. Reflection appears in registration and annotated listener discovery, outside primitive value reads and writes.

[Definitions and profiles](Definitions-and-Profiles.md) · [Events and concurrency](Events-and-Concurrency.md) · [Persistence and replication](Persistence-and-Replication.md)
