package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.LongStatistic;

public final class LongKey extends StatisticKey<Long> {
    private final long minimum, maximum;
    private final boolean bounded;

    LongKey(LongStatistic definition, int index, int slot) {
        super(definition, index, slot);
        minimum = definition.minimum();
        maximum = definition.maximum();
        if (minimum > maximum)
            throw new IllegalArgumentException("Invalid bounds for " + id());
        bounded = minimum != Long.MIN_VALUE || maximum != Long.MAX_VALUE;
    }

    public long minimum() { return minimum; }
    public long maximum() { return maximum; }
    public long clamp(long value) { return bounded ? Math.clamp(value, minimum, maximum) : value; }

    public void validate(long value) {
        ((LongStatistic) definition()).validate(value);
    }
}
