package fr.olympus.heracles.examples;

import fr.olympus.heracles.*;
import fr.olympus.heracles.assignment.StatisticProfile;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.register.DoubleKey;
import fr.olympus.heracles.stats.*;

import java.util.*;
import java.util.function.Supplier;

/** Consumer-side bindings. External APIs supply IDs, groups and costs at these boundaries. */
public final class OlympusIntegration {
    private OlympusIntegration() {}

    public record Owner(UUID uuid, Supplier<String[]> externalGroups) implements GroupedStatable {
        public Owner {
            Objects.requireNonNull(uuid);
            Objects.requireNonNull(externalGroups);
        }

        @Override public Set<String> groups() {
            String[] current = externalGroups.get();
            return current == null ? Set.of() : Set.copyOf(Arrays.asList(current));
        }
    }

    /** Bind the map from Nomos to resource IDs and pay exactly once, in Heracles. */
    public static boolean pay(HeraclesContext world, EntityHandle owner, Map<String, Double> costs) {
        var resolved = new LinkedHashMap<DoubleKey, Double>();
        costs.forEach((id, amount) -> resolved.put(world.registry().doubleKey(id), amount));
        return world.tryConsume(owner, resolved);
    }

    public static void main(String[] args) {
        try (var world = HeraclesContext.create()) {
            world.register(new ResourceStatistic("mana", 20, 0, 20));
            world.register(new ResourceStatistic("stamina", 8, 0, 8));
            world.register(new DoubleStatistic("power", 7));
            world.register(new ResourceStatistic("energy", 35, 0, 35));
            world.register(new DoubleStatistic("temperature", 60));
            world.registerProfile(new StatisticProfile("caster", Set.of(), Set.of("mana", "stamina", "power"), Map.of(), 0));
            world.registerProfile(new StatisticProfile("machine", Set.of(), Set.of("energy", "temperature"), Map.of(), 0));
            world.freeze();

            // Pass IEntity.currentUUID() and IEntity::entityGroup from the Prometheus factory.
            var caster = world.attach(new Owner(UUID.randomUUID(), () -> new String[]{"player"}), Set.of("caster"));
            var mana = world.registry().doubleKey("mana");
            var stamina = world.registry().doubleKey("stamina");
            require(!pay(world, caster, Map.of("mana", 4.0, "stamina", 15.0)));
            require(world.getDouble(caster, mana) == 20 && world.getDouble(caster, stamina) == 8);
            require(pay(world, caster, Map.of("mana", 4.0, "stamina", 3.0)));

            // An Athena prerequisite reads the effective key. Removing the competence clears its source.
            var power = world.registry().doubleKey("power");
            require(world.getDouble(caster, power) >= 5);
            var competence = new ModifierSource("athena:fire-mastery");
            world.applyModifier(caster, new StatisticModifier(power, competence, "skill", ModifierOperation.ADD, 3.0));
            require(world.getDouble(caster, power) == 10);
            require(world.removeModifiersBySource(caster, competence) == 1);

            // The game checks statistics before starting a Hephaestus manufacturing operation.
            var machine = world.attach(new Owner(UUID.randomUUID(), () -> new String[]{"forge"}), Set.of("machine"));
            var energy = world.registry().doubleKey("energy");
            var temperature = world.registry().doubleKey("temperature");
            if (world.getDouble(machine, temperature) >= 55 && world.tryConsume(machine, energy, 10)) {
                // Start the admitted recipe and drive Factory.update from the game's simulation loop.
                require(world.getDouble(machine, energy) == 25);
            } else {
                throw new IllegalStateException("Machine should meet the admission requirements");
            }
            require(world.detach(machine.uuid()));
            require(world.detach(caster.uuid()));
        }
        System.out.println("Olympus integration example passed");
    }

    private static void require(boolean passed) {
        if (!passed) throw new IllegalStateException("Integration example invariant failed");
    }
}
