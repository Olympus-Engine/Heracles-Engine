package fr.olympus.heracles.serialization;

import java.util.*;

public record StatisticValue(Kind kind, Object value) {
    public enum Kind {
        DOUBLE(1, Double.class), LONG(2, Long.class), BOOLEAN(3, Boolean.class),
        RESOURCE(4, Double.class), TEMPORAL(5, Double.class), DERIVED(6, Void.class),
        CUSTOM(7, Custom.class), COUNTER(8, Long.class);

        private final int tag;
        private final Class<?> type;

        Kind(int tag, Class<?> type) { this.tag = tag; this.type = type; }
        public int tag() { return tag; }
    }

    /** Canonical base64 is an immutable representation of an opaque codec payload. */
    public record Custom(String codec, String payload) {
        public Custom {
            if (codec == null || codec.isBlank()) throw new IllegalArgumentException("Invalid codec ID");
            payload = Base64.getEncoder().encodeToString(Base64.getDecoder().decode(payload));
        }
    }

    public StatisticValue {
        Objects.requireNonNull(kind);
        if (kind == Kind.DERIVED ? value != null : !kind.type.isInstance(value))
            throw new IllegalArgumentException("Invalid value for " + kind);
        if (value instanceof Double number && !Double.isFinite(number))
            throw new IllegalArgumentException("Non-finite snapshot value");
    }
}
