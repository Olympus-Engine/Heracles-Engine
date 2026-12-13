package fr.olympus.heracles.event;

import fr.olympus.heracles.modifier.*;

public record ModifierAddedEvent(EventData data, ModifierHandle handle,
                             StatisticModifier modifier) implements StatisticEvent {}
