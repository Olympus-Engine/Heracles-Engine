package fr.olympus.heracles;

import fr.olympus.heracles.stats.*;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ContextTest {
    @Test
    void mixedRegistrySharesLegacyInstances() {
        var data = context.data();
        data.registerStatistic(new fr.olympus.heracles.register.StatisticRegistryEntry("old", Old::new));
        context.register(new Speed());
        data.createStatistic("old", owner);
        var h = context.handle(id);
        var old = context.registry().key("old", IStatistic.class);
        assertSame(context.get(h, old), data.getStatisticForStatable(id, "old"));
        context.setBaseDouble(h, context.registry().doubleKey("speed"), 3);
        data.destroyStatistic(id, "old");
        assertFalse(context.has(h, old));
        assertSame(h, context.handle(id));
    }

    static final class Old extends Statistic {}

    @Test
    void invalidInitialValueDoesNotPublishRegistry() {
        context.register(new DoubleStatistic("bad", Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, context::freeze);
        assertEquals(HeraclesContext.State.CONFIGURING, context.state());
    }

    @Test
    void nullableValuesArePresent() {
        context.register(new CustomStatistic<>("name", String.class, null, java.util.function.UnaryOperator.identity()));
        context.freeze();
        var key = context.registry().key("name", String.class);
        var h = context.attach(owner);
        context.add(h, key);
        assertTrue(context.has(h, key));
        assertNull(context.get(h, key));
    }

    static final class Speed extends DoubleStatistic {
        Speed() { super("speed", 2); }
    }

    private final UUID id = UUID.randomUUID();
    private final Statable owner = () -> id;
    private final HeraclesContext context = HeraclesContext.create();

    @Test
    void lifecycleAndIsolation() {
        context.register(new Speed());
        assertThrows(IllegalStateException.class, () -> context.attach(owner));
        assertThrows(IllegalStateException.class, () -> context.register(new Speed()));
        context.freeze();
        var key = context.registry().doubleKey("speed");
        assertSame(key, context.registry().key(Speed.class));
        assertThrows(IllegalArgumentException.class, () -> context.registry().longKey("speed"));
        assertThrows(IllegalArgumentException.class, () -> context.registry().key("unknown"));
        assertThrows(IllegalStateException.class, () -> context.register(new Speed()));
        var handle = context.attach(owner);
        assertSame(handle, context.attach(owner));
        assertThrows(IllegalStateException.class, () -> context.attach(() -> id));
        assertFalse(context.has(handle, key));
        assertThrows(MissingStatisticException.class, () -> context.getDouble(handle, key));
        context.add(handle, key);
        assertEquals(2, context.getDouble(handle, key));
        assertThrows(IllegalArgumentException.class, () -> context.setBaseDouble(handle, key, Double.NaN));
        try (var other = HeraclesContext.create()) {
            other.register(new Speed());
            other.freeze();
            assertThrows(IllegalArgumentException.class, () -> other.has(other.attach(owner), key));
            assertThrows(IllegalArgumentException.class, () -> context.has(other.attach(owner), key));
        }
        assertTrue(context.detach(id));
        assertFalse(context.detach(id));
        var fresh = context.attach(owner);
        assertThrows(IllegalStateException.class, () -> context.has(handle, key));
        context.close();
        assertThrows(IllegalStateException.class, () -> context.has(fresh, key));
        assertThrows(IllegalStateException.class, context::freeze);
    }

    @Test
    void sortedSlotsAndCopyBoundaries() {
        context.register(new LongStatistic("z", Long.MAX_VALUE) {});
        context.register(new BooleanStatistic("b", false) {});
        context.register(new LongStatistic("a", 0) {});
        context.register(new CustomStatistic<>("c", int[].class, new int[1], int[]::clone));
        context.freeze();
        var h = context.attach(owner);
        var r = context.registry();
        var z = r.longKey("z");
        assertEquals(3, z.index());
        assertEquals(1, z.slot());
        context.add(h, z);
        assertThrows(ArithmeticException.class, () -> context.addLong(h, z, 1));
        assertEquals(Long.MAX_VALUE, context.getLong(h, z));
        var b = r.booleanKey("b");
        context.add(h, b);
        assertFalse(context.getBoolean(h, b));
        assertTrue(context.remove(h, b));
        assertFalse(context.remove(h, b));
        var c = r.key("c", int[].class);
        int[] value = {4};
        context.set(h, c, value);
        value[0]++;
        context.get(h, c)[0]++;
        assertEquals(4, context.get(h, c)[0]);
    }
}
