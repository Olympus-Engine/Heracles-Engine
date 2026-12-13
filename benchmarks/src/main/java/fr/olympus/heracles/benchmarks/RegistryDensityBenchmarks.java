package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.*;
import org.openjdk.jmh.annotations.*;

import java.lang.management.ManagementFactory;
import java.lang.ref.Reference;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class RegistryDensityBenchmarks {
    @Param({"10", "100", "1000"}) public int definitions;
    private HeraclesContext context;
    private DoubleKey[] activeKeys;
    private static final UUID REUSED_ID = new UUID(0, 0);
    private final Statable reused = () -> REUSED_ID;

    @Setup
    public void setup() {
        context = HeraclesContext.create();
        for (int i = 0; i < definitions; i++) context.register(new DoubleStatistic("attribute-" + i, 0));
        context.freeze();
        activeKeys = new DoubleKey[5];
        for (int i = 0; i < activeKeys.length; i++) activeKeys[i] = context.registry().doubleKey("attribute-" + i);
    }

    private EntityHandle attach(Statable owner) {
        var handle = context.attach(owner);
        for (var key : activeKeys) context.add(handle, key);
        return handle;
    }

    @Benchmark
    public EntityHandle attachFiveKeys() {
        var handle = attach(reused);
        context.detach(handle.uuid());
        return handle;
    }

    @TearDown public void close() { context.close(); }

    /** Separate process for a coarse retained-heap estimate with a fixed JVM configuration. */
    public static void main(String[] args) {
        var scenario = new RegistryDensityBenchmarks();
        scenario.definitions = Integer.parseInt(args[0]);
        int entities = 10_000;
        scenario.setup();
        long baseline = usedHeap();
        for (int i = 0; i < entities; i++) {
            var id = new UUID(0, i);
            scenario.attach(() -> id);
        }
        long occupied = usedHeap();
        System.out.printf(java.util.Locale.ROOT, "%d,%d,%.1f%n", scenario.definitions, entities,
                (double) (occupied - baseline) / entities);
        Reference.reachabilityFence(scenario);
        scenario.close();
    }

    private static long usedHeap() {
        System.gc();
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }
}
