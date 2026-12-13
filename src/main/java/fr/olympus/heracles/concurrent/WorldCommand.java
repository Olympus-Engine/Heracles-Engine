package fr.olympus.heracles.concurrent;

import fr.olympus.heracles.*;
import java.util.*;

/** Immutable requests. No reference to live storage crosses the queue. */
public sealed interface WorldCommand<T> {
    T execute(HeraclesContext world);

    record Attach(UUID owner, Set<String> profiles) implements WorldCommand<Boolean> {
        public Attach {
            Objects.requireNonNull(owner);
            profiles = Set.copyOf(profiles);
        }

        public Boolean execute(HeraclesContext world) {
            if (world.handle(owner) != null) return false;
            world.attach(() -> owner, profiles);
            return true;
        }
    }

    record Detach(UUID owner) implements WorldCommand<Boolean> {
        public Boolean execute(HeraclesContext world) { return world.detach(owner); }
    }

    record AddLong(UUID owner, String id, long amount) implements WorldCommand<Long> {
        public Long execute(HeraclesContext world) {
            var h = Objects.requireNonNull(world.handle(owner), "Detached owner");
            var key = world.registry().longKey(id);
            world.addLong(h, key, amount);
            return world.getLong(h, key);
        }
    }

    record SetDouble(UUID owner, String id, double value) implements WorldCommand<Double> {
        public Double execute(HeraclesContext world) {
            var h = Objects.requireNonNull(world.handle(owner), "Detached owner");
            var key = world.registry().doubleKey(id);
            world.setBaseDouble(h, key, value);
            return world.getDouble(h, key);
        }
    }

    record TryConsume(UUID owner, String id, double amount) implements WorldCommand<Boolean> {
        public Boolean execute(HeraclesContext world) {
            var h = Objects.requireNonNull(world.handle(owner), "Detached owner");
            return world.tryConsume(h, world.registry().doubleKey(id), amount);
        }
    }
}
