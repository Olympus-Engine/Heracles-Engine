package fr.olympus.heracles.benchmarks;

import org.openjdk.jmh.annotations.*;

import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class UpdateBenchmarks {
    @State(Scope.Thread)
    public static class ActiveValues {
        @Param({"1", "10", "100"})
        public int activePercent;

        int stride;

        @Setup
        public void prepare() {
            stride = 100 / activePercent;
        }
    }

    @Benchmark
    public long updateActiveValues(BenchmarkWorld world, ActiveValues active) {
        long checksum = 0;
        for (int i = 0; i < world.entities; i += active.stride) {
            var value = (BenchmarkWorld.Value) world.data.getStatisticForStatable(
                    world.owners[i].uuid(), world.lookupIds[i]);
            checksum += ++value.value;
        }
        return checksum;
    }
}
