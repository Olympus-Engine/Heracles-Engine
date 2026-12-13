package fr.olympus.heracles.serialization;

import fr.olympus.heracles.modifier.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Version 1 HERC format. Limits also apply to encoding. */
public final class BinaryStatisticCodec {
    private static final int MAGIC = 0x48455243;
    public static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final int MAX_PAYLOAD = 1024 * 1024;
    public static final int MAX_CUSTOM_BYTES = MAX_PAYLOAD - 4096 - Integer.BYTES;
    private static final int MAX_TEXT = 4096;
    private static final int MAX_ENTITIES = 100_000;
    private static final int MAX_ENTRIES = 65_536;
    private static final int MAX_PROFILES = 4096;
    private static final StatisticValue.Kind[] KINDS = StatisticValue.Kind.values();
    private static final ModifierOperation[] OPERATIONS = {
            ModifierOperation.ADD, ModifierOperation.SUBTRACT, ModifierOperation.ADD_PERCENT,
            ModifierOperation.MULTIPLY, ModifierOperation.OVERRIDE, ModifierOperation.CLAMP_MIN, ModifierOperation.CLAMP_MAX
    };
    private static final ModifierStackPolicy[] POLICIES = {
            ModifierStackPolicy.STACK, ModifierStackPolicy.UNIQUE, ModifierStackPolicy.REPLACE,
            ModifierStackPolicy.REFRESH_DURATION, ModifierStackPolicy.KEEP_HIGHEST,
            ModifierStackPolicy.KEEP_LOWEST, ModifierStackPolicy.LIMITED_STACK
    };

    private interface Writer { void write(DataOutputStream out) throws IOException; }

    private static byte[] encode(int limit, Writer writer) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(new FilterOutputStream(bytes) {
            private void check(int length) throws IOException {
                if (length > limit - bytes.size()) throw new IOException("HERC length limit exceeded");
            }
            @Override public void write(int value) throws IOException {
                check(1);
                bytes.write(value);
            }
            @Override public void write(byte[] buffer, int start, int length) throws IOException {
                check(length);
                bytes.write(buffer, start, length);
            }
        });
        writer.write(out);
        return bytes.toByteArray();
    }

    public byte[] encode(StatisticSnapshot snapshot) throws IOException {
        return encode(MAX_BYTES, out -> {
            out.writeInt(MAGIC);
            out.writeShort(snapshot.version());
            out.writeShort(0);
            count(out, snapshot.entities().size(), MAX_ENTITIES);
            for (var entity : snapshot.entities()) {
                out.writeLong(entity.owner().getMostSignificantBits());
                out.writeLong(entity.owner().getLeastSignificantBits());
                count(out, entity.profiles().size(), MAX_PROFILES);
                for (String profile : new TreeSet<>(entity.profiles())) text(out, profile);
                count(out, entity.values().size(), MAX_ENTRIES);
                for (var entry : new TreeMap<>(entity.values()).entrySet()) {
                    text(out, entry.getKey());
                    var value = entry.getValue();
                    out.writeByte(value.kind().tag());
                    int size = fixedSize(value.kind());
                    if (size >= 0) {
                        out.writeInt(size);
                        value(out, value);
                    } else {
                        payload(out, encode(MAX_PAYLOAD, nested -> value(nested, value)));
                    }
                }
                count(out, entity.modifiers().size(), MAX_ENTRIES);
                for (var modifier : entity.modifiers())
                    payload(out, encode(MAX_PAYLOAD, nested -> modifier(nested, modifier)));
            }
        });
    }

    public StatisticSnapshot decode(byte[] input) throws IOException {
        if (input.length > MAX_BYTES) throw new IOException("HERC input limit exceeded");
        var in = new DataInputStream(new ByteArrayInputStream(input));
        if (in.readInt() != MAGIC) throw new IOException("Invalid HERC magic");
        int version = in.readUnsignedShort();
        if (version != StatisticSnapshot.VERSION) throw new IOException("Unsupported HERC version " + version);
        if (in.readUnsignedShort() != 0) throw new IOException("Unsupported HERC flags");
        try {
            int size = count(in, MAX_ENTITIES);
            var entities = new ArrayList<EntityStatisticSnapshot>();
            for (int i = 0; i < size; i++) entities.add(entity(in));
            end(in);
            return new StatisticSnapshot(version, entities);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid HERC content", ex);
        }
    }

    private static EntityStatisticSnapshot entity(DataInputStream in) throws IOException {
        var owner = new UUID(in.readLong(), in.readLong());
        var profiles = new LinkedHashSet<String>();
        for (int n = count(in, MAX_PROFILES); n > 0; n--)
            if (!profiles.add(text(in))) throw new IOException("Duplicate profile");
        var values = new LinkedHashMap<String, StatisticValue>();
        for (int n = count(in, MAX_ENTRIES); n > 0; n--) {
            String id = text(in);
            int tag = in.readUnsignedByte();
            StatisticValue.Kind kind = null;
            for (var candidate : KINDS) if (candidate.tag() == tag) kind = candidate;
            if (kind == null) throw new IOException("Unknown statistic tag " + tag);
            StatisticValue entry;
            int size = fixedSize(kind);
            if (size >= 0) {
                if (count(in, MAX_PAYLOAD) != size) throw new IOException("Invalid HERC scalar length");
                entry = value(in, kind);
            } else {
                var nested = frame(in);
                entry = value(nested, kind);
                end(nested);
            }
            if (values.putIfAbsent(id, entry) != null) throw new IOException("Duplicate statistic " + id);
        }
        var modifiers = new ArrayList<ModifierSnapshot>();
        for (int n = count(in, MAX_ENTRIES); n > 0; n--) {
            var nested = frame(in);
            modifiers.add(modifier(nested));
            end(nested);
        }
        return new EntityStatisticSnapshot(owner, profiles, values, modifiers);
    }

    private static int fixedSize(StatisticValue.Kind kind) {
        return switch (kind) {
            case DOUBLE, RESOURCE, TEMPORAL, LONG, COUNTER -> Long.BYTES;
            case BOOLEAN -> 1;
            case DERIVED -> 0;
            case CUSTOM -> -1;
        };
    }

    private static void value(DataOutputStream out, StatisticValue entry) throws IOException {
        switch (entry.kind()) {
            case DOUBLE, RESOURCE, TEMPORAL -> out.writeDouble((Double) entry.value());
            case LONG, COUNTER -> out.writeLong((Long) entry.value());
            case BOOLEAN -> out.writeBoolean((Boolean) entry.value());
            case DERIVED -> { }
            case CUSTOM -> {
                var custom = (StatisticValue.Custom) entry.value();
                text(out, custom.codec());
                out.write(Base64.getDecoder().decode(custom.payload()));
            }
        }
    }

    private static StatisticValue value(DataInputStream in, StatisticValue.Kind kind) throws IOException {
        Object value = switch (kind) {
            case DOUBLE, RESOURCE, TEMPORAL -> in.readDouble();
            case LONG, COUNTER -> in.readLong();
            case BOOLEAN -> flag(in);
            case DERIVED -> null;
            case CUSTOM -> new StatisticValue.Custom(text(in), Base64.getEncoder().encodeToString(in.readAllBytes()));
        };
        return new StatisticValue(kind, value);
    }

    private static void modifier(DataOutputStream out, ModifierSnapshot entry) throws IOException {
        out.writeByte(1);
        text(out, entry.key());
        text(out, entry.source());
        text(out, entry.group());
        out.writeByte(Arrays.asList(OPERATIONS).indexOf(entry.operation()));
        out.writeByte(Arrays.asList(POLICIES).indexOf(entry.policy()));
        out.writeInt(entry.priority());
        out.writeInt(entry.limit());
        out.writeBoolean(entry.magnitude() instanceof Long);
        if (entry.magnitude() instanceof Long number) out.writeLong(number);
        else out.writeDouble(entry.magnitude().doubleValue());
        out.writeBoolean(entry.remainingNanos() != null);
        if (entry.remainingNanos() != null) out.writeLong(entry.remainingNanos());
    }

    private static ModifierSnapshot modifier(DataInputStream in) throws IOException {
        if (in.readUnsignedByte() != 1) throw new IOException("Unsupported modifier version");
        String key = text(in);
        String source = text(in);
        String group = text(in);
        int operation = in.readUnsignedByte();
        int policy = in.readUnsignedByte();
        if (operation >= OPERATIONS.length || policy >= POLICIES.length) throw new IOException("Unknown modifier tag");
        int priority = in.readInt();
        int limit = in.readInt();
        Number magnitude;
        if (flag(in)) magnitude = in.readLong();
        else magnitude = in.readDouble();
        Long duration = flag(in) ? in.readLong() : null;
        return new ModifierSnapshot(key, source, group, OPERATIONS[operation], magnitude, priority,
                POLICIES[policy], limit, duration);
    }

    private static boolean flag(DataInputStream in) throws IOException {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IOException("Invalid HERC boolean");
        return value == 1;
    }

    private static void count(DataOutputStream out, int count, int limit) throws IOException {
        if (count < 0 || count > limit) throw new IOException("HERC count limit exceeded");
        out.writeInt(count);
    }

    private static int count(DataInputStream in, int limit) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > limit) throw new IOException("HERC count limit exceeded");
        return count;
    }

    private static void text(DataOutputStream out, String text) throws IOException {
        if (text.length() > MAX_TEXT) throw new IOException("HERC string limit exceeded");
        // String.getBytes replaces malformed UTF-16. Preserve the format's strictness.
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (!Character.isSurrogate(current)) continue;
            if (!Character.isHighSurrogate(current) || ++i == text.length()
                    || !Character.isLowSurrogate(text.charAt(i)))
                throw new IOException("Malformed HERC text");
        }
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        count(out, bytes.length, MAX_TEXT);
        out.write(bytes);
    }

    private static String text(DataInputStream in) throws IOException {
        byte[] encoded = bytes(in, MAX_TEXT);
        for (byte value : encoded) {
            if (value < 0) return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(encoded)).toString();
        }
        return new String(encoded, StandardCharsets.ISO_8859_1);
    }

    private static byte[] bytes(DataInputStream in, int limit) throws IOException {
        int size = count(in, limit);
        if (size > in.available()) throw new EOFException("Truncated HERC record");
        return in.readNBytes(size);
    }

    private static void payload(DataOutputStream out, byte[] bytes) throws IOException {
        count(out, bytes.length, MAX_PAYLOAD);
        out.write(bytes);
    }

    private static DataInputStream frame(DataInputStream in) throws IOException {
        return new DataInputStream(new ByteArrayInputStream(bytes(in, MAX_PAYLOAD)));
    }

    private static void end(DataInputStream in) throws IOException {
        if (in.read() != -1) throw new IOException("Unexpected HERC bytes");
    }
}
