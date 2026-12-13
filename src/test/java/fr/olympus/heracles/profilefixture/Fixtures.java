package fr.olympus.heracles.profilefixture;

import fr.olympus.heracles.assignment.*;
import fr.olympus.heracles.stats.*;
import java.util.*;

public final class Fixtures {
    public interface Living extends Statable {}
    public static class Actor implements Living, GroupedStatable {
        public final UUID uuid = UUID.randomUUID();
        public Set<String> groups = Set.of(" Red ", "BLUE");
        public UUID uuid() { return uuid; }
        public Set<String> groups() { return groups; }
    }

    @StatisticAnnotation(id = "health", targets = Living.class, groups = {"red", "blue"},
            groupMatch = GroupMatch.ALL, profiles = "base")
    public static class Health extends DoubleStatistic {
        public Health() { super(100); }
    }

    @StatisticAnnotation(id = "armor", targets = Actor.class, groups = {"green", "blue"})
    public static class Armor extends Statistic {}

    @StatisticAnnotation(id = "power")
    public static class Power extends LongStatistic {
        public Power() { super("power", 1); }
    }

    @StatisticProfileAnnotation(id = "child")
    public static class Child extends StatisticProfile {
        public Child() { super("child", Set.of("base", "second"), Set.of(), Map.of("power", 7L), 0); }
    }

    @StatisticProfileAnnotation(id = "base")
    public static class Base extends StatisticProfile {
        public Base() { super("base", Map.of("power", 4L)); }
    }

    @StatisticProfileAnnotation(id = "second")
    public static class Second extends StatisticProfile {
        public Second() { super("second", Set.of(), Set.of("power"), Map.of(), 0); }
    }
}
