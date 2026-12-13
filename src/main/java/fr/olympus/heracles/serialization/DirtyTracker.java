package fr.olympus.heracles.serialization;

import java.util.*;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** Latest revision per key. Tombstones live as long as the entity generation. */
public final class DirtyTracker {
    private final UUID generation = UUID.randomUUID();
    private final BitSet changed = new BitSet();
    private final BitSet pending = new BitSet();
    private final long[] lastChanged;
    private final Map<String, StatisticValue> values = new HashMap<>();
    private EntityStatisticSnapshot last;
    private long revision;
    private long time;
    private boolean dirty = true;
    private StatisticDelta idle;

    public DirtyTracker(int keys) { lastChanged = new long[keys]; }

    public void invalidate() { dirty = true; }

    /** Fast path for a committed primitive write that affects no other base value. */
    public void invalidate(int index) { pending.set(index); }

    public StatisticDelta idle(ReplicationCursor base) {
        return idle != null && !dirty && pending.isEmpty() && idle.base().equals(base) ? idle : null;
    }

    public StatisticDelta read(ReplicationCursor base, List<String> keys, UUID owner, long now,
                               Supplier<EntityStatisticSnapshot> capture, IntFunction<StatisticValue> primitive) {
        if (base != null && !owner.equals(base.owner())) throw new IllegalArgumentException("Wrong cursor UUID");
        if (dirty || last == null) refresh(keys, now, capture.get());
        else if (!pending.isEmpty()) refreshPrimitives(keys, primitive);
        var cursor = new ReplicationCursor(owner, generation, revision);
        boolean full = base == null || !generation.equals(base.generation()) || base.revision() > revision;
        var modifiers = remaining(now);
        if (full) {
            var image = new EntityStatisticSnapshot(owner, last.profiles(), values, modifiers);
            return new StatisticDelta(base, cursor, true, false, image, Set.of());
        }
        if (cursor.equals(base) && modifiers.isEmpty()) {
            var empty = new EntityStatisticSnapshot(owner, last.profiles(), Map.of(), List.of());
            idle = new StatisticDelta(base, cursor, false, false, empty, Set.of());
            return idle;
        }
        var updates = new LinkedHashMap<String, StatisticValue>();
        var removed = new LinkedHashSet<String>();
        for (int i = changed.nextSetBit(0); i >= 0; i = changed.nextSetBit(i + 1)) {
            if (lastChanged[i] <= base.revision()) continue;
            String id = keys.get(i);
            var value = values.get(id);
            if (value == null) removed.add(id);
            else updates.put(id, value);
        }
        var update = new EntityStatisticSnapshot(owner, last.profiles(), updates, modifiers);
        return new StatisticDelta(base, cursor, false, false, update, removed);
    }

    private void refresh(List<String> keys, long now, EntityStatisticSnapshot current) {
        long next = Math.incrementExact(revision);
        boolean modified = last == null || !last.profiles().equals(current.profiles())
                || !atTime(current.modifiers(), time - now, false).equals(last.modifiers());
        for (int i = 0; i < keys.size(); i++) {
            String id = keys.get(i);
            if (last == null || !Objects.equals(values.get(id), current.values().get(id))) {
                if (last == null && !current.values().containsKey(id)) continue;
                changed.set(i);
                lastChanged[i] = next;
                modified = true;
            }
        }
        if (modified) {
            revision = next;
            idle = null;
        }
        values.clear();
        values.putAll(current.values());
        last = new EntityStatisticSnapshot(current.owner(), current.profiles(), Map.of(), current.modifiers());
        time = now;
        dirty = false;
        pending.clear();
    }

    private void refreshPrimitives(List<String> keys, IntFunction<StatisticValue> primitive) {
        long next = Math.incrementExact(revision);
        boolean modified = false;
        for (int i = pending.nextSetBit(0); i >= 0; i = pending.nextSetBit(i + 1)) {
            var value = primitive.apply(i);
            var old = values.put(keys.get(i), value);
            if (Objects.equals(old, value)) continue;
            changed.set(i);
            lastChanged[i] = next;
            modified = true;
        }
        if (modified) {
            revision = next;
            idle = null;
        }
        pending.clear();
    }

    private List<ModifierSnapshot> remaining(long now) {
        return atTime(last.modifiers(), now - time, true);
    }

    private static List<ModifierSnapshot> atTime(List<ModifierSnapshot> modifiers, long elapsed, boolean dropExpired) {
        if (elapsed == 0 || modifiers.isEmpty()) return modifiers;
        var effects = new ArrayList<ModifierSnapshot>();
        for (var mod : modifiers) {
            if (mod.remainingNanos() == null) effects.add(mod);
            else if (!dropExpired || mod.remainingNanos() > elapsed) {
                effects.add(new ModifierSnapshot(mod.key(), mod.source(), mod.group(), mod.operation(),
                        mod.magnitude(), mod.priority(), mod.policy(), mod.limit(), mod.remainingNanos() - elapsed));
            }
        }
        return effects;
    }
}
