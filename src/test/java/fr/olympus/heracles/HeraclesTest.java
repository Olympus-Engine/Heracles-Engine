package fr.olympus.heracles;

import fr.olympus.heracles.fixture.ScannedStatistic;
import fr.olympus.heracles.invalidfixture.InvalidScan;
import fr.olympus.heracles.register.RegisterType;
import fr.olympus.heracles.throwingfixture.ThrowingStatistic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class HeraclesTest {
    @BeforeAll
    static void initializesOnlyOnce() throws Exception {
        assertThrows(IllegalStateException.class, Heracles::getData);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tryInit(start));
            var second = executor.submit(() -> tryInit(start));
            start.countDown();
            assertNotEquals(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
        }
        assertThrows(IllegalStateException.class, Heracles::init);
    }

    @Test
    void scansAnnotatedStatisticsAndRejectsAnExistingIdAtomically() {
        assertThrows(IllegalArgumentException.class, () -> Heracles.autoRegister(RegisterType.ALL));

        Heracles.autoRegister(RegisterType.STATS, ScannedStatistic.class.getPackageName());
        var data = Heracles.getData();
        assertTrue(data.getStatistics().containsKey(ScannedStatistic.ID));
        assertThrows(IllegalStateException.class, () -> Heracles.autoRegister(RegisterType.ALL,
                ScannedStatistic.class.getPackageName(), ThrowingStatistic.class.getPackageName()));
        assertFalse(data.getStatistics().containsKey(ThrowingStatistic.ID));

        Heracles.autoRegister(RegisterType.ALL, ThrowingStatistic.class.getPackageName());
        UUID uuid = UUID.randomUUID();
        data.createStatistic(ScannedStatistic.ID, () -> uuid);
        assertInstanceOf(ScannedStatistic.class, data.getStatisticForStatable(uuid, ScannedStatistic.ID));

        assertThrows(IllegalStateException.class, () -> data.registerStatistics(java.util.List.of()));
        var exception = assertThrows(IllegalStateException.class,
                () -> data.createStatistic(ThrowingStatistic.ID, () -> uuid));
        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
        assertEquals("failed to initialize", exception.getCause().getMessage());
        assertNull(data.getStatisticForStatable(uuid, ThrowingStatistic.ID));
        assertEquals(1, data.getStatisticsForStatable(uuid).size());
    }

    @Test
    void invalidConstructorPreventsTheWholeScanFromBeingRegistered() {
        var error = assertThrows(IllegalStateException.class,
                () -> Heracles.autoRegister(RegisterType.STATS, InvalidScan.class.getPackageName()));
        assertTrue(error.getMessage().contains("no-argument constructor"));
        assertFalse(Heracles.getData().getStatistics().containsKey(InvalidScan.AValid.ID));
        assertFalse(Heracles.getData().getStatistics().containsKey(InvalidScan.ZInvalid.ID));
    }

    private static boolean tryInit(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            Heracles.init();
            return true;
        } catch (IllegalStateException alreadyInitialized) {
            return false;
        }
    }
}
