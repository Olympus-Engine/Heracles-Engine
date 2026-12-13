package fr.olympus.heracles;

import fr.olympus.heracles.event.*;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.ResourceStatistic;
import java.math.BigDecimal;
import java.util.*;

/** Observe committed values, including changes propagated through formulas and capacities. */
final class WorldEvents {
    private record Sample(Object base, Object value, boolean min, boolean max,
                          Map<ModifierHandle, StatisticModifier> effects) {}
    record Frame(Map<StatisticKey<?>, Sample> before, EventCause cause) {}

    private final UUID contextId = UUID.randomUUID();
    private final HeraclesContext world;
    private final List<StatisticKey<?>> keys;
    private final StatisticEventBus bus;

    WorldEvents(HeraclesContext world, StatisticRegistry registry, StatisticEventBus bus) {
        this.world = world;
        this.keys = registry.keys();
        this.bus = bus;
    }

    Frame capture(EntityHandle h, EventCause cause) {
        if (!bus.active() || h.staging) return null;
        return new Frame(sample(h), cause);
    }

    private Map<StatisticKey<?>, Sample> sample(EntityHandle h) {
        var result = new LinkedHashMap<StatisticKey<?>, Sample>();
        for (var key : keys) {
            if (!h.present.get(key.index()) || !bus.watches(key.id())) continue;
            Object base = null, value = null;
            boolean min = false, max = false;
            if (key instanceof DoubleKey k) {
                base = world.getBaseDouble(h, k);
                double number = world.getDouble(h, k);
                value = number;
                min = number == k.minimum();
                max = number == (k.definition() instanceof ResourceStatistic ? world.capacity(h, k) : k.maximum());
            } else if (key instanceof LongKey k) {
                base = world.getBaseLong(h, k);
                long number = world.getLong(h, k);
                value = number;
                min = number == k.minimum();
                max = number == k.maximum();
            } else if (key instanceof BooleanKey k) {
                base = value = world.getBoolean(h, k);
            } else {
                // A custom object is never exposed as a mutable event payload.
                base = value = h.objects[key.slot()];
            }
            var effects = h.modifiers == null ? Map.<ModifierHandle, StatisticModifier>of() : h.modifiers.effects(key);
            result.put(key, new Sample(base, value, min, max, effects));
        }
        return result;
    }

    private static Object immutable(Object value) {
        return value instanceof String || value instanceof Boolean || value instanceof Double ||
                value instanceof Long || value instanceof Integer || value instanceof UUID ? value : null;
    }

    void publish(Frame frame, EntityHandle h) {
        if (frame == null) return;
        var after = h.owner == null ? Map.<StatisticKey<?>, Sample>of() : sample(h);
        for (var key : keys) {
            var old = frame.before.get(key);
            var next = after.get(key);
            if (old == null && next == null) continue;
            var id = key.id();
            var meta = new EventData(contextId, h.uuid(), id, frame.cause, world.timeNanos());
            if (old == null || next == null) bus.boundary(h.uuid(), id);
            if (old == null && bus.wants(StatisticCreatedEvent.class, id))
                bus.emit(new StatisticCreatedEvent(meta, immutable(next.value)));
            effects(meta, old, next);
            if (next == null && bus.wants(StatisticRemovedEvent.class, id))
                bus.emit(new StatisticRemovedEvent(meta, immutable(old.value)));
            if (old == null || next == null) continue;
            if (bus.wants(StatisticChangedEvent.class, id)) {
                change(meta, ValueKind.BASE, old.base, next.base);
                change(meta, ValueKind.EFFECTIVE, old.value, next.value);
            }
            if (!old.min && next.min && bus.wants(StatisticMinReachedEvent.class, id))
                bus.emit(new StatisticMinReachedEvent(meta, next.value));
            if (!old.max && next.max && bus.wants(StatisticMaxReachedEvent.class, id))
                bus.emit(new StatisticMaxReachedEvent(meta, next.value));
            if (old.value instanceof Number a && next.value instanceof Number b) {
                for (double threshold : bus.thresholds(id)) {
                    boolean low = below(a, threshold);
                    if (low != below(b, threshold))
                        bus.emit(new ThresholdCrossedEvent(meta, a, b, threshold, low));
                }
            }
        }
        if (!Thread.holdsLock(world)) bus.flush();
    }

    private static boolean below(Number value, double threshold) {
        if (value instanceof Long l) return BigDecimal.valueOf(l).compareTo(BigDecimal.valueOf(threshold)) < 0;
        return value.doubleValue() < threshold;
    }

    private void change(EventData data, ValueKind kind, Object before, Object after) {
        if (!Objects.deepEquals(before, after))
            bus.emit(new StatisticChangedEvent(data, kind, immutable(before), immutable(after)));
    }

    private void effects(EventData meta, Sample old, Sample next) {
        if (old != null) old.effects.forEach((token, effect) -> {
            if (next != null && next.effects.containsKey(token)) return;
            if (meta.cause() == EventCause.EXPIRATION) {
                if (bus.wants(ModifierExpiredEvent.class, meta.key()))
                    bus.emit(new ModifierExpiredEvent(meta, token, effect));
            } else if (bus.wants(ModifierRemovedEvent.class, meta.key()))
                bus.emit(new ModifierRemovedEvent(meta, token, effect));
        });
        if (next != null && bus.wants(ModifierAddedEvent.class, meta.key()))
            next.effects.forEach((token, effect) -> {
                if (old == null || !old.effects.containsKey(token))
                    bus.emit(new ModifierAddedEvent(meta, token, effect));
            });
    }
}
