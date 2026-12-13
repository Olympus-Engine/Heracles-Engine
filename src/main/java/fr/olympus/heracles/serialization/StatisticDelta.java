package fr.olympus.heracles.serialization;

import java.util.*;

/** A full update replaces all state. An incremental update requires its exact base cursor. */
public record StatisticDelta(ReplicationCursor base, ReplicationCursor cursor, boolean full, boolean detached,
                             EntityStatisticSnapshot changes, Set<String> removed) {
    public StatisticDelta {
        Objects.requireNonNull(cursor);
        Objects.requireNonNull(changes);
        removed = Set.copyOf(removed);
        if (!cursor.owner().equals(changes.owner()) || (base != null && !base.owner().equals(cursor.owner())))
            throw new IllegalArgumentException("Mismatched delta UUID");
        if ((!full && (base == null || !base.generation().equals(cursor.generation())
                || base.revision() > cursor.revision())) || (full && !removed.isEmpty())
                || !Collections.disjoint(removed, changes.values().keySet()))
            throw new IllegalArgumentException("Invalid delta");
        if (detached && (full || !removed.isEmpty() || !changes.values().isEmpty()
                || !changes.profiles().isEmpty() || !changes.modifiers().isEmpty()))
            throw new IllegalArgumentException("Invalid detach delta");
    }
}
