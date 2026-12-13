package fr.olympus.heracles.benchmarks;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;

import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class LifecycleBenchmarks {
    @Benchmark
    public void createAndDestroyProfile(BenchmarkWorld world) {
        world.createProfile(world.temporary, 0);
        world.data.destroyStatistics(world.temporary);
    }
}
