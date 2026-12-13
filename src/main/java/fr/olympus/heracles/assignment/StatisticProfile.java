package fr.olympus.heracles.assignment;

import java.util.*;

/** Values imply membership. Keys without a value inherit the parent or definition default. */
public class StatisticProfile {
    private final String id;
    private final Set<String> parents;
    private final Set<String> keys;
    private final Map<String, ?> values;
    private final int priority;

    public StatisticProfile(String id, Map<String, ?> values) {
        this(id, Set.of(), Set.of(), values, 0);
    }

    public StatisticProfile(String id, Set<String> parents, Set<String> keys, Map<String, ?> values, int priority) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Invalid profile ID");
        this.id = id;
        this.parents = Set.copyOf(parents);
        this.keys = Set.copyOf(keys);
        this.values = Collections.unmodifiableMap(new HashMap<>(values));
        this.priority = priority;
    }

    public final String id() { return id; }
    public final Set<String> parents() { return parents; }
    public final Set<String> keys() { return keys; }
    public final Map<String, ?> values() { return values; }
    public final int priority() { return priority; }
}
