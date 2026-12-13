package fr.olympus.heracles.stats;

/** Shared immutable metadata. Subclasses must keep validation and copy operations pure. */
public abstract sealed class StatisticDefinition<T>
        permits DoubleStatistic, LongStatistic, BooleanStatistic, CustomStatistic {
    private final String id;
    private final Class<T> type;

    StatisticDefinition(String id, Class<T> type) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Invalid statistic ID");
        this.id = id;
        this.type = java.util.Objects.requireNonNull(type);
    }

    public final String id() { return id; }
    public final Class<T> type() { return type; }
    public abstract T initial();
}
