package fr.olympus.heracles.examples;

import fr.olympus.heracles.EntityHandle;
import fr.olympus.heracles.HeraclesContext;
import fr.olympus.heracles.assignment.StatisticProfile;
import fr.olympus.heracles.modifier.ModifierOperation;
import fr.olympus.heracles.modifier.ModifierSource;
import fr.olympus.heracles.modifier.StatisticModifier;
import fr.olympus.heracles.serialization.BinaryStatisticCodec;
import fr.olympus.heracles.stats.*;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class LifecycleExample {
    private static final long SECOND = 1_000_000_000L;

    private LifecycleExample() {}

    private static HeraclesContext createWorld() {
        var world = HeraclesContext.create();
        world.register(new DoubleStatistic("power", 10));
        world.register(new DerivedStatistic("max-health", Set.of("power"), input ->
                50 + input.getDouble("power") * 5));
        world.register(new ResourceStatistic("health", 90, 0, "max-health", CapacityPolicy.KEEP_CURRENT_CLAMPED, 5));
        world.registerProfile(new StatisticProfile("fighter", Set.of(), Set.of("power", "max-health", "health"), Map.of(), 0));
        world.freeze();
        return world;
    }

    public static void main(String[] args) throws IOException {
        Statable owner = () -> new UUID(0, 7);
        try (var source = createWorld(); var destination = createWorld()) {
            EntityHandle fighter = source.attach(owner, Set.of("fighter"));
            var power = source.registry().doubleKey("power");
            var health = source.registry().doubleKey("health");
            var effect = new StatisticModifier(power, new ModifierSource("example:armor"), "equipment",
                    ModifierOperation.ADD, 10.0).withDeadline(source.timeNanos() + SECOND);
            source.applyModifier(fighter, effect);
            verify(source.capacity(fighter, health) == 150);
            verify(source.tryConsume(fighter, health, 14));

            var codec = new BinaryStatisticCodec();
            byte[] binary = codec.encode(source.snapshots().capture());
            destination.update(3 * SECOND);
            destination.snapshots().restore(codec.decode(binary), id -> owner);
            var restored = destination.handle(owner.uuid());
            var targetHealth = destination.registry().doubleKey("health");
            verify(destination.getDouble(restored, targetHealth) == 76);
            destination.update(2 * SECOND);
            verify(destination.capacity(restored, targetHealth) == 100);
            verify(destination.getDouble(restored, targetHealth) == 86);
            verify(source.getDouble(fighter, health) == 76);
            verify(source.detach(fighter.uuid()));
        }
        System.out.println("Heracles lifecycle example passed");
    }

    private static void verify(boolean condition) {
        if (!condition) throw new IllegalStateException("Lifecycle example invariant failed");
    }
}
