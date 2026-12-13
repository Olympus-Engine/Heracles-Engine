package fr.olympus.heracles;

import fr.olympus.heracles.assignment.AssignmentResolver;
import fr.olympus.heracles.calculation.CalculationCache;
import fr.olympus.heracles.modifier.ModifierContainer;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.serialization.DirtyTracker;
import fr.olympus.heracles.stats.Statable;
import java.util.*;

/** One container per attachment. Its identity is the generation, never recycled. */
public final class EntityHandle {
    private final UUID uuid;
    final HeraclesContext context;
    Statable owner;
    AssignmentResolver.Plan plan;
    ModifierContainer modifiers;
    CalculationCache calculations;
    boolean staging;
    DirtyTracker replication;
    final double[] doubles;
    final long[] longs;
    final BitSet booleans;
    final Object[] objects;
    final BitSet present = new BitSet();
    List<StatisticKey<?>> legacyOrder;

    EntityHandle(HeraclesContext context, UUID uuid, Statable owner) {
        this.context = context;
        this.uuid = uuid;
        this.owner = owner;
        var registry = context.registry();
        doubles = registry.doubles() == 0 ? null : new double[registry.doubles()];
        longs = registry.longs() == 0 ? null : new long[registry.longs()];
        booleans = registry.booleans() == 0 ? null : new BitSet(registry.booleans());
        objects = registry.objects() == 0 ? null : new Object[registry.objects()];
    }

    public UUID uuid() { return uuid; }

    public Set<String> profiles() {
        context.checkOwner();
        if (owner == null) throw new IllegalStateException("Detached handle");
        return plan.profiles();
    }

    void stageFrom(EntityHandle source) {
        calculations = source.calculations == null ? null : source.calculations.copy();
        modifiers = source.modifiers == null ? null : source.modifiers.copy();
        legacyOrder = source.legacyOrder == null ? null : new ArrayList<>(source.legacyOrder);
        copyValues(source);
        staging = true;
    }

    /** A staged handle never escapes, so its independent caches can be transferred. */
    void commitFrom(EntityHandle source) {
        calculations = source.calculations;
        modifiers = source.modifiers;
        legacyOrder = source.legacyOrder;
        copyValues(source);
    }

    private void copyValues(EntityHandle source) {
        if (doubles != null) System.arraycopy(source.doubles, 0, doubles, 0, doubles.length);
        if (longs != null) System.arraycopy(source.longs, 0, longs, 0, longs.length);
        if (objects != null) System.arraycopy(source.objects, 0, objects, 0, objects.length);
        if (booleans != null) {
            booleans.clear();
            booleans.or(source.booleans);
        }
        present.clear();
        present.or(source.present);
    }

    void invalidate() {
        owner = null;
        plan = null;
        modifiers = null;
        calculations = null;
        replication = null;
        if (objects != null) Arrays.fill(objects, null);
        legacyOrder = null;
    }
}
