package fr.olympus.heracles.serialization;

import java.util.*;

public record ReplicationCursor(UUID owner, UUID generation, long revision) {
    public ReplicationCursor {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(generation);
        if (revision <= 0) throw new IllegalArgumentException("Invalid revision");
    }
}
