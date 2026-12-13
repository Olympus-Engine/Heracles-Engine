# Events and concurrency

## Working with events

Runtime subscriptions return a `Subscription` that you can close. Supply a key to receive events for one statistic. `onError` configures handling for callback failures. `@StatisticListener` supports static methods which return `void` and receive one event type. Scan them using `RegisterType.LISTENERS` or `ALL` before freezing.

```java
try (var subscription = world.onThreshold(health, 25.0, event -> {
    System.out.println(event.owner() + " crossed the health threshold");
})) {
    world.tryConsume(player, health, 80);
}
```

Common events cover value creation, change and removal, thresholds and bound crossings, and modifier application, removal and expiration. Changes distinguish base and effective values. A threshold treats equality as the upper side. Repeated writes on the same side do not create a crossing. Listeners execute after the underlying change commits. An error in one subscription is reported without rolling back that committed change.

Use `world.batch(NotificationMode.FINAL, action)` to consolidate repeated value writes. `ALL` preserves each transition. `FINAL` still reports distinct threshold and lifecycle events. Batches control delivery. If later operations fail, completed mutations are still applied. Callbacks must avoid re-entering direct world mutations. Queue follow-up commands for a subsequent update in queue mode.

## Choosing a thread mode

| Mode | Owner thread | Other threads |
| --- | --- | --- |
| `SINGLE_THREAD` | Performs registration completion, updates, live reads, and writes | Keep use to immutable data passed from the owner |
| `COMMAND_QUEUE` | Performs the same live operations and drains commands in FIFO order | Submit sealed `WorldCommand` records; read the latest published `ReadSnapshot` |

The thread that freezes a context owns its live state. Separate worlds may be owned by different threads. Do not share a handle's live reads or mutations across threads. Running a command or completing its future is not a license to block the owner thread.

```java
var world = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE));
// Register, freeze, and attach on the simulation thread.
var result = world.submit(new WorldCommand.AddLong(playerId, "xp", 3L));
// On the simulation thread.
world.update(0);
// A consumer can wait for the outcome outside the owner loop.
long value = result.join();
var latest = world.snapshot(playerId);
```

`enqueue` avoids a result future when the caller does not need it. Commands include attach, detach, add long, set double, and try consume. The restricted command set defines what producers may submit. Do application-specific orchestration on the owner thread. A queued attach supplies a UUID-backed owner. Use a game-owned `GroupedStatable` with direct owner-thread attachment when class or group selection matters.

The latest reader view is an immutable projection of primitive effective values, updated for modified owners at a completed tick. An unchanged owner reuses its previous view and its timestamp. A detached owner has no view at the next publication. The view is neither a persistence image nor a cross-entity atomic read. Persistence snapshots are captured separately on the owner thread. The queue is currently unbounded. Size producer workloads to what the simulation can drain. Context closure rejects pending and future work. [Concurrency tests](../src/test/java/fr/olympus/heracles/CommandTest.java)
