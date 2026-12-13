package fr.olympus.heracles.event;

public record StatisticRemovedEvent(EventData data, Object previous) implements StatisticEvent {}
