package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.DoubleStatistic;
import org.openjdk.jmh.annotations.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class ModifierBenchmarks {
    @Param({"0", "1", "10", "100"}) public int effects;
    private HeraclesContext world;
    private EntityHandle handle;
    private DoubleKey key;
    private StatisticModifier effect;
    private int tick;

    @Setup
    public void setup() {
        world = HeraclesContext.create();
        world.register(new DoubleStatistic("power", 100));
        world.freeze();
        key = world.registry().doubleKey("power");
        var id = new UUID(0, 1);
        handle = world.attach(() -> id);
        world.add(handle, key);
        effect = new StatisticModifier(key, new ModifierSource("item"), "bonus", ModifierOperation.ADD, 1.0);
        for (int i = 0; i < effects; i++) world.applyModifier(handle, effect);
    }

    @Benchmark public double readEffective() { return world.getDouble(handle, key); }

    @Benchmark public double writeAndRead() {
        world.setBaseDouble(handle, key, 100 + (tick++ & 1));
        return world.getDouble(handle, key);
    }

    @Benchmark public boolean addAndRemove() {
        var token = world.applyModifier(handle, effect);
        return world.removeModifier(handle, token);
    }

    @TearDown public void close() { world.close(); }
}
