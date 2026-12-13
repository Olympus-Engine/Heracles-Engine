package fr.olympus.heracles.event;

public record StatisticMaxReachedEvent(EventData data, Object current) implements StatisticEvent {}
