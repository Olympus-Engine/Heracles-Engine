package fr.olympus.heracles.resources;

import fr.olympus.heracles.register.StatisticRegistryEntry;
import fr.olympus.heracles.stats.IStatistic;
import fr.olympus.heracles.stats.Statable;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores statistic definitions and the statistics loaded for each entity.
 * Structural changes are serialized per UUID. Custom statistic fields
 * require their own synchronization when accessed concurrently.
 */
public class HeraclesData {
    private final Map<String, StatisticRegistryEntry> statistics = new HashMap<>();

    // All structural writes use compute on the UUID. Inner maps synchronize reads and snapshots.
    private final ConcurrentHashMap<UUID, Map<String, IStatistic>> loadedStatistics = new ConcurrentHashMap<>();

    /** Creates an empty registry and storage. */
    public HeraclesData() {
    }

    /**
     * Reads the current registry.
     *
     * @return an immutable snapshot of the registered definitions
     */
    public Map<String, StatisticRegistryEntry> getStatistics() {
        synchronized (statistics) {
            return Map.copyOf(statistics);
        }
    }

    /**
     * Registers a definition.
     *
     * @param entry the definition and its factory
     * @throws IllegalStateException if the ID is already registered
     */
    public void registerStatistic(StatisticRegistryEntry entry) {
        Objects.requireNonNull(entry, "entry");
        synchronized (statistics) {
            if (statistics.putIfAbsent(entry.id(), entry) != null) {
                throw duplicateDefinition(entry.id());
            }
        }
    }

    /**
     * Registers all definitions in a batch after checking for collisions.
     *
     * @param entries definitions to register
     * @throws IllegalStateException if an ID occurs twice in the batch or is already registered
     */
    public void registerStatistics(Collection<StatisticRegistryEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        var batch = new LinkedHashMap<String, StatisticRegistryEntry>();
        for (var entry : entries) {
            Objects.requireNonNull(entry, "entry");
            if (batch.putIfAbsent(entry.id(), entry) != null) {
                throw duplicateDefinition(entry.id());
            }
        }

        synchronized (statistics) {
            for (String id : batch.keySet()) {
                if (statistics.containsKey(id)) {
                    throw duplicateDefinition(id);
                }
            }
            statistics.putAll(batch);
        }
    }

    /**
     * Creates one statistic for the entity. The factory runs outside the
     * storage lock, so concurrent attempts can construct more than one candidate.
     *
     * @param id the registered statistic ID
     * @param statable the entity that owns the statistic
     * @throws IllegalArgumentException if the ID is blank or unknown
     * @throws IllegalStateException if the entity already has the statistic or the factory returns null
     */
    public void createStatistic(String id, Statable statable) {
        validateId(id);
        UUID uuid = uuidOf(statable);
        StatisticRegistryEntry entry;
        synchronized (statistics) {
            entry = statistics.get(id);
        }
        if (entry == null) {
            throw new IllegalArgumentException("No statistic registered with ID: " + id);
        }
        if (findStatistic(uuid, id) != null) {
            throw duplicateStatistic(uuid, id);
        }

        IStatistic statistic = entry.createInstance();
        statistic.registerMeta(uuid, id);
        loadedStatistics.compute(uuid, (owner, loaded) -> {
            if (loaded == null) {
                loaded = Collections.synchronizedMap(new LinkedHashMap<>());
            }
            if (loaded.putIfAbsent(id, statistic) != null) {
                throw duplicateStatistic(owner, id);
            }
            return loaded;
        });
    }

    /**
     * Reads the statistics of an entity.
     *
     * @param statable the entity whose statistics are requested
     * @return an immutable list in creation order, empty for an unknown entity
     */
    public List<IStatistic> getStatisticsForStatable(Statable statable) {
        return getStatisticsForStatable(uuidOf(statable));
    }

    /**
     * Looks up a statistic by UUID and ID.
     *
     * @param uuid the entity UUID
     * @param statisticId the statistic ID
     * @return the statistic, or null if absent
     */
    public IStatistic getStatisticForStatable(UUID uuid, String statisticId) {
        Objects.requireNonNull(uuid, "uuid");
        validateId(statisticId);
        return findStatistic(uuid, statisticId);
    }

    /**
     * Looks up a statistic by entity and ID.
     *
     * @param statable the entity whose statistic is requested
     * @param statisticId the statistic ID
     * @return the statistic, or null if absent
     */
    public IStatistic getStatisticForStatable(Statable statable, String statisticId) {
        return getStatisticForStatable(uuidOf(statable), statisticId);
    }

    /**
     * Reads the statistics of an entity by UUID.
     *
     * @param statableUuid the entity UUID
     * @return an immutable list in creation order, empty for an unknown entity
     */
    public List<IStatistic> getStatisticsForStatable(UUID statableUuid) {
        Objects.requireNonNull(statableUuid, "statableUuid");
        Map<String, IStatistic> loaded = loadedStatistics.get(statableUuid);
        return loaded == null ? List.of() : snapshot(loaded);
    }

    /**
     * Reads all currently loaded statistics.
     *
     * @return immutable snapshots of the loaded lists by UUID. Concurrent changes
     *         to different UUIDs may be observed at different times.
     */
    public Map<UUID, List<IStatistic>> getLoadedStatistics() {
        var result = new HashMap<UUID, List<IStatistic>>();
        loadedStatistics.forEach((uuid, loaded) -> {
            List<IStatistic> values = snapshot(loaded);
            if (!values.isEmpty()) {
                result.put(uuid, values);
            }
        });
        return Map.copyOf(result);
    }

    /**
     * Removes all statistics for an entity.
     *
     * @param statable the entity whose statistics are removed
     */
    public void destroyStatistics(Statable statable) {
        destroyStatistics(uuidOf(statable));
    }

    /**
     * Removes all statistics for the given UUID.
     *
     * @param statableUuid the UUID whose statistics are removed
     */
    public void destroyStatistics(UUID statableUuid) {
        Objects.requireNonNull(statableUuid, "statableUuid");
        loadedStatistics.compute(statableUuid, (uuid, loaded) -> null);
    }

    /**
     * Removes a statistic from an entity.
     *
     * @param statable the owner of the statistic to remove
     * @param statisticId the ID of the statistic to remove
     */
    public void destroyStatistic(Statable statable, String statisticId) {
        destroyStatistic(uuidOf(statable), statisticId);
    }

    /**
     * Removes a statistic by UUID and ID.
     *
     * @param statableUuid the owner UUID of the statistic to remove
     * @param statisticId the ID of the statistic to remove
     */
    public void destroyStatistic(UUID statableUuid, String statisticId) {
        Objects.requireNonNull(statableUuid, "statableUuid");
        validateId(statisticId);
        loadedStatistics.computeIfPresent(statableUuid, (uuid, loaded) -> {
            loaded.remove(statisticId);
            return loaded.isEmpty() ? null : loaded;
        });
    }

    private IStatistic findStatistic(UUID uuid, String id) {
        Map<String, IStatistic> loaded = loadedStatistics.get(uuid);
        return loaded == null ? null : loaded.get(id);
    }

    private static List<IStatistic> snapshot(Map<String, IStatistic> loaded) {
        synchronized (loaded) {
            return List.copyOf(loaded.values());
        }
    }

    private static UUID uuidOf(Statable statable) {
        return Objects.requireNonNull(Objects.requireNonNull(statable, "statable").uuid(), "statable.uuid()");
    }

    private static void validateId(String id) {
        Objects.requireNonNull(id, "statistic ID");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Statistic ID cannot be blank");
        }
    }

    private static IllegalStateException duplicateDefinition(String id) {
        return new IllegalStateException("Statistic ID already registered: " + id);
    }

    private static IllegalStateException duplicateStatistic(UUID uuid, String id) {
        return new IllegalStateException("Statistic " + id + " already loaded for " + uuid);
    }
}
