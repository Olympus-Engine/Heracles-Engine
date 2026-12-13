package fr.olympus.heracles.resources;

import fr.olympus.heracles.register.StatisticRegistryEntry;
import fr.olympus.heracles.stats.Statable;
import fr.olympus.heracles.stats.Statistic;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CyclicBarrier;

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
    void registrationWithDuplicateIdKeepsThePreviousEntry() {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        assertThrows(IllegalStateException.class,
                () -> data.registerStatistic(new StatisticRegistryEntry(HEALTH, Energy::new)));
        data.createStatistic(HEALTH, entity);
        assertInstanceOf(Health.class, data.getStatisticForStatable(uuid, HEALTH));
    }

    @Test
    void rejectsDuplicateInstancesAndKeepsTheFirst() {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        data.createStatistic(HEALTH, entity);
        var first = data.getStatisticForStatable(uuid, HEALTH);
        assertThrows(IllegalStateException.class, () -> data.createStatistic(HEALTH, entity));
        assertEquals(List.of(first), data.getStatisticsForStatable(uuid));
        assertSame(first, data.getStatisticForStatable(uuid, HEALTH));
    }

    @Test
    void snapshotsPreserveCreationOrderAndRemainIndependentOfLaterWrites() {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        var registry = data.getStatistics();
        data.registerStatistic(new StatisticRegistryEntry(ENERGY, Energy::new));
        data.createStatistic(ENERGY, entity);
        data.createStatistic(HEALTH, entity);
        var loaded = data.getLoadedStatistics();
        var values = data.getStatisticsForStatable(uuid);

        assertEquals(List.of(ENERGY, HEALTH), values.stream().map(stat -> stat.registerId()).toList());
        assertThrows(UnsupportedOperationException.class, registry::clear);
        assertThrows(UnsupportedOperationException.class, loaded::clear);
        assertThrows(UnsupportedOperationException.class, loaded.get(uuid)::clear);
        assertThrows(UnsupportedOperationException.class, values::clear);
        data.destroyStatistics(uuid);
        assertEquals(2, values.size());
        assertEquals(values, loaded.get(uuid));
        assertFalse(registry.containsKey(ENERGY));
        assertTrue(data.getStatisticsForStatable(uuid).isEmpty());
    }

    @Test
    void invalidBatchesNeverPublishDefinitions() {
        var health = new StatisticRegistryEntry(HEALTH, Health::new);
        var energy = new StatisticRegistryEntry(ENERGY, Energy::new);
        assertThrows(IllegalStateException.class, () -> data.registerStatistics(List.of(health, energy, energy)));
        assertTrue(data.getStatistics().isEmpty());

        data.registerStatistic(health);
        assertThrows(IllegalStateException.class, () -> data.registerStatistics(List.of(energy, health)));
        assertEquals(List.of(HEALTH), List.copyOf(data.getStatistics().keySet()));
    }

    @Test
    void validatesInputsAndLeavesStorageEmptyWhenAFactoryReturnsNull() {
        assertThrows(IllegalArgumentException.class, () -> new StatisticRegistryEntry(" ", Health::new));
        assertThrows(NullPointerException.class, () -> data.registerStatistic(null));
        assertThrows(NullPointerException.class, () -> data.createStatistic(HEALTH, () -> null));
        assertThrows(NullPointerException.class, () -> data.getStatisticForStatable(uuid, null));
        assertThrows(IllegalArgumentException.class, () -> data.destroyStatistic(uuid, ""));
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, () -> null));
        assertThrows(IllegalStateException.class, () -> data.createStatistic(HEALTH, entity));
        assertTrue(data.getLoadedStatistics().isEmpty());
    }

    @Test
    void concurrentCreationOfTheSameStatisticPublishesOnlyOne() throws Exception {
        var constructors = new CyclicBarrier(2);
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, () -> {
            try {
                constructors.await(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            return new Health();
        }));
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(this::tryCreateHealth);
            var second = executor.submit(this::tryCreateHealth);
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
        assertEquals(1, data.getStatisticsForStatable(uuid).size());
    }

    @Test
    void concurrentRemovalOfTheLastStatisticDoesNotLoseAnotherCreation() throws Exception {
        data.registerStatistic(new StatisticRegistryEntry(HEALTH, Health::new));
        data.registerStatistic(new StatisticRegistryEntry(ENERGY, Energy::new));
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (int attempt = 0; attempt < 200; attempt++) {
                data.createStatistic(HEALTH, entity);
                var start = new CyclicBarrier(2);
                var remove = executor.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    data.destroyStatistic(uuid, HEALTH);
                    return null;
                });
                var create = executor.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    data.createStatistic(ENERGY, entity);
                    return null;
                });
                remove.get(10, TimeUnit.SECONDS);
                create.get(10, TimeUnit.SECONDS);
                assertNull(data.getStatisticForStatable(uuid, HEALTH));
                assertInstanceOf(Energy.class, data.getStatisticForStatable(uuid, ENERGY));
                data.destroyStatistics(uuid);
            }
        }
    }

    private boolean tryCreateHealth() {
        try {
            data.createStatistic(HEALTH, entity);
            return true;
        } catch (IllegalStateException duplicate) {
            assertTrue(duplicate.getMessage().contains("already loaded"));
            return false;
        }
    }

    private static final class Health extends Statistic {
        private int value = 100;
    }

    private static final class Energy extends Statistic {
    }
}
