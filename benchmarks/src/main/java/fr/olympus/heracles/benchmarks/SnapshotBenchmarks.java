package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.serialization.*;
import fr.olympus.heracles.stats.*;
import org.openjdk.jmh.annotations.*;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class SnapshotBenchmarks {
    private static void register(HeraclesContext world) {
        for (int i = 0; i < 16; i++) world.register(new DoubleStatistic("attribute-" + i, 0));
        world.freeze();
    }

    @State(Scope.Thread)
    public static class Images {
        @Param({"1", "100"}) public int entities;
        final BinaryStatisticCodec codec = new BinaryStatisticCodec();
        HeraclesContext target;
        Statable[] owners;
        StatisticSnapshot snapshot;
        byte[] binary;

        @Setup public void setup() throws IOException {
            owners = new Statable[entities];
            try (var source = HeraclesContext.create()) {
                register(source);
                for (int i = 0; i < entities; i++) {
                    var id = new UUID(0, i);
                    owners[i] = () -> id;
                    var handle = source.attach(owners[i]);
                    for (var key : source.registry().keys()) source.add(handle, key);
                }
                snapshot = source.snapshots().capture();
                binary = codec.encode(snapshot);
            }
            target = HeraclesContext.create();
            register(target);
        }

        @TearDown public void close() { target.close(); }
    }

    @State(Scope.Thread)
    public static class Deltas {
        @Param({"0", "1", "16"}) public int changedKeys;
        HeraclesContext world;
        EntityHandle owner;
        DoubleKey[] keys;
        ReplicationCursor cursor;
        double value;

        @Setup public void setup() {
            world = HeraclesContext.create();
            register(world);
            var id = new UUID(0, 0);
            owner = world.attach(() -> id);
            keys = world.registry().keys().stream().map(DoubleKey.class::cast).toArray(DoubleKey[]::new);
            for (var key : keys) world.add(owner, key);
            cursor = world.snapshots().delta(owner.uuid(), null).cursor();
        }

        @TearDown public void close() { world.close(); }
    }

    @Benchmark public byte[] encodeSnapshot(Images images) throws IOException {
        return images.codec.encode(images.snapshot);
    }

    @Benchmark public StatisticSnapshot decodeSnapshot(Images images) throws IOException {
        return images.codec.decode(images.binary);
    }

    @Benchmark public ImportReport restoreSnapshot(Images images) {
        return images.target.snapshots().restore(images.snapshot, id -> images.owners[(int) id.getLeastSignificantBits()],
                ImportMode.STRICT);
    }

    @Benchmark public StatisticDelta readDelta(Deltas state) {
        double value = ++state.value;
        for (int i = 0; i < state.changedKeys; i++) state.world.setBaseDouble(state.owner, state.keys[i], value);
        var delta = state.world.snapshots().delta(state.owner.uuid(), state.cursor);
        state.cursor = delta.cursor();
        return delta;
    }
}
