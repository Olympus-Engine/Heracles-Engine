package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.DoubleStatistic;

public final class DoubleKey extends StatisticKey<Double> {
    DoubleKey(DoubleStatistic definition, int index, int slot) {
        super(definition, index, slot);
    }

    public void validate(double value) {
        ((DoubleStatistic) definition()).validate(value);
    }
}
