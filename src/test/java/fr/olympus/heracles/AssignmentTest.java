package fr.olympus.heracles;

import fr.olympus.heracles.assignment.*;
import fr.olympus.heracles.profilefixture.Fixtures.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AssignmentTest {
    private final HeraclesContext world = HeraclesContext.create();
    private final Actor actor = new Actor() {};

    @StatisticAnnotation(id = "visible", autoAttach = true)
    static class Visible extends BooleanStatistic {
        Visible() { super(false); }
    }

    @Test
    void scansInEitherOrderAndSupportsExplicitAutomaticDefaults() {
        for (var first : List.of(RegisterType.PROFILES, RegisterType.STATS)) {
            try (var w = HeraclesContext.create()) {
                w.autoRegister(first, Actor.class.getPackageName());
                w.autoRegister(first == RegisterType.STATS ? RegisterType.PROFILES : RegisterType.STATS,
                        Actor.class.getPackageName());
                w.register(new Visible());
                w.freeze();
                var h = w.attach(actor, Set.of("child"));
                assertFalse(w.getBoolean(h, w.registry().booleanKey("visible")));
                assertEquals(7, w.getLong(h, w.registry().longKey("power")));
                assertThrows(IllegalStateException.class, () -> w.registerProfile(new Child()));
                Statable unrelated = new Statable() {
                    final UUID id = UUID.randomUUID();
                    public UUID uuid() { return id; }
                };
                var other = w.attach(unrelated, Set.of("child"));
                assertFalse(w.has(other, w.registry().doubleKey("health")));
                assertFalse(w.has(other, w.registry().key("armor")));
            }
        }
    }

    @Test
    void validatesSelectorsAndConflictingParentsBeforePublishing() {
        world.register(new Health());
        assertThrows(IllegalArgumentException.class, world::freeze);
        world.register(new Power());
        world.registerProfile(new Base());
        world.registerProfile(new StatisticProfile("other", Map.of("power", 5L)));
        world.registerProfile(new StatisticProfile("conflict", Set.of("base", "other"), Set.of(), Map.of(), 0));
        assertThrows(IllegalArgumentException.class, world::freeze);
        assertEquals(HeraclesContext.State.CONFIGURING, world.state());
    }

    @Test
    void rollbackPreservesExistingValuesAndManualAssignments() {
        world.register(new Power());
        world.register(new LongStatistic("manual", 2));
        world.registerProfile(new Base());
        world.data().registerStatistic(new StatisticRegistryEntry("bad", () -> null));
        world.registerProfile(new StatisticProfile("bad", Set.of(), Set.of("bad"), Map.of(), 0));
        world.freeze();
        var h = world.attach(actor, Set.of("base"));
        var power = world.registry().longKey("power");
        var manual = world.registry().longKey("manual");
        world.setBaseLong(h, power, 42);
        world.add(h, manual);
        assertThrows(IllegalStateException.class, () -> world.reconcile(h, Set.of("bad"), RemovalPolicy.REMOVE));
        assertEquals(42, world.getLong(h, power));
        assertEquals(Set.of("base"), h.profiles());
        world.reconcile(h, Set.of(), RemovalPolicy.REMOVE);
        assertFalse(world.has(h, power));
        assertEquals(2, world.getLong(h, manual));
    }

    @Test
    void scannedSelectorsInheritanceOverridesAndReconciliation() {
        world.autoRegister(RegisterType.ALL, Actor.class.getPackageName());
        world.freeze();
        var r = world.registry();
        var health = r.doubleKey("health");
        var power = r.longKey("power");
        var armor = r.key("armor");
        var child = Set.of("child");
        var h = world.attach(actor, child, Map.of("power", 9L));
        assertEquals(9, world.getLong(h, power));
        assertEquals(100, world.getDouble(h, health));
        assertTrue(world.has(h, armor));
        assertSame(h, world.attach(actor, child));
        assertThrows(IllegalStateException.class, () -> world.attach(actor));
        actor.groups = Set.of("blue");
        world.reconcile(h, child, RemovalPolicy.REMOVE);
        assertFalse(world.has(h, health));
        assertTrue(world.has(h, armor));
        assertEquals(9, world.getLong(h, power));
        actor.groups = Set.of("red", "Blue");
        world.reconcile(h, child, RemovalPolicy.REMOVE);
        assertEquals(100, world.getDouble(h, health));
        world.reconcile(h, Set.of(), RemovalPolicy.KEEP);
        assertTrue(world.has(h, health));
        world.detach(actor.uuid());
        assertTrue(world.data().getLoadedStatistics().isEmpty());
        assertNull(world.handle(actor.uuid()));
        var fresh = world.attach(actor);
        assertFalse(world.has(fresh, health));
        assertFalse(world.has(fresh, power));
        world.reconcile(fresh, child, RemovalPolicy.REMOVE);
        assertEquals(7, world.getLong(fresh, power));
    }

    @Test
    void conflictsAndPriorityAreIndependentOfRegistrationOrder() {
        for (int seed = 0; seed < 10; seed++) {
            try (var w = HeraclesContext.create()) {
                var profiles = new ArrayList<>(List.of(new Base(), new Second(), new Child(),
                        new StatisticProfile("other", Map.of("power", 6L)),
                        new StatisticProfile("high", Set.of(), Set.of(), Map.of("power", 8L), 2)));
                Collections.shuffle(profiles, new Random(seed));
                profiles.forEach(w::registerProfile);
                w.register(new Power());
                w.freeze();
                assertThrows(IllegalArgumentException.class, () -> w.attach(actor, Set.of("base", "other")));
                assertNull(w.handle(actor.uuid()));
                var h = w.attach(actor, Set.of("base", "high", "other"));
                assertEquals(8, w.getLong(h, w.registry().longKey("power")));
            }
        }
    }

    @Test
    void failedFactoriesNeverPublishPartialState() {
        world.register(new Power());
        world.data().registerStatistic(new StatisticRegistryEntry("z", () -> { throw new IllegalStateException(); }));
        world.registerProfile(new StatisticProfile("bad", Set.of(), Set.of("power", "z"), Map.of(), 0));
        world.freeze();
        assertThrows(IllegalStateException.class, () -> world.attach(actor, Set.of("bad")));
        assertNull(world.handle(actor.uuid()));
        assertThrows(IllegalArgumentException.class, () -> world.attach(actor, Set.of(), Map.of("power", 1.5)));
        var h = world.attach(actor);
        assertThrows(IllegalStateException.class, () -> world.reconcile(h, Set.of("bad"), RemovalPolicy.REMOVE));
        assertFalse(world.has(h, world.registry().longKey("power")));
        assertSame(h, world.attach(actor));
    }

    @Test
    void invalidGraphsNeverFreeze() {
        for (var profile : List.of(new StatisticProfile("bad", Map.of("missing", 1)),
                new StatisticProfile("bad", Set.of("missing"), Set.of(), Map.of(), 0),
                new StatisticProfile("bad", Set.of("loop"), Set.of(), Map.of(), 0))) {
            try (var w = HeraclesContext.create()) {
                w.registerProfile(profile);
                w.registerProfile(new StatisticProfile("loop", Set.of("bad"), Set.of(), Map.of(), 0));
                assertThrows(IllegalArgumentException.class, w::freeze);
                assertEquals(HeraclesContext.State.CONFIGURING, w.state());
            }
        }
    }
}
