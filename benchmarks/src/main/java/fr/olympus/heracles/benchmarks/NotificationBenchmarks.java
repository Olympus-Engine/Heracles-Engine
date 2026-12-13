package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.concurrent.*;
import fr.olympus.heracles.event.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.*;
import org.openjdk.jmh.annotations.*;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class NotificationBenchmarks {
    @State(Scope.Thread)
    public static class Writes {
        @Param({"none", "target", "unrelated", "final", "all"}) public String delivery;
        HeraclesContext world;
        EntityHandle h;
        DoubleKey key;
        long seen;
        int value;
        Runnable writes;

        @Setup public void setup() {
            world = HeraclesContext.create();
            world.register(new DoubleStatistic("rate", 1));
            world.register(new DoubleStatistic("other", 2));
            world.freeze();
            var id = new UUID(0, 1);
            h = world.attach(() -> id);
            key = world.registry().doubleKey("rate");
            world.add(h, key);
            var other = world.registry().doubleKey("other");
            world.add(h, other);
            if (!delivery.equals("none"))
                world.on(StatisticChangedEvent.class, delivery.equals("unrelated") ? other : key, event -> seen++);
            writes = () -> {
                for (int i = 0; i < 8; i++) world.setBaseDouble(h, key, ++value);
            };
        }
        @TearDown public void close() { world.close(); }
    }

    @State(Scope.Thread)
    public static class Commands {
        @Param({"false", "true"}) public boolean future;
        HeraclesContext world;
        WorldCommand.AddLong command;
        UUID id;

        @Setup public void setup() {
            world = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE));
            world.register(new CounterStatistic("xp", 0));
            world.freeze();
            id = new UUID(0, 1);
            world.add(world.attach(() -> id), world.registry().longKey("xp"));
            command = new WorldCommand.AddLong(id, "xp", 1);
        }
        @TearDown public void close() { world.close(); }
    }

    @Benchmark public double eightWrites(Writes state) {
        switch (state.delivery) {
            case "final" -> state.world.batch(NotificationMode.FINAL, state.writes);
            case "all" -> state.world.batch(NotificationMode.ALL, state.writes);
            default -> state.writes.run();
        }
        return state.world.getDouble(state.h, state.key) + state.seen;
    }

    @Benchmark public ReadSnapshot drainCommands(Commands state) {
        for (int i = 0; i < 32; i++) {
            if (state.future) state.world.submit(state.command);
            else state.world.enqueue(state.command);
        }
        state.world.update(0);
        return state.world.snapshot(state.id);
    }
}
