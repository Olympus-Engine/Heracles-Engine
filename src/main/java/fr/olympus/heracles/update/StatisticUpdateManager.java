package fr.olympus.heracles.update;

import fr.olympus.heracles.*;
import fr.olympus.heracles.modifier.ModifierHandle;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import java.util.*;
import java.util.function.BiConsumer;

/** No wall clock. Each segment samples the active rates before writing its results. */
public final class StatisticUpdateManager {
    private record Rule(DoubleKey key, DoubleKey rateKey, double rate, boolean resource) {}

    private static final class Task {
        final EntityHandle entity;
        final DoubleKey key;
        int index;
        double rate;
        double next;

        Task(EntityHandle entity, DoubleKey key, int index) {
            this.entity = entity;
            this.key = key;
            this.index = index;
        }
    }

    private final HeraclesContext world;
    private final ModifierScheduler deadlines;
    private final Rule[] rules;
    private final List<Task> active = new ArrayList<>();
    private final Map<EntityHandle, Map<DoubleKey, Task>> tasks = new IdentityHashMap<>();
    private Task[] segment = new Task[0];
    private long now;
    private boolean updating;

    public StatisticUpdateManager(HeraclesContext world, StatisticRegistry registry,
                                  Collection<StatisticDefinition<?>> definitions, UpdatePolicy policy) {
        this.world = world;
        deadlines = new ModifierScheduler(policy);
        var compiled = new ArrayList<Rule>();
        for (var definition : definitions) {
            if (definition instanceof TemporalStatistic t && t.ratePerSecond() != 0)
                compiled.add(new Rule(registry.doubleKey(t.id()), null, t.ratePerSecond(), false));
            if (definition instanceof ResourceStatistic r && (r.regenerationPerSecond() > 0 || r.regenerationId() != null))
                compiled.add(new Rule(registry.doubleKey(r.id()),
                        r.regenerationId() == null ? null : registry.doubleKey(r.regenerationId()),
                        r.regenerationPerSecond(), true));
        }
        compiled.sort(Comparator.comparingInt(rule -> rule.key.index()));
        rules = compiled.toArray(Rule[]::new);
    }

    public long now() { return now; }
    public int activeCount() { return active.size(); }
    public int queuedCount() { return deadlines.size(); }

    public void cancel(EntityHandle entity, ModifierHandle token) {
        if (deadlines.size() != 0) deadlines.cancel(entity, token);
    }

    public void effects(EntityHandle entity, ModifierHandle added) {
        if (added != null || deadlines.size() > 0) deadlines.sync(world, entity, added);
    }

    public void sync(EntityHandle entity) {
        if (rules.length == 0) return;
        var owned = tasks.get(entity);
        for (var rule : rules) {
            var key = rule.key;
            double rate = 0;
            if (world.has(entity, key)) {
                rate = rule.rateKey == null ? rule.rate : world.getDouble(entity, rule.rateKey);
                double value = world.getBaseDouble(entity, key);
                double max = rule.resource ? world.capacity(entity, key) : key.maximum();
                if (rate > 0 && value >= max || rate < 0 && (rule.resource || value <= key.minimum())) rate = 0;
            }
            var task = owned == null ? null : owned.get(key);
            if (rate != 0) {
                if (task == null) {
                    if (owned == null) {
                        owned = new IdentityHashMap<>();
                        tasks.put(entity, owned);
                    }
                    task = new Task(entity, key, active.size());
                    owned.put(key, task);
                    active.add(task);
                }
                task.rate = rate;
            } else if (task != null) {
                remove(task);
                owned.remove(key);
            }
        }
        if (owned != null && owned.isEmpty()) tasks.remove(entity);
    }

    private void remove(Task task) {
        var last = active.removeLast();
        if (last != task) {
            last.index = task.index;
            active.set(last.index, last);
        }
    }

    public void detach(EntityHandle entity) {
        var owned = tasks.remove(entity);
        if (owned != null) owned.values().forEach(this::remove);
        deadlines.detach(entity);
    }

    private void advance(long end) {
        if (end == now) return;
        double seconds = (end - now) / 1_000_000_000.0;
        int size = active.size();
        if (segment.length < size) segment = new Task[Math.max(size, segment.length * 2)];
        try {
            for (int i = 0; i < size; i++) {
                var task = segment[i] = active.get(i);
                double value = Math.fma(task.rate, seconds, world.getBaseDouble(task.entity, task.key));
                task.next = task.key.clamp(value);
                if (!Double.isFinite(task.next)) throw new ArithmeticException("Temporal overflow");
            }
            now = end;
            for (int i = 0; i < size; i++) {
                var task = segment[i];
                world.setBaseDouble(task.entity, task.key, task.next);
            }
        } finally {
            Arrays.fill(segment, 0, size, null);
        }
    }

    public void update(long delta, BiConsumer<EntityHandle, ModifierHandle> expire) {
        if (delta < 0) throw new IllegalArgumentException("Negative simulation delta");
        long end = Math.addExact(now, delta);
        if (updating) throw new IllegalStateException("Recursive update");
        updating = true;
        try {
            for (var next = deadlines.next(); next != null && next.deadline() <= end; next = deadlines.next()) {
                advance(next.deadline());
                expire.accept(next.owner(), next.token());
            }
            advance(end);
        } finally {
            updating = false;
        }
    }

    public void close() {
        active.clear();
        tasks.clear();
        deadlines.close();
        segment = new Task[0];
    }
}
