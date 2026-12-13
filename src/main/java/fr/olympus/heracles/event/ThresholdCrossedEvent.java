package fr.olympus.heracles.event;

public record ThresholdCrossedEvent(EventData data, Number previous, Number current,
                                    double threshold, boolean rising) implements StatisticEvent {}
