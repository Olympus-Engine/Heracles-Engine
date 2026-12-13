package fr.olympus.heracles.serialization;

import fr.olympus.heracles.modifier.*;
import java.util.Objects;

/** Null remaining time denotes a permanent effect. List order is application order. */
public record ModifierSnapshot(String key, String source, String group, ModifierOperation operation,
                               Number magnitude, int priority, ModifierStackPolicy policy,
                               int limit, Long remainingNanos) {
    public ModifierSnapshot {
        if (key == null || key.isBlank() || source == null || source.isBlank() || group == null || group.isBlank())
            throw new IllegalArgumentException("Invalid modifier ID");
        Objects.requireNonNull(operation);
        Objects.requireNonNull(policy);
        if (!(magnitude instanceof Long) && !(magnitude instanceof Double d && Double.isFinite(d)))
            throw new IllegalArgumentException("Invalid magnitude");
        if (remainingNanos != null && remainingNanos <= 0) throw new IllegalArgumentException("Invalid remaining duration");
        if (policy == ModifierStackPolicy.LIMITED_STACK && limit <= 0)
            throw new IllegalArgumentException("Invalid modifier limit");
    }
}
