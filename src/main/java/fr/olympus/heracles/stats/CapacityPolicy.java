package fr.olympus.heracles.stats;

/** Called only when capacity changes. Results are clamped to the new range. */
@FunctionalInterface
public interface CapacityPolicy {
    CapacityPolicy KEEP_CURRENT_CLAMPED = (current, min, oldMax, newMax) -> current;
    CapacityPolicy FILL = (current, min, oldMax, newMax) -> newMax;
    CapacityPolicy KEEP_RATIO = (current, min, oldMax, newMax) -> oldMax == min
            ? min : min + (current - min) / (oldMax - min) * (newMax - min);

    double adjust(double current, double minimum, double previousCapacity, double capacity);
}
