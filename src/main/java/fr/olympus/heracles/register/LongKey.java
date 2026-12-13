package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.LongStatistic;

public final class LongKey extends StatisticKey<Long> {
    LongKey(LongStatistic definition, int index, int slot) {
        super(definition, index, slot);
    }

    public void validate(long value) {
        ((LongStatistic) definition()).validate(value);
    }
}
