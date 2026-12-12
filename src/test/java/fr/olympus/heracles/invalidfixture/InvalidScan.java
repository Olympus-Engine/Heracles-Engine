package fr.olympus.heracles.invalidfixture;

import fr.olympus.heracles.stats.Statistic;
import fr.olympus.heracles.stats.StatisticAnnotation;

public final class InvalidScan {
    @StatisticAnnotation(id = AValid.ID)
    public static final class AValid extends Statistic {
        public static final String ID = "test:valid-in-failed-scan";
    }

    @StatisticAnnotation(id = ZInvalid.ID)
    public static final class ZInvalid extends Statistic {
        public static final String ID = "test:no-default-constructor";

        public ZInvalid(int value) {
        }
    }
}
