package fr.olympus.heracles.resources;

import fr.olympus.heracles.register.StatisticRegistryEntry;
import fr.olympus.heracles.stats.Statable;
import fr.olympus.heracles.stats.Statistic;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class HeraclesDataTest {
    private static final String HEALTH = "test:health";
    private static final String ENERGY = "test:energy";

    private final HeraclesData data = new HeraclesData();
    private final UUID uuid = UUID.randomUUID();
    private final Statable entity = () -> uuid;

    @Test
    void registersAndCreatesIndependentCustomStatistics() {
        var entry = new StatisticRegistryEntry(HEALTH, Health::new);
        data.registerStatistic(entry);
        assertSame(entry, data.getStatistics().get(HEALTH));
        data.createStatistic(HEALTH, entity);
        UUID other = UUID.randomUUID();
        data.createStatistic(HEALTH, () -> other);

        var health = assertInstanceOf(Health.class, data.getStatisticForStatable(uuid, HEALTH));
        assertSame(health, data.getStatisticForStatable(entity, HEALTH));
        assertEquals(List.of(health), data.getStatisticsForStatable(uuid));
        assertEquals(List.of(health), data.getStatisticsForStatable(entity));
        assertEquals(uuid, health.uuid());
        assertEquals(HEALTH, health.registerId());
        assertSame(health, health.getValue(Health.class));
        assertThrows(ClassCastException.class, () -> health.getValue(Energy.class));
        health.value = 25;
        assertEquals(100, data.getStatisticForStatable(other, HEALTH).getValue(Health.class).value);
    }

    @Test
    void handlesUnknownEntitiesAndStatisticIds() {
        assertTrue(data.getStatisticsForStatable(uuid).isEmpty());
        assertTrue(data.getStatisticsForStatable(entity).isEmpty());
        assertNull(data.getStatisticForStatable(uuid, HEALTH));
        assertNull(data.getStatisticForStatable(entity, HEALTH));
        assertThrows(IllegalArgumentException.class, () -> data.createStatistic(HEALTH, entity));
        assertDoesNotThrow(() -> data.destroyStatistic(uuid, HEALTH));
        assertDoesNotThrow(() -> data.destroyStatistics(entity));
        assertTrue(data.getLoadedStatistics().isEmpty());
    }

    @Test
    void removesOneStatisticOrTheWholeEntity() {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        data.registerStatistic(new StatisticRegistryEntry(ENERGY, Energy::new));
        data.createStatistic(HEALTH, entity);
        data.createStatistic(ENERGY, entity);
        data.destroyStatistic(entity, HEALTH);
        assertNull(data.getStatisticForStatable(uuid, HEALTH));
        assertInstanceOf(Energy.class, data.getStatisticForStatable(uuid, ENERGY));
        data.destroyStatistic(uuid, ENERGY);
        assertFalse(data.getLoadedStatistics().containsKey(uuid));

        data.createStatistic(HEALTH, entity);
        data.createStatistic(ENERGY, entity);
        data.destroyStatistics(uuid);
        assertTrue(data.getStatisticsForStatable(entity).isEmpty());
        assertEquals(2, data.getStatistics().size());
    }

    @Test
    void concurrentlyAccessesIndependentEntities() throws Exception {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(4)) {
            List<Future<?>> workers = new ArrayList<>();
            for (int worker = 0; worker < 4; worker++) {
                UUID owner = UUID.randomUUID();
                workers.add(executor.submit(() -> {
                    start.await();
                    for (int i = 0; i < 200; i++) {
                        data.createStatistic(HEALTH, () -> owner);
                        assertEquals(owner, data.getStatisticForStatable(owner, HEALTH).uuid());
                        data.destroyStatistics(owner);
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> worker : workers) {
                worker.get(5, TimeUnit.SECONDS);
            }
        }
        assertTrue(data.getLoadedStatistics().isEmpty());
    }

    @Test
    @Tag("legacy-observation")
    void registrationWithDuplicateIdOverwritesThePreviousEntry() {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Energy::new));
        data.createStatistic(HEALTH, entity);
        assertInstanceOf(Energy.class, data.getStatisticForStatable(uuid, HEALTH));
    }

    @Test
    @Tag("legacy-observation")
    void duplicateInstancesAreAcceptedAndTheFirstIsReturned() {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        data.createStatistic(HEALTH, entity);
        var first = data.getStatisticForStatable(uuid, HEALTH);
        data.createStatistic(HEALTH, entity);
        assertEquals(2, data.getStatisticsForStatable(uuid).size());
        assertSame(first, data.getStatisticForStatable(uuid, HEALTH));
    }

    private static final class Health extends Statistic {
        private int value = 100;
    }

    private static final class Energy extends Statistic {
    }
}
