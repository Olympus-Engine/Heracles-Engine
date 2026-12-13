package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.stats.IStatistic;
import org.openjdk.jmh.annotations.*;

import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class ReadBenchmarks {
    @State(Scope.Thread)
    public static class AccessOrder {
        @Param({"sequential", "random"})
        public String order;
        private int[] indexes;
        private int cursor;

        @Setup
        public void prepare(BenchmarkWorld world) {
            cursor = 0;
            indexes = new int[world.entities];
            for (int i = 0; i < indexes.length; i++) {
                indexes[i] = i;
            }
            if (order.equals("random")) {
                var random = new SplittableRandom(84);
                for (int i = indexes.length - 1; i > 0; i--) {
                    int j = random.nextInt(i + 1);
                    int previous = indexes[i];
                    indexes[i] = indexes[j];
                    indexes[j] = previous;
                }
            }
        }

        int next() {
            int index = indexes[cursor++];
            if (cursor == indexes.length) {
                cursor = 0;
            }
            return index;
        }
    }

    @Benchmark
    public long statisticByUuid(BenchmarkWorld world, AccessOrder access) {
        int i = access.next();
        return ((BenchmarkWorld.Value) world.data.getStatisticForStatable(
                world.owners[i].uuid(), world.lookupIds[i])).value;
    }

    @Benchmark
    public IStatistic missingStatistic(BenchmarkWorld world, AccessOrder access) {
        int i = access.next();
        return world.data.getStatisticForStatable(world.owners[i].uuid(), "benchmark:missing");
    }

    @Benchmark
    public List<IStatistic> listByUuid(BenchmarkWorld world, AccessOrder access) {
        return world.data.getStatisticsForStatable(world.owners[access.next()].uuid());
    }

    @Benchmark
    public List<IStatistic> missingListByUuid(BenchmarkWorld world, AccessOrder access) {
        return world.data.getStatisticsForStatable(world.unknownOwners[access.next()]);
    }

    @Benchmark
    public long directValue(BenchmarkWorld world, AccessOrder access) {
        return world.directValues[access.next()].value;
    }
}
