package fr.olympus.heracles.modifier;

import fr.olympus.heracles.register.StatisticKey;

/** Identity is local to one application, including after replacement. */
public final class ModifierHandle {
    final StatisticKey<?> key;
    final long sequence;

    ModifierHandle(StatisticKey<?> key, long sequence) {
        this.key = key;
        this.sequence = sequence;
    }
}
