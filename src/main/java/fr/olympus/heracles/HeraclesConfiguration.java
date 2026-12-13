package fr.olympus.heracles;

/** Initial capacity hint for the entity table. */
public record HeraclesConfiguration(int expectedEntities) {
    public HeraclesConfiguration {
        if (expectedEntities < 0) throw new IllegalArgumentException("Negative entity count");
    }

    public HeraclesConfiguration() { this(16); }
}
