package fr.olympus.heracles.modifier;

import fr.olympus.heracles.register.*;
import java.util.List;

/** Input is sorted by ascending priority and sequence. The last override wins. */
final class ModifierEngine {
    private ModifierEngine() {}

    static double calculate(DoubleKey key, double base, List<ModifierContainer.Entry> effects) {
        double flat = 0, percent = 0, multiplier = 1, override = 0;
        double min = key.minimum(), max = key.maximum();
        boolean replaced = false;
        for (var entry : effects) {
            var effect = entry.effect();
            double amount = effect.magnitude().doubleValue();
            switch (effect.operation()) {
                case ADD -> flat += amount;
                case SUBTRACT -> flat -= amount;
                case ADD_PERCENT -> percent += amount;
                case MULTIPLY -> multiplier *= amount;
                case OVERRIDE -> {
                    override = amount;
                    replaced = true;
                }
                case CLAMP_MIN -> min = Math.max(min, amount);
                case CLAMP_MAX -> max = Math.min(max, amount);
            }
        }
        if (min > max) throw new IllegalArgumentException("Conflicting bounds for " + key.id());
        double result = (base + flat + base * percent) * multiplier;
        if (!Double.isFinite(result)) throw new IllegalArgumentException("Non-finite result for " + key.id());
        return Math.clamp(replaced ? override : result, min, max);
    }

    static long calculate(LongKey key, long base, List<ModifierContainer.Entry> effects) {
        long flat = 0, multiplier = 1, override = 0;
        long min = key.minimum(), max = key.maximum();
        boolean replaced = false;
        for (var entry : effects) {
            var effect = entry.effect();
            long amount = effect.magnitude().longValue();
            switch (effect.operation()) {
                case ADD -> flat = Math.addExact(flat, amount);
                case SUBTRACT -> flat = Math.subtractExact(flat, amount);
                case ADD_PERCENT -> throw new IllegalArgumentException("No fractional long modifiers");
                case MULTIPLY -> multiplier = Math.multiplyExact(multiplier, amount);
                case OVERRIDE -> {
                    override = amount;
                    replaced = true;
                }
                case CLAMP_MIN -> min = Math.max(min, amount);
                case CLAMP_MAX -> max = Math.min(max, amount);
            }
        }
        if (min > max) throw new IllegalArgumentException("Conflicting bounds for " + key.id());
        long result = Math.multiplyExact(Math.addExact(base, flat), multiplier);
        return Math.clamp(replaced ? override : result, min, max);
    }
}
