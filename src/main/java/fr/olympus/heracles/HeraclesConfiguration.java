package fr.olympus.heracles;

/** Initial capacity hint for the entity table. */
public record HeraclesConfiguration(int expectedEntities, fr.olympus.heracles.update.UpdatePolicy updatePolicy) {
    public HeraclesConfiguration {
        if (expectedEntities < 0) throw new IllegalArgumentException("Negative entity count");
        java.util.Objects.requireNonNull(updatePolicy);
    }

    public HeraclesConfiguration(int expectedEntities) {
        this(expectedEntities, new fr.olympus.heracles.update.UpdatePolicy(64));
    }

    public HeraclesConfiguration() { this(16); }
}
