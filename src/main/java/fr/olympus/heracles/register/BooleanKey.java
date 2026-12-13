package fr.olympus.heracles.register;

import fr.olympus.heracles.stats.BooleanStatistic;

public final class BooleanKey extends StatisticKey<Boolean> {
    BooleanKey(BooleanStatistic definition, int index, int slot) {
        super(definition, index, slot);
    }

    public void validate(boolean value) {
        ((BooleanStatistic) definition()).validate(value);
    }
}
