package fr.olympus.heracles.serialization;

import java.util.*;
import java.util.function.Supplier;

/** Latest revision per key. Tombstones live as long as the entity generation. */
public final class DirtyTracker {
    private final UUID generation = UUID.randomUUID();
    private final BitSet changed = new BitSet();
    private final long[] lastChanged;
    private EntityStatisticSnapshot last;
    private long revision;
    private long time;
    private boolean dirty = true;

    public DirtyTracker(int keys) { lastChanged = new long[keys]; }

    public void invalidate() { dirty = true; }

    public StatisticDelta read(ReplicationCursor base, List<String> keys, UUID owner, long now,
                               Supplier<EntityStatisticSnapshot> capture) {
        if (base != null && !owner.equals(base.owner())) throw new IllegalArgumentException("Wrong cursor UUID");
        if (dirty || last == null) refresh(keys, now, capture.get());
        var cursor = new ReplicationCursor(owner, generation, revision);
        boolean full = base == null || !generation.equals(base.generation()) || base.revision() > revision;
        var adjusted = new EntityStatisticSnapshot(owner, last.profiles(), last.values(), remaining(now));
        if (full) return new StatisticDelta(base, cursor, true, false, adjusted, Set.of());
        var values = new LinkedHashMap<String, StatisticValue>();
        var removed = new LinkedHashSet<String>();
        for (int i = changed.nextSetBit(0); i >= 0; i = changed.nextSetBit(i + 1)) {
            if (lastChanged[i] <= base.revision()) continue;
            String id = keys.get(i);
            var value = last.values().get(id);
            if (value == null) removed.add(id);
            else values.put(id, value);
        }
        var update = new EntityStatisticSnapshot(owner, last.profiles(), values, adjusted.modifiers());
        return new StatisticDelta(base, cursor, false, false, update, removed);
    }

    private void refresh(List<String> keys, long now, EntityStatisticSnapshot current) {
        long next = Math.incrementExact(revision);
        boolean modified = last == null || !last.profiles().equals(current.profiles())
                || !atTime(current.modifiers(), time - now, false).equals(last.modifiers());
        for (int i = 0; i < keys.size(); i++) {
            String id = keys.get(i);
            if (last == null || !Objects.equals(last.values().get(id), current.values().get(id))) {
                if (last == null && !current.values().containsKey(id)) continue;
                changed.set(i);
                lastChanged[i] = next;
                modified = true;
            }
        }
        if (modified) revision = next;
        last = current;
        time = now;
        dirty = false;
    }

    private List<ModifierSnapshot> remaining(long now) {
        return atTime(last.modifiers(), now - time, true);
    }

    private static List<ModifierSnapshot> atTime(List<ModifierSnapshot> modifiers, long elapsed, boolean dropExpired) {
        if (elapsed == 0) return modifiers;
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
