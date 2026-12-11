package fr.olympus.heracles.fixture;

import fr.olympus.heracles.stats.Statistic;
import fr.olympus.heracles.stats.StatisticAnnotation;

@StatisticAnnotation(id = ScannedStatistic.ID)
public final class ScannedStatistic extends Statistic {
    public static final String ID = "test:scanned";

    private ScannedStatistic() {
    }
}
