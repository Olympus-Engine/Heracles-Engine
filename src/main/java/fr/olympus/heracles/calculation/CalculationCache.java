package fr.olympus.heracles.calculation;

import java.util.*;

/** Values use the entity's existing primitive slots. Capacities track the last committed range. */
public final class CalculationCache {
    private final BitSet valid = new BitSet();
    private final BitSet initialized = new BitSet();
    private final double[] capacities;

    public CalculationCache(int resources) { capacities = new double[resources]; }

    public CalculationCache copy() {
        var copy = new CalculationCache(capacities.length);
        copy.valid.or(valid);
        copy.initialized.or(initialized);
        System.arraycopy(capacities, 0, copy.capacities, 0, capacities.length);
        return copy;
    }

    public boolean valid(int index) { return valid.get(index); }
    public void markValid(int index) { valid.set(index); }
    public void invalidate(int index) { valid.clear(index); }
    public void forget(int index) {
        valid.clear(index);
        initialized.clear(index);
    }
    public boolean initialized(int index) { return initialized.get(index); }
    public double capacity(int slot) { return capacities[slot]; }
    public void capacity(int index, int slot, double value) {
        capacities[slot] = value;
        initialized.set(index);
        valid.set(index);
    }
}
