package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.concurrent.ThreadMode;
import fr.olympus.heracles.stats.CounterStatistic;
import org.openjdk.jmh.annotations.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Isolate publication cost without pending commands, listeners, readers or active simulation tasks. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class PublicationBenchmarks {
    @Param({"1", "1000"}) public int owners;
    @Param({"SINGLE_THREAD", "COMMAND_QUEUE"}) public ThreadMode threadMode;
    private HeraclesContext world;

    @Setup public void setup() {
        world = HeraclesContext.create(new HeraclesConfiguration(threadMode));
        world.register(new CounterStatistic("xp", 0));
        world.freeze();
        var key = world.registry().longKey("xp");
        for (int i = 0; i < owners; i++) {
            var id = new UUID(0, i);
            world.add(world.attach(() -> id), key);
        }
        world.update(0);
    }

    @Benchmark public long idlePublication() {
        world.update(0);
        return world.timeNanos();
    }

    @TearDown public void close() { world.close(); }
}
