package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.concurrent.*;
import fr.olympus.heracles.stats.CounterStatistic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread)
@BenchmarkMode(Mode.SampleTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class CommandContentionBenchmarks {
    private static final int BATCH_SIZE = 128;
    private static final UUID OWNER = new UUID(0, 1);

    @Param({"1", "4"}) public int producers;
    private HeraclesContext world;
    private WorldCommand.AddLong command;
    private CyclicBarrier start;
    private CyclicBarrier submitted;
    private ExecutorService pool;
    private final List<Future<?>> tasks = new ArrayList<>();
    private boolean stop;

    @Setup
    public void setup() {
        world = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE));
        world.register(new CounterStatistic("xp", 0));
        world.freeze();
        var owner = world.attach(() -> OWNER);
        world.add(owner, world.registry().longKey("xp"));
        command = new WorldCommand.AddLong(OWNER, "xp", 1);
        start = new CyclicBarrier(producers + 1);
        submitted = new CyclicBarrier(producers + 1);
        pool = Executors.newFixedThreadPool(producers);
        for (int i = 0; i < producers; i++) tasks.add(pool.submit(this::produce));
    }

    private Void produce() throws InterruptedException, BrokenBarrierException, TimeoutException {
        while (true) {
            start.await(30, TimeUnit.SECONDS);
            if (stop) return null;
            for (int i = 0; i < BATCH_SIZE / producers; i++) world.enqueue(command);
            submitted.await(30, TimeUnit.SECONDS);
        }
    }

    @Benchmark
    public ReadSnapshot publishConcurrentBatch() throws InterruptedException, BrokenBarrierException, TimeoutException {
        start.await(30, TimeUnit.SECONDS);
        submitted.await(30, TimeUnit.SECONDS);
        world.update(0);
        return world.snapshot(OWNER);
    }

    @TearDown
    public void close() throws Exception {
        try {
            stop = true;
            start.await(30, TimeUnit.SECONDS);
            for (var task : tasks) task.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
            world.close();
        }
    }
}
