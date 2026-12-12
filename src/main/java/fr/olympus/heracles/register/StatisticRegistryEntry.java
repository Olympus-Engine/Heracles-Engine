package fr.olympus.heracles.register;


import fr.olympus.heracles.stats.IStatistic;

import java.util.function.Supplier;

/**
 * Represents an entry in the IStatistic registry, containing the IStatistic's unique identifier and a supplier for creating instances of the IStatistic.
 *
 * @param id The unique identifier for the IStatistic.
 * @param supplier A supplier that provides instances of the IStatistic when requested.
 */
public record StatisticRegistryEntry(String id, Supplier<? extends IStatistic> supplier) {

    /**
     * Constructs a new StatisticRegistryEntry with the specified unique identifier and supplier.
     * @param id The unique identifier for the IStatistic.
     * @param supplier A supplier that provides instances of the IStatistic when requested.
     * @throws IllegalArgumentException if the ID is null or blank, or the supplier is null
     */
    public StatisticRegistryEntry {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Statistic ID cannot be null or blank");
        if (supplier == null) throw new IllegalArgumentException("IStatistic supplier cannot be null");
    }

    /**
     * Creates a new instance of the IStatistic using the supplier.
     * @return A new instance of the IStatistic provided by the supplier.
     * @throws RuntimeException if the supplier fails to create an instance
     * @throws IllegalStateException if the supplier returns null
     */
    public IStatistic createInstance() {
        IStatistic statistic = supplier.get();
        if (statistic == null) {
            throw new IllegalStateException("Supplier returned null for statistic: " + id);
        }
        return statistic;
    }



}
