package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.*;
import fr.olympus.heracles.update.UpdatePolicy;
import org.openjdk.jmh.annotations.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static fr.olympus.heracles.modifier.ModifierStackPolicy.*;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class SimulationBenchmarks {
    @State(Scope.Thread)
    public static class Population {
        @Param({"0", "1", "10", "100"}) public int activePercent;
        HeraclesContext world;
        EntityHandle first;
        DoubleKey hp;

        @Setup public void setup() {
            world = HeraclesContext.create();
            world.register(new ResourceStatistic("hp", 1e15, 0, 1e15, 1));
            world.freeze();
            hp = world.registry().doubleKey("hp");
            for (int i = 0; i < 1000; i++) {
                var id = new UUID(0, i);
                var h = world.attach(() -> id);
                if (i == 0) first = h;
                world.setBaseDouble(h, hp, i < activePercent * 10 ? 0 : 1e15);
            }
            if (world.activeTasks() != activePercent * 10) throw new IllegalStateException();
        }
        @TearDown public void close() { world.close(); }
    }

    @State(Scope.Thread)
    public static class Timers {
        @Param({"16", "64", "256"}) public int threshold;
        HeraclesContext world;
        EntityHandle h;
        StatisticModifier aura;
        long deadline;

        @Setup public void setup() {
            world = HeraclesContext.create(new HeraclesConfiguration(1, new UpdatePolicy(threshold)));
            world.register(new DoubleStatistic("rate", 1));
            world.freeze();
            var id = new UUID(1, 0);
            h = world.attach(() -> id);
            var key = world.registry().doubleKey("rate");
            world.add(h, key);
            aura = new StatisticModifier(key, new ModifierSource("ring"), "speed",
                    ModifierOperation.ADD, 2.0, 0, REFRESH_DURATION, 0, null);
        }
        @TearDown public void close() { world.close(); }
    }

    @Benchmark public double updatePopulation(Population p) {
        p.world.update(16_000_000);
        return p.world.getDouble(p.first, p.hp);
    }

    @Benchmark public int refreshDeadline(Timers t) {
        t.world.applyModifier(t.h, t.aura.withDeadline(++t.deadline));
        return t.world.queuedExpirations();
    }

    @Benchmark public int expireDeadline(Timers t) {
        t.world.applyModifier(t.h, t.aura.withDeadline(++t.deadline));
        t.world.update(1);
        return t.world.queuedExpirations();
    }
}
