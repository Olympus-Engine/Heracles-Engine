package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.*;
import org.openjdk.jmh.annotations.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class ResourceBenchmarks {
    private HeraclesContext world;
    private EntityHandle h;
    private DoubleKey strength, hp, mana;
    private Map<DoubleKey, Double> costs;
    private int tick;

    @Setup
    public void setup() {
        world = HeraclesContext.create();
        world.register(new DoubleStatistic("strength", 10));
        world.register(new DerivedStatistic("max", Set.of("strength"), c -> c.getDouble("strength") * 10));
        world.register(new ResourceStatistic("hp", 100, 0, "max", CapacityPolicy.KEEP_RATIO));
        world.register(new ResourceStatistic("mana", 50, 0, 50));
        world.freeze();
        var id = UUID.randomUUID();
        h = world.attach(() -> id);
        for (String name : List.of("strength", "max", "hp", "mana"))
            world.add(h, world.registry().doubleKey(name));
        strength = world.registry().doubleKey("strength");
        hp = world.registry().doubleKey("hp");
        mana = world.registry().doubleKey("mana");
        costs = Map.of(hp, 1.0, mana, 1.0);
    }

    @Benchmark public double capacityChange() {
        world.setBaseDouble(h, strength, 10 + (++tick & 1));
        return world.getDouble(h, hp);
    }

    @Benchmark public boolean atomicCosts() {
        boolean consumed = world.tryConsume(h, costs);
        world.restore(h, hp, 1);
        world.restore(h, mana, 1);
        return consumed;
    }

    @TearDown public void close() { world.close(); }
}
