package fr.olympus.heracles.event;

public record StatisticChangedEvent(EventData data, ValueKind kind, Object previous,
                                    Object current) implements StatisticEvent {}
