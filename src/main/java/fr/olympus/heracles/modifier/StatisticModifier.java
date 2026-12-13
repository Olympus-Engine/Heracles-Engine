package fr.olympus.heracles.modifier;

import fr.olympus.heracles.register.*;
import java.util.Objects;

/** Absolute simulation deadline, or null for a permanent effect. */
public record StatisticModifier(StatisticKey<?> key, ModifierSource source, String group,
                                ModifierOperation operation, Number magnitude, int priority,
                                ModifierStackPolicy policy, int limit, Long expiresAt) {
    public StatisticModifier {
        Objects.requireNonNull(source);
        Objects.requireNonNull(operation);
        Objects.requireNonNull(policy);
        if (group == null || group.isBlank()) throw new IllegalArgumentException("Blank modifier group");
        if (policy == ModifierStackPolicy.LIMITED_STACK && limit <= 0)
            throw new IllegalArgumentException("Positive stack limit required");
        if (expiresAt != null && expiresAt < 0) throw new IllegalArgumentException("Negative deadline");
        if (key instanceof DoubleKey) {
            if (!(magnitude instanceof Double value) || !Double.isFinite(value))
                throw new IllegalArgumentException("Expected finite Double");
        } else if (key instanceof LongKey) {
            if (!(magnitude instanceof Long) || operation == ModifierOperation.ADD_PERCENT)
                throw new IllegalArgumentException("Expected exact Long operation");
        } else throw new IllegalArgumentException("Expected numeric key");
    }

    public StatisticModifier(StatisticKey<?> key, ModifierSource source, String group,
                             ModifierOperation operation, Number magnitude) {
        this(key, source, group, operation, magnitude, 0, ModifierStackPolicy.STACK, 0, null);
    }

    public StatisticModifier withDeadline(Long deadline) {
        return new StatisticModifier(key, source, group, operation, magnitude, priority, policy, limit, deadline);
    }
}
