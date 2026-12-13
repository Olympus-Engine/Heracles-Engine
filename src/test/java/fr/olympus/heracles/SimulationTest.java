package fr.olympus.heracles;

import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.*;
import fr.olympus.heracles.update.UpdatePolicy;
import org.junit.jupiter.api.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SimulationTest {
    static final long SECOND = 1_000_000_000L;
    final HeraclesContext w = HeraclesContext.create(new HeraclesConfiguration(8, new UpdatePolicy(16)));
    final UUID id = UUID.randomUUID();
    final ModifierSource source = new ModifierSource("aura");
    EntityHandle h;
    DoubleKey rate, hp, elapsed;

    @BeforeEach void setup() {
        w.register(new DoubleStatistic("rate", 2));
        w.register(new ResourceStatistic("hp", 0, 0, 100, "rate"));
        w.register(new TemporalStatistic("elapsed", 0, 1));
        w.freeze();
        h = w.attach(() -> id);
        rate = w.registry().doubleKey("rate");
        hp = w.registry().doubleKey("hp");
        elapsed = w.registry().doubleKey("elapsed");
        w.add(h, rate);
    }

    ModifierHandle buff(long end) {
        return w.applyModifier(h, new StatisticModifier(rate, source, "aura", ModifierOperation.ADD, 3.0,
                0, ModifierStackPolicy.REFRESH_DURATION, 0, end));
    }

    @Test void segmentsAndSaturation() {
        w.add(h, hp);
        w.add(h, elapsed);
        buff(SECOND);
        w.update(0);
        assertEquals(0, w.timeNanos());
        w.update(3 * SECOND);
        assertEquals(9, w.getDouble(h, hp));
        assertEquals(3, w.getDouble(h, elapsed));
        assertEquals(2, w.getDouble(h, rate));
        w.update(100 * SECOND);
        assertEquals(100, w.getDouble(h, hp));
        assertEquals(1, w.activeTasks());
        w.consume(h, hp, 10);
        assertEquals(2, w.activeTasks());
        w.setBaseDouble(h, rate, 0);
        assertEquals(1, w.activeTasks());
        w.remove(h, elapsed);
        assertEquals(0, w.activeTasks());
    }

    @Test void refreshAndExactDeadline() {
        var token = buff(1);
        for (long i = 2; i <= 10_000; i++) assertSame(token, buff(i));
        assertTrue(w.queuedExpirations() <= 17);
        w.update(9999);
        assertEquals(5, w.getDouble(h, rate));
        w.update(1);
        assertNull(w.modifier(h, token));
        assertEquals(0, w.queuedExpirations());
        assertThrows(IllegalArgumentException.class, () -> buff(w.timeNanos()));
    }

    @Test void oldDeadlinesNeverAffectNewGenerations() {
        w.add(h, hp);
        var token = buff(2);
        w.removeModifier(h, token);
        buff(3);
        w.detach(id);
        assertEquals(0, w.activeTasks());
        h = w.attach(() -> id);
        w.add(h, rate);
        buff(5);
        w.update(3);
        assertEquals(5, w.getDouble(h, rate));
        w.removeModifiersBySource(h, source);
        w.update(5);
        assertEquals(2, w.getDouble(h, rate));
    }

    @Test void simultaneousDeadlinesAndClockBounds() {
        assertThrows(IllegalArgumentException.class, () -> w.update(-1));
        buff(10);
        for (int i = 0; i < 50; i++) w.applyModifier(h,
                new StatisticModifier(rate, source, "stack", ModifierOperation.ADD, 1.0).withDeadline(10L));
        w.update(10);
        assertEquals(2, w.getDouble(h, rate));
        w.update(Long.MAX_VALUE - 10);
        assertThrows(ArithmeticException.class, () -> w.update(1));
        assertEquals(Long.MAX_VALUE, w.timeNanos());
    }

    @RepeatedTest(5) void randomSegmentsMatchReference(RepetitionInfo info) {
        var random = new java.util.Random(702L + info.getCurrentRepetition());
        w.add(h, hp);
        double expected = 0;
        for (int i = 0; i < 500; i++) {
            long duration = random.nextLong(1, SECOND);
            long delta = random.nextLong(1, 2 * SECOND);
            var token = buff(w.timeNanos() + duration);
            w.update(delta);
            expected = Math.min(100, expected + (2.0 * delta + 3.0 * Math.min(delta, duration)) / SECOND);
            assertEquals(expected, w.getDouble(h, hp), 1e-9);
            w.removeModifier(h, token);
            if (expected >= 80) {
                w.consume(h, hp, 70);
                expected -= 70;
            }
        }
    }

    @Test void swappingSaturatedTasksDoesNotSkipRemainingOwners() {
        var handles = new EntityHandle[300];
        for (int i = 0; i < handles.length; i++) {
            var uuid = new UUID(0, i);
            handles[i] = w.attach(() -> uuid);
            w.add(handles[i], rate);
            w.setBaseDouble(handles[i], hp, i % 2 == 0 ? 99 : 0);
        }
        w.update(SECOND);
        assertEquals(150, w.activeTasks());
        for (int i = 0; i < handles.length; i++)
            assertEquals(i % 2 == 0 ? 100 : 2, w.getDouble(handles[i], hp));
    }
}
