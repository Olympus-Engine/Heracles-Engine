package fr.olympus.heracles;

import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.Statable;
import java.util.*;

/** One container per attachment. Its identity is the generation, never recycled. */
public final class EntityHandle {
    private final UUID uuid;
    final HeraclesContext context;
    Statable owner;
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

    void invalidate() {
        owner = null;
        if (objects != null) Arrays.fill(objects, null);
        legacyOrder = null;
    }
}
