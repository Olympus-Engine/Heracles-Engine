package fr.olympus.heracles;

import fr.olympus.heracles.calculation.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import java.util.*;

/** Coordinates lazy formulas and immediate capacity reconciliation for one context. */
final class WorldCalculations {
    private final DependencyGraph graph;
    private final Inputs[] views;
    private Inputs active;
    private int callbacks;

    WorldCalculations(StatisticRegistry registry, Collection<StatisticDefinition<?>> definitions) {
        graph = new DependencyGraph(registry, definitions);
        views = new Inputs[registry.doubles()];
        for (var definition : definitions) {
            if (definition instanceof DerivedStatistic d) {
                var key = registry.doubleKey(d.id());
                views[key.slot()] = new Inputs(key.index());
            }
        }
    }

    void checkAccess() {
        if (callbacks != 0) throw new IllegalStateException("Use only declared inputs during calculation");
    }

    private CalculationCache cache(EntityHandle h) {
        if (h.calculations == null) h.calculations = new CalculationCache(graph.resources().size());
        return h.calculations;
    }

    void addDerived(EntityHandle h, DoubleKey key) {
        if (!h.staging) graph.validateInputs(key.index(), h.present);
        cache(h).invalidate(key.index());
        h.present.set(key.index());
    }

    void removing(EntityHandle h, StatisticKey<?> key) {
        if (!h.staging) graph.validateRemoval(key.index(), h.present);
        if (h.calculations != null) h.calculations.forget(key.index());
    }

    void finishPlan(EntityHandle h) {
        validatePlan(h);
        reconcile(h);
        h.staging = false;
    }

    void validatePlan(EntityHandle h) {
        if (h.calculations != null) {
            for (int i = h.present.nextSetBit(0); i >= 0; i = h.present.nextSetBit(i + 1))
                graph.validateInputs(i, h.present);
        }
    }

    EntityHandle stage(EntityHandle h) {
        var copy = new EntityHandle(h.context, h.uuid(), h.owner);
        copy.stageFrom(h);
        return copy;
    }

    EntityHandle before(EntityHandle h, StatisticKey<?> key) {
        if (!h.staging && h.calculations != null && graph.affectsCapacity(key.index())) return stage(h);
        return h;
    }

    void changed(EntityHandle h, StatisticKey<?> key) {
        if (h.calculations != null) graph.invalidate(key.index(), h.present, h.calculations);
    }

    void commit(EntityHandle original, EntityHandle edited) {
        if (original == edited) return;
        reconcile(edited);
        original.commitFrom(edited);
    }

    double base(EntityHandle h, DoubleKey key) {
        if (key.definition() instanceof DerivedStatistic d && !h.calculations.valid(key.index())) {
            // The acyclic graph cannot re-enter this node during a nested evaluation.
            var inputs = views[key.slot()];
            var parent = active;
            active = inputs;
            inputs.handle = h;
            double result;
            callbacks++;
            try {
                result = d.calculator().calculate(inputs);
            } finally {
                inputs.handle = null;
                active = parent;
                callbacks--;
            }
            if (!Double.isFinite(result)) throw new IllegalArgumentException("Invalid formula result: " + key.id());
            key.validate(result);
            if (h.modifiers != null) h.modifiers.update(key, result);
            h.doubles[key.slot()] = result;
            h.calculations.markValid(key.index());
        }
        return h.doubles[key.slot()];
    }

    private double effective(EntityHandle h, DoubleKey key) {
        double base = base(h, key);
        return h.modifiers == null ? key.clamp(base) : h.modifiers.read(key, base);
    }

    private final class Inputs implements CalculationContext {
        private EntityHandle handle;
        private final int index;

        Inputs(int index) {
            this.index = index;
        }

        private <K> K input(String id, Class<K> type) {
            if (active != this) throw new IllegalStateException("Inactive calculation context");
            var key = graph.input(index, id);
            if (!type.isInstance(key)) throw new IllegalArgumentException("Wrong input type: " + id);
            return type.cast(key);
        }

        public double getDouble(String id) { return effective(handle, input(id, DoubleKey.class)); }
        public double getBaseDouble(String id) { return base(handle, input(id, DoubleKey.class)); }
        public long getBaseLong(String id) {
            var key = input(id, LongKey.class);
            return handle.longs[key.slot()];
        }
        public long getLong(String id) {
            var key = input(id, LongKey.class);
            long value = handle.longs[key.slot()];
            return handle.modifiers == null ? key.clamp(value) : handle.modifiers.read(key, value);
        }
        public boolean getBoolean(String id) {
            var key = input(id, BooleanKey.class);
            return handle.booleans.get(key.slot());
        }
    }

    double capacity(EntityHandle h, DoubleKey key) {
        return h.calculations.capacity(graph.resourceSlot(key));
    }

    void initializeResource(EntityHandle h, DoubleKey key, double value) {
        cache(h).forget(key.index());
        h.doubles[key.slot()] = value;
        h.present.set(key.index());
    }

    private void reconcile(EntityHandle h) {
        if (h.calculations == null) return;
        for (var key : graph.resources()) {
            int index = key.index();
            var cache = h.calculations;
            if (!h.present.get(index) || cache.valid(index)) continue;
            var resource = (ResourceStatistic) key.definition();
            if (resource.regenerationId() != null)
                effective(h, (DoubleKey) graph.input(index, resource.regenerationId()));
            double min = key.minimum();
            double max = resource.capacityId() == null ? key.maximum()
                    : effective(h, (DoubleKey) graph.input(index, resource.capacityId()));
            if (!Double.isFinite(max) || max < min)
                throw new IllegalArgumentException("Invalid capacity for " + key.id());
            double current = h.doubles[key.slot()];
            if (cache.initialized(index) && capacity(h, key) != max) {
                callbacks++;
                try {
                    current = resource.policy().adjust(current, min, capacity(h, key), max);
                } finally {
                    callbacks--;
                }
            }
            if (!Double.isFinite(current)) throw new IllegalArgumentException("Invalid resource: " + key.id());
            current = Math.clamp(current, min, max);
            key.validate(current);
            h.doubles[key.slot()] = current;
            cache.capacity(index, graph.resourceSlot(key), max);
        }
    }
}
