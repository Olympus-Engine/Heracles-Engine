package fr.olympus.heracles.event;

public record StatisticCreatedEvent(EventData data, Object current) implements StatisticEvent {}
