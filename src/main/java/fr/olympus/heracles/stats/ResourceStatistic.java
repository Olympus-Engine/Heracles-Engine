package fr.olympus.heracles.stats;

import java.util.Objects;

/** The current amount is separate from the effective attribute supplying its capacity. */
public class ResourceStatistic extends DoubleStatistic {
    private final double minimum, fixedCapacity, regeneration;
    private final String capacityId, regenerationId;
    private final CapacityPolicy policy;

    public ResourceStatistic(String id, double initial, double minimum, double capacity) {
        this(id, initial, minimum, capacity, 0);
    }

    public ResourceStatistic(String id, double initial, double minimum, double capacity, double regeneration) {
        this(id, initial, minimum, capacity, null, CapacityPolicy.KEEP_CURRENT_CLAMPED, regeneration, null);
    }

    public ResourceStatistic(String id, double initial, double minimum, double capacity, String regenerationId) {
        this(id, initial, minimum, capacity, null, CapacityPolicy.KEEP_CURRENT_CLAMPED, 0,
                Objects.requireNonNull(regenerationId));
    }

    public ResourceStatistic(String id, double initial, double minimum, String capacityId) {
        this(id, initial, minimum, capacityId, CapacityPolicy.KEEP_CURRENT_CLAMPED);
    }

    public ResourceStatistic(String id, double initial, double minimum, String capacityId, CapacityPolicy policy) {
        this(id, initial, minimum, capacityId, policy, 0);
    }

    public ResourceStatistic(String id, double initial, double minimum, String capacityId,
                             CapacityPolicy policy, double regeneration) {
        this(id, initial, minimum, Double.MAX_VALUE, Objects.requireNonNull(capacityId), policy, regeneration, null);
    }

    public ResourceStatistic(String id, double initial, double minimum, String capacityId,
                             CapacityPolicy policy, String regenerationId) {
        this(id, initial, minimum, Double.MAX_VALUE, Objects.requireNonNull(capacityId), policy, 0,
                Objects.requireNonNull(regenerationId));
    }

    private ResourceStatistic(String id, double initial, double minimum, double capacity, String capacityId,
                              CapacityPolicy policy, double regeneration, String regenerationId) {
        super(id, initial);
        if (!Double.isFinite(minimum) || !Double.isFinite(capacity) || minimum > capacity
                || !Double.isFinite(regeneration) || regeneration < 0)
            throw new IllegalArgumentException("Invalid resource limits or rate: " + id);
        this.minimum = minimum;
        this.fixedCapacity = capacity;
        this.capacityId = capacityId;
        this.regenerationId = regenerationId;
        this.policy = Objects.requireNonNull(policy);
        this.regeneration = regeneration;
    }

    @Override public final double minimum() { return minimum; }
    @Override public final double maximum() { return fixedCapacity; }
    public final String capacityId() { return capacityId; }
    public final String regenerationId() { return regenerationId; }
    public final CapacityPolicy policy() { return policy; }
    public final double regenerationPerSecond() { return regeneration; }
}
