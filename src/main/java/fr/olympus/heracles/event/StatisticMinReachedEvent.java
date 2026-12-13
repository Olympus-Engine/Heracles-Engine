package fr.olympus.heracles.event;

public record StatisticMinReachedEvent(EventData data, Object current) implements StatisticEvent {}
