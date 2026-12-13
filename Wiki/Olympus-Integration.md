# Olympus integration

Keep Heracles as the owner of the statistics and resources you migrate. The other engines provide entity identity, spell costs, skills, or manufacturing. The integration example uses adapters in the consumer project and can run without installing the other engines. [Runnable example](../examples/src/main/java/fr/olympus/heracles/examples/OlympusIntegration.java) · [API versions checked](../docs/phase-9.md)

## Prometheus entities

```java
var adapter = new OlympusIntegration.Owner(entity.currentUUID(), entity::entityGroup);
var stats = world.attach(adapter, Set.of("fighter"));
```

Create and cache the adapter in the game factory beside the Prometheus entity. Bind its groups to the live group supplier. When groups or profiles change, reconcile the same handle. When the Prometheus owner is destroyed, detach its UUID from Heracles on the simulation thread. A replacement object needs a new handle even when it keeps the same UUID.

During migration, import values from `StatableEntity.getStatsValues()` once. Resolve the appropriate key for each ID and normalize incoming numeric types explicitly. Once migrated, use Heracles getters and setters for gameplay. If legacy UI code requires a map, provide a new read-only projection of requested effective values. Remove writes through `mergeStats` or `replaceStats` for the migrated keys.

## Nomos spell costs

```java
var costs = spellCost.getCosts();
if (OlympusIntegration.pay(world, casterHandle, costs)) {
    castSpell();
}
```

`SpellCost.getCosts()` supplies the amount requested per resource. Map Nomos IDs to the exact registered Heracles resource IDs when they differ. Resolve those IDs to `DoubleKey` values before making the payment. `OlympusIntegration.pay` shows payment through the atomic, multi-resource `tryConsume`. Hook the adapter into spell admission. Only launch the effect after payment succeeds. Use the same Heracles-backed quantity for HUD display, affordability checks, debits and restoration. Running Nomos `ResourceContainer.consume` as a second debit would charge twice. Nomos builds targeting Java 25 require Java 25 for the combined application even though Heracles itself targets Java 21.

## Athena skills

```java
Prerequisites requirement = ignored -> world.getDouble(playerHandle, powerKey) >= 5;
var source = new ModifierSource("athena:" + competence.getRegistryId());
world.applyModifier(playerHandle, new StatisticModifier(powerKey, source, "skill",
        ModifierOperation.ADD, 3.0));
```

Use the prerequisite in the game's skill acquisition path. Read effective values when gear or buffs should count. Read base values if the requirement is meant to ignore those effects. At unlock, apply the effects once. On removal or respec, use `removeModifiersBySource(playerHandle, source)`. For upgrade paths, choose a stacking policy such as `REPLACE` or explicitly remove the old effect before applying the new one. Use the stable skill ID and add an instance ID when multiple copies should coexist.

## Hephaestus machines

```java
if (world.getDouble(machineHandle, temperatureKey) >= 55
        && world.tryConsume(machineHandle, energyKey, 10)) {
    factory.startFactory();
}
```

Give each machine instance a stable game UUID. Bind its energy, temperature and throughput to a dedicated profile. Check requirements and debit the operation once when the game admits it. Advance the running session via `Factory.update(dt, data)`. The recipe can continue to exchange materials through Hephaestus. When destroying a machine, stop the factory and detach its handle. Decide whether cancellation refunds resources as part of the game's transaction policy.

## Coordinating the engines

Use one owner thread for the live context. If other systems run on workers, pass immutable views back to them. Enqueue supported commands or marshal application-specific logic to the owning thread before reading resources and applying effects. Store UUIDs, public key names, and saved state in durable data. Never store JVM handles or registry slot indexes in another engine's save. [Threads and callbacks](Events-and-Concurrency.md) · [Snapshots](Persistence-and-Replication.md)
