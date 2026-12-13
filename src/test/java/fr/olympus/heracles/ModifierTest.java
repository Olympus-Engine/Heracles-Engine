package fr.olympus.heracles;

import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import org.junit.jupiter.api.*;
import java.util.UUID;
import static fr.olympus.heracles.modifier.ModifierOperation.*;
import static fr.olympus.heracles.modifier.ModifierStackPolicy.*;
import static org.junit.jupiter.api.Assertions.*;

class ModifierTest {
    final HeraclesContext world = HeraclesContext.create();
    final ModifierSource gear = new ModifierSource("gear");
    final ModifierSource skill = new ModifierSource("skill");
    final UUID id = UUID.randomUUID();
    DoubleKey hp;
    LongKey xp;
    EntityHandle h;

    @BeforeEach void setup() {
        world.register(new DoubleStatistic("hp", 100) {
            public double minimum() { return -50; }
            public double maximum() { return 250; }
        });
        world.register(new LongStatistic("xp", 0));
        world.freeze();
        hp = world.registry().doubleKey("hp");
        xp = world.registry().longKey("xp");
        h = world.attach(() -> id);
        world.add(h, hp);
        world.add(h, xp);
    }

    ModifierHandle add(ModifierOperation op, double amount) {
        return world.applyModifier(h, new StatisticModifier(hp, gear, "all", op, amount));
    }

    ModifierHandle stack(ModifierStackPolicy policy, double value, int priority, long deadline) {
        return world.applyModifier(h, new StatisticModifier(hp, skill, "buff", ADD, value,
                priority, policy, 2, deadline));
    }

    double read() { return world.getDouble(h, hp); }

    @Test void reusableDefinitionSurvivesReconciliationOnlyForCommonKeys() {
        try (var context = HeraclesContext.create()) {
            context.autoRegister(RegisterType.MODIFIERS, "fr.olympus.heracles.modifierfixture");
            context.register(new LongStatistic("xp", 0));
            context.registerProfile(new fr.olympus.heracles.assignment.StatisticProfile("hero", java.util.Map.of("xp", 8L)));
            context.freeze();
            var profile = java.util.Set.of("hero");
            var entity = context.attach(() -> id, profile);
            var key = context.registry().longKey("xp");
            var token = context.applyModifier(entity, "bonus", gear);
            var remove = fr.olympus.heracles.assignment.RemovalPolicy.REMOVE;
            context.reconcile(entity, profile, remove);
            assertEquals(13, context.getLong(entity, key));
            context.reconcile(entity, java.util.Set.of(), remove);
            assertNull(context.modifier(entity, token));
            context.reconcile(entity, profile, remove);
            assertEquals(8, context.getLong(entity, key));
        }
    }

    @Test void sourceRemovalIsAtomicAcrossKeys() {
        add(ADD, 5);
        world.setBaseLong(h, xp, Long.MAX_VALUE);
        world.applyModifier(h, new StatisticModifier(xp, gear, "xp", MULTIPLY, 0L));
        var doubling = world.applyModifier(h, new StatisticModifier(xp, skill, "xp", MULTIPLY, 2L));
        assertThrows(ArithmeticException.class, () -> world.removeModifiersBySource(h, gear));
        assertEquals(105, read());
        assertEquals(0, world.getLong(h, xp));
        assertTrue(world.removeModifier(h, doubling));
        assertEquals(2, world.removeModifiersBySource(h, gear));
        assertEquals(Long.MAX_VALUE, world.getLong(h, xp));
    }

    @Test void rejectedBaseWritePreservesCacheAndOtherEntities() {
        var token = add(MULTIPLY, 2);
        assertThrows(IllegalArgumentException.class, () -> world.setBaseDouble(h, hp, Double.MAX_VALUE));
        assertEquals(100, world.getBaseDouble(h, hp));
        assertEquals(200, read());
        var otherId = UUID.randomUUID();
        var other = world.attach(() -> otherId);
        world.add(other, hp);
        world.applyModifier(other, new StatisticModifier(hp, skill, "all", ADD, 5.0));
        assertFalse(world.removeModifier(other, token));
        assertEquals(105, world.getDouble(other, hp));
        assertEquals(200, read());
    }

    @Test void orderCacheAndBase() {
        add(MULTIPLY, 1.5);
        add(ADD_PERCENT, .15);
        add(ADD, 20);
        assertEquals(202.5, read());
        assertEquals(202.5, world.get(h, hp));
        assertEquals(100, world.getBaseDouble(h, hp));
        world.setBaseDouble(h, hp, 0);
        assertEquals(30, read());
        add(SUBTRACT, 100);
        assertEquals(-50, read());
        assertEquals(4, world.removeModifiersBySource(h, gear));
        assertEquals(0, read());
        world.setBaseDouble(h, hp, 300);
        assertEquals(250, read());
        assertEquals(300, world.getBaseDouble(h, hp));
    }

    @Test void overrideAndConflictingBounds() {
        world.applyModifier(h, new StatisticModifier(hp, skill, "first", OVERRIDE, 12.0, 3, STACK, 0, null));
        add(OVERRIDE, 7);
        assertEquals(12, read());
        world.applyModifier(h, new StatisticModifier(hp, skill, "first", OVERRIDE, -20.0, 3, STACK, 0, null));
        assertEquals(-20, read());
        add(CLAMP_MIN, 0);
        assertThrows(IllegalArgumentException.class, () -> add(CLAMP_MAX, -1));
        assertThrows(IllegalArgumentException.class, () -> add(CLAMP_MIN, 251));
        assertEquals(0, read());
        assertEquals(2, world.removeModifierGroup(h, hp, "first"));
        assertEquals(7, read());
    }

    @Test void stackingAndIdentity() {
        var old = stack(UNIQUE, 5, 0, 1);
        assertThrows(IllegalStateException.class, () -> stack(UNIQUE, 8, 0, 2));
        assertThrows(IllegalStateException.class, () -> stack(STACK, 8, 0, 2));
        assertTrue(world.removeModifier(h, old));
        assertFalse(world.removeModifier(h, old));
        old = stack(REPLACE, 2, 0, 1);
        stack(REPLACE, 9, 0, 2);
        assertFalse(world.removeModifier(h, old));
        assertEquals(109, read());
        world.removeModifiersBySource(h, skill);
        var token = stack(REFRESH_DURATION, 2, 0, 1);
        assertSame(token, stack(REFRESH_DURATION, 9, 0, 3));
        assertEquals(3L, world.modifier(h, token).expiresAt());
        assertEquals(102, read());
        world.removeModifiersBySource(h, skill);
        stack(LIMITED_STACK, 1, 0, 1);
        stack(LIMITED_STACK, 2, 0, 1);
        assertThrows(IllegalStateException.class, () -> stack(LIMITED_STACK, 3, 0, 1));
        assertEquals(103, read());
    }

    @Test void strongestAndWeakest() {
        for (var policy : new ModifierStackPolicy[]{KEEP_HIGHEST, KEEP_LOWEST}) {
            stack(policy, -3, 0, 1);
            stack(policy, 5, 0, 2);
            stack(policy, 1, 0, 3);
            assertEquals(policy == KEEP_HIGHEST ? 105 : 97, read());
            world.removeModifierGroup(h, hp, "buff");
        }
    }

    @Test void exactLongAndOverflow() {
        long large = (1L << 54) + 1;
        world.setBaseLong(h, xp, large);
        world.applyModifier(h, new StatisticModifier(xp, gear, "xp", ADD, 2L));
        assertEquals(large + 2, world.getLong(h, xp));
        world.addLong(h, xp, 1);
        assertEquals(large + 3, world.get(h, xp));
        assertThrows(ArithmeticException.class, () -> world.applyModifier(h,
                new StatisticModifier(xp, gear, "xp", MULTIPLY, Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class, () -> new StatisticModifier(xp, gear, "xp", ADD_PERCENT, 1L));
        assertThrows(IllegalArgumentException.class, () -> add(MULTIPLY, Double.MAX_VALUE));
        assertEquals(100, read());
    }

    @Test void removalAndDetachDiscardEffects() {
        var token = add(ADD, 3);
        world.remove(h, hp);
        assertThrows(MissingStatisticException.class, () -> add(ADD, 3));
        world.add(h, hp);
        assertEquals(100, read());
        assertFalse(world.removeModifier(h, token));
        add(ADD, 4);
        world.detach(id);
        h = world.attach(() -> id);
        world.add(h, hp);
        assertEquals(100, read());
    }
}
