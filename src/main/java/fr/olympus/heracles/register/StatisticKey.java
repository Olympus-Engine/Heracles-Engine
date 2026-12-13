package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.StatisticDefinition;

/** Only the exact instance published by its registry is accepted. */
public sealed class StatisticKey<T> permits DoubleKey, LongKey, BooleanKey {
    private final StatisticDefinition<T> definition;
    private final int index;
    private final int slot;

    StatisticKey(StatisticDefinition<T> definition, int index, int slot) {
        this.definition = definition;
        this.index = index;
        this.slot = slot;
    }

    public final String id() { return definition.id(); }
    public final Class<T> type() { return definition.type(); }
    public final StatisticDefinition<T> definition() { return definition; }
    public final int index() { return index; }
    public final int slot() { return slot; }
}
