package fr.olympus.heracles.update;

import fr.olympus.heracles.*;
import fr.olympus.heracles.modifier.*;
import java.util.*;

final class ModifierScheduler {
    // The entity handle itself identifies its generation. Sequence also identifies the revision.
    record Expiration(EntityHandle owner, ModifierHandle token, long deadline, long sequence) {}
    private final PriorityQueue<Expiration> queue = new PriorityQueue<>(
            Comparator.comparingLong(Expiration::deadline).thenComparingLong(Expiration::sequence));
    private final Map<EntityHandle, Map<ModifierHandle, Expiration>> live = new IdentityHashMap<>();
    private final int threshold;
    private long sequence;
    private int count;

    ModifierScheduler(UpdatePolicy policy) { threshold = policy.staleThreshold(); }

    void cancel(EntityHandle owner, ModifierHandle token) {
        var entries = live.get(owner);
        if (entries == null || entries.remove(token) == null) return;
        count--;
        if (entries.isEmpty()) live.remove(owner);
        compact();
    }

    void sync(HeraclesContext world, EntityHandle owner, ModifierHandle added) {
        var entries = live.get(owner);
        if (entries != null) {
            var it = entries.values().iterator();
            while (it.hasNext()) {
                var old = it.next();
                var current = world.modifier(owner, old.token);
                if (current == null || current.expiresAt() == null || current.expiresAt() != old.deadline) {
                    it.remove();
                    count--;
                }
            }
            if (entries.isEmpty()) live.remove(owner);
        }
        if (added != null) {
            var effect = world.modifier(owner, added);
            if (effect.expiresAt() != null && (entries == null || !entries.containsKey(added))) {
                var next = new Expiration(owner, added, effect.expiresAt(), ++sequence);
                live.computeIfAbsent(owner, ignored -> new IdentityHashMap<>()).put(added, next);
                queue.add(next);
                count++;
            }
        }
        compact();
    }

    private boolean obsolete(Expiration expiration) {
        var entries = live.get(expiration.owner);
        return entries == null || entries.get(expiration.token) != expiration;
    }

    private void compact() {
        int stale = queue.size() - count;
        if (count == 0) queue.clear();
        else if (stale >= threshold && stale >= count) queue.removeIf(this::obsolete);
    }

    Expiration next() {
        while (!queue.isEmpty() && obsolete(queue.peek())) queue.remove();
        return queue.peek();
    }

    void detach(EntityHandle owner) {
        var entries = live.remove(owner);
        if (entries != null) count -= entries.size();
        compact();
    }

    int size() { return queue.size(); }
    void close() {
        queue.clear();
        live.clear();
        count = 0;
    }
}
