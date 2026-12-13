package fr.olympus.heracles.calculation;

import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import java.util.*;

/** Frozen graph. Scratch space belongs to its single-threaded world. */
public final class DependencyGraph {
    private final StatisticKey<?>[] keys;
    private final List<Map<String, StatisticKey<?>>> inputs = new ArrayList<>();
    private final int[][] outputs;
    private final List<DoubleKey> resources;
    private final int[] resourceSlots;
    private final BitSet affectsCapacity = new BitSet();
    private final BitSet seen = new BitSet();
    private final int[] queue;

    public DependencyGraph(StatisticRegistry registry, Collection<StatisticDefinition<?>> definitions) {
        int size = definitions.size();
        keys = new StatisticKey<?>[size];
        for (var definition : definitions) {
            var key = registry.key(definition.id());
            keys[key.index()] = key;
        }
        queue = new int[size];
        resourceSlots = new int[size];
        var edges = new ArrayList<List<Integer>>();
        for (int i = 0; i < size; i++) edges.add(new ArrayList<>());
        for (var key : keys) {
            var dependencies = new TreeMap<String, StatisticKey<?>>();
            if (key.definition() instanceof DerivedStatistic d) {
                for (String id : d.inputs()) {
                    var input = registry.key(id);
                    if (input.definition() instanceof CustomStatistic<?>)
                        throw new IllegalArgumentException("Expected primitive input: " + id);
                    dependencies.put(id, input);
                }
            } else if (key.definition() instanceof ResourceStatistic r) {
                if (r.capacityId() != null) dependencies.put(r.capacityId(), registry.doubleKey(r.capacityId()));
                if (r.regenerationId() != null) dependencies.put(r.regenerationId(), registry.doubleKey(r.regenerationId()));
            }
            inputs.add(Collections.unmodifiableMap(dependencies));
            for (var input : dependencies.values()) edges.get(input.index()).add(key.index());
        }
        outputs = new int[size][];
        for (int i = 0; i < size; i++) outputs[i] = edges.get(i).stream().mapToInt(Integer::intValue).toArray();
        var ordered = new ArrayList<DoubleKey>();
        var done = new BitSet();
        var path = new LinkedHashSet<String>();
        for (var key : keys) visit(key, done, path, ordered);
        resources = List.copyOf(ordered);
    }

    private void visit(StatisticKey<?> key, BitSet done, Set<String> path, List<DoubleKey> ordered) {
        int i = key.index();
        if (done.get(i)) return;
        if (!path.add(key.id()))
            throw new IllegalArgumentException("Dependency cycle: " + String.join(" -> ", path) + " -> " + key.id());
        for (var input : inputs.get(i).values()) visit(input, done, path, ordered);
        path.remove(key.id());
        done.set(i);
        if (key.definition() instanceof ResourceStatistic) {
            resourceSlots[i] = ordered.size();
            ordered.add((DoubleKey) key);
            markAncestors(i);
        }
    }

    private void markAncestors(int index) {
        for (var key : inputs.get(index).values()) {
            if (!affectsCapacity.get(key.index())) {
                affectsCapacity.set(key.index());
                markAncestors(key.index());
            }
        }
    }

    public boolean affectsCapacity(int index) { return affectsCapacity.get(index); }
    public List<DoubleKey> resources() { return resources; }
    public int resourceSlot(DoubleKey key) { return resourceSlots[key.index()]; }

    public StatisticKey<?> input(int index, String id) {
        var input = inputs.get(index).get(id);
        if (input == null) throw new IllegalArgumentException("Undeclared input " + id + " for " + keys[index].id());
        return input;
    }

    public void validateInputs(int index, BitSet present) {
        for (var key : inputs.get(index).values()) {
            if (!present.get(key.index()))
                throw new IllegalStateException(keys[index].id() + " requires " + key.id());
        }
    }

    public void validateRemoval(int index, BitSet present) {
        for (int output : outputs[index]) {
            if (present.get(output))
                throw new IllegalStateException(keys[output].id() + " requires " + keys[index].id());
        }
    }

    public void invalidate(int index, BitSet present, CalculationCache cache) {
        if (outputs[index].length == 0) return;
        seen.clear();
        queue[0] = index;
        int tail = 1;
        for (int head = 0; head < tail; head++) {
            for (int next : outputs[queue[head]]) {
                if (present.get(next) && !seen.get(next)) {
                    seen.set(next);
                    cache.invalidate(next);
                    queue[tail++] = next;
                }
            }
        }
    }
}
