package fr.olympus.heracles;

import fr.olympus.heracles.register.*;
import fr.olympus.heracles.resources.HeraclesData;
import fr.olympus.heracles.stats.*;
import java.util.*;
import java.util.function.UnaryOperator;

/** Single-threaded world. Legacy facade operations synchronize on this context. */
public final class HeraclesContext implements AutoCloseable {
    public enum State { CONFIGURING, READY, CLOSED }

    private static final class LegacyObject extends CustomStatistic<IStatistic> {
        LegacyObject(String id) { super(id, IStatistic.class, null, UnaryOperator.identity()); }
    }

    private final Map<UUID, EntityHandle> entities;
    private final Map<String, StatisticDefinition<?>> definitions = new HashMap<>();
    private final Map<String, StatisticRegistryEntry> legacy = new HashMap<>();
    private final HeraclesData data = new HeraclesData(this);
    private State state = State.CONFIGURING;
    private StatisticRegistry registry;

    private HeraclesContext(HeraclesConfiguration configuration) {
        entities = HashMap.newHashMap(configuration.expectedEntities());
    }

    public static HeraclesContext create() { return create(new HeraclesConfiguration()); }

    public static HeraclesContext create(HeraclesConfiguration configuration) {
        return new HeraclesContext(configuration);
    }

    public State state() { return state; }
    public HeraclesData data() { return data; }

    private void require(State expected) {
        if (state != expected) throw new IllegalStateException("Expected " + expected + ", got " + state);
    }

    public void register(StatisticDefinition<?> definition) {
        registerBatch(List.of(definition), List.of());
    }

    public synchronized void registerBatch(Collection<StatisticDefinition<?>> typed,
                                           Collection<StatisticRegistryEntry> entries) {
        require(State.CONFIGURING);
        var batch = new ArrayList<>(typed);
        for (var entry : entries) batch.add(new LegacyObject(entry.id()));
        var ids = new HashSet<String>();
        for (var definition : batch) {
            if (!ids.add(definition.id()) || definitions.containsKey(definition.id()))
                throw new IllegalStateException("Statistic ID already registered: " + definition.id());
        }
        for (var definition : batch) definitions.put(definition.id(), definition);
        for (var entry : entries) legacy.put(entry.id(), entry);
    }

    public void autoRegister(RegisterType type, String... packages) {
        require(State.CONFIGURING);
        AutoRegistrar.scan(this, type, packages);
    }

    public synchronized void freeze() {
        require(State.CONFIGURING);
        registry = new StatisticRegistry(definitions.values());
        state = State.READY;
    }

    public StatisticRegistry registry() {
        require(State.READY);
        return registry;
    }

    public EntityHandle attach(Statable owner) {
        require(State.READY);
        return attach(owner, Objects.requireNonNull(owner.uuid()));
    }

    private EntityHandle attach(Statable owner, UUID id) {
        var handle = entities.get(id);
        if (handle == null) {
            handle = new EntityHandle(this, id, owner);
            entities.put(id, handle);
        } else if (handle.owner != owner) {
            throw new IllegalStateException("UUID already attached: " + id);
        }
        return handle;
    }

    /** Returns null for a detached UUID. */
    public EntityHandle handle(UUID id) {
        require(State.READY);
        return entities.get(Objects.requireNonNull(id));
    }

    public boolean detach(UUID id) {
        require(State.READY);
        var handle = entities.remove(Objects.requireNonNull(id));
        if (handle == null) return false;
        handle.invalidate();
        return true;
    }

    private void check(EntityHandle handle, StatisticKey<?> key) {
        require(State.READY);
        if (handle.context != this) throw new IllegalArgumentException("Foreign handle");
        if (handle.owner == null) throw new IllegalStateException("Detached handle");
        registry.check(key);
    }

    public boolean has(EntityHandle handle, StatisticKey<?> key) {
        check(handle, key);
        return handle.present.get(key.index());
    }

    private void requirePresent(EntityHandle handle, StatisticKey<?> key) {
        if (!has(handle, key)) throw new MissingStatisticException(key.id());
    }

    public boolean remove(EntityHandle handle, StatisticKey<?> key) {
        if (!has(handle, key)) return false;
        handle.present.clear(key.index());
        if (key.definition() instanceof CustomStatistic<?>) handle.objects[key.slot()] = null;
        if (key.definition() instanceof LegacyObject) handle.legacyOrder.remove(key);
        return true;
    }

    public <T> void add(EntityHandle handle, StatisticKey<T> key) {
        if (has(handle, key)) throw new IllegalStateException("Already assigned: " + key.id());
        if (key.definition() instanceof LegacyObject) createLegacy(key.id(), handle.owner, handle.uuid());
        else set(handle, key, key.definition().initial());
    }

    public double getDouble(EntityHandle handle, DoubleKey key) {
        requirePresent(handle, key);
        return handle.doubles[key.slot()];
    }

    public double getBaseDouble(EntityHandle handle, DoubleKey key) {
        return getDouble(handle, key);
    }

    public void setBaseDouble(EntityHandle handle, DoubleKey key, double value) {
        check(handle, key);
        key.validate(value);
        handle.doubles[key.slot()] = value;
        handle.present.set(key.index());
    }

    public long getLong(EntityHandle handle, LongKey key) {
        requirePresent(handle, key);
        return handle.longs[key.slot()];
    }

    public long getBaseLong(EntityHandle handle, LongKey key) {
        return getLong(handle, key);
    }

    public void setBaseLong(EntityHandle handle, LongKey key, long value) {
        check(handle, key);
        key.validate(value);
        handle.longs[key.slot()] = value;
        handle.present.set(key.index());
    }

    public boolean getBoolean(EntityHandle handle, BooleanKey key) {
        requirePresent(handle, key);
        return handle.booleans.get(key.slot());
    }

    public boolean getBaseBoolean(EntityHandle handle, BooleanKey key) {
        return getBoolean(handle, key);
    }

    public void setBaseBoolean(EntityHandle handle, BooleanKey key, boolean value) {
        check(handle, key);
        key.validate(value);
        handle.booleans.set(key.slot(), value);
        handle.present.set(key.index());
    }

    public void addLong(EntityHandle handle, LongKey key, long delta) {
        setBaseLong(handle, key, Math.addExact(getLong(handle, key), delta));
    }

    public <T> T get(EntityHandle handle, StatisticKey<T> key) {
        requirePresent(handle, key);
        int slot = key.slot();
        if (key instanceof DoubleKey) return key.type().cast(handle.doubles[slot]);
        if (key instanceof LongKey) return key.type().cast(handle.longs[slot]);
        if (key instanceof BooleanKey) return key.type().cast(handle.booleans.get(slot));
        return ((CustomStatistic<T>) key.definition()).copy(key.type().cast(handle.objects[slot]));
    }

    public <T> void set(EntityHandle handle, StatisticKey<T> key, T value) {
        check(handle, key);
        if (key instanceof DoubleKey k) setBaseDouble(handle, k, (Double) value);
        else if (key instanceof LongKey k) setBaseLong(handle, k, (Long) value);
        else if (key instanceof BooleanKey k) setBaseBoolean(handle, k, (Boolean) value);
        else {
            if (key.definition() instanceof LegacyObject) throw new IllegalArgumentException("Use add for legacy");
            var definition = (CustomStatistic<T>) key.definition();
            T copy = definition.copy(value);
            definition.validate(copy);
            handle.objects[key.slot()] = copy;
            handle.present.set(key.index());
        }
    }

    public synchronized Map<String, StatisticRegistryEntry> legacyEntries() {
        return Map.copyOf(legacy);
    }

    public void createLegacy(String id, Statable owner) {
        createLegacy(id, owner, Objects.requireNonNull(owner.uuid()));
    }

    private void createLegacy(String id, Statable owner, UUID uuid) {
        StatisticRegistryEntry entry;
        synchronized (this) {
            if (state == State.CLOSED) throw new IllegalStateException("Closed context");
            entry = legacy.get(id);
            if (entry == null) throw new IllegalArgumentException("Unknown legacy statistic: " + id);
            if (state == State.CONFIGURING) freeze();
            checkAvailable(uuid, registry.key(id));
        }
        // User factories may block or reenter the facade. Recheck before publication.
        var value = entry.createInstance();
        value.registerMeta(uuid, id);
        publishLegacy(id, owner, uuid, value);
    }

    private void checkAvailable(UUID uuid, StatisticKey<?> key) {
        var existing = entities.get(uuid);
        if (existing != null && has(existing, key))
            throw new IllegalStateException("Statistic " + key.id() + " already loaded for " + uuid);
    }

    private synchronized void publishLegacy(String id, Statable owner, UUID uuid, IStatistic value) {
        var key = registry().key(id);
        checkAvailable(uuid, key);
        var handle = attach(owner, uuid);
        if (handle.legacyOrder == null) handle.legacyOrder = new ArrayList<>();
        handle.legacyOrder.add(key);
        handle.objects[key.slot()] = value;
        handle.present.set(key.index());
    }

    public synchronized List<IStatistic> legacyValues(UUID id) {
        var handle = entities.get(Objects.requireNonNull(id));
        if (handle == null || handle.legacyOrder == null) return List.of();
        var values = new ArrayList<IStatistic>();
        for (var key : handle.legacyOrder) values.add((IStatistic) handle.objects[key.slot()]);
        return List.copyOf(values);
    }

    public synchronized Map<UUID, List<IStatistic>> legacySnapshot() {
        var result = new HashMap<UUID, List<IStatistic>>();
        for (var id : entities.keySet()) {
            var values = legacyValues(id);
            if (!values.isEmpty()) result.put(id, values);
        }
        return Map.copyOf(result);
    }

    public synchronized IStatistic legacyValue(UUID uuid, String id, boolean destroy) {
        var handle = entities.get(Objects.requireNonNull(uuid));
        if (handle == null || !legacy.containsKey(id)) return null;
        var key = registry.key(id);
        var value = (IStatistic) handle.objects[key.slot()];
        if (destroy && remove(handle, key) && handle.present.isEmpty()) detach(uuid);
        return value;
    }

    @Override
    public synchronized void close() {
        state = State.CLOSED;
        entities.values().forEach(EntityHandle::invalidate);
        entities.clear();
        legacy.clear();
        definitions.clear();
        registry = null;
    }
}
