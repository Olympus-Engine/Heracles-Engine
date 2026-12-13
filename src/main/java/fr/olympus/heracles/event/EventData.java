package fr.olympus.heracles.event;

import java.util.UUID;

public record EventData(UUID contextId, UUID owner, String key, EventCause cause, long timeNanos) {}
