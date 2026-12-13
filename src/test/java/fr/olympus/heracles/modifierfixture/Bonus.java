package fr.olympus.heracles.modifierfixture;

import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.StatisticRegistry;

@ModifierAnnotation(id = "bonus")
public final class Bonus implements ModifierDefinition {
    @Override
    public StatisticModifier create(StatisticRegistry registry, ModifierSource source) {
        return new StatisticModifier(registry.longKey("xp"), source, "bonus", ModifierOperation.ADD, 5L);
    }
}
