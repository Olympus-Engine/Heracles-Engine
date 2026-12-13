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
public class DerivedBenchmarks {
    @Param({"chain", "diamond"}) public String shape;
    @Param({"0", "10", "100"}) public int invalidationPercent;
    private HeraclesContext world;
    private EntityHandle h;
    private DoubleKey input, result;
    private int tick;
    private double value;

    @Setup
    public void setup() {
        world = HeraclesContext.create();
        world.register(new DoubleStatistic("input", 1));
        world.register(new DerivedStatistic("a", Set.of("input"), c -> c.getDouble("input") * 2));
        world.register(new DerivedStatistic("b", Set.of("a"), c -> c.getDouble("a") + 1));
        if (shape.equals("diamond")) {
            world.register(new DerivedStatistic("c", Set.of("a"), c -> c.getDouble("a") + 2));
            world.register(new DerivedStatistic("result", Set.of("b", "c"), c -> c.getDouble("b") + c.getDouble("c")));
        } else {
            world.register(new DerivedStatistic("c", Set.of("b"), c -> c.getDouble("b") + 2));
            world.register(new DerivedStatistic("result", Set.of("c"), c -> c.getDouble("c") * 2));
        }
        world.freeze();
        var id = UUID.randomUUID();
        h = world.attach(() -> id);
        for (String name : List.of("input", "a", "b", "c", "result"))
            world.add(h, world.registry().doubleKey(name));
        input = world.registry().doubleKey("input");
        result = world.registry().doubleKey("result");
        world.getDouble(h, result);
    }

    @Benchmark public double readDerived() {
        if (invalidationPercent == 100 || (invalidationPercent == 10 && ++tick % 10 == 0))
            world.setBaseDouble(h, input, ++value);
        return world.getDouble(h, result);
    }

    @TearDown public void close() { world.close(); }
}
