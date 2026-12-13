package fr.olympus.heracles.event;

import java.util.UUID;

public interface StatisticEvent {
    EventData data();
    default UUID contextId() { return data().contextId(); }
    default UUID owner() { return data().owner(); }
    default String key() { return data().key(); }
    default long timeNanos() { return data().timeNanos(); }
    default EventCause cause() { return data().cause(); }
}
