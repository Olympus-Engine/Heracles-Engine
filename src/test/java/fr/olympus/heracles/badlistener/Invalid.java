package fr.olympus.heracles.badlistener;

import fr.olympus.heracles.event.StatisticListener;

public class Invalid {
    @StatisticListener public static int invalid(String value) { return 0; }
}
