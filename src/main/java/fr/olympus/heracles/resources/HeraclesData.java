package fr.olympus.heracles.resources;

import fr.olympus.heracles.HeraclesContext;
import fr.olympus.heracles.register.StatisticRegistryEntry;
import fr.olympus.heracles.stats.*;
import java.util.*;

/** Compatibility view of legacy statistics. First creation freezes registration. */
@Deprecated
public class HeraclesData {
    private final HeraclesContext context;

    public HeraclesData() { this(HeraclesContext.create()); }

    public HeraclesData(HeraclesContext context) {
        this.context = Objects.requireNonNull(context);
    }

    public Map<String, StatisticRegistryEntry> getStatistics() {
        return context.legacyEntries();
    }

    public void registerStatistic(StatisticRegistryEntry entry) {
        registerStatistics(List.of(entry));
    }

    public void registerStatistics(Collection<StatisticRegistryEntry> entries) {
        context.registerBatch(List.of(), entries);
    }

    public void createStatistic(String id, Statable statable) {
        validateId(id);
        context.createLegacy(id, statable);
    }

    public List<IStatistic> getStatisticsForStatable(Statable statable) {
        return getStatisticsForStatable(statable.uuid());
    }

    public IStatistic getStatisticForStatable(UUID uuid, String id) {
        validateId(id);
        return context.legacyValue(uuid, id, false);
    }

    public IStatistic getStatisticForStatable(Statable statable, String id) {
        return getStatisticForStatable(statable.uuid(), id);
    }

    public List<IStatistic> getStatisticsForStatable(UUID uuid) {
        return context.legacyValues(uuid);
    }

    public Map<UUID, List<IStatistic>> getLoadedStatistics() {
        return context.legacySnapshot();
    }

    public void destroyStatistics(Statable statable) {
        destroyStatistics(statable.uuid());
    }

    public void destroyStatistics(UUID uuid) {
        Objects.requireNonNull(uuid);
        synchronized (context) {
            if (context.state() == HeraclesContext.State.READY) context.detach(uuid);
        }
    }

    public void destroyStatistic(Statable statable, String id) {
        destroyStatistic(statable.uuid(), id);
    }

    public void destroyStatistic(UUID uuid, String id) {
        validateId(id);
        context.legacyValue(uuid, id, true);
    }

    private static void validateId(String id) {
        if (id.isBlank()) throw new IllegalArgumentException("Statistic ID cannot be blank");
    }
}
