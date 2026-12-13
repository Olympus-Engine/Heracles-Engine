package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.assignment.*;
import fr.olympus.heracles.stats.*;
import org.openjdk.jmh.annotations.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class AssignmentBenchmarks {
    private record Owner(UUID uuid, Set<String> groups) implements GroupedStatable {}
    private final Owner[] owners = new Owner[512];
    private final Set<String> base = Set.of("base");
    private final Set<String> full = Set.of("full");
    private HeraclesContext world;
    private EntityHandle persistent;
    private int index;

    @Setup
    public void setup() {
        world = HeraclesContext.create();
        var first = new HashSet<String>();
        var second = new HashSet<String>();
        for (int i = 0; i < 32; i++) {
            var id = "metric" + i;
            world.register(new DoubleStatistic(id, i));
            (i < 16 ? first : second).add(id);
        }
        world.registerProfile(new StatisticProfile("base", Set.of(), first, Map.of(), 0));
        world.registerProfile(new StatisticProfile("full", base, second, Map.of(), 0));
        world.freeze();
        for (int i = 0; i < owners.length; i++) owners[i] = new Owner(new UUID(0, i), Set.of("g" + i));
        persistent = world.attach(new Owner(new UUID(1, 0), Set.of()), base);
    }

    private EntityHandle cycle(Owner owner) {
        var handle = world.attach(owner, full);
        world.detach(owner.uuid());
        return handle;
    }

    @Benchmark public EntityHandle cachedAttachDetach() { return cycle(owners[0]); }

    @Benchmark public EntityHandle uncachedAttachDetach() {
        return cycle(owners[index++ & (owners.length - 1)]);
    }

    @Benchmark public EntityHandle reconcile() {
        world.reconcile(persistent, (index++ & 1) == 0 ? full : base, RemovalPolicy.REMOVE);
        return persistent;
    }

    @TearDown public void close() { world.close(); }
}
