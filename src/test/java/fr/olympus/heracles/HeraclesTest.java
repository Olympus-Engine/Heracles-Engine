package fr.olympus.heracles;

import fr.olympus.heracles.fixture.ScannedStatistic;
import fr.olympus.heracles.register.RegisterType;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class HeraclesTest {
    @Test
    void initializesOnlyOnceAndScansAnnotatedStatistics() throws Exception {
        assertThrows(IllegalStateException.class, Heracles::getData);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> tryInit(start));
            var second = executor.submit(() -> tryInit(start));
            start.countDown();
            assertNotEquals(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
        }
        assertThrows(IllegalStateException.class, Heracles::init);
        assertThrows(IllegalArgumentException.class, () -> Heracles.autoRegister(RegisterType.ALL));

        Heracles.autoRegister(RegisterType.STATS, ScannedStatistic.class.getPackageName());
        var data = Heracles.getData();
        assertTrue(data.getStatistics().containsKey(ScannedStatistic.ID));
        UUID uuid = UUID.randomUUID();
        data.createStatistic(ScannedStatistic.ID, () -> uuid);
        assertInstanceOf(ScannedStatistic.class, data.getStatisticForStatable(uuid, ScannedStatistic.ID));
    }

    private boolean tryInit(CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            Heracles.init();
            return true;
        } catch (IllegalStateException alreadyInitialized) {
            return false;
        }
    }
}
