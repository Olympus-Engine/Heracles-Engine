package fr.olympus.heracles.serialization;

import java.util.*;

public record EntityStatisticSnapshot(UUID owner, Set<String> profiles, Map<String, StatisticValue> values,
                                      List<ModifierSnapshot> modifiers) {
    public EntityStatisticSnapshot {
        Objects.requireNonNull(owner);
        profiles = Set.copyOf(profiles);
        values = Map.copyOf(values);
        modifiers = List.copyOf(modifiers);
        if (profiles.stream().anyMatch(String::isBlank) || values.keySet().stream().anyMatch(String::isBlank))
            throw new IllegalArgumentException("Invalid snapshot ID");
    }
}
