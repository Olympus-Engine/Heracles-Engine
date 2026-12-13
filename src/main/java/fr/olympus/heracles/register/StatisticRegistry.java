package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.*;
import java.util.*;

public final class StatisticRegistry {
    private final Map<String, StatisticKey<?>> keys = new HashMap<>();
    private final StatisticKey<?>[] ordered;
    private int doubles, longs, booleans, objects;

    public StatisticRegistry(Collection<StatisticDefinition<?>> definitions) {
        ordered = new StatisticKey<?>[definitions.size()];
        var sorted = new ArrayList<>(definitions);
        sorted.sort(Comparator.comparing(StatisticDefinition::id));
        for (var definition : sorted) {
            int index = keys.size();
            StatisticKey<?> key = switch (definition) {
                case DoubleStatistic d -> new DoubleKey(d, index, doubles++);
                case LongStatistic d -> new LongKey(d, index, longs++);
                case BooleanStatistic d -> new BooleanKey(d, index, booleans++);
                case CustomStatistic<?> d -> new StatisticKey<>(d, index, objects++);
            };
            switch (key) {
                case DoubleKey k -> {
                    if (!(definition instanceof DerivedStatistic)) k.validate(k.definition().initial());
                }
                case LongKey k -> k.validate(k.definition().initial());
                case BooleanKey k -> k.validate(k.definition().initial());
                default -> validateInitial((CustomStatistic<?>) definition);
            }
            if (keys.put(key.id(), key) != null) throw new IllegalStateException("Duplicate " + key.id());
            ordered[index] = key;
        }
    }

    private static <T> void validateInitial(CustomStatistic<T> definition) {
        definition.validate(definition.initial());
    }

    public int doubles() { return doubles; }
    public int longs() { return longs; }
    public int booleans() { return booleans; }
    public int objects() { return objects; }
    public List<StatisticKey<?>> keys() { return List.of(ordered); }

    public void check(StatisticKey<?> key) {
        if (key.index() < 0 || key.index() >= ordered.length || ordered[key.index()] != key)
            throw new IllegalArgumentException("Foreign statistic key: " + key.id());
    }

    public StatisticKey<?> key(String id) {
        var key = keys.get(id);
        if (key == null) throw new IllegalArgumentException("Unknown statistic: " + id);
        return key;
    }

    public StatisticKey<?> key(Class<? extends StatisticDefinition<?>> definition) {
        StatisticKey<?> result = null;
        for (var key : ordered) {
            if (key.definition().getClass() == definition) {
                if (result != null) throw new IllegalArgumentException("Ambiguous definition: " + definition);
                result = key;
            }
        }
        if (result == null) throw new IllegalArgumentException("Unknown definition: " + definition);
        return result;
    }

    @SuppressWarnings("unchecked")
    public <T> StatisticKey<T> key(String id, Class<T> type) {
        var key = key(id);
        if (key.type() != type) throw new IllegalArgumentException("Wrong type for " + id);
        return (StatisticKey<T>) key;
    }

    public DoubleKey doubleKey(String id) {
        if (key(id) instanceof DoubleKey key) return key;
        throw new IllegalArgumentException("Expected Double: " + id);
    }

    public LongKey longKey(String id) {
        if (key(id) instanceof LongKey key) return key;
        throw new IllegalArgumentException("Expected Long: " + id);
    }

    public BooleanKey booleanKey(String id) {
        if (key(id) instanceof BooleanKey key) return key;
        throw new IllegalArgumentException("Expected Boolean: " + id);
    }
}
