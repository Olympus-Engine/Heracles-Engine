package fr.olympus.heracles;

import fr.olympus.heracles.concurrent.ThreadMode;
import fr.olympus.heracles.update.UpdatePolicy;
import java.util.Objects;

public record HeraclesConfiguration(int expectedEntities, UpdatePolicy updatePolicy, ThreadMode threadMode) {
    public HeraclesConfiguration {
        if (expectedEntities < 0) throw new IllegalArgumentException("Negative entity count");
        Objects.requireNonNull(updatePolicy);
        Objects.requireNonNull(threadMode);
    }

    public HeraclesConfiguration(int expectedEntities, UpdatePolicy policy) {
        this(expectedEntities, policy, ThreadMode.SINGLE_THREAD);
    }

    public HeraclesConfiguration(ThreadMode mode) { this(16, new UpdatePolicy(64), mode); }
    public HeraclesConfiguration(int expectedEntities) { this(expectedEntities, new UpdatePolicy(64)); }
    public HeraclesConfiguration() { this(16); }
}
