package fr.olympus.heracles;

import fr.olympus.heracles.assignment.*;
import fr.olympus.heracles.calculation.CalculationContext;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CalculationTest {
    final HeraclesContext w = HeraclesContext.create();
    final UUID id = UUID.randomUUID();
    final Statable owner = () -> id;
    final ModifierSource source = new ModifierSource("ring");
    DoubleKey key(String id) { return w.registry().doubleKey(id); }
    double get(EntityHandle h, String id) { return w.getDouble(h, key(id)); }
    void profile(String... ids) {
        w.registerProfile(new StatisticProfile("all", Set.of(), Set.of(ids), Map.of(), 0));
        w.freeze();
    }
    EntityHandle attach() { return w.attach(owner, Set.of("all")); }

    @Test void nestedCalculationsCannotReuseAnotherFormulasView() {
        CalculationContext[] captured = new CalculationContext[1];
        w.register(new DoubleStatistic("secret", 8));
        w.register(new DerivedStatistic("inner", Set.of(), c -> {
            assertThrows(IllegalStateException.class, () -> captured[0].getDouble("secret"));
            return 2;
        }));
        w.register(new DerivedStatistic("outer", Set.of("secret", "inner"), c -> {
            captured[0] = c;
            return c.getDouble("inner") + c.getDouble("secret");
        }));
        profile("outer", "inner", "secret");
        assertEquals(10, get(attach(), "outer"));
        assertThrows(IllegalStateException.class, () -> captured[0].getDouble("secret"));
    }

    @Test void externalInvalidationAndThresholdUseOnlyDeclaredInputs() {
        int[] bonus = {2};
        w.register(new BooleanStatistic("enabled", true));
        w.register(new ResourceStatistic("energy", 5, 0, 5, 1));
        w.register(new DerivedStatistic("active", Set.of("enabled", "energy"),
                c -> c.getBoolean("enabled") && c.getDouble("energy") >= 3 ? bonus[0] : 0));
        profile("energy", "enabled", "active");
        var h = attach();
        assertEquals(2, get(h, "active"));
        bonus[0] = 4;
        assertEquals(2, get(h, "active"));
        w.invalidateDerived(h, key("active"));
        assertEquals(4, get(h, "active"));
        w.consume(h, key("energy"), 2);
        assertEquals(4, get(h, "active"));
        w.consume(h, key("energy"), 1);
        assertEquals(0, get(h, "active"));
        w.restore(h, key("energy"), 1);
        assertEquals(4, get(h, "active"));
        w.setBaseBoolean(h, w.registry().booleanKey("enabled"), false);
        assertEquals(0, get(h, "active"));
    }

    @Test void manualAssignmentValidatesAndRollsBackCapacityModifiers() {
        w.register(new DoubleStatistic("cap", 10));
        w.register(new ResourceStatistic("ammo", 4, 1, "cap", CapacityPolicy.FILL));
        w.register(new TemporalStatistic("elapsed", 0, 1));
        w.freeze();
        var h = w.attach(owner);
        var ammo = key("ammo");
        var cap = key("cap");
        assertThrows(IllegalStateException.class, () -> w.add(h, ammo));
        assertFalse(w.has(h, ammo));
        w.add(h, cap);
        w.add(h, ammo);
        assertEquals(4, get(h, "ammo"));
        assertThrows(IllegalArgumentException.class, () -> w.applyModifier(h,
                new StatisticModifier(ammo, source, "bonus", ModifierOperation.ADD, 1.0)));
        assertThrows(IllegalArgumentException.class, () -> w.applyModifier(h,
                new StatisticModifier(cap, source, "bonus", ModifierOperation.ADD, -10.0)));
        assertEquals(10, w.capacity(h, ammo));
        assertEquals(4, get(h, "ammo"));
        var token = w.applyModifier(h, new StatisticModifier(cap, source, "bonus", ModifierOperation.ADD, 3.0));
        assertEquals(13, get(h, "ammo"));
        w.removeModifier(h, token);
        assertEquals(10, get(h, "ammo"));
        w.add(h, key("elapsed"));
        assertEquals(0, get(h, "elapsed"));
    }

    @Test void reconcileChainedResourcesInTopologicalOrderAndRejectInvalidStrategy() {
        w.register(new ResourceStatistic("a", 9, 0, "b"));
        w.register(new ResourceStatistic("b", 9, 0, "cap", (value, min, oldMax, max) ->
                max > 10 ? Double.NaN : Math.min(max, value)));
        w.register(new DoubleStatistic("cap", 10));
        profile("a", "b", "cap");
        var h = attach();
        w.setBaseDouble(h, key("cap"), 5);
        assertEquals(5, get(h, "a"));
        assertEquals(5, get(h, "b"));
        assertThrows(IllegalArgumentException.class, () -> w.setBaseDouble(h, key("cap"), 11));
        assertEquals(5, get(h, "cap"));
        assertEquals(5, w.capacity(h, key("a")));
        assertTrue(w.tryConsume(h, Map.of(key("b"), 3.0, key("a"), 1.0)));
        assertEquals(2, get(h, "a"));
    }

    @Test void diamondCachesAndInvalidatesOnlyAffectedEntities() {
        int[] calls = {0};
        w.register(new DoubleStatistic("x", 2));
        w.register(new DerivedStatistic("a", Set.of("x"), c -> {
            calls[0]++;
            return c.getDouble("x") * 2;
        }, true));
        w.register(new DerivedStatistic("b", Set.of("a"), c -> c.getBaseDouble("a") + 1));
        w.register(new DerivedStatistic("c", Set.of("a"), c -> c.getDouble("a") + 2));
        w.register(new DerivedStatistic("d", Set.of("b", "c"), c -> c.getDouble("b") + c.getDouble("c")));
        profile("x", "a", "b", "c", "d");
        var h = attach();
        var otherId = UUID.randomUUID();
        var other = w.attach(() -> otherId, Set.of("all"));
        assertEquals(0, calls[0]);
        assertEquals(11, get(h, "d"));
        assertEquals(11, w.get(h, key("d")));
        assertEquals(1, calls[0]);
        assertEquals(11, get(other, "d"));
        w.setBaseDouble(h, key("x"), 3);
        assertEquals(15, get(h, "d"));
        assertEquals(11, get(other, "d"));
        assertEquals(3, calls[0]);
        var token = w.applyModifier(h, new StatisticModifier(key("a"), source, "bonus", ModifierOperation.ADD, 5.0));
        assertEquals(20, get(h, "d"));
        w.removeModifier(h, token);
        assertEquals(15, get(h, "d"));
        assertThrows(IllegalStateException.class, () -> w.remove(h, key("x")));
        assertThrows(IllegalArgumentException.class, () -> w.setBaseDouble(h, key("a"), 1));
        assertThrows(IllegalArgumentException.class, () -> w.applyModifier(h,
                new StatisticModifier(key("d"), source, "bonus", ModifierOperation.ADD, 2.0)));
    }

    @Test void cyclesAndMissingReferences() {
        w.register(new DerivedStatistic("a", Set.of("b"), c -> 0));
        assertThrows(IllegalArgumentException.class, w::freeze);
        w.register(new DerivedStatistic("b", Set.of("a"), c -> 0));
        assertTrue(assertThrows(IllegalArgumentException.class, w::freeze).getMessage().contains("a -> b -> a"));
    }

    @Test void missingDependencyRollsBackAttachmentAndProfileChanges() {
        w.register(new DoubleStatistic("x", 4));
        w.register(new DerivedStatistic("d", Set.of("x"), c -> c.getDouble("x")));
        w.registerProfile(new StatisticProfile("bad", Set.of(), Set.of("d"), Map.of(), 0));
        profile("x", "d");
        assertThrows(IllegalStateException.class, () -> w.attach(owner, Set.of("bad")));
        assertNull(w.handle(id));
        var h = attach();
        assertThrows(IllegalStateException.class, () -> w.reconcile(h, Set.of("bad"), RemovalPolicy.REMOVE));
        assertEquals(4, get(h, "d"));
    }

    @Test void failedOrUnauthorizedFormulaNeverCaches() {
        var attempts = new int[1];
        w.register(new DoubleStatistic("x", 7));
        w.register(new DerivedStatistic("retry", Set.of(), c -> attempts[0]++ == 0 ? Double.NaN : 8));
        w.register(new DerivedStatistic("bad", Set.of(), c -> c.getDouble("x")));
        w.register(new DerivedStatistic("impure", Set.of(), c -> {
            w.setBaseDouble(w.handle(id), key("x"), 9);
            return 0;
        }));
        profile("x", "retry", "bad", "impure");
        var h = attach();
        assertThrows(IllegalArgumentException.class, () -> get(h, "retry"));
        assertEquals(8, get(h, "retry"));
        assertThrows(IllegalArgumentException.class, () -> get(h, "bad"));
        assertThrows(IllegalStateException.class, () -> get(h, "impure"));
        assertEquals(7, get(h, "x"));
    }

    @Test void immediateCapacityAndAtomicCosts() {
        w.register(new LongStatistic("level", 10));
        w.register(new DerivedStatistic("max", Set.of("level"), c -> c.getLong("level") * 10, true));
        w.register(new ResourceStatistic("hp", 80, 0, "max", CapacityPolicy.KEEP_RATIO));
        w.register(new ResourceStatistic("mana", 90, 0, "max"));
        profile("hp", "mana", "level", "max");
        var h = attach();
        var level = w.registry().longKey("level");
        var hp = key("hp");
        var mana = key("mana");
        w.setBaseLong(h, level, 5);
        assertEquals(40, get(h, "hp"));
        assertEquals(50, get(h, "mana"));
        w.setBaseLong(h, level, 10);
        assertEquals(80, get(h, "hp"));
        assertEquals(50, get(h, "mana"));
        w.applyModifier(h, new StatisticModifier(key("max"), source, "bonus", ModifierOperation.ADD, -50.0));
        assertEquals(40, get(h, "hp"));
        assertFalse(w.tryConsume(h, Map.of(hp, 30.0, mana, 51.0)));
        assertEquals(40, get(h, "hp"));
        assertTrue(w.tryConsume(h, Map.of(hp, 40.0, mana, 1.0)));
        assertEquals(0, get(h, "hp"));
        assertEquals(49, get(h, "mana"));
        assertFalse(w.tryConsume(h, hp, 1));
        w.restore(h, hp, 1000);
        assertEquals(50, get(h, "hp"));
        w.removeModifiersBySource(h, source);
        assertEquals(100, get(h, "hp"));
        assertThrows(IllegalArgumentException.class, () -> w.setBaseLong(h, level, -1));
        assertEquals(10, w.getLong(h, level));
        assertEquals(100, get(h, "hp"));
    }

    @Test void limitsCountersAndFixedResource() {
        w.register(new ResourceStatistic("charge", 5, 2, 10));
        w.register(new CounterStatistic("count", 8, 0, 10, 4, 3, CounterStatistic.Overflow.SATURATE));
        w.register(new CounterStatistic("exact", Long.MAX_VALUE));
        profile("charge", "count", "exact");
        var h = attach();
        var count = w.registry().longKey("count");
        w.increment(h, count);
        assertEquals(10, w.getLong(h, count));
        w.decrement(h, count);
        assertEquals(7, w.getLong(h, count));
        assertThrows(ArithmeticException.class, () -> w.increment(h, w.registry().longKey("exact")));
        var charge = key("charge");
        w.consume(h, charge, 3);
        assertFalse(w.tryConsume(h, charge, 1));
        assertThrows(IllegalArgumentException.class, () -> w.restore(h, charge, -1));
        w.setCurrent(h, charge, 50);
        assertEquals(10, get(h, "charge"));
    }
}
