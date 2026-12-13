package fr.olympus.heracles;

import fr.olympus.heracles.event.*;
import fr.olympus.heracles.listenerfixture.Observer;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import fr.olympus.heracles.modifier.*;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EventTest {
    final HeraclesContext w = HeraclesContext.create();
    final List<StatisticEvent> events = new ArrayList<>();
    final UUID owner = UUID.randomUUID();
    DoubleKey hp, rate;
    EntityHandle h;

    @BeforeEach void setup() {
        w.register(new ResourceStatistic("hp", 50, 0, 100));
        w.register(new DoubleStatistic("rate", 2));
        w.autoRegister(RegisterType.LISTENERS, Observer.class.getPackageName());
        w.freeze();
        Observer.calls = 0;
        hp = w.registry().doubleKey("hp");
        rate = w.registry().doubleKey("rate");
        h = w.attach(() -> owner);
        w.add(h, hp);
        w.add(h, rate);
    }

    @Test void finalValuesAndAllIntermediateThresholds() {
        w.on(StatisticChangedEvent.class, hp, events::add);
        var crossings = new ArrayList<ThresholdCrossedEvent>();
        w.onThreshold(hp, 60, crossings::add);
        w.batch(NotificationMode.FINAL, () -> {
            w.setCurrent(h, hp, 60);
            w.setCurrent(h, hp, 80);
            w.setCurrent(h, hp, 40);
            assertTrue(events.isEmpty());
        });
        assertEquals(2, events.size());
        var base = (StatisticChangedEvent) events.getFirst();
        assertEquals(ValueKind.BASE, base.kind());
        assertEquals(50.0, base.previous());
        assertEquals(40.0, base.current());
        assertEquals(1, Observer.calls);
        assertEquals(2, crossings.size());
        assertTrue(crossings.getFirst().rising());
        assertFalse(crossings.getLast().rising());
        w.batch(NotificationMode.ALL, () -> {
            w.restore(h, hp, 10);
            w.restore(h, hp, 10);
        });
        assertEquals(6, events.size());
        assertEquals(3, Observer.calls);
    }

    @Test void failureIsolationUnsubscribeAndNoReentrance() {
        var errors = new ArrayList<Throwable>();
        w.onError(errors::add);
        w.on(StatisticMaxReachedEvent.class, hp, e -> { throw new IllegalStateException(); });
        w.on(StatisticMaxReachedEvent.class, hp, e -> w.consume(h, hp, 10));
        var last = w.on(StatisticMaxReachedEvent.class, hp, e -> {
            assertFalse(Thread.holdsLock(w));
            assertEquals(100, w.getDouble(h, hp));
            events.add(e);
        });
        w.restore(h, hp, 100);
        w.restore(h, hp, 100);
        assertEquals(1, events.size());
        assertEquals(2, errors.size());
        last.close();
        w.consume(h, hp, 90);
        w.restore(h, hp, 90);
        assertEquals(1, events.size());
        assertEquals(4, errors.size());
    }

    @Test void modifierAndBaseAreDistinct() {
        w.on(StatisticEvent.class, rate, events::add);
        var effect = new StatisticModifier(rate, new ModifierSource("ring"), "bonus", ModifierOperation.OVERRIDE, 7.0);
        w.applyModifier(h, effect.withDeadline(5L));
        assertTrue(events.stream().anyMatch(ModifierAddedEvent.class::isInstance));
        events.clear();
        w.setBaseDouble(h, rate, 4);
        assertEquals(1, events.size());
        assertEquals(ValueKind.BASE, ((StatisticChangedEvent) events.getFirst()).kind());
        events.clear();
        w.update(9);
        var expiration = events.stream().filter(ModifierExpiredEvent.class::isInstance).findFirst().orElseThrow();
        assertEquals(5, expiration.timeNanos());
        assertEquals(owner, expiration.owner());
        assertEquals("rate", expiration.key());
        assertEquals(4, w.getDouble(h, rate));
        assertEquals(0, Observer.calls);
    }

    @Test void lifecycleAndMin() {
        w.on(StatisticEvent.class, hp, events::add);
        w.consume(h, hp, 50);
        assertEquals(1, events.stream().filter(StatisticMinReachedEvent.class::isInstance).count());
        w.remove(h, hp);
        w.add(h, hp);
        w.detach(owner);
        assertEquals(2, events.stream().filter(StatisticRemovedEvent.class::isInstance).count());
        assertEquals(1, events.stream().filter(StatisticCreatedEvent.class::isInstance).count());
    }

    @Test void validatesDiscoveredSignaturesBeforeRegistration() {
        try (var other = HeraclesContext.create()) {
            assertThrows(IllegalArgumentException.class, () -> other.autoRegister(RegisterType.LISTENERS,
                    "fr.olympus.heracles.badlistener"));
            other.freeze();
        }
    }

    @Test void derivedEventsAndSimultaneousExpirationsKeepTheirOrder() {
        try (var other = HeraclesContext.create()) {
            other.register(new DoubleStatistic("x", 1));
            other.register(new DerivedStatistic("square", Set.of("x"), c -> Math.pow(c.getDouble("x"), 2)));
            other.freeze();
            var x = other.registry().doubleKey("x");
            var square = other.registry().doubleKey("square");
            var entity = other.attach(() -> owner);
            other.add(entity, x);
            other.add(entity, square);
            var expired = new ArrayList<ModifierHandle>();
            other.on(ModifierExpiredEvent.class, e -> expired.add(e.handle()));
            other.on(StatisticChangedEvent.class, square, events::add);
            var effect = new StatisticModifier(x, new ModifierSource("ring"), "bonus", ModifierOperation.ADD, 1.0);
            var a = other.applyModifier(entity, effect.withDeadline(5L));
            var b = other.applyModifier(entity, effect.withDeadline(5L));
            events.clear();
            other.update(6);
            assertEquals(List.of(a, b), expired);
            assertEquals(2, events.size());
            var change = (StatisticChangedEvent) events.getLast();
            assertEquals(9.0, change.previous());
            assertEquals(1.0, change.current());
        }
    }

    @Test void noFalseEffectiveChangeAfterRoundTripAndLegacyCallbackOutsideLock() {
        w.on(StatisticChangedEvent.class, hp, events::add);
        w.batch(NotificationMode.FINAL, () -> {
            w.restore(h, hp, 10);
            w.consume(h, hp, 10);
        });
        assertTrue(events.isEmpty());
        var locks = new ArrayList<Boolean>();
        w.on(StatisticRemovedEvent.class, hp, e -> locks.add(Thread.holdsLock(w)));
        w.data().destroyStatistics(owner);
        assertEquals(List.of(false), locks);
    }
}
