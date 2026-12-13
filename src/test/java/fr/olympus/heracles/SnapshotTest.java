package fr.olympus.heracles;

import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.serialization.*;
import fr.olympus.heracles.stats.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SnapshotTest {
    private static final UUID ID = new UUID(12, 34);
    private static final Statable OWNER = () -> ID;
    private static final BinaryStatisticCodec BINARY = new BinaryStatisticCodec();
    private static final StatisticCodec<String> LABEL = new StatisticCodec<>() {
        public String id() { return "utf8/v1"; }
        public byte[] encode(String label) { return label.getBytes(StandardCharsets.UTF_8); }
        public String decode(byte[] payload) { return new String(payload, StandardCharsets.UTF_8); }
    };

    private static HeraclesContext world(boolean extra, boolean codec) {
        var world = HeraclesContext.create();
        if (extra) world.register(new DoubleStatistic("aaa", 0));
        world.register(new DoubleStatistic("power", 30));
        world.register(new BooleanStatistic("alive", true));
        world.register(new CounterStatistic("xp", 0));
        world.register(new DerivedStatistic("max", Set.of("power"), c -> c.getDouble("power") * 2, true));
        world.register(new ResourceStatistic("health", 50, 0, "max", CapacityPolicy.KEEP_RATIO));
        world.register(new TemporalStatistic("age", 1, 1));
        world.register(new CustomStatistic<>("nom 🐉", String.class, "Épée", s -> s));
        world.registerProfile(new fr.olympus.heracles.assignment.StatisticProfile("hero", Map.of()));
        if (codec) world.snapshots().registerCodec("nom 🐉", LABEL);
        world.freeze();
        return world;
    }

    private static EntityHandle hero(HeraclesContext world) {
        var handle = world.attach(OWNER, Set.of("hero"));
        var registry = world.registry();
        for (String id : List.of("power", "max", "health", "age", "alive", "xp", "nom 🐉"))
            world.add(handle, registry.key(id));
        return handle;
    }

    @Test void roundTripAcrossRegistriesWithAbsoluteSimulationClocks() throws IOException {
        try (var source = world(false, true); var target = world(true, true)) {
            var h = hero(source);
            var power = source.registry().doubleKey("power");
            source.update(20);
            source.applyModifier(h, new StatisticModifier(power, new ModifierSource("ring"), "bonus",
                    ModifierOperation.ADD, 10.0).withDeadline(120L));
            source.applyModifier(h, new StatisticModifier(power, new ModifierSource("spell"), "permanent",
                    ModifierOperation.ADD, 5.0));
            source.setCurrent(h, source.registry().doubleKey("health"), 70);
            source.setBaseLong(h, source.registry().longKey("xp"), 1L << 59);
            source.update(25);
            var snapshot = source.snapshots().capture();
            byte[] binary = BINARY.encode(snapshot);
            assertArrayEquals(binary, BINARY.encode(BINARY.decode(binary)));
            target.update(1000);
            var report = target.snapshots().restore(BINARY.decode(binary), id -> OWNER);
            assertEquals(List.of(ID), report.published());
            var restored = target.handle(ID);
            assertNotEquals(power.index(), target.registry().doubleKey("power").index());
            assertEquals(snapshot, target.snapshots().capture());
            assertEquals(70, target.getDouble(restored, target.registry().doubleKey("health")));
            assertEquals(90, target.capacity(restored, target.registry().doubleKey("health")));
            target.update(74);
            assertEquals(45, target.getDouble(restored, target.registry().doubleKey("power")));
            target.update(1);
            assertEquals(35, target.getDouble(restored, target.registry().doubleKey("power")));
            assertEquals(70, target.capacity(restored, target.registry().doubleKey("health")));
        }
    }

    @Test void rejectsCorruptCountsTagsFlagsAndTruncation() throws IOException {
        var image = new EntityStatisticSnapshot(ID, Set.of(), Map.of("x",
                new StatisticValue(StatisticValue.Kind.BOOLEAN, true)), List.of());
        byte[] binary = BINARY.encode(new StatisticSnapshot(List.of(image)));
        for (int i = 0; i < binary.length; i++) {
            byte[] truncated = Arrays.copyOf(binary, i);
            assertThrows(IOException.class, () -> BINARY.decode(truncated), "length " + i);
        }
        for (int index : new int[]{0, 5, 7, 9, 41, 46}) {
            byte[] corrupt = binary.clone();
            corrupt[index] = (byte) 0xff;
            assertThrows(IOException.class, () -> BINARY.decode(corrupt), "index " + index);
        }
        byte[] huge = binary.clone();
        ByteBuffer.wrap(huge).putInt(8, Integer.MAX_VALUE);
        assertThrows(IOException.class, () -> BINARY.decode(huge));
        assertThrows(IllegalArgumentException.class, () -> new StatisticSnapshot(List.of(image, image)));
    }

    @Test void preservesVersionOneBytesAndRejectsMalformedText() throws IOException {
        byte[] original = Base64.getDecoder().decode("SEVSQwABAAAAAAABAAAAAAAAAAwAAAAAAAAAIgAAAAIAAAAEaGVybwAAAAZow6lyb3MAAAAIAAAABmNsw6ktMAEAAAAIgAAAAAAAAAAAAAAGY2zDqS0xAgAAAAiAAAAAAAAAAAAAAAZjbMOpLTIDAAAAAQEAAAAGY2zDqS0zBAAAAAg/9AAAAAAAAAAAAAZjbMOpLTQFAAAACEAOAAAAAAAAAAAABmNsw6ktNQYAAAAAAAAABmNsw6ktNgcAAAAPAAAACGNvZGVjL3YxAP+AAAAABmNsw6ktNwgAAAAIf/////////8AAAACAAAAQQEAAAAGY2zDqS0wAAAAC8OpcXVpcGVtZW50AAAAB3ZpdGVzc2UABv////4AAAADAD/AAAAAAAAAAQAAAAAAAAB7AAAAMAEAAAAGY2zDqS0xAAAABXRpbWVyAAAABGJ1ZmYEAAAAAAMAAAAAAQAAAAAAAAAqAA==");
        var image = BINARY.decode(original);
        assertEquals(8, image.entities().getFirst().values().size());
        assertEquals(2, image.entities().getFirst().modifiers().size());
        assertArrayEquals(original, BINARY.encode(image));
        original[44] = (byte) 0xff; // First non-ASCII profile.
        assertThrows(IOException.class, () -> BINARY.decode(original));
        var bad = new EntityStatisticSnapshot(ID, Set.of("\uD800"), Map.of(), List.of());
        assertThrows(IOException.class, () -> BINARY.encode(new StatisticSnapshot(List.of(bad))));
    }

    @Test void primitiveTrackingKeepsResourceInvalidationsAndSkipsUnchangedWrites() {
        try (var source = world(false, true)) {
            var handle = source.attach(OWNER);
            var power = source.registry().doubleKey("power");
            source.setBaseDouble(handle, power, 30);
            var initial = source.snapshots().delta(ID, null);
            source.setBaseDouble(handle, power, 30);
            var idle = source.snapshots().delta(ID, initial.cursor());
            assertEquals(initial.cursor(), idle.cursor());
            assertSame(idle, source.snapshots().delta(ID, idle.cursor()));
            source.add(handle, source.registry().doubleKey("max"));
            source.add(handle, source.registry().doubleKey("health"));
            var withResource = source.snapshots().delta(ID, idle.cursor());
            source.setBaseDouble(handle, power, 10);
            var changed = source.snapshots().delta(ID, withResource.cursor());
            assertEquals(Set.of("power", "health"), changed.changes().values().keySet());
            assertEquals(50.0 / 3.0, (double) changed.changes().values().get("health").value(), 1e-12);
        }
    }

    @Test void tolerantReportsUnknownIdsAndMissingCodecsAndStrictKeepsOldState() {
        try (var source = world(false, true); var target = world(false, false)) {
            hero(source);
            var old = target.attach(OWNER);
            var key = target.registry().doubleKey("power");
            target.setBaseDouble(old, key, 17);
            var image = source.snapshots().capture(source.handle(ID));
            assertThrows(IllegalArgumentException.class, () -> target.snapshots().restore(OWNER, image));
            assertEquals(17, target.getDouble(old, key));
            var values = new HashMap<>(image.values());
            values.put("unknown", new StatisticValue(StatisticValue.Kind.LONG, 5L));
            var incoming = new EntityStatisticSnapshot(ID, image.profiles(), values, image.modifiers());
            var report = target.snapshots().restore(new StatisticSnapshot(List.of(incoming)), id -> OWNER, ImportMode.TOLERANT);
            assertEquals(List.of(ID), report.published());
            assertEquals(Set.of("unknown", "nom 🐉"), new HashSet<>(report.ignored().stream()
                    .map(ImportReport.Issue::entry).toList()));
            assertSame(old, target.handle(ID));
            assertEquals(30, target.getDouble(old, key));
        }
    }

    @Test void strictMultiEntityImportCommitsOnlyEarlierValidEntities() {
        try (var source = world(false, true); var target = world(false, true)) {
            hero(source);
            var badId = new UUID(12, 99);
            var bad = new EntityStatisticSnapshot(badId, Set.of(), Map.of("max",
                    new StatisticValue(StatisticValue.Kind.DERIVED, null)), List.of());
            var multi = new StatisticSnapshot(List.of(source.snapshots().capture(source.handle(ID)), bad));
            assertThrows(IllegalArgumentException.class,
                    () -> target.snapshots().restore(multi, id -> () -> id, ImportMode.STRICT));
            assertNotNull(target.handle(ID));
            assertNull(target.handle(badId));
        }
    }

    @Test void independentReadersKeepTombstonesAndReceiveNewGenerations() {
        try (var source = world(false, true); var target = world(true, true)) {
            var handle = hero(source);
            var start = source.snapshots().delta(ID, null);
            var a = target.snapshots().apply(OWNER, null, start);
            var b = start.cursor();
            var xp = source.registry().longKey("xp");
            source.setBaseLong(handle, xp, 123);
            var first = source.snapshots().delta(ID, a);
            a = target.snapshots().apply(OWNER, a, first);
            source.remove(handle, xp);
            var second = source.snapshots().delta(ID, a);
            var slow = source.snapshots().delta(ID, b);
            assertEquals(Set.of("xp"), second.removed());
            assertEquals(second.removed(), slow.removed());
            var previous = a;
            a = target.snapshots().apply(OWNER, a, second);
            assertThrows(IllegalArgumentException.class, () -> target.snapshots().apply(OWNER, previous, first));
            assertFalse(target.has(target.handle(ID), target.registry().longKey("xp")));
            assertEquals(a, source.snapshots().delta(ID, a).cursor());
            source.detach(ID);
            a = target.snapshots().apply(OWNER, a, source.snapshots().delta(ID, a));
            assertNull(target.handle(ID));
            source.attach(OWNER);
            var fresh = source.snapshots().delta(ID, a);
            assertTrue(fresh.full());
            assertNotEquals(a.generation(), fresh.cursor().generation());
        }
    }

    @Test void temporaryEffectExpirationAdvancesRevisionEvenWithoutBaseChange() {
        try (var world = world(false, true)) {
            var handle = hero(world);
            var power = world.registry().doubleKey("power");
            world.applyModifier(handle, new StatisticModifier(power, new ModifierSource("ring"), "test",
                    ModifierOperation.ADD, 0.0).withDeadline(10L));
            var start = world.snapshots().delta(ID, null).cursor();
            world.update(10);
            var delta = world.snapshots().delta(ID, start);
            assertTrue(delta.cursor().revision() > start.revision());
            assertTrue(delta.changes().modifiers().isEmpty());
        }
    }

    @RepeatedTest(4) void delayedConsumersConverge(RepetitionInfo run) {
        var random = new Random(1907L + run.getCurrentRepetition());
        try (var source = world(false, true); var fast = world(true, true); var slow = world(true, true)) {
            var handle = hero(source);
            var cursors = new ReplicationCursor[2];
            var targets = List.of(fast, slow);
            var xp = source.registry().longKey("xp");
            for (int step = 0; step < 150; step++) {
                if (random.nextBoolean()) source.setBaseLong(handle, xp, random.nextLong());
                else source.remove(handle, xp);
                for (int i = 0; i < targets.size(); i++) {
                    if (i == 1 && step % 11 != 0 && step != 149) continue;
                    var target = targets.get(i).snapshots();
                    cursors[i] = target.apply(OWNER, cursors[i], source.snapshots().delta(ID, cursors[i]));
                    assertEquals(source.snapshots().capture(), target.capture());
                }
            }
        }
    }
}
