package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.DoubleStatistic;

public final class DoubleKey extends StatisticKey<Double> {
    private final double minimum, maximum;
    private final boolean bounded;

    DoubleKey(DoubleStatistic definition, int index, int slot) {
        super(definition, index, slot);
        minimum = definition.minimum();
        maximum = definition.maximum();
        if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum > maximum)
            throw new IllegalArgumentException("Invalid bounds for " + id());
        bounded = minimum != -Double.MAX_VALUE || maximum != Double.MAX_VALUE;
    }

    public double minimum() { return minimum; }
    public double maximum() { return maximum; }
    public double clamp(double value) { return bounded ? Math.clamp(value, minimum, maximum) : value; }

    public void validate(double value) {
        ((DoubleStatistic) definition()).validate(value);
    }
}
