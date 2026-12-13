# Persistence and replication

## Save and restore

```java
var codec = new BinaryStatisticCodec();
byte[] bytes = codec.encode(source.snapshots().capture());
var report = target.snapshots().restore(codec.decode(bytes), owners::get);
```

Both worlds need compatible registered IDs and definitions. The image contains entity UUIDs, requested profiles, base values, resource quantities, temporal values, derived presence markers, modifiers and their remaining durations. Each duration is rebased to the destination clock on restoration. The destination recalculates derived values and applies its resource policies and bounds. Supply the actual owner objects through the resolver. An existing entity must use the same owner instance to keep its handle. A restore reconstructs modifier tokens, so refresh retained references to those tokens.

The default mode is strict. It stops at a rejection. Each entity is validated in private before publication, and earlier successes remain committed. In tolerant mode, `ImportReport` identifies skipped values, effects, and entities. A missing dependency after filtering can reject the entity. Malformed binary data is always an error. For a dry run, import into a separate test context with the production registry and owners before applying to the active world.

## Custom codecs

Register `StatisticCodec<T>` for each custom key before freezing. Use a stable, versioned codec ID and validate the encoded payload before creating an object. Keep encoder and decoder behavior compatible during migration. The decoder must handle null when the statistic permits it. The binary format stores opaque codec bytes. Legacy statistic objects have no automatic representation. Migrate them to modern typed or custom definitions before capturing them.

## HERC v1 envelope

HERC starts with ASCII magic, a u16 version, u16 flags, and a bounded entity count. Values use public string keys, type tags, lengths and payloads. All integers and floating-point values are big-endian. Strings use standard UTF-8. Limits include 64 MiB per binary message, 4,096 bytes per text field and 1 MiB per framed payload. Unknown flags, versions, duplicate IDs, malformed UTF-8, and truncated lengths are rejected. [Full binary layout](../docs/phase-8.md)

## Incremental state

```java
ReplicationCursor acknowledged = null;
var first = source.snapshots().delta(uuid, acknowledged);
acknowledged = target.snapshots().apply(owner, acknowledged, first);

// Later, after the source changes.
var next = source.snapshots().delta(uuid, acknowledged);
acknowledged = target.snapshots().apply(owner, acknowledged, next);
```

Track one acknowledged cursor per receiver and owner. Update it only after successful application. Asking with a null cursor requests a full image. Subsequent deltas include the changed values, explicit tombstones, profiles, and modifiers. If the entity detached, a reader with its cursor receives a removal record. Reusing the same UUID in a new attachment changes generation and sends a full image. A cursor for another owner or an incremental update with the wrong base is rejected. Lost synchronization requires a new full image. Run application on the destination's owner thread and keep authoritative changes on the source.

The HERC v1 codec handles full snapshots. Choose a wire representation and transport for delta records in the application. Heracles does not manage packet delivery, ordering, retransmission, encryption, or disk durability. [Snapshot and replication tests](../src/test/java/fr/olympus/heracles/SnapshotTest.java)
