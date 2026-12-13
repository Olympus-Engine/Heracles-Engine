package fr.olympus.heracles.event;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;

/** Owner-thread delivery. A batch groups notifications, not the underlying state changes. */
public final class StatisticEventBus {
    private record Listener(String key, Double threshold, Consumer<StatisticEvent> action) {}
    private record Change(UUID owner, String key, ValueKind kind) {}
    private final Map<Class<?>, List<Listener>> listeners = new HashMap<>();
    private final Map<String, Integer> watched = new HashMap<>();
    private final List<StatisticEvent> pending = new ArrayList<>();
    private final Map<Change, Integer> positions = new HashMap<>();
    private final Map<String, NavigableSet<Double>> thresholds = new HashMap<>();
    private final Runnable checkOwner;
    private Consumer<Throwable> errors = Throwable::printStackTrace;
    private NotificationMode mode;
    private boolean delivering;

    public StatisticEventBus(Runnable checkOwner) { this.checkOwner = checkOwner; }
    public boolean active() { return !listeners.isEmpty(); }
    public boolean batching() { return mode != null; }
    public void checkMutation() {
        if (delivering) throw new IllegalStateException("Mutation during notification");
    }
    public void onError(Consumer<Throwable> handler) { errors = Objects.requireNonNull(handler); }
    public void error(Throwable failure) {
        try { errors.accept(failure); }
        catch (Throwable ignored) { /* A faulty diagnostics hook must not skip the next listener. */ }
    }

    public <E extends StatisticEvent> Subscription on(Class<E> type, String key, Double threshold, Consumer<E> action) {
        Objects.requireNonNull(action);
        var listener = new Listener(key, threshold, event -> action.accept(type.cast(event)));
        var list = listeners.computeIfAbsent(type, ignored -> new ArrayList<>());
        list.add(listener);
        watched.merge(key, 1, Integer::sum);
        if (threshold != null) thresholds.computeIfAbsent(key, ignored -> new TreeSet<>()).add(threshold);
        return () -> {
            checkOwner.run();
            if (!list.remove(listener)) return;
            watched.computeIfPresent(key, (ignored, count) -> count == 1 ? null : count - 1);
            if (list.isEmpty()) listeners.remove(type);
            if (threshold != null && list.stream().noneMatch(entry ->
                    Objects.equals(entry.key, key) && Objects.equals(entry.threshold, threshold))) {
                thresholds.get(key).remove(threshold);
            }
        };
    }

    /** Resolve once during package discovery. No Method.invoke on publication. */
    public static Consumer<StatisticEvent> resolve(Method method) {
        if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 1
                || !StatisticEvent.class.isAssignableFrom(method.getParameterTypes()[0])
                || method.getReturnType() != void.class || !method.trySetAccessible())
            throw new IllegalArgumentException("Expected static void listener with one event: " + method);
        try {
            var target = MethodHandles.lookup().unreflect(method);
            return event -> {
                try { target.invoke(event); }
                catch (RuntimeException | Error failure) { throw failure; }
                catch (Throwable failure) { throw new IllegalStateException(failure); }
            };
        } catch (IllegalAccessException ex) {
            throw new IllegalArgumentException("Inaccessible listener: " + method, ex);
        }
    }

    public Set<Double> thresholds(String key) {
        return thresholds.getOrDefault(key, Collections.emptyNavigableSet());
    }

    public boolean watches(String key) {
        return watched.containsKey(null) || watched.containsKey(key);
    }

    private boolean matches(Class<?> type, String key) {
        var list = listeners.get(type);
        if (list == null) return false;
        for (var listener : list) if (listener.key == null || listener.key.equals(key)) return true;
        return false;
    }

    public boolean wants(Class<?> type, String key) {
        return matches(type, key) || matches(StatisticEvent.class, key);
    }

    public void begin(NotificationMode mode) {
        checkMutation();
        if (batching()) throw new IllegalStateException("Nested notification batch");
        this.mode = Objects.requireNonNull(mode);
    }

    public void emit(StatisticEvent event) {
        if (mode == NotificationMode.FINAL) {
            if (event instanceof StatisticChangedEvent change) {
                var id = new Change(event.owner(), event.key(), change.kind());
                Integer index = positions.putIfAbsent(id, pending.size());
                if (index != null) {
                    var first = (StatisticChangedEvent) pending.get(index);
                    pending.set(index, new StatisticChangedEvent(change.data(), change.kind(),
                            first.previous(), change.current()));
                    return;
                }
            } else if (event instanceof StatisticRemovedEvent || event instanceof StatisticCreatedEvent) {
                boundary(event.owner(), event.key());
            }
        }
        pending.add(event);
    }

    public void boundary(UUID owner, String key) {
        if (mode == NotificationMode.FINAL) {
            positions.remove(new Change(owner, key, ValueKind.BASE));
            positions.remove(new Change(owner, key, ValueKind.EFFECTIVE));
        }
    }

    public void end() {
        mode = null;
        positions.clear();
        flush();
    }

    public void flush() {
        if (batching() || delivering || pending.isEmpty()) return;
        delivering = true;
        try {
            for (var event : pending) {
                if (event instanceof StatisticChangedEvent change &&
                        Objects.equals(change.previous(), change.current())) continue;
                deliver(event.getClass(), event);
                deliver(StatisticEvent.class, event);
            }
        } finally {
            pending.clear();
            delivering = false;
        }
    }

    private void deliver(Class<?> type, StatisticEvent event) {
        var list = listeners.get(type);
        if (list == null) return;
        for (var listener : List.copyOf(list)) {
            if (listener.key != null && !listener.key.equals(event.key())) continue;
            if (listener.threshold != null && event instanceof ThresholdCrossedEvent threshold
                    && threshold.threshold() != listener.threshold) continue;
            try { listener.action.accept(event); }
            catch (Throwable failure) { error(failure); }
        }
    }

    public void close() {
        listeners.clear();
        watched.clear();
        thresholds.clear();
        pending.clear();
        positions.clear();
        errors = ignored -> {};
    }
}
