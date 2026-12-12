package fr.olympus.heracles.throwingfixture;

import fr.olympus.heracles.stats.Statistic;
import fr.olympus.heracles.stats.StatisticAnnotation;

@StatisticAnnotation(id = ThrowingStatistic.ID)
public final class ThrowingStatistic extends Statistic {
    public static final String ID = "test:throwing";

    private ThrowingStatistic() {
        throw new IllegalArgumentException("failed to initialize");
    }
}
