package fr.olympus.heracles.listenerfixture;

import fr.olympus.heracles.event.*;

public class Observer {
    public static int calls;

    @StatisticListener(key = "hp")
    public static void onHealth(StatisticChangedEvent event) {
        if (event.kind() == ValueKind.EFFECTIVE) calls++;
    }
}
