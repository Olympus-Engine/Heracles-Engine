package fr.olympus.heracles;

import fr.olympus.heracles.assignment.*;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.*;
import fr.olympus.heracles.resources.HeraclesData;
import fr.olympus.heracles.stats.*;
import fr.olympus.heracles.update.*;
import fr.olympus.heracles.concurrent.*;
import fr.olympus.heracles.event.*;
import fr.olympus.heracles.serialization.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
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
    private final Map<String, StatisticProfile> profiles = new HashMap<>();
    private final Map<String, StatisticSelector> selectors = new HashMap<>();
    private final Map<String, ModifierDefinition> modifierDefinitions = new HashMap<>();
    private AssignmentResolver resolver;
    private WorldCalculations calculations;
    private final UpdatePolicy updatePolicy;
    private StatisticUpdateManager updates;
    private final java.util.function.BiConsumer<EntityHandle, ModifierHandle> expiration = this::expire;
    private volatile State state = State.CONFIGURING;
    private volatile Thread ownerThread;
    private final CommandQueue commands;
    private final Map<UUID, ReadSnapshot> published;
    private final Set<UUID> dirtyOwners;
    private List<StatisticKey<?>> snapshotKeys;
    private final StatisticEventBus bus = new StatisticEventBus(this::checkOwner);
    private final Consumer<Throwable> commandError = bus::error;
    private final Set<String> listenerKeys = new HashSet<>();
    private WorldEvents events;
    private EventCause currentCause;
    private boolean ticking;
    private boolean legacyOnly;
    private final SnapshotService snapshots = new SnapshotService(this);
    private StatisticRegistry registry;

    private HeraclesContext(HeraclesConfiguration configuration) {
        commands = configuration.threadMode() == ThreadMode.COMMAND_QUEUE ? new CommandQueue() : null;
        published = commands == null ? Map.of() : new ConcurrentHashMap<>();
        dirtyOwners = commands == null ? Set.of() : new LinkedHashSet<>();
        updatePolicy = configuration.updatePolicy();
        entities = HashMap.newHashMap(configuration.expectedEntities());
    }

    public static HeraclesContext create() { return create(new HeraclesConfiguration()); }

    /** Standalone legacy facades expose no live handles and serialize storage access. */
    public static HeraclesData standaloneData() {
        var context = create();
        context.legacyOnly = true;
        return context.data;
    }

    public static HeraclesContext create(HeraclesConfiguration configuration) {
        return new HeraclesContext(configuration);
    }

    public State state() { return state; }
    public HeraclesData data() { return data; }

    void checkOwner() {
        if (ownerThread != null && Thread.currentThread() != ownerThread)
            throw new IllegalStateException("Live world access requires its owner thread");
    }

    void require(State expected) {
        checkOwner();
        if (calculations != null) calculations.checkAccess();
        if (state != expected) throw new IllegalStateException("Expected " + expected + ", got " + state);
    }

    public void register(StatisticDefinition<?> definition) {
        registerBatch(List.of(definition), List.of());
    }

    public void register(StatisticDefinition<?> definition, StatisticSelector selector) {
        registerBatch(List.of(definition), List.of(), List.of(), Map.of(definition.id(), selector));
    }

    public synchronized void registerBatch(Collection<StatisticDefinition<?>> typed,
                                           Collection<StatisticRegistryEntry> entries) {
        registerBatch(typed, entries, List.of(), Map.of());
    }

    public void registerProfile(StatisticProfile profile) {
        registerBatch(List.of(), List.of(), List.of(profile), Map.of());
    }

    public synchronized void registerBatch(Collection<StatisticDefinition<?>> typed,
                                           Collection<StatisticRegistryEntry> entries,
                                           Collection<StatisticProfile> additions,
                                           Map<String, StatisticSelector> rules) {
        registerBatch(typed, entries, additions, rules, Map.of());
    }

    public void registerModifier(String id, ModifierDefinition definition) {
        registerBatch(List.of(), List.of(), List.of(), Map.of(), Map.of(id, definition));
    }

    public synchronized void registerBatch(Collection<StatisticDefinition<?>> typed,
                                           Collection<StatisticRegistryEntry> entries,
                                           Collection<StatisticProfile> additions,
                                           Map<String, StatisticSelector> rules,
                                           Map<String, ModifierDefinition> modifiers) {
        require(State.CONFIGURING);
        var pendingModifiers = Map.copyOf(modifiers);
        for (String id : pendingModifiers.keySet()) {
            if (id.isBlank() || modifierDefinitions.containsKey(id))
                throw new IllegalStateException("Invalid or duplicate modifier ID: " + id);
        }
        var pendingProfiles = new HashMap<String, StatisticProfile>();
        for (var profile : additions) {
            if (profiles.containsKey(profile.id()) || pendingProfiles.put(profile.id(), profile) != null)
                throw new IllegalStateException("Duplicate profile: " + profile.id());
        }
        var pendingRules = new HashMap<>(Map.copyOf(rules));
        for (var definition : typed) {
            var annotation = definition.getClass().getAnnotation(StatisticAnnotation.class);
            if (annotation != null) {
                if (!annotation.id().equals(definition.id())) throw new IllegalArgumentException("Mismatched ID");
                pendingRules.putIfAbsent(definition.id(), StatisticSelector.from(annotation));
            }
        }
        var batch = new ArrayList<>(typed);
        for (var entry : entries) batch.add(new LegacyObject(entry.id()));
        var ids = new HashSet<String>();
        for (var definition : batch) {
            if (!ids.add(definition.id()) || definitions.containsKey(definition.id()))
                throw new IllegalStateException("Statistic ID already registered: " + definition.id());
        }
        if (!ids.containsAll(pendingRules.keySet())) throw new IllegalArgumentException("Selector without definition");
        modifierDefinitions.putAll(pendingModifiers);
        profiles.putAll(pendingProfiles);
        selectors.putAll(pendingRules);
        for (var definition : batch) definitions.put(definition.id(), definition);
        for (var entry : entries) legacy.put(entry.id(), entry);
    }

    public void autoRegister(RegisterType type, String... packages) {
        require(State.CONFIGURING);
        AutoRegistrar.scan(this, type, packages);
    }

    public synchronized void freeze() {
        require(State.CONFIGURING);
        var frozen = new StatisticRegistry(definitions.values());
        snapshots.validateCodecs(frozen);
        listenerKeys.forEach(frozen::key);
        var graph = new WorldCalculations(frozen, definitions.values());
        resolver = new AssignmentResolver(frozen, profiles, selectors, legacy.keySet());
        updates = new StatisticUpdateManager(this, frozen, definitions.values(), updatePolicy);
        calculations = graph;
        registry = frozen;
        events = new WorldEvents(this, registry, bus);
        if (commands != null) snapshotKeys = registry.keys();
        if (!legacyOnly) ownerThread = Thread.currentThread();
        profiles.clear();
        selectors.clear();
        state = State.READY;
    }

    public StatisticRegistry registry() {
        require(State.READY);
        return registry;
    }

    public long timeNanos() { require(State.READY); return updates.now(); }
    public int activeTasks() { require(State.READY); return updates.activeCount(); }
    public int queuedExpirations() { require(State.READY); return updates.queuedCount(); }

    public void registerListener(java.lang.reflect.Method method, Consumer<StatisticEvent> action) {
        require(State.CONFIGURING);
        var annotation = method.getAnnotation(StatisticListener.class);
        String key = annotation.key().isEmpty() ? null : annotation.key();
        if (key != null) listenerKeys.add(key);
        var type = method.getParameterTypes()[0].asSubclass(StatisticEvent.class);
        bus.on(type, key, null, action::accept);
    }

    public <E extends StatisticEvent> Subscription on(Class<E> type, Consumer<E> action) {
        return on(type, null, action);
    }

    public <E extends StatisticEvent> Subscription on(Class<E> type, StatisticKey<?> key, Consumer<E> action) {
        require(State.READY);
        if (key != null) registry.check(key);
        return bus.on(Objects.requireNonNull(type), key == null ? null : key.id(), null, action);
    }

    public Subscription onThreshold(StatisticKey<?> key, double threshold, Consumer<ThresholdCrossedEvent> action) {
        require(State.READY);
        registry.check(key);
        if (!(key instanceof DoubleKey || key instanceof LongKey) || !Double.isFinite(threshold))
            throw new IllegalArgumentException("Expected numeric key and finite threshold");
        return bus.on(ThresholdCrossedEvent.class, key.id(), threshold, action);
    }

    public void onError(Consumer<Throwable> handler) {
        require(State.READY);
        bus.onError(handler);
    }

    public void batch(NotificationMode mode, Runnable changes) {
        require(State.READY);
        bus.begin(mode);
        try { changes.run(); }
        finally { bus.end(); }
    }

    private WorldEvents.Frame before(EntityHandle handle, EventCause cause) {
        bus.checkMutation();
        return events.capture(handle, currentCause == null ? cause : currentCause);
    }

    private WorldEvents.Frame beforeWrite(EntityHandle handle, StatisticKey<?> key) {
        bus.checkMutation();
        if (!bus.active() || handle.staging) return null;
        if (handle.calculations == null && !bus.watches(key.id())) return null;
        return events.capture(handle, currentCause == null ? EventCause.WRITE : currentCause);
    }

    private CommandQueue queue() {
        if (commands == null) throw new IllegalStateException("COMMAND_QUEUE required");
        if (state != State.READY) throw new RejectedExecutionException("World is not ready");
        return commands;
    }

    public <T> CompletableFuture<T> submit(WorldCommand<T> command) {
        var result = new CompletableFuture<T>();
        try { queue().offer(command, result); }
        catch (RejectedExecutionException closed) { result.completeExceptionally(closed); }
        return result;
    }

    public void enqueue(WorldCommand<?> command) { queue().offer(command, null); }

    public ReadSnapshot snapshot(UUID id) {
        queue();
        return published.get(id);
    }

    private void publishSnapshots() {
        if (dirtyOwners.isEmpty()) return;
        var iterator = dirtyOwners.iterator();
        while (iterator.hasNext()) {
            UUID id = iterator.next();
            var handle = entities.get(id);
            if (handle == null) {
                published.remove(id);
            } else {
                var values = new HashMap<String, Object>();
                for (int i = handle.present.nextSetBit(0); i >= 0; i = handle.present.nextSetBit(i + 1)) {
                    var key = snapshotKeys.get(i);
                    if (!(key.definition() instanceof CustomStatistic<?>)) values.put(key.id(), get(handle, key));
                }
                published.put(id, new ReadSnapshot(id, updates.now(), values));
            }
            iterator.remove();
        }
    }

    private void publish(WorldEvents.Frame frame, EntityHandle handle) {
        publish(frame, handle, null);
    }

    private void publish(WorldEvents.Frame frame, EntityHandle handle, StatisticKey<?> primitive) {
        if (commands != null && !handle.staging) dirtyOwners.add(handle.uuid());
        if (handle.replication != null && !handle.staging) {
            if (primitive != null && handle.calculations == null) handle.replication.invalidate(primitive.index());
            else handle.replication.invalidate();
        }
        events.publish(frame, handle);
    }

    public SnapshotService snapshots() {
        checkOwner();
        return snapshots;
    }

    void checkSnapshotHandle(EntityHandle handle) { checkHandle(handle); }

    Collection<EntityHandle> snapshotHandles() {
        require(State.READY);
        return entities.values();
    }

    boolean legacyKey(StatisticKey<?> key) { return key.definition() instanceof LegacyObject; }

    EntityHandle restoreSnapshot(Statable owner, UUID id, Set<String> profiles,
                                 Map<StatisticKey<?>, Object> values, List<StatisticModifier> modifiers,
                                 Consumer<RuntimeException> valueError, Consumer<RuntimeException> modifierError) {
        require(State.READY);
        bus.checkMutation();
        if (!id.equals(owner.uuid())) throw new IllegalArgumentException("Snapshot UUID differs from owner");
        var existing = entities.get(id);
        if (existing != null && existing.owner != owner) throw new IllegalStateException("UUID already attached");
        var staged = new EntityHandle(this, id, owner);
        staged.staging = true;
        staged.plan = resolver.resolve(owner, profiles);
        for (var entry : values.entrySet()) {
            var key = entry.getKey();
            try {
                if (key.definition() instanceof DerivedStatistic) add(staged, key);
                else setInitial(staged, key, entry.getValue());
            } catch (RuntimeException error) {
                valueError.accept(new IllegalArgumentException(key.id(), error));
            }
        }
        calculations.validatePlan(staged);
        for (var modifier : modifiers) {
            try { applyModifier(staged, modifier); }
            catch (RuntimeException error) {
                modifierError.accept(new IllegalArgumentException(modifier.key().id(), error));
            }
        }
        calculations.finishPlan(staged);
        var live = existing == null ? new EntityHandle(this, id, owner) : existing;
        var frame = before(live, EventCause.RESTORE);
        live.commitFrom(staged);
        live.plan = staged.plan;
        if (existing == null) entities.put(id, live);
        else updates.detach(live);
        if (live.modifiers != null)
            for (var token : live.modifiers.inApplicationOrder().keySet()) updates.effects(live, token);
        updates.sync(live);
        publish(frame, live);
        return live;
    }

    public void update(long deltaNanos) {
        require(State.READY);
        bus.checkMutation();
        if (deltaNanos < 0) throw new IllegalArgumentException("Negative simulation delta");
        Math.addExact(updates.now(), deltaNanos);
        if (ticking) throw new IllegalStateException("Recursive update");
        boolean batch = bus.active() && !bus.batching();
        if (batch) bus.begin(NotificationMode.FINAL);
        ticking = true;
        try {
            if (commands != null) commands.drain(this, commandError);
            currentCause = EventCause.SIMULATION;
            updates.update(deltaNanos, expiration);
            if (commands != null) publishSnapshots();
        } finally {
            currentCause = null;
            ticking = false;
            if (batch) bus.end();
        }
    }

    private void expire(EntityHandle entity, ModifierHandle token) {
        currentCause = EventCause.EXPIRATION;
        try { removeModifier(entity, token); }
        finally { currentCause = EventCause.SIMULATION; }
    }

    private void commit(EntityHandle handle, EntityHandle edited) {
        calculations.commit(handle, edited);
        if (!handle.staging) updates.sync(handle);
    }

    public EntityHandle attach(Statable owner) {
        return attach(owner, Set.of());
    }

    public EntityHandle attach(Statable owner, Set<String> profiles) {
        return attach(owner, profiles, Map.of());
    }

    public EntityHandle attach(Statable owner, Set<String> profiles, Map<String, ?> overrides) {
        require(State.READY);
        bus.checkMutation();
        var uuid = Objects.requireNonNull(owner.uuid());
        var plan = resolver.resolve(owner, profiles);
        var existing = entities.get(uuid);
        if (existing != null) {
            if (existing.owner != owner || !existing.plan.groups().equals(plan.groups())
                    || !existing.plan.profiles().equals(plan.profiles()))
                throw new IllegalStateException("Incompatible attachment: " + uuid);
            return existing;
        }
        return initialize(owner, uuid, plan, overrides, null);
    }

    private EntityHandle initialize(Statable owner, UUID uuid, AssignmentResolver.Plan plan,
                                    Map<String, ?> overrides, IStatistic explicit) {
        var handle = new EntityHandle(this, uuid, owner);
        var frame = before(handle, EventCause.ATTACH);
        handle.staging = true;
        handle.plan = plan;
        if (explicit != null) storeLegacy(handle, registry.key(explicit.registerId()), explicit);
        populate(handle, resolver.override(plan, overrides));
        calculations.finishPlan(handle);
        require(State.READY);
        if (entities.putIfAbsent(uuid, handle) != null)
            throw new IllegalStateException("Concurrent attachment: " + uuid);
        updates.sync(handle);
        publish(frame, handle);
        return handle;
    }

    private void populate(EntityHandle handle, AssignmentResolver.Plan plan) {
        for (var entry : plan.values().entrySet()) {
            var key = entry.getKey();
            if (has(handle, key)) continue;
            if (key.definition() instanceof LegacyObject) {
                var value = legacy.get(key.id()).createInstance();
                value.registerMeta(handle.uuid(), key.id());
                storeLegacy(handle, key, value);
            } else if (plan.usesDefault(key)) {
                add(handle, key);
            } else {
                setInitial(handle, key, entry.getValue());
            }
        }
    }

    private <T> void setInitial(EntityHandle handle, StatisticKey<T> key, Object value) {
        set(handle, key, key.type().cast(value));
    }

    /** Stages all changes before updating the live handle, preserving common and manual values. */
    public void reconcile(EntityHandle handle, Set<String> profiles, RemovalPolicy policy) {
        require(State.READY);
        Objects.requireNonNull(policy);
        if (handle.context != this) throw new IllegalArgumentException("Foreign handle");
        if (handle.owner == null) throw new IllegalStateException("Detached handle");
        var frame = before(handle, EventCause.PROFILE);
        var plan = resolver.resolve(handle.owner, profiles);
        var staged = calculations.stage(handle);
        if (policy == RemovalPolicy.REMOVE) {
            for (var key : handle.plan.values().keySet()) {
                if (!plan.values().containsKey(key)) remove(staged, key);
            }
        }
        populate(staged, plan);
        calculations.finishPlan(staged);
        if (handle.owner == null) throw new IllegalStateException("Detached during reconciliation");
        handle.commitFrom(staged);
        handle.plan = plan;
        updates.effects(handle, null);
        updates.sync(handle);
        publish(frame, handle);
    }

    /** Returns null for a detached UUID. */
    public EntityHandle handle(UUID id) {
        require(State.READY);
        return entities.get(Objects.requireNonNull(id));
    }

    public boolean detach(UUID id) {
        require(State.READY);
        var handle = entities.get(Objects.requireNonNull(id));
        if (handle == null) return false;
        var frame = before(handle, EventCause.DETACH);
        entities.remove(id);
        updates.detach(handle);
        handle.invalidate();
        publish(frame, handle);
        return true;
    }

    private void check(EntityHandle handle, StatisticKey<?> key) {
        checkHandle(handle);
        registry.check(key);
    }

    private void checkHandle(EntityHandle handle) {
        require(State.READY);
        if (handle.context != this) throw new IllegalArgumentException("Foreign handle");
        if (handle.owner == null) throw new IllegalStateException("Detached handle");
    }

    public ModifierHandle applyModifier(EntityHandle handle, String id, ModifierSource source) {
        checkHandle(handle);
        bus.checkMutation();
        var definition = modifierDefinitions.get(id);
        if (definition == null) throw new IllegalArgumentException("Unknown modifier: " + id);
        return applyModifier(handle, definition.create(registry, source));
    }

    public ModifierHandle applyModifier(EntityHandle handle, StatisticModifier effect) {
        var key = effect.key();
        requirePresent(handle, key);
        var frame = before(handle, EventCause.MODIFIER);
        if (effect.expiresAt() != null && effect.expiresAt() <= updates.now())
            throw new IllegalArgumentException("Expiration must be in the future");
        if (key.definition() instanceof ResourceStatistic ||
                key.definition() instanceof DerivedStatistic d && !d.modifiable())
            throw new IllegalArgumentException("Modifiers forbidden on " + key.id());
        var edited = calculations.before(handle, key);
        var container = edited.modifiers == null ? new ModifierContainer() : edited.modifiers;
        var token = container.apply(effect, key instanceof DoubleKey k ? calculations.base(edited, k) : 0,
                key instanceof LongKey ? edited.longs[key.slot()] : 0);
        edited.modifiers = container;
        calculations.changed(edited, key);
        commit(handle, edited);
        if (!handle.staging) updates.effects(handle, token);
        publish(frame, handle);
        return token;
    }

    public StatisticModifier modifier(EntityHandle handle, ModifierHandle token) {
        checkHandle(handle);
        return handle.modifiers == null ? null : handle.modifiers.find(token);
    }

    private void releaseEmptyModifiers(EntityHandle handle) {
        if (handle.modifiers.isEmpty()) handle.modifiers = null;
    }

    public boolean removeModifier(EntityHandle handle, ModifierHandle token) {
        var effect = modifier(handle, token);
        if (effect == null) return false;
        var frame = before(handle, EventCause.MODIFIER);
        var edited = calculations.before(handle, effect.key());
        edited.modifiers.remove(token);
        releaseEmptyModifiers(edited);
        calculations.changed(edited, effect.key());
        commit(handle, edited);
        updates.cancel(handle, token);
        publish(frame, handle);
        return true;
    }

    public int removeModifiersBySource(EntityHandle handle, ModifierSource source) {
        checkHandle(handle);
        if (handle.modifiers == null) return 0;
        var frame = before(handle, EventCause.MODIFIER);
        var edited = handle.calculations == null ? handle : calculations.stage(handle);
        var keys = edited.calculations == null ? Set.<StatisticKey<?>>of() : edited.modifiers.keysFor(source);
        int removed = edited.modifiers.removeSource(source);
        releaseEmptyModifiers(edited);
        for (var key : keys) calculations.changed(edited, key);
        commit(handle, edited);
        updates.effects(handle, null);
        publish(frame, handle);
        return removed;
    }

    public int removeModifierGroup(EntityHandle handle, StatisticKey<?> key, String group) {
        check(handle, key);
        if (handle.modifiers == null) return 0;
        var frame = before(handle, EventCause.MODIFIER);
        var edited = calculations.before(handle, key);
        int removed = edited.modifiers.removeGroup(key, group);
        releaseEmptyModifiers(edited);
        if (removed > 0) calculations.changed(edited, key);
        commit(handle, edited);
        updates.effects(handle, null);
        publish(frame, handle);
        return removed;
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
        var frame = before(handle, EventCause.REMOVE);
        calculations.removing(handle, key);
        handle.present.clear(key.index());
        if (handle.modifiers != null) {
            handle.modifiers.discard(key);
            releaseEmptyModifiers(handle);
        }
        if (key.definition() instanceof CustomStatistic<?>) handle.objects[key.slot()] = null;
        if (key.definition() instanceof LegacyObject) handle.legacyOrder.remove(key);
        if (!handle.staging) {
            updates.effects(handle, null);
            updates.sync(handle);
        }
        publish(frame, handle);
        return true;
    }

    public <T> void add(EntityHandle handle, StatisticKey<T> key) {
        if (has(handle, key)) throw new IllegalStateException("Already assigned: " + key.id());
        if (key instanceof DoubleKey k && key.definition() instanceof DerivedStatistic) {
            var frame = before(handle, EventCause.ADD);
            calculations.addDerived(handle, k);
            publish(frame, handle);
        } else if (key.definition() instanceof LegacyObject) createLegacy(key.id(), handle.owner, handle.uuid());
        else set(handle, key, key.definition().initial());
    }

    public double getDouble(EntityHandle handle, DoubleKey key) {
        double base = getBaseDouble(handle, key);
        return handle.modifiers == null ? key.clamp(base) : handle.modifiers.read(key, base);
    }

    public double getBaseDouble(EntityHandle handle, DoubleKey key) {
        requirePresent(handle, key);
        return calculations.base(handle, key);
    }

    public void setBaseDouble(EntityHandle handle, DoubleKey key, double value) {
        check(handle, key);
        var frame = beforeWrite(handle, key);
        if (key.definition() instanceof DerivedStatistic)
            throw new IllegalArgumentException("Read-only statistic: " + key.id());
        key.validate(value);
        if (key.definition() instanceof ResourceStatistic) {
            if (!handle.present.get(key.index())) {
                var edited = handle.staging ? handle : calculations.stage(handle);
                calculations.initializeResource(edited, key, value);
                if (edited != handle) {
                    calculations.finishPlan(edited);
                    handle.commitFrom(edited);
                    updates.sync(handle);
                    publish(frame, handle);
                }
                return;
            }
            value = Math.clamp(value, key.minimum(), calculations.capacity(handle, key));
        }
        var edited = calculations.before(handle, key);
        if (edited.modifiers != null) edited.modifiers.update(key, value);
        edited.doubles[key.slot()] = value;
        edited.present.set(key.index());
        calculations.changed(edited, key);
        commit(handle, edited);
        publish(frame, handle, key);
    }

    public long getLong(EntityHandle handle, LongKey key) {
        long base = getBaseLong(handle, key);
        return handle.modifiers == null ? key.clamp(base) : handle.modifiers.read(key, base);
    }

    public long getBaseLong(EntityHandle handle, LongKey key) {
        requirePresent(handle, key);
        return handle.longs[key.slot()];
    }

    public void setBaseLong(EntityHandle handle, LongKey key, long value) {
        check(handle, key);
        var frame = beforeWrite(handle, key);
        key.validate(value);
        var edited = calculations.before(handle, key);
        if (edited.modifiers != null) edited.modifiers.update(key, value);
        edited.longs[key.slot()] = value;
        edited.present.set(key.index());
        calculations.changed(edited, key);
        commit(handle, edited);
        publish(frame, handle, key);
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
        var frame = beforeWrite(handle, key);
        key.validate(value);
        var edited = calculations.before(handle, key);
        edited.booleans.set(key.slot(), value);
        edited.present.set(key.index());
        calculations.changed(edited, key);
        commit(handle, edited);
        publish(frame, handle, key);
    }

    public void addLong(EntityHandle handle, LongKey key, long delta) {
        long base = getBaseLong(handle, key);
        setBaseLong(handle, key, key.definition() instanceof CounterStatistic c
                ? c.add(base, delta) : Math.addExact(base, delta));
    }

    public void increment(EntityHandle handle, LongKey key) {
        step(handle, key, true);
    }

    public void decrement(EntityHandle handle, LongKey key) {
        step(handle, key, false);
    }

    private void step(EntityHandle handle, LongKey key, boolean up) {
        requirePresent(handle, key);
        if (!(key.definition() instanceof CounterStatistic counter))
            throw new IllegalArgumentException("Expected counter: " + key.id());
        addLong(handle, key, counter.step(up));
    }

    /** Explicitly refresh a formula after an external input changes. */
    public void invalidateDerived(EntityHandle handle, DoubleKey key) {
        requirePresent(handle, key);
        var frame = before(handle, EventCause.INVALIDATION);
        if (!(key.definition() instanceof DerivedStatistic))
            throw new IllegalArgumentException("Expected formula: " + key.id());
        var edited = calculations.before(handle, key);
        edited.calculations.invalidate(key.index());
        calculations.changed(edited, key);
        commit(handle, edited);
        publish(frame, handle);
    }

    public double capacity(EntityHandle handle, DoubleKey key) {
        requirePresent(handle, key);
        if (!(key.definition() instanceof ResourceStatistic))
            throw new IllegalArgumentException("Expected resource: " + key.id());
        return calculations.capacity(handle, key);
    }

    public void setCurrent(EntityHandle handle, DoubleKey key, double value) {
        capacity(handle, key);
        setBaseDouble(handle, key, value);
    }

    private static void validateAmount(double amount) {
        if (!Double.isFinite(amount) || amount < 0)
            throw new IllegalArgumentException("Expected finite non-negative amount");
    }

    public void restore(EntityHandle handle, DoubleKey key, double amount) {
        validateAmount(amount);
        double max = capacity(handle, key);
        setBaseDouble(handle, key, Math.min(max, handle.doubles[key.slot()] + amount));
    }

    public boolean tryConsume(EntityHandle handle, DoubleKey key, double amount) {
        validateAmount(amount);
        capacity(handle, key);
        double current = handle.doubles[key.slot()];
        if (amount > current - key.minimum()) return false;
        setBaseDouble(handle, key, current - amount);
        return true;
    }

    public void consume(EntityHandle handle, DoubleKey key, double amount) {
        if (!tryConsume(handle, key, amount)) throw new IllegalStateException("Insufficient " + key.id());
    }

    /** Validate every cost against the original state before committing the new amounts together. */
    public boolean tryConsume(EntityHandle handle, Map<DoubleKey, Double> costs) {
        checkHandle(handle);
        var frame = before(handle, EventCause.WRITE);
        var snapshot = Map.copyOf(costs);
        for (var entry : snapshot.entrySet()) {
            var key = entry.getKey();
            validateAmount(entry.getValue());
            capacity(handle, key);
            if (entry.getValue() > handle.doubles[key.slot()] - key.minimum()) return false;
        }
        var edited = calculations.stage(handle);
        snapshot.forEach((key, cost) -> setBaseDouble(edited, key, handle.doubles[key.slot()] - cost));
        commit(handle, edited);
        publish(frame, handle);
        return true;
    }

    public <T> T get(EntityHandle handle, StatisticKey<T> key) {
        requirePresent(handle, key);
        int slot = key.slot();
        if (key instanceof DoubleKey k) return key.type().cast(getDouble(handle, k));
        if (key instanceof LongKey k) return key.type().cast(getLong(handle, k));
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
            var frame = before(handle, EventCause.WRITE);
            var definition = (CustomStatistic<T>) key.definition();
            T copy = definition.copy(value);
            definition.validate(copy);
            handle.objects[key.slot()] = copy;
            handle.present.set(key.index());
            publish(frame, handle);
        }
    }

    public synchronized Map<String, StatisticRegistryEntry> legacyEntries() {
        return Map.copyOf(legacy);
    }

    public void createLegacy(String id, Statable owner) {
        createLegacy(id, owner, Objects.requireNonNull(owner.uuid()));
    }

    private void createLegacy(String id, Statable owner, UUID uuid) {
        checkOwner();
        bus.checkMutation();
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
        if (!legacyOnly) bus.flush();
    }

    private void checkAvailable(UUID uuid, StatisticKey<?> key) {
        var existing = entities.get(uuid);
        if (existing != null && has(existing, key))
            throw new IllegalStateException("Statistic " + key.id() + " already loaded for " + uuid);
    }

    private synchronized void publishLegacy(String id, Statable owner, UUID uuid, IStatistic value) {
        var key = registry().key(id);
        checkAvailable(uuid, key);
        var handle = entities.get(uuid);
        if (handle == null) {
            initialize(owner, uuid, resolver.resolve(owner, Set.of()), Map.of(), value);
            return;
        }
        if (handle.owner != owner) throw new IllegalStateException("UUID already attached: " + uuid);
        var frame = before(handle, EventCause.ADD);
        storeLegacy(handle, key, value);
        publish(frame, handle);
    }

    private void storeLegacy(EntityHandle handle, StatisticKey<?> key, IStatistic value) {
        if (handle.legacyOrder == null) handle.legacyOrder = new ArrayList<>();
        handle.legacyOrder.add(key);
        handle.objects[key.slot()] = value;
        handle.present.set(key.index());
    }

    public synchronized List<IStatistic> legacyValues(UUID id) {
        checkOwner();
        var handle = entities.get(Objects.requireNonNull(id));
        if (handle == null || handle.legacyOrder == null) return List.of();
        var values = new ArrayList<IStatistic>();
        for (var key : handle.legacyOrder) values.add((IStatistic) handle.objects[key.slot()]);
        return List.copyOf(values);
    }

    public synchronized Map<UUID, List<IStatistic>> legacySnapshot() {
        checkOwner();
        var result = new HashMap<UUID, List<IStatistic>>();
        for (var id : entities.keySet()) {
            var values = legacyValues(id);
            if (!values.isEmpty()) result.put(id, values);
        }
        return Map.copyOf(result);
    }

    public void destroyLegacyEntity(UUID uuid) {
        synchronized (this) {
            if (state == State.READY) detach(uuid);
        }
        if (!legacyOnly) bus.flush();
    }

    public IStatistic legacyValue(UUID uuid, String id, boolean destroy) {
        var value = accessLegacy(uuid, id, destroy);
        if (destroy && !legacyOnly) bus.flush();
        return value;
    }

    private synchronized IStatistic accessLegacy(UUID uuid, String id, boolean destroy) {
        checkOwner();
        if (calculations != null) calculations.checkAccess();
        var handle = entities.get(Objects.requireNonNull(uuid));
        if (handle == null || !legacy.containsKey(id)) return null;
        var key = registry.key(id);
        var value = (IStatistic) handle.objects[key.slot()];
        if (destroy && remove(handle, key) && handle.present.isEmpty()) detach(uuid);
        return value;
    }

    @Override
    public void close() {
        checkOwner();
        bus.checkMutation();
        if (ticking || bus.batching()) throw new IllegalStateException("Cannot close during an update or batch");
        if (calculations != null) calculations.checkAccess();
        calculations = null;
        if (updates != null) updates.close();
        updates = null;
        state = State.CLOSED;
        if (commands != null) commands.close();
        bus.close();
        if (commands != null) {
            dirtyOwners.clear();
            published.clear();
            snapshotKeys = null;
        }
        events = null;
        listenerKeys.clear();
        entities.values().forEach(EntityHandle::invalidate);
        entities.clear();
        legacy.clear();
        modifierDefinitions.clear();
        definitions.clear();
        profiles.clear();
        selectors.clear();
        resolver = null;
        registry = null;
        snapshots.clear();
    }
}
