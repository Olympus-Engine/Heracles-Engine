package fr.olympus.heracles;

import fr.olympus.heracles.concurrent.*;
import fr.olympus.heracles.stats.*;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class CommandTest {
    @Test void onlyChangedOwnersGetNewViews() {
        try (var w = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE))) {
            w.register(new CounterStatistic("xp", 0));
            w.freeze();
            var key = w.registry().longKey("xp");
            var a = UUID.randomUUID();
            var b = UUID.randomUUID();
            w.add(w.attach(() -> a), key);
            w.add(w.attach(() -> b), key);
            w.update(1);
            var first = w.snapshot(a);
            var second = w.snapshot(b);
            w.update(10);
            assertSame(first, w.snapshot(a));
            w.enqueue(new WorldCommand.AddLong(a, "xp", 3));
            w.update(1);
            assertEquals(12, w.snapshot(a).timeNanos());
            assertEquals(3L, w.snapshot(a).values().get("xp"));
            assertSame(second, w.snapshot(b));
            w.detach(a);
            w.update(0);
            assertNull(w.snapshot(a));
        }
    }
    @RepeatedTest(3) void concurrentAttachDetachAndReadersDuringDrain() throws Exception {
        try (var w = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE));
             var pool = Executors.newFixedThreadPool(4)) {
            w.freeze();
            var start = new CountDownLatch(1);
            var workers = new ArrayList<Future<?>>();
            for (int i = 0; i < 4; i++) {
                var id = new UUID(0, i);
                workers.add(pool.submit(() -> {
                    start.await();
                    var results = new ArrayList<CompletableFuture<Boolean>>();
                    for (int j = 0; j < 100; j++) {
                        results.add(w.submit(new WorldCommand.Attach(id, Set.of())));
                        var view = w.snapshot(id);
                        if (view != null) assertEquals(id, view.owner());
                        results.add(w.submit(new WorldCommand.Detach(id)));
                    }
                    for (var result : results) assertTrue(result.get(10, TimeUnit.SECONDS));
                    return null;
                }));
            }
            start.countDown();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (workers.stream().anyMatch(f -> !f.isDone()) && System.nanoTime() < deadline) {
                w.update(1);
                Thread.yield();
            }
            for (var worker : workers) worker.get(1, TimeUnit.SECONDS);
            for (int i = 0; i < 4; i++) assertNull(w.handle(new UUID(0, i)));
        }
    }

    @Test void commandQueuedByListenerRunsDuringNextTick() {
        try (var w = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE))) {
            w.register(new CounterStatistic("xp", 0));
            w.freeze();
            UUID id = UUID.randomUUID();
            var h = w.attach(() -> id);
            var xp = w.registry().longKey("xp");
            w.add(h, xp);
            w.onThreshold(xp, 1, e -> w.enqueue(new WorldCommand.AddLong(id, "xp", 3)));
            w.enqueue(new WorldCommand.AddLong(id, "xp", 1));
            w.update(1);
            assertEquals(1L, w.snapshot(id).values().get("xp"));
            w.update(1);
            assertEquals(4L, w.snapshot(id).values().get("xp"));
        }
    }
    @RepeatedTest(5) void concurrentWritersAndImmutableReads() throws Exception {
        try (var w = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE));
             var pool = Executors.newFixedThreadPool(4)) {
            w.register(new CounterStatistic("xp", 0));
            w.freeze();
            UUID id = UUID.randomUUID();
            var h = w.attach(() -> id);
            var xp = w.registry().longKey("xp");
            w.add(h, xp);
            w.update(0);
            var before = w.snapshot(id);
            var workers = new ArrayList<Future<?>>();
            for (int i = 0; i < 4; i++) workers.add(pool.submit(() -> {
                assertThrows(IllegalStateException.class, () -> w.getLong(h, xp));
                assertThrows(IllegalStateException.class, () -> w.detach(id));
                for (int j = 0; j < 500; j++) w.enqueue(new WorldCommand.AddLong(id, "xp", 1));
                assertEquals(0L, w.snapshot(id).values().get("xp"));
            }));
            for (var worker : workers) worker.get(10, TimeUnit.SECONDS);
            assertEquals(0, w.getLong(h, xp));
            w.update(0);
            assertEquals(2000L, w.snapshot(id).values().get("xp"));
            assertEquals(0L, before.values().get("xp"));
            assertThrows(UnsupportedOperationException.class, () -> before.values().clear());
        }
    }

    @Test void fifoFailureAndShutdown() {
        var w = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE));
        w.freeze();
        UUID id = UUID.randomUUID();
        var attach = w.submit(new WorldCommand.Attach(id, Set.of()));
        var failure = w.submit(new WorldCommand.AddLong(id, "missing", 1));
        var detach = w.submit(new WorldCommand.Detach(id));
        assertFalse(attach.isDone());
        w.update(0);
        assertTrue(attach.join());
        assertThrows(CompletionException.class, failure::join);
        assertTrue(detach.join());
        assertNull(w.snapshot(id));
        var rejected = w.submit(new WorldCommand.Detach(id));
        w.close();
        assertTrue(rejected.isCompletedExceptionally());
        assertThrows(RejectedExecutionException.class, () -> w.enqueue(new WorldCommand.Detach(id)));
    }

    @Test void singleThreadRejectsExternalLiveAccess() throws Exception {
        try (var w = HeraclesContext.create(); var pool = Executors.newSingleThreadExecutor()) {
            w.freeze();
            pool.submit(() -> assertThrows(IllegalStateException.class, () -> w.attach(UUID::randomUUID))).get();
            assertThrows(IllegalStateException.class, () -> w.enqueue(new WorldCommand.Detach(UUID.randomUUID())));
        }
    }
}
