package fr.olympus.heracles.update;

/** Compact when the stale entry count reaches this threshold and exceeds the live count. */
public record UpdatePolicy(int staleThreshold) {
    public UpdatePolicy {
        if (staleThreshold < 1) throw new IllegalArgumentException("Positive compaction threshold required");
    }
}
