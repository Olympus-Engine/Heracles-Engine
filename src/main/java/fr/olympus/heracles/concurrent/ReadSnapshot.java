package fr.olympus.heracles.concurrent;

import java.util.*;

/** Published primitive effective values at a simulation boundary. */
public record ReadSnapshot(UUID owner, long timeNanos, Map<String, Object> values) {
    public ReadSnapshot {
        values = Map.copyOf(values);
    }
}
