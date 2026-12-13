package fr.olympus.heracles.serialization;

import java.util.*;

public record StatisticSnapshot(int version, List<EntityStatisticSnapshot> entities) {
    public static final int VERSION = 1;

    public StatisticSnapshot {
        if (version != VERSION) throw new IllegalArgumentException("Unsupported snapshot version " + version);
        entities = List.copyOf(entities);
        var owners = new HashSet<UUID>();
        for (var entity : entities)
            if (!owners.add(entity.owner())) throw new IllegalArgumentException("Duplicate UUID " + entity.owner());
    }

    public StatisticSnapshot(List<EntityStatisticSnapshot> entities) { this(VERSION, entities); }
}
