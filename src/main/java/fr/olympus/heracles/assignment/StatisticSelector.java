package fr.olympus.heracles.assignment;

import fr.olympus.heracles.stats.StatisticAnnotation;
import java.util.*;

public record StatisticSelector(Set<Class<?>> targets, Set<String> groups, Set<String> profiles,
                                GroupMatch groupMatch, boolean autoAttach) {
    public StatisticSelector {
        targets = Set.copyOf(targets);
        groups = normalize(groups);
        profiles = Set.copyOf(profiles);
        Objects.requireNonNull(groupMatch);
    }

    public static StatisticSelector from(StatisticAnnotation annotation) {
        return new StatisticSelector(Set.copyOf(Arrays.asList(annotation.targets())),
                Set.copyOf(Arrays.asList(annotation.groups())), Set.copyOf(Arrays.asList(annotation.profiles())),
                annotation.groupMatch(), annotation.autoAttach());
    }

    static Set<String> normalize(Set<String> groups) {
        if (groups.isEmpty()) return Set.of();
        var result = new HashSet<String>();
        for (String group : groups) {
            if (group.isBlank()) throw new IllegalArgumentException("Blank group");
            result.add(group.strip().toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(result);
    }

    boolean automatic() {
        return autoAttach || !targets.isEmpty() || !groups.isEmpty() || !profiles.isEmpty();
    }

    boolean matches(Class<?> type, Set<String> actual, Set<String> active) {
        if (!profiles.isEmpty() && Collections.disjoint(profiles, active)) return false;
        if (!groups.isEmpty() && (groupMatch == GroupMatch.ALL
                ? !actual.containsAll(groups) : Collections.disjoint(groups, actual))) return false;
        for (var target : targets) if (target.isAssignableFrom(type)) return true;
        return targets.isEmpty();
    }
}
