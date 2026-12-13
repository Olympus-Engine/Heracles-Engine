package fr.olympus.heracles.modifier;

import fr.olympus.heracles.register.StatisticRegistry;

/** Reusable factory. Duration and source belong to the application. */
@FunctionalInterface
public interface ModifierDefinition {
    StatisticModifier create(StatisticRegistry registry, ModifierSource source);
}
