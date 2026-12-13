package fr.olympus.heracles.stats;

import java.util.function.UnaryOperator;

public non-sealed class CustomStatistic<T> extends StatisticDefinition<T> {
    private final T initial;
    private final UnaryOperator<T> copier;

    /** Use UnaryOperator.identity() only for immutable values. Null represents a present null. */
    public CustomStatistic(String id, Class<T> type, T initial, UnaryOperator<T> copier) {
        super(id, type);
        if (type.isPrimitive()) throw new IllegalArgumentException("Expected reference type");
        this.copier = java.util.Objects.requireNonNull(copier);
        this.initial = copy(initial);
    }

    public final T copy(T value) {
        return value == null ? null : type().cast(copier.apply(type().cast(value)));
    }

    public final T initial() { return copy(initial); }
    public void validate(T value) {}
}
