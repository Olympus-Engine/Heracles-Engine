package fr.olympus.heracles.register;

import fr.olympus.heracles.assignment.*;
import fr.olympus.heracles.modifier.*;
import fr.olympus.heracles.event.*;
import java.util.HashMap;
import fr.olympus.heracles.Heracles;
import fr.olympus.heracles.HeraclesContext;
import fr.olympus.heracles.stats.StatisticDefinition;
import fr.olympus.heracles.stats.IStatistic;
import fr.olympus.heracles.stats.StatisticAnnotation;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ScanResult;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.ArrayList;

/**
 * Utility class for automatically registering statistics
 * by scanning specified base packages for annotated classes.
 */
public final class AutoRegistrar {

    // Prevent instantiation
    private AutoRegistrar() {
    }


    /**
     * Registers components based on the specified type and base packages.
     *
     * @param type         The type of components to register. see {@link RegisterType}.
     * @param basePackages The base packages to scan for components.
     * @throws IllegalArgumentException if type is null or basePackages is null/empty.
     * @throws IllegalStateException    if any annotated class is invalid or an ID collides
     */
    public static void register(RegisterType type, String... basePackages) {
        Heracles.context().autoRegister(type, basePackages);
    }

    public static void scan(HeraclesContext context, RegisterType type, String... basePackages) {
        if (type == null) throw new IllegalArgumentException("type cannot be null.");
        if (basePackages == null || basePackages.length == 0)
            throw new IllegalArgumentException("basePackages required.");

        for (String basePackage : basePackages) {
            if (basePackage == null || basePackage.isBlank()) {
                throw new IllegalArgumentException("basePackages must contain non-blank package names.");
            }
        }

        var definitions = new ArrayList<StatisticDefinition<?>>();
        var modifiers = new HashMap<String, ModifierDefinition>();
        var profiles = new ArrayList<StatisticProfile>();
        var selectors = new HashMap<String, StatisticSelector>();
        var entries = new ArrayList<StatisticRegistryEntry>();
        var callbacks = new java.util.LinkedHashMap<java.lang.reflect.Method,
                java.util.function.Consumer<StatisticEvent>>();

        try (ScanResult scan = new ClassGraph()
                .enableClassInfo()
                .enableAnnotationInfo()
                .enableMethodInfo()
                .ignoreMethodVisibility()
                .acceptPackages(basePackages)
                .scan()) {

            if (type == RegisterType.ALL || type == RegisterType.STATS) {

                for (var candidate : scan.getClassesWithAnnotation(StatisticAnnotation.class.getName())) {
                    var clazz = candidate.loadClass();
                    if (StatisticDefinition.class.isAssignableFrom(clazz)) {
                        definitions.add(resolveDefinition(clazz));
                    } else {
                        var entry = resolveEntry(clazz);
                        entries.add(entry);
                        selectors.put(entry.id(), StatisticSelector.from(clazz.getAnnotation(StatisticAnnotation.class)));
                    }
                }
            }
            if (type == RegisterType.ALL || type == RegisterType.PROFILES) {
                for (var candidate : scan.getClassesWithAnnotation(StatisticProfileAnnotation.class.getName())) {
                    profiles.add(resolveProfile(candidate.loadClass()));
                }
            }
            if (type == RegisterType.ALL || type == RegisterType.MODIFIERS) {
                for (var candidate : scan.getClassesWithAnnotation(ModifierAnnotation.class.getName())) {
                    var clazz = candidate.loadClass();
                    String id = clazz.getAnnotation(ModifierAnnotation.class).id();
                    if (modifiers.put(id, instantiate(clazz, ModifierDefinition.class)) != null)
                        throw new IllegalStateException("Duplicate modifier: " + id);
                }
            }
            if (type == RegisterType.ALL || type == RegisterType.LISTENERS) {
                for (var candidate : scan.getClassesWithMethodAnnotation(StatisticListener.class.getName())) {
                    var methods = candidate.loadClass().getDeclaredMethods();
                    java.util.Arrays.sort(methods, java.util.Comparator.comparing(java.lang.reflect.Method::toString));
                    for (var method : methods) {
                        if (method.isAnnotationPresent(StatisticListener.class))
                            callbacks.put(method, StatisticEventBus.resolve(method));
                    }
                }
            }
        }
        context.registerBatch(definitions, entries, profiles, selectors, modifiers);
        callbacks.forEach(context::registerListener);
    }

    private static <T> T instantiate(Class<?> clazz, Class<T> type) {
        try {
            var constructor = clazz.asSubclass(type).getDeclaredConstructor();
            if (!constructor.trySetAccessible()) throw new IllegalStateException("Inaccessible: " + clazz);
            return constructor.newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException("Invalid " + type.getSimpleName() + ": " + clazz, e);
        }
    }

    private static StatisticProfile resolveProfile(Class<?> clazz) {
        var profile = instantiate(clazz, StatisticProfile.class);
        if (!profile.id().equals(clazz.getAnnotation(StatisticProfileAnnotation.class).id()))
            throw new IllegalStateException("Mismatched profile ID: " + clazz);
        return profile;
    }

    private static StatisticDefinition<?> resolveDefinition(Class<?> clazz) {
        var definition = instantiate(clazz, StatisticDefinition.class);
        if (!definition.id().equals(clazz.getAnnotation(StatisticAnnotation.class).id()))
            throw new IllegalStateException("Mismatched statistic ID: " + clazz);
        return definition;
    }

    private static StatisticRegistryEntry resolveEntry(Class<?> candidate) {
        if (!IStatistic.class.isAssignableFrom(candidate) || Modifier.isAbstract(candidate.getModifiers())) {
            throw new IllegalStateException("Annotated class must be a concrete IStatistic: " + candidate.getName());
        }
        String id = candidate.getAnnotation(StatisticAnnotation.class).id();
        if (id.isBlank()) {
            throw new IllegalStateException("Blank statistic ID on " + candidate.getName());
        }
        Class<? extends IStatistic> type = candidate.asSubclass(IStatistic.class);
        try {
            Constructor<? extends IStatistic> constructor = type.getDeclaredConstructor();
            if (!constructor.trySetAccessible()) {
                throw new IllegalStateException("Cannot access statistic constructor: " + type.getName());
            }
            return new StatisticRegistryEntry(id, () -> newInstance(constructor));
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Statistic requires a no-argument constructor: " + type.getName(), e);
        } catch (SecurityException e) {
            throw new IllegalStateException("Cannot access statistic constructor: " + type.getName(), e);
        }
    }

    private static IStatistic newInstance(Constructor<? extends IStatistic> constructor) {
        try {
            return constructor.newInstance();
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Statistic constructor failed: " + constructor.getDeclaringClass().getName(),
                    e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate statistic: " + constructor.getDeclaringClass().getName(), e);
        }
    }
}
