package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.DoubleStatistic;
import fr.olympus.heracles.stats.Statable;
import org.openjdk.jmh.annotations.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class IndexedBenchmarks {
    private HeraclesContext context;
    private EntityHandle handle;
    private DoubleKey key;
    private UUID uuid;
    private String id;
    private double value;

    private record Owner(UUID uuid) implements Statable {}

    @Setup
    public void setup() {
        context = HeraclesContext.create();
        for (int i = 0; i < 32; i++) context.register(new DoubleStatistic("stat" + i, 1));
        context.freeze();
        uuid = new UUID(0, 0);
        id = "stat15";
        key = context.registry().doubleKey(id);
        handle = context.attach(new Owner(uuid));
        context.add(handle, key);
    }

    @Benchmark public double readKey() { return context.getDouble(handle, key); }
    @Benchmark public double readString() { return context.getDouble(handle, context.registry().doubleKey(id)); }
    @Benchmark public double readUuid() { return context.getDouble(context.handle(uuid), key); }
    @Benchmark public void writeKey() { context.setBaseDouble(handle, key, ++value); }
    @Benchmark public void writeString() { context.setBaseDouble(handle, context.registry().doubleKey(id), ++value); }
    @Benchmark public void writeUuid() { context.setBaseDouble(context.handle(uuid), key, ++value); }

    private static long usedHeap() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    public static void main(String[] args) {
        var world = new IndexedBenchmarks();
        world.setup();
        long before = usedHeap();
        for (int i = 1; i <= 100_000; i++) {
            var entity = world.context.attach(new Owner(new UUID(0, i)));
            world.context.add(entity, world.key);
        }
        System.out.println("Approximate retained bytes/entity: " + (usedHeap() - before) / 100_000.0);
        world.context.close();
    }
}
