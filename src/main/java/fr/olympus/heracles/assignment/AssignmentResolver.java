package fr.olympus.heracles.assignment;

import fr.olympus.heracles.register.*;
import fr.olympus.heracles.stats.*;
import java.util.*;

public final class AssignmentResolver {
    static final Object DEFAULT = new Object();
    private static final int CAPACITY = 256;
    private record Criteria(Class<?> type, Set<String> groups, Set<String> profiles) {}
    private record Rule(StatisticKey<?> key, StatisticSelector selector) {}

    public record Plan(Set<String> groups, Set<String> profiles, Map<StatisticKey<?>, Object> values) {
        public boolean usesDefault(StatisticKey<?> key) { return values.get(key) == DEFAULT; }
    }

    private final StatisticRegistry registry;
    private final ProfileRegistry profiles;
    private final Rule[] rules;
    private final Map<Criteria, Plan> cache = new LinkedHashMap<>(16, 0.75f, true);

    public AssignmentResolver(StatisticRegistry registry, Map<String, StatisticProfile> definitions,
                              Map<String, StatisticSelector> selectors, Set<String> legacy) {
        this.registry = registry;
        profiles = new ProfileRegistry(registry, definitions, legacy);
        var compiled = new ArrayList<Rule>();
        selectors.forEach((id, selector) -> {
            var key = registry.key(id);
            selector.profiles().forEach(profiles::require);
            if (selector.automatic()) compiled.add(new Rule(key, selector));
        });
        rules = compiled.toArray(Rule[]::new);
    }

    public Plan resolve(Statable owner, Set<String> requested) {
        var groups = owner instanceof GroupedStatable grouped ? StatisticSelector.normalize(grouped.groups()) : Set.<String>of();
        var criteria = new Criteria(owner.getClass(), groups, Set.copyOf(requested));
        var cached = cache.get(criteria);
        if (cached != null) return cached;
        var entries = new TreeMap<StatisticKey<?>, Object>(Comparator.comparingInt(StatisticKey::index));
        var active = profiles.resolve(criteria.profiles, entries);
        for (var rule : rules) {
            if (rule.selector.matches(criteria.type, groups, active) && !entries.containsKey(rule.key))
                entries.put(rule.key, DEFAULT);
        }
        var plan = new Plan(groups, criteria.profiles, Collections.unmodifiableMap(entries));
        if (cache.size() >= CAPACITY) cache.remove(cache.keySet().iterator().next());
        cache.put(criteria, plan);
        return plan;
    }

    public Plan override(Plan plan, Map<String, ?> overrides) {
        if (overrides.isEmpty()) return plan;
        var values = new LinkedHashMap<>(plan.values);
        overrides.forEach((id, value) -> {
            var key = registry.key(id);
            values.put(key, profiles.checked(key, value));
        });
        return new Plan(plan.groups, plan.profiles, Collections.unmodifiableMap(values));
    }
}
