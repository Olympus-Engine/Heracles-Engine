package fr.olympus.heracles.benchmarks;

import fr.olympus.heracles.register.StatisticRegistryEntry;
import fr.olympus.heracles.resources.HeraclesData;
import fr.olympus.heracles.stats.Statable;
import fr.olympus.heracles.stats.Statistic;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.SplittableRandom;
import java.util.UUID;

@State(Scope.Thread)
public class BenchmarkWorld {
    @Param({"100", "1000", "10000", "100000"})
    public int entities;

    @Param({"10", "20", "64"})
    public int statistics;

    @Param({"homogeneous", "heterogeneous"})
    public String profile;

    HeraclesData data;
    Entity[] owners;
    UUID[] unknownOwners;
    String[] ids;
    String[] lookupIds;
    Value[] directValues;
    Entity temporary;
    private boolean heterogeneous;

    @Setup
    public void populate() {
        heterogeneous = profile.equals("heterogeneous");
        data = new HeraclesData();
        ids = new String[heterogeneous ? statistics * 2 : statistics];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = "benchmark:stat-" + i;
            data.registerStatistic(new StatisticRegistryEntry(ids[i], Value::new));
        }

        var random = new SplittableRandom(42);
        owners = new Entity[entities];
        unknownOwners = new UUID[entities];
        lookupIds = new String[entities];
        directValues = new Value[entities];
        for (int i = 0; i < entities; i++) {
            owners[i] = new Entity(new UUID(random.nextLong(), i));
            unknownOwners[i] = new UUID(0, -1L - i);
            int offset = heterogeneous ? (i % 2) * statistics : 0;
            createProfile(owners[i], offset);
            lookupIds[i] = ids[offset + i % statistics];
            directValues[i] = (Value) data.getStatisticForStatable(owners[i], lookupIds[i]);
            directValues[i].value = random.nextLong(1, Long.MAX_VALUE);
        }
        temporary = new Entity(new UUID(0, Long.MIN_VALUE));
    }

    void createProfile(Entity entity, int offset) {
        for (int i = 0; i < statistics; i++) {
            data.createStatistic(ids[offset + i], entity);
        }
    }

    record Entity(UUID uuid) implements Statable {
    }

    static final class Value extends Statistic {
        long value;
    }
}
