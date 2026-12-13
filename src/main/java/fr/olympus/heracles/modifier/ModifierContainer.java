package fr.olympus.heracles.modifier;

import fr.olympus.heracles.register.*;
import java.util.*;
import java.util.function.Predicate;
import static fr.olympus.heracles.modifier.ModifierStackPolicy.*;

/** Allocated on the first modifier. Only changed keys are recalculated. */
public final class ModifierContainer {
    record Entry(ModifierHandle handle, StatisticModifier effect) {}
    private static final Comparator<Entry> ORDER = Comparator
            .comparingInt((Entry e) -> e.effect.priority()).thenComparingLong(e -> e.handle.sequence);

    private static final class Bucket {
        final List<Entry> entries;
        double baseDouble, effectiveDouble;
        long baseLong, effectiveLong;

        Bucket(List<Entry> entries) { this.entries = entries; }

        void update(DoubleKey key, double base) {
            effectiveDouble = ModifierEngine.calculate(key, base, entries);
            baseDouble = base;
        }

        void update(LongKey key, long base) {
            effectiveLong = ModifierEngine.calculate(key, base, entries);
            baseLong = base;
        }
    }

    private final Map<StatisticKey<?>, Bucket> buckets = new HashMap<>();
    private long sequence;

    /** Lists are replaced on mutation. The cached numeric fields need an independent copy. */
    public ModifierContainer copy() {
        var result = new ModifierContainer();
        result.sequence = sequence;
        buckets.forEach((key, old) -> {
            var bucket = new Bucket(old.entries);
            bucket.baseDouble = old.baseDouble;
            bucket.effectiveDouble = old.effectiveDouble;
            bucket.baseLong = old.baseLong;
            bucket.effectiveLong = old.effectiveLong;
            result.buckets.put(key, bucket);
        });
        return result;
    }

    public Set<StatisticKey<?>> keysFor(ModifierSource source) {
        var result = new HashSet<StatisticKey<?>>();
        buckets.forEach((key, bucket) -> {
            for (var entry : bucket.entries) {
                if (entry.effect.source().equals(source)) {
                    result.add(key);
                    break;
                }
            }
        });
        return result;
    }

    public boolean isEmpty() { return buckets.isEmpty(); }
    public Map<ModifierHandle, StatisticModifier> inApplicationOrder() {
        var result = new LinkedHashMap<ModifierHandle, StatisticModifier>();
        buckets.values().stream().flatMap(bucket -> bucket.entries.stream())
                .sorted(Comparator.comparingLong(entry -> entry.handle.sequence))
                .forEach(entry -> result.put(entry.handle, entry.effect));
        return result;
    }
    public Map<ModifierHandle, StatisticModifier> effects(StatisticKey<?> key) {
        var bucket = buckets.get(key);
        if (bucket == null) return Map.of();
        var result = new LinkedHashMap<ModifierHandle, StatisticModifier>();
        for (var entry : bucket.entries) result.put(entry.handle, entry.effect);
        return result;
    }
    public void discard(StatisticKey<?> key) { buckets.remove(key); }

    public double read(DoubleKey key, double base) {
        var bucket = buckets.get(key);
        return bucket == null ? key.clamp(base) : bucket.effectiveDouble;
    }

    public long read(LongKey key, long base) {
        var bucket = buckets.get(key);
        return bucket == null ? key.clamp(base) : bucket.effectiveLong;
    }

    public void update(DoubleKey key, double base) {
        var bucket = buckets.get(key);
        if (bucket != null) bucket.update(key, base);
    }

    public void update(LongKey key, long base) {
        var bucket = buckets.get(key);
        if (bucket != null) bucket.update(key, base);
    }

    public StatisticModifier find(ModifierHandle handle) {
        var bucket = buckets.get(handle.key);
        if (bucket != null) {
            for (var entry : bucket.entries) if (entry.handle == handle) return entry.effect;
        }
        return null;
    }

    public ModifierHandle apply(StatisticModifier effect, double baseDouble, long baseLong) {
        var key = effect.key();
        var previous = buckets.get(key);
        var entries = previous == null ? new ArrayList<Entry>() : new ArrayList<>(previous.entries);
        Entry match = null;
        int count = 0;
        for (var entry : entries) {
            var other = entry.effect;
            if (!other.group().equals(effect.group())) continue;
            if (other.policy() != effect.policy() || (effect.policy() == LIMITED_STACK && other.limit() != effect.limit()))
                throw new IllegalStateException("Incompatible stack policy for " + effect.group());
            match = entry;
            count++;
        }

        ModifierHandle token = null;
        if (match != null) {
            switch (effect.policy()) {
                case UNIQUE -> throw new IllegalStateException("Duplicate unique modifier");
                case LIMITED_STACK -> {
                    if (count >= effect.limit()) throw new IllegalStateException("Stack limit reached");
                }
                case REFRESH_DURATION -> {
                    token = match.handle;
                    effect = match.effect.withDeadline(effect.expiresAt());
                    entries.remove(match);
                }
                case REPLACE -> entries.remove(match);
                case KEEP_HIGHEST, KEEP_LOWEST -> {
                    if (effect.operation() != match.effect.operation())
                        throw new IllegalArgumentException("Cannot compare different operations");
                    int comparison = key instanceof DoubleKey
                            ? Double.compare(effect.magnitude().doubleValue(), match.effect.magnitude().doubleValue())
                            : Long.compare(effect.magnitude().longValue(), match.effect.magnitude().longValue());
                    if (effect.policy() == KEEP_HIGHEST ? comparison <= 0 : comparison >= 0) return match.handle;
                    entries.remove(match);
                }
                case STACK -> { }
            }
        }
        if (token == null) token = new ModifierHandle(key, Math.incrementExact(sequence));
        entries.add(new Entry(token, effect));
        entries.sort(ORDER);
        var next = new Bucket(entries);
        if (key instanceof DoubleKey k) next.update(k, baseDouble);
        else next.update((LongKey) key, baseLong);
        buckets.put(key, next);
        sequence = Math.max(sequence, token.sequence);
        return token;
    }

    public boolean remove(ModifierHandle token) {
        return removeMatching(token.key, entry -> entry.handle == token) != 0;
    }

    public int removeGroup(StatisticKey<?> key, String group) {
        return removeMatching(key, entry -> entry.effect.group().equals(group));
    }

    public int removeSource(ModifierSource source) {
        return removeMatching(null, entry -> entry.effect.source().equals(source));
    }

    // Removing a multiplier can expose an overflow. Validate the entire change before publishing.
    private int removeMatching(StatisticKey<?> target, Predicate<Entry> filter) {
        var changes = new HashMap<StatisticKey<?>, Bucket>();
        int removed = 0;
        for (var pair : buckets.entrySet()) {
            var key = pair.getKey();
            if (target != null && target != key) continue;
            var old = pair.getValue();
            var entries = new ArrayList<>(old.entries);
            if (!entries.removeIf(filter)) continue;
            removed += old.entries.size() - entries.size();
            if (entries.isEmpty()) {
                changes.put(key, null);
            } else {
                var next = new Bucket(entries);
                if (key instanceof DoubleKey k) next.update(k, old.baseDouble);
                else next.update((LongKey) key, old.baseLong);
                changes.put(key, next);
            }
        }
        changes.forEach((key, bucket) -> {
            if (bucket == null) buckets.remove(key);
            else buckets.put(key, bucket);
        });
        return removed;
    }
}
