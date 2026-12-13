package fr.olympus.heracles.assignment;

import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.CustomStatistic;
import java.util.*;

/** Frozen profiles retain the source of each value for diamond inheritance and priority checks. */
public final class ProfileRegistry {
    private record Value(String source, int priority, Object value) {}
    private record Flat(Set<String> active, Map<StatisticKey<?>, Value> entries) {}
    private final Map<String, Flat> compiled = new HashMap<>();
    private final StatisticRegistry registry;
    private final Set<String> legacy;

    ProfileRegistry(StatisticRegistry registry, Map<String, StatisticProfile> profiles, Set<String> legacy) {
        this.registry = registry;
        this.legacy = Set.copyOf(legacy);
        for (String id : profiles.keySet()) compile(id, profiles, new LinkedHashSet<>());
    }

    private Flat compile(String id, Map<String, StatisticProfile> profiles, Set<String> path) {
        if (compiled.containsKey(id)) return compiled.get(id);
        var profile = profiles.get(id);
        if (profile == null) throw new IllegalArgumentException("Unknown parent: " + id);
        if (!path.add(id)) throw new IllegalArgumentException("Profile cycle: " + path + " -> " + id);
        for (String parent : profile.parents()) compile(parent, profiles, path);
        path.remove(id);

        var active = new HashSet<String>();
        var entries = merge(profile.parents(), active, profile.values().keySet());
        active.add(id);
        for (var key : profile.keys()) entries.putIfAbsent(registry.key(key), null);
        profile.values().forEach((name, value) -> {
            var key = registry.key(name);
            entries.put(key, new Value(id, profile.priority(), checked(key, value)));
        });
        var result = new Flat(Set.copyOf(active), Collections.unmodifiableMap(entries));
        compiled.put(id, result);
        return result;
    }

    void require(String id) {
        if (!compiled.containsKey(id)) throw new IllegalArgumentException("Unknown profile: " + id);
    }

    private Map<StatisticKey<?>, Value> merge(Set<String> ids, Set<String> active, Set<String> overridden) {
        var candidates = new HashMap<StatisticKey<?>, List<Value>>();
        for (var id : ids) {
            require(id);
            var profile = compiled.get(id);
            active.addAll(profile.active);
            profile.entries.forEach((key, value) -> {
                if (overridden.contains(key.id())) return;
                var list = candidates.computeIfAbsent(key, ignored -> new ArrayList<>());
                if (value != null) list.add(value);
            });
        }
        var entries = new HashMap<StatisticKey<?>, Value>();
        candidates.forEach((key, values) -> entries.put(key, choose(key, values)));
        return entries;
    }

    private Value choose(StatisticKey<?> key, List<Value> values) {
        // Drop ancestors before comparing independent branches. Detect ties only at the winning priority.
        var ancestors = new HashSet<String>();
        for (var value : values) {
            for (var id : compiled.get(value.source).active) {
                if (!id.equals(value.source)) ancestors.add(id);
            }
        }
        Value winner = null;
        boolean conflict = false;
        for (var value : values) {
            if (ancestors.contains(value.source)) continue;
            if (winner == null || value.priority > winner.priority) {
                winner = value;
                conflict = false;
            } else if (value.priority == winner.priority && !Objects.deepEquals(value.value, winner.value)) {
                conflict = true;
            }
        }
        if (conflict) throw new IllegalArgumentException("Conflicting profile values for " + key.id());
        return winner;
    }

    Set<String> resolve(Set<String> ids, Map<StatisticKey<?>, Object> plan) {
        var active = new HashSet<String>();
        var entries = ids.size() == 1 ? single(ids.iterator().next(), active) : merge(ids, active, Set.of());
        entries.forEach((key, value) -> plan.put(key, value == null ? AssignmentResolver.DEFAULT : value.value));
        return active;
    }

    private Map<StatisticKey<?>, Value> single(String id, Set<String> active) {
        require(id);
        var flat = compiled.get(id);
        active.addAll(flat.active);
        return flat.entries;
    }

    <T> Object checked(StatisticKey<T> key, Object value) {
        if (key.definition() instanceof fr.olympus.heracles.stats.DerivedStatistic)
            throw new IllegalArgumentException("Cannot initialize derived statistic: " + key.id());
        if (legacy.contains(key.id()) || (value == null && !(key.definition() instanceof CustomStatistic<?>))
                || (value != null && !key.type().isInstance(value)))
            throw new IllegalArgumentException("Invalid initial value for " + key.id());
        if (key instanceof DoubleKey k) k.validate((Double) value);
        else if (key instanceof LongKey k) k.validate((Long) value);
        else if (key instanceof BooleanKey k) k.validate((Boolean) value);
        else {
            var definition = (CustomStatistic<T>) key.definition();
            T copy = definition.copy(key.type().cast(value));
            definition.validate(copy);
            return copy;
        }
        return value;
    }
}
