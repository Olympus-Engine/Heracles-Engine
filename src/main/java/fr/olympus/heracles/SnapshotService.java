package fr.olympus.heracles;

import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.serialization.*;
import fr.olympus.heracles.stats.*;
import java.util.*;
import java.util.function.Function;

import static fr.olympus.heracles.HeraclesContext.State.CONFIGURING;
import static fr.olympus.heracles.HeraclesContext.State.READY;

/** Owner-thread persistence and replication using public identifiers. */
public final class SnapshotService {
    private final HeraclesContext world;
    private final Map<String, StatisticCodec<?>> codecs = new HashMap<>();
    private List<String> keyIds;
    private List<StatisticKey<?>> keys;

    SnapshotService(HeraclesContext world) { this.world = world; }

    /** Register a codec against a custom statistic ID before freeze. */
    public void registerCodec(String key, StatisticCodec<?> codec) {
        world.require(CONFIGURING);
        if (key == null || key.isBlank() || codec.id() == null || codec.id().isBlank())
            throw new IllegalArgumentException("Invalid codec registration");
        if (codecs.putIfAbsent(key, codec) != null) throw new IllegalArgumentException("Duplicate codec for " + key);
    }

    void validateCodecs(StatisticRegistry registry) {
        for (String id : codecs.keySet()) {
            var key = registry.key(id);
            if (!(key.definition() instanceof CustomStatistic<?>) || world.legacyKey(key))
                throw new IllegalArgumentException("Expected modern custom statistic " + id);
        }
    }

    void clear() {
        codecs.clear();
        keyIds = null;
        keys = null;
    }

    public StatisticSnapshot capture() {
        var images = new ArrayList<EntityStatisticSnapshot>();
        for (var handle : world.snapshotHandles()) images.add(capture(handle));
        images.sort(Comparator.comparing(EntityStatisticSnapshot::owner));
        return new StatisticSnapshot(images);
    }

    public EntityStatisticSnapshot capture(EntityHandle handle) {
        world.checkSnapshotHandle(handle);
        var values = new LinkedHashMap<String, StatisticValue>();
        var keys = world.registry().keys();
        for (int i = handle.present.nextSetBit(0); i >= 0; i = handle.present.nextSetBit(i + 1)) {
            var key = keys.get(i);
            values.put(key.id(), captureValue(handle, key));
        }
        var modifiers = new ArrayList<ModifierSnapshot>();
        if (handle.modifiers != null) {
            for (var mod : handle.modifiers.inApplicationOrder().values()) {
                Long remaining = mod.expiresAt() == null ? null : mod.expiresAt() - world.timeNanos();
                modifiers.add(new ModifierSnapshot(mod.key().id(), mod.source().id(), mod.group(), mod.operation(),
                        mod.magnitude(), mod.priority(), mod.policy(), mod.limit(), remaining));
            }
        }
        return new EntityStatisticSnapshot(handle.uuid(), handle.profiles(), values, modifiers);
    }

    private StatisticValue captureValue(EntityHandle handle, StatisticKey<?> key) {
        int slot = key.slot();
        var kind = kind(key);
        Object value = switch (kind) {
            case DOUBLE, RESOURCE, TEMPORAL -> handle.doubles[slot];
            case LONG, COUNTER -> handle.longs[slot];
            case BOOLEAN -> handle.booleans.get(slot);
            case DERIVED -> null;
            case CUSTOM -> encodeCustom(handle, key);
        };
        return new StatisticValue(kind, value);
    }

    private <T> StatisticValue.Custom encodeCustom(EntityHandle handle, StatisticKey<T> key) {
        var codec = this.<T>codec(key);
        byte[] bytes = codec.encode(world.get(handle, key));
        if (bytes.length > BinaryStatisticCodec.MAX_CUSTOM_BYTES) throw new IllegalArgumentException("Custom payload too large");
        return new StatisticValue.Custom(codec.id(), Base64.getEncoder().encodeToString(bytes));
    }

    @SuppressWarnings("unchecked")
    private <T> StatisticCodec<T> codec(StatisticKey<T> key) {
        var codec = codecs.get(key.id());
        if (codec == null) throw new IllegalArgumentException("Missing codec for " + key.id());
        return (StatisticCodec<T>) codec;
    }

    private StatisticValue.Kind kind(StatisticKey<?> key) {
        if (world.legacyKey(key)) throw new IllegalArgumentException("Legacy statistic cannot be serialized " + key.id());
        return switch (key.definition()) {
            case ResourceStatistic ignored -> StatisticValue.Kind.RESOURCE;
            case TemporalStatistic ignored -> StatisticValue.Kind.TEMPORAL;
            case DerivedStatistic ignored -> StatisticValue.Kind.DERIVED;
            case CounterStatistic ignored -> StatisticValue.Kind.COUNTER;
            case DoubleStatistic ignored -> StatisticValue.Kind.DOUBLE;
            case LongStatistic ignored -> StatisticValue.Kind.LONG;
            case BooleanStatistic ignored -> StatisticValue.Kind.BOOLEAN;
            case CustomStatistic<?> ignored -> StatisticValue.Kind.CUSTOM;
        };
    }

    public EntityHandle restore(Statable owner, EntityStatisticSnapshot image) {
        return restore(owner, image, ImportMode.STRICT, new ArrayList<>());
    }

    public ImportReport restore(StatisticSnapshot snapshot, Function<UUID, ? extends Statable> owners) {
        return restore(snapshot, owners, ImportMode.STRICT);
    }

    /** Each entity commits independently. Strict mode stops at the first rejection. */
    public ImportReport restore(StatisticSnapshot snapshot, Function<UUID, ? extends Statable> owners, ImportMode mode) {
        world.require(READY);
        Objects.requireNonNull(mode);
        var published = new ArrayList<UUID>();
        var ignored = new ArrayList<ImportReport.Issue>();
        for (var image : snapshot.entities()) {
            try {
                restore(Objects.requireNonNull(owners.apply(image.owner())), image, mode, ignored);
                published.add(image.owner());
            } catch (RuntimeException error) {
                reject(image.owner(), "entity", error, mode, ignored);
            }
        }
        return new ImportReport(published, ignored);
    }

    private EntityHandle restore(Statable owner, EntityStatisticSnapshot image, ImportMode mode,
                                 List<ImportReport.Issue> ignored) {
        var registry = world.registry();
        var values = new LinkedHashMap<StatisticKey<?>, Object>();
        new TreeMap<>(image.values()).forEach((id, entry) -> {
            try {
                var key = registry.key(id);
                if (kind(key) != entry.kind()) throw new IllegalArgumentException("Incompatible statistic type");
                values.put(key, decodeValue(key, entry));
            } catch (RuntimeException error) {
                reject(image.owner(), id, error, mode, ignored);
            }
        });
        var modifiers = new ArrayList<StatisticModifier>();
        record Group(StatisticKey<?> key, String name) {}
        var groups = new HashMap<Group, ModifierSnapshot>();
        for (var mod : image.modifiers()) {
            try {
                var key = registry.key(mod.key());
                if (!values.containsKey(key)) throw new IllegalArgumentException("Modifier without statistic");
                Long due = mod.remainingNanos() == null ? null : Math.addExact(world.timeNanos(), mod.remainingNanos());
                var effect = new StatisticModifier(key, new ModifierSource(mod.source()), mod.group(), mod.operation(),
                        mod.magnitude(), mod.priority(), mod.policy(), mod.limit(), due);
                var group = new Group(key, mod.group());
                var first = groups.get(group);
                if (first != null && (mod.policy() != first.policy()
                        || (mod.policy() != ModifierStackPolicy.STACK && mod.policy() != ModifierStackPolicy.LIMITED_STACK)))
                    throw new IllegalArgumentException("Duplicate modifier stack");
                groups.putIfAbsent(group, mod);
                modifiers.add(effect);
            } catch (RuntimeException error) {
                reject(image.owner(), "modifier " + mod.key(), error, mode, ignored);
            }
        }
        return world.restoreSnapshot(owner, image.owner(), image.profiles(), values, modifiers,
                error -> reject(image.owner(), error.getMessage(), (RuntimeException) error.getCause(), mode, ignored),
                error -> reject(image.owner(), "modifier " + error.getMessage(), (RuntimeException) error.getCause(), mode, ignored));
    }

    private Object decodeValue(StatisticKey<?> key, StatisticValue entry) {
        if (!(entry.value() instanceof StatisticValue.Custom custom)) return entry.value();
        var codec = codec(key);
        if (!codec.id().equals(custom.codec())) throw new IllegalArgumentException("Incompatible codec for " + key.id());
        byte[] bytes = Base64.getDecoder().decode(custom.payload());
        if (bytes.length > BinaryStatisticCodec.MAX_CUSTOM_BYTES) throw new IllegalArgumentException("Custom payload too large");
        return key.type().cast(codec.decode(bytes));
    }

    private static void reject(UUID owner, String entry, RuntimeException error, ImportMode mode,
                               List<ImportReport.Issue> ignored) {
        if (mode == ImportMode.STRICT) throw new IllegalArgumentException("Rejected " + owner + " / " + entry, error);
        ignored.add(new ImportReport.Issue(owner, entry, error.toString()));
    }

    /** The caller acknowledges a successfully applied delta by retaining its cursor. */
    public StatisticDelta delta(UUID owner, ReplicationCursor acknowledged) {
        var handle = world.handle(owner);
        if (handle == null) {
            if (acknowledged == null || !owner.equals(acknowledged.owner()))
                throw new IllegalArgumentException("Detached UUID requires its prior cursor");
            var gone = new EntityStatisticSnapshot(owner, Set.of(), Map.of(), List.of());
            return new StatisticDelta(acknowledged, acknowledged, false, true, gone, Set.of());
        }
        if (keyIds == null) {
            keys = world.registry().keys();
            keyIds = keys.stream().map(StatisticKey::id).toList();
        }
        if (handle.replication == null) handle.replication = new DirtyTracker(keyIds.size());
        var idle = handle.replication.idle(acknowledged);
        if (idle != null) return idle;
        return handle.replication.read(acknowledged, keyIds, owner, world.timeNanos(), () -> capture(handle),
                index -> captureValue(handle, keys.get(index)));
    }

    /** Ordered application. Discarding an acknowledged cursor requests a fresh image from the sender. */
    public ReplicationCursor apply(Statable owner, ReplicationCursor acknowledged, StatisticDelta delta) {
        if (!Objects.equals(acknowledged, delta.base()) || !owner.uuid().equals(delta.cursor().owner()))
            throw new IllegalArgumentException("Unexpected delta base or UUID");
        if (acknowledged != null && acknowledged.generation().equals(delta.cursor().generation())
                && delta.cursor().revision() < acknowledged.revision())
            throw new IllegalArgumentException("Older delta revision");
        var current = world.handle(owner.uuid());
        if (current != null && current.owner != owner) throw new IllegalStateException("UUID already attached");
        if (delta.detached()) {
            world.detach(owner.uuid());
        } else if (delta.full()) {
            restore(owner, delta.changes());
        } else {
            if (current == null) throw new IllegalStateException("Full snapshot required for detached owner");
            if (delta.cursor().equals(acknowledged)) return acknowledged;
            var merged = new LinkedHashMap<>(capture(current).values());
            delta.removed().forEach(merged::remove);
            merged.putAll(delta.changes().values());
            restore(owner, new EntityStatisticSnapshot(owner.uuid(), delta.changes().profiles(), merged,
                    delta.changes().modifiers()));
        }
        return delta.cursor();
    }
}
